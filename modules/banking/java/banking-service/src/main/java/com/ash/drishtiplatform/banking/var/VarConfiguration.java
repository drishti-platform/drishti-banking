/*
 * Project Drishti · Any data. Any domain. One grammar.
 *
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
 * All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL.
 *
 * This file is the confidential and proprietary property of Ashutosh Sinha.
 * Unauthorised copying, use, modification, distribution or disclosure of this
 * file, via any medium, is strictly prohibited except with the express prior
 * written permission of the copyright holder.
 *
 * See the LICENSE file in the root of this repository for the full terms.
 */
package com.ash.drishtiplatform.banking.var;

import com.ash.drishtiplatform.banking.compute.var.PositionRules;
import com.ash.drishtiplatform.framework.compute.vector.ParallelSums;
import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import com.ash.drishtiplatform.framework.identity.AuditLog;
import com.ash.drishtiplatform.framework.identity.content.ContentStore;
import com.ash.drishtiplatform.framework.packs.Pack;
import com.ash.drishtiplatform.framework.packs.PackRegistry;
import com.ash.drishtiplatform.framework.server.loads.LoadService;
import com.ash.drishtiplatform.framework.server.security.Entitlements;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

/**
 * The VaR engine's beans: its settings, the bounded pool its sums run on, the service the API answers from, the position rules (a
 * loaded pack's {@code positions:} section, else {@code drishti.var.positions}), the official end-of-day captures (run after the
 * data-load signal of an input, and once at start for the newest date), the {@code var-positions} connector's engine, and the VaR
 * figures the position, portfolio and desk pages show.
 */
@Configuration
@EnableConfigurationProperties({VarShardingProperties.class, VarReadProperties.class, StressWindowProperties.class,
        VarExplainProperties.class, VarParametricProperties.class})
public class VarConfiguration {

    /** The VaR settings: {@code drishti.var.*}, and the ones the banking module owns from {@code drishti.module.banking.var.*} (the manifest's settings). */
    @Bean
    public VarProperties varProperties(org.springframework.core.env.Environment env) {
        VarCurrencies.reporting(env.getProperty("drishti.module.banking.var.reporting-currency", VarDate.USD));
        return com.ash.drishtiplatform.banking.ModuleBound.bind(env, "drishti.var", VarProperties.class, java.util.Map.ofEntries(
                java.util.Map.entry("scenario-window", "var.window"), java.util.Map.entry("confidence", "var.confidence"),
                java.util.Map.entry("es-confidence", "var.es-confidence"), java.util.Map.entry("ten-day-method", "var.ten-day-method"),
                java.util.Map.entry("rank-rule", "var.rank-rule"), java.util.Map.entry("threads", "var.threads"),
                java.util.Map.entry("hot-dates", "var.hot-dates"), java.util.Map.entry("root-name", "var.root-name"),
                java.util.Map.entry("hierarchy.empty-label", "var.hierarchy.empty-label")));
    }

    /** What the market-risk engine computes with against what the VaR settings say: {@code differs} in words, null when they are the same. */
    record EngineAgrees(String fixed, Supplier<String> packs) {

        EngineAgrees(String fixed) {
            this(fixed, () -> null);
        }

        /** Why the engine's figures would not be the ones this site's settings name; null when they are. A pack's hierarchies and statuses are read as they are now. */
        String differs() {
            return fixed != null ? fixed : packs.get();
        }
    }

    private org.springframework.context.ApplicationContext context;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void context(org.springframework.context.ApplicationContext c) {
        this.context = c;
    }

    /**
     * The settings that change a figure are named by the market-risk engine's file too ({@code engines/market-risk.yaml}), so both routes compute the same.
     * Where the engine would compute with another value, its route answers nothing but the reason ({@link VarEngineAsk#ask}); the server's own route and the
     * rest of Banking are as they were. A site that limits roles and opens the engine's own routes to everybody does not start.
     */
    @Bean
    EngineAgrees varEngineAgrees(org.springframework.core.env.Environment env, VarProperties props) {
        org.springframework.core.env.Environment server = com.ash.drishtiplatform.banking.EngineSettings.server(env, context);
        String limits = props.access() != null && !props.access().isEmpty() ? "drishti.var.access" : rowRules(env) ? "drishti.security.roles.<role>.rows" : null;
        com.ash.drishtiplatform.banking.EngineSettings.directAdminOnly(server, VarEnginePath.ENGINE, limits != null, limits, VarEnginePath.SETTING);
        EngineAgrees agrees = new EngineAgrees(differs(env, server, props), trades(server, props));
        String why = agrees.differs();
        if (why != null) {
            org.slf4j.LoggerFactory.getLogger(VarConfiguration.class).atLevel(VarService.engineRoute(env) ? org.slf4j.event.Level.ERROR : org.slf4j.event.Level.WARN)
                    .log("VaR: the engine route answers nothing: {}", why);
        }
        return agrees;
    }

    /** Whether the engine counts other trades than Banking under one name: {@link #otherStatuses}, {@link #otherLevel}. */
    private Supplier<String> trades(org.springframework.core.env.Environment server, VarProperties props) {
        Map<?, ?> options = com.ash.drishtiplatform.banking.EngineSettings.lists(server, VarEnginePath.ENGINE);
        if (options == null) {
            return () -> null;
        }
        ObjectProvider<PackRegistry> packs = context == null ? new org.springframework.beans.factory.support.StaticListableBeanFactory().getBeanProvider(PackRegistry.class)
                : context.getBeanProvider(PackRegistry.class);
        Supplier<PositionRules> rules = rules(props, packs);
        Supplier<Hierarchies> hierarchies = Hierarchies.of(props, packs::getIfAvailable);
        return () -> {
            String statuses = otherStatuses(rules.get(), options);
            return statuses != null ? statuses : otherLevel(hierarchies.get(), options);
        };
    }

    private static final String BOTH = " Write the same in both files.";

    /** The live statuses of the engine's file against Banking's, as sets: with others the engine's figure is of other trades. Null when they are the same. */
    static String otherStatuses(PositionRules own, Map<?, ?> options) {
        Map<String, Object> section = new java.util.HashMap<>();
        section.put("live-statuses", options.get("live-statuses"));         // none: the engine's default, which is Banking's too
        java.util.Set<String> engine = PositionRules.of(section).liveStatuses();
        return engine.equals(own.liveStatuses()) ? null : "drishti.var.positions.live-statuses (" + SITE_FILE + ", or the pack's positions: live-statuses) is "
                + new java.util.TreeSet<>(own.liveStatuses()) + " and the engine " + VarEnginePath.ENGINE + " counts trades of the statuses " + new java.util.TreeSet<>(engine)
                + " (drishti.engines." + VarEnginePath.ENGINE + ".options.live-statuses in config/engines/" + VarEnginePath.ENGINE + ".yaml)." + BOTH;
    }

    /**
     * A level name that a hierarchy of both files has, over another column in the engine's: one scope word would name other trades. Null when there is none.
     * Nothing else of the hierarchies is compared: what only one of them has is a node the other does not know.
     */
    static String otherLevel(Hierarchies own, Map<?, ?> options) {
        if (!(options.get("hierarchies") instanceof List<?> all)) {
            return null;
        }
        for (Object o : all) {
            if (!(o instanceof Map<?, ?> m) || m.get("id") == null || own.spec(String.valueOf(m.get("id")).strip()) == null) {
                continue;
            }
            com.ash.drishtiplatform.banking.compute.var.HierarchySpec ours = own.spec(String.valueOf(m.get("id")).strip());
            com.ash.drishtiplatform.banking.compute.var.HierarchySpec engine = new com.ash.drishtiplatform.banking.compute.var.HierarchySpec(ours.id(), null, split(m.get("levels")),
                    split(m.get("level-names")), null, null, false, null, null, null);
            for (int i = 0; i < ours.levels().size(); i++) {
                for (int j = 0; j < engine.levels().size(); j++) {
                    if (ours.levelNames().get(i).equalsIgnoreCase(engine.levelNames().get(j)) && !ours.levels().get(i).equals(engine.levels().get(j))) {
                        return "the level " + ours.levelNames().get(i) + " of the hierarchy " + ours.id() + " (drishti.var.hierarchies in " + SITE_FILE + ", or the pack's hierarchies:) is "
                                + ours.levels().get(i) + " and the engine " + VarEnginePath.ENGINE + " reads " + engine.levels().get(j) + " (drishti.engines." + VarEnginePath.ENGINE
                                + ".options.hierarchies in config/engines/" + VarEnginePath.ENGINE + ".yaml)." + BOTH;
                    }
                }
            }
        }
        return null;
    }

    private static List<String> split(Object levels) {
        return levels == null ? List.of() : levels instanceof List<?> l ? l.stream().map(String::valueOf).toList() : List.of(String.valueOf(levels).split(">"));
    }

    /** Whether any role has a row rule. */
    private static boolean rowRules(org.springframework.core.env.Environment env) {
        return org.springframework.boot.context.properties.bind.Binder.get(env).bind("drishti.security.roles",
                org.springframework.boot.context.properties.bind.Bindable.mapOf(String.class, Object.class)).orElse(java.util.Map.of()).values().stream()
                .anyMatch(r -> r instanceof java.util.Map<?, ?> m && m.get("rows") != null);
    }

    private static final String SITE_FILE = "config/engines/var.yaml";

    /** The first of the settings the engine would not compute with, in words; null when there is none or no such engine file. */
    static String differs(org.springframework.core.env.Environment env, org.springframework.core.env.Environment server, VarProperties p) {
        java.util.Map<String, String> options = com.ash.drishtiplatform.banking.EngineSettings.options(server, VarEnginePath.ENGINE);
        if (options == null) {
            return null;
        }
        if (p.componentWindow() > 50) {
            return "drishti.var.component-window is " + p.componentWindow() + " in " + SITE_FILE + ": the engine " + VarEnginePath.ENGINE
                    + " averages a component over at most 50 scenarios. Write 50 or less there.";
        }
        return java.util.stream.Stream.<java.util.function.Supplier<String>>of(
                () -> differs(env, server, options, "drishti.module.banking.var.confidence", p.confidence(), "confidence", 0.99),
                () -> differs(env, server, options, "drishti.module.banking.var.es-confidence", p.esConfidence(), "es-confidence", 0.975),
                () -> differs(env, server, options, "drishti.module.banking.var.rank-rule",
                        p.rule() == com.ash.drishtiplatform.quant.var.VarMath.RankRule.INTERPOLATED ? "interpolated" : "kth-worst", "rank-rule", "kth-worst"),
                () -> differs(env, server, options, "drishti.var.component-window", p.componentWindow(), "component-window", 5),
                () -> differs(env, server, options, "drishti.var.component-scale-to-var", p.componentScaleToVar(), "scale-to-var", true),
                () -> otherKind(server, p, env.getProperty("drishti.regulatory.pnl-kind", "")),
                () -> own(options, p, org.springframework.boot.context.properties.bind.Binder.get(env).bind("drishti.regulatory", RegulatoryProperties.class)
                        .orElseGet(() -> new RegulatoryProperties(null, null, null, null, null, null)).backtesting()))
                .map(java.util.function.Supplier::get).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    /**
     * The first setting the engine's file does not hand on where the engine computes with another value, in words; null when there is none. The engine's
     * zones are fixed at 4 and 9 exceptions.
     */
    private static String own(Map<String, String> options, VarProperties p, RegulatoryProperties.Backtesting b) {
        String regulatory = "drishti.regulatory.backtesting.";
        for (Object[] w : new Object[][] {{regulatory + "window", b.window(), "backtest-window", "250"}, {regulatory + "count", b.count(), "backtest-count", "actual"},
                {regulatory + "multipliers", b.multipliers(), "backtest-multipliers", RegulatoryProperties.US_MULTIPLIERS.toString()}, {regulatory + "green", b.green(), null, "4"},
                {regulatory + "amber", b.amber(), null, "9"}, {"drishti.var.stress.id-prefix", p.stress().idPrefix(), "stressed-prefix", "HS-STRESS-"}}) {
            String engine = w[2] == null ? String.valueOf(w[3]) : options.getOrDefault((String) w[2], (String) w[3]);
            if (!plain(engine).equals(plain(String.valueOf(w[1])))) {
                return w[0] + " is " + w[1] + " in " + SITE_FILE + " and the engine " + VarEnginePath.ENGINE + " computes with " + engine + (w[2] == null ? ""
                        : " (drishti.engines." + VarEnginePath.ENGINE + ".options." + w[2] + " in config/engines/" + VarEnginePath.ENGINE + ".yaml)") + ". Write " + w[0] + ": "
                        + engine + " in " + SITE_FILE + (w[2] == null ? "." : ", or the same value in both files.");
            }
        }
        return null;
    }

    /** A number or a list of numbers without how it was written (3, 3.0, 3.00); any other text as it is. */
    private static String plain(String value) {
        try {
            return java.util.Arrays.stream(value.replaceAll("[\\[\\]\\s]", "").split(",")).map(Double::valueOf).toList().toString();
        } catch (NumberFormatException e) {
            return value;
        }
    }

    /** The first kind the engine reads from another place than Banking's setting names, in words; null when both read the same. */
    private static String otherKind(org.springframework.core.env.Environment server, VarProperties p, String pnlKind) {
        VarProperties.Kinds k = p.kinds();
        Map<String, List<String>> read = com.ash.drishtiplatform.banking.EngineSettings.inputKinds(server, VarEnginePath.ENGINE);
        for (String[] w : new String[][] {{"drishti.var.kinds.vector", k.vector(), "pnl-vector"}, {"drishti.var.kinds.scenario-set", k.scenarioSet(), "scenario-set"},
                {"drishti.var.kinds.scenario-pv", k.scenarioPv(), "scenario-pv"}, {"drishti.var.kinds.fx-scenario", k.fxScenario(), "fx-scenario"},
                {"drishti.var.kinds.limit", k.limit(), "var-limit"},
                {"drishti.regulatory.pnl-kind", pnlKind.isBlank() ? "desk-pnl" : pnlKind.strip(), "desk-pnl"}}) {
            List<String> engine = read.getOrDefault(w[2], List.of());
            if (!engine.equals(List.of(w[1]))) {
                String theirs = String.join(", ", engine);
                return w[0] + " is '" + w[1] + "' in " + SITE_FILE + " and the engine " + VarEnginePath.ENGINE + " reads " + (engine.isEmpty() ? "no kind" : "'" + theirs + "'")
                        + " (drishti.engines." + VarEnginePath.ENGINE + ".inputs." + w[2] + ".kinds in config/engines/" + VarEnginePath.ENGINE
                        + ".yaml): its figures would be of other rows than the labels say. Write " + w[0] + ": " + (engine.size() == 1 ? theirs : w[2]) + " in " + SITE_FILE
                        + (engine.size() == 1 ? "." : " and take inputs." + w[2] + " out of the site's config/engines/" + VarEnginePath.ENGINE + ".yaml.");
            }
        }
        return null;
    }

    private static String differs(org.springframework.core.env.Environment env, org.springframework.core.env.Environment server, java.util.Map<String, String> options,
            String setting, Object value, String option, Object unset) {
        return com.ash.drishtiplatform.banking.EngineSettings.differs(env, server, VarEnginePath.ENGINE, options, setting, SITE_FILE, value, option, unset);
    }

    @Bean(destroyMethod = "close")
    public VarService varService(VarProperties props, VarShardingProperties sharding, SourceRouter router, Entitlements entitlements,
            ContentStore store, ObjectProvider<AuditLog> audit, ObjectProvider<PackRegistry> packs,
            ObjectProvider<com.ash.drishtiplatform.framework.server.net.NetService> net, ObjectProvider<com.ash.drishtiplatform.framework.server.net.DigestService> digests,
            ObjectProvider<com.ash.drishtiplatform.framework.server.disk.DiskBudget> disk, VarReadProperties reads,
            ObjectProvider<com.ash.drishtiplatform.framework.engine.time.BusinessDates> businessDates,
            ObjectProvider<com.ash.drishtiplatform.api.kernel.hot.HotMemory> hot,
            ObjectProvider<com.ash.drishtiplatform.framework.server.nativelib.NativeLibraries> nativeLibraries, org.springframework.core.env.Environment env,
            com.ash.drishtiplatform.framework.common.Scope scope, com.ash.drishtiplatform.api.kernel.services.ModuleExecutors executors,
            ObjectProvider<VarEnginePath> enginePath, ObjectProvider<com.ash.drishtiplatform.api.kernel.services.Engines> engines) {
        nativeLibraries.getIfAvailable();                                 // BLAS bound from drishti.native.* before any sum (OPERATIONS_GUIDE.md 2.1)
        ParallelSums sums = new ParallelSums(props.threads(), props.parallelRows());
        com.ash.drishtiplatform.banking.compute.var.VarBook.positionCacheBytes(props.memoryBudgetMb() * 1024 * 1024 / 4);   // heap tier: a quarter of a date's budget
        VarAccess access = new VarAccess(props, entitlements, () -> VarService.engineRoute(env), closedByDefault(env));
        access.grantsFrom(p -> {                                         // the grants the engine is given, from the kernel's one home
            com.ash.drishtiplatform.api.kernel.services.Engines e = engines.getIfAvailable();
            return e == null ? null : e.grants(VarEngineAsk.ENGINE, p);
        });
        java.util.function.Supplier<Hierarchies> hierarchies = Hierarchies.of(props, packs::getIfAvailable);   // a bad setting refuses the start
        // VaR sharding across Drishti*net (DATA_ARCHITECTURE.md#13-var-sharding-how-it-is-built): off unless the pack's sharding block or drishti.var.sharding switches it on
        java.util.function.Supplier<VarSharding> shardSettings = VarSharding.of(sharding, props, packs::getIfAvailable);
        com.ash.drishtiplatform.framework.server.shard.ShardPeers peers = new com.ash.drishtiplatform.framework.server.shard.ShardPeers(VarSharding.MEASURE.service(),
                net::getIfAvailable, digests::getIfAvailable);
        // the window built ahead (VAR_GUIDE.md section 26.10): on a server-sized heap unless set; sharded, each shard's owner builds it instead; on a
        // cluster without sharding, each date by one member (the others build it when a person asks them)
        boolean ahead = !shardSettings.get().enabled() && VarDatesAhead.buildsAhead(env.getProperty(VarDatesAhead.BUILD_AHEAD, "auto"), Runtime.getRuntime().maxMemory());
        VarTier tier = new VarTier(props.tier(), hot.getObject(), hot.getObject().root(), tables(props))
                .window(com.ash.drishtiplatform.banking.hot.SiteHotDates.of(env, "drishti.module.banking.var.hot-dates", props.hotDates())).ahead(ahead)
                .aheadHere(d -> !peers.clustered() || peers.self().equals(VarDatesAhead.builder(d,
                        peers.peers(com.ash.drishtiplatform.framework.server.shard.ShardPeers.State.NONE, "").stream().filter(x -> x.routable())
                                .map(x -> x.node()).toList(), peers.self())))
                .member(() -> !peers.alone())                           // a Drishti*net member: its start-up work waits for the members to settle
                .engineAhead(() -> VarService.engineRoute(env), d -> enginePath.getObject().prepareAhead(d))   // the shipped route's dates in the same window
                .site(env).start().budget(disk.getIfAvailable());
        VarLoader loader = new VarLoader(router, props, sums, rules(props, packs), tier, hierarchies);
        loader.reads(reads.options());                                  // a first open's files decoded several at once (VAR_GUIDE.md 27a.6)
        VarService svc = new VarService(props, loader, access, new VarSaved(store, access::seesAll), new VarOfficialStore(store),
                audit.getIfAvailable(), sums, executors);
        svc.saved().words(() -> svc.words().keySet());
        com.ash.drishtiplatform.framework.engine.time.BusinessDates bd = businessDates.getIfAvailable();
        svc.calendar(bd == null ? null : bd.calendar());                 // the pinned dates' calendars (VAR_GUIDE.md section 26.8)
        svc.buildWaitSeconds(env.getProperty(VarDatesAhead.BUILD_WAIT, Integer.class, VarDatesAhead.DEFAULT_WAIT_SECONDS));
        svc.shards(new VarShards(props, sharding, shardSettings, loader, peers, access,
                sums, executors).start());
        scope.hold(VarPositions.install(new VarPositions(svc)));
        svc.onEngineRoute(() -> VarService.engineRoute(env) && !props.inputsPinned());          // i9a heap A2: no in-tree currency books built ahead on the engine route
        seedSystemBaskets(svc, packs, env);
        return svc;
    }

    /** The symbolic tables the VaR hot files are built from, those that say which dates there are first. */
    static java.util.List<String> tables(VarProperties props) {
        VarProperties.Kinds k = props.kinds();
        return java.util.List.of(k.vector(), k.scenarioPv(), k.scenarioSet(), k.position(), k.fxScenario(), k.fxSpot(), k.limit());
    }

    /**
     * The demo's system baskets (VAR_GUIDE.md section 5.7): when {@code drishti.module.banking.var.system-baskets.seed} is on (it follows
     * {@code DRISHTI_DEMO_ENABLED}) and the basket store's system scope is empty and was never seeded, the seed file a loaded pack names
     * ({@code system-baskets: {seed: seeds/system-baskets.yaml}} in the market-risk pack) is imported once, audited as
     * {@code var-system-basket-create} by {@code system (seed)}. A bank's installation turns the seed off and imports its own file.
     */
    static int seedSystemBaskets(VarService svc, ObjectProvider<PackRegistry> packs, org.springframework.core.env.Environment env) {
        if (env != null && !env.getProperty(com.ash.drishtiplatform.banking.ModuleBound.PREFIX + "var.system-baskets.seed", Boolean.class, Boolean.TRUE)) {
            return 0;
        }
        PackRegistry r = packs == null ? null : packs.getIfAvailable();
        if (r == null) {
            return 0;
        }
        for (Pack p : r.packs()) {
            if (p.manifest().get("system-baskets") instanceof Map<?, ?> m && m.get("seed") != null) {
                Path file = p.resolve(String.valueOf(m.get("seed")));
                try {
                    Object doc = VarSystemBasketEdit.YAML.readValue(java.nio.file.Files.readAllBytes(file), Object.class);
                    String actor = "system (seed)";
                    int n = svc.saved().system().seed(doc, actor, (action, b) -> svc.audit(actor, "var-system-basket-" + action, b.id(),
                            "seeded from " + p.name() + "/" + m.get("seed") + " version=" + b.version() + " type=" + b.type()));
                    if (n > 0) {
                        org.slf4j.LoggerFactory.getLogger(VarConfiguration.class).info("VaR: {} system baskets seeded from the {} pack's {}", n, p.name(),
                                m.get("seed"));
                    }
                    return n;
                } catch (java.io.IOException | RuntimeException e) {
                    org.slf4j.LoggerFactory.getLogger(VarConfiguration.class).warn("VaR: the system baskets' seed {} of the {} pack was not imported: {}",
                            file, p.name(), e.getMessage());
                    return 0;
                }
            }
        }
        return 0;
    }

    /** The VaR engine's figures on Admin -> Capacity (KERNEL_AND_MODULES.md J3). */
    /** The VaR intake's rules, for the checks of a file before it is pushed (DATA_LAKE_GUIDE.md section 3.5). */
    @Bean
    com.ash.drishtiplatform.lake.inbox.ReadyRule varReadyRule(VarProperties props, ObjectProvider<PackRegistry> packs) {
        return new VarReadyRule(props::input, Hierarchies.of(props, packs::getIfAvailable));
    }

    @Bean
    VarCapacityFigures varCapacityFigures(VarController controller) {
        return new VarCapacityFigures(controller);
    }

    /**
     * {@code /api/v1/admin/health}'s {@code hierarchyWarnings} (KERNEL_AND_MODULES.md J4): a level column the VaR or exposure engine's source does not
     * promote (its rows sit under (Blank) at that level), "var LL LIMIT_LETTER scenario-pv" to the words and the fix (DRS-5211, a warning).
     */
    @Bean
    com.ash.drishtiplatform.api.kernel.health.HealthFigures hierarchyWarningsHealth() {
        return new com.ash.drishtiplatform.api.kernel.health.HealthFigures() {
            @Override
            public String key() {
                return "hierarchyWarnings";
            }

            @Override
            public Object value() {
                return Hierarchies.warnings();
            }
        };
    }

    /**
     * Whether a role without an entry in {@code drishti.var.access} sees no node (VAR_GUIDE.md section 9): {@code drishti.module.banking.var.access-default} is
     * {@code none} (the default) or {@code all}; with security off nobody has roles to close, and VaR stays open.
     */
    static boolean closedByDefault(org.springframework.core.env.Environment env) {
        String d = env.getProperty(VarAccess.DEFAULT_SETTING, env.getProperty("DRISHTI_VAR_UNLISTED_ROLES", "none")).trim().toLowerCase(java.util.Locale.ROOT);
        if (!d.equals("none") && !d.equals("all")) {
            throw new IllegalStateException(VarAccess.DEFAULT_SETTING + " is none or all, not " + d);
        }
        return d.equals("none") && env.getProperty("drishti.security.enabled", Boolean.class, false);
    }

    /**
     * {@code /api/v1/admin/health}'s {@code varAccessWarnings}: the roles that open the VaR kind and have no entry in {@code drishti.var.access}, which see
     * no node while {@code drishti.module.banking.var.access-default} is none; and, with security off, that the entries of {@code drishti.var.access}
     * limit nobody. Logged once at start too. Empty when there is nothing to say.
     */
    @Bean
    com.ash.drishtiplatform.api.kernel.health.HealthFigures varAccessHealth(VarService svc, VarProperties props,
            ObjectProvider<com.ash.drishtiplatform.framework.server.security.RoleCatalog> catalog, org.springframework.core.env.Environment env) {
        String off = VarAccess.securityOffWarning(env.getProperty("drishti.security.enabled", Boolean.class, false), props.access().size());
        java.util.function.Supplier<String> unlisted = () -> {
            com.ash.drishtiplatform.framework.server.security.RoleCatalog roles = catalog.getIfAvailable();
            if (roles == null || svc.access() == null) {
                return null;
            }
            return svc.access().unlistedWarning(roles, props.kinds().vector());
        };
        java.util.function.Supplier<List<String>> words = () -> {
            List<String> w = new java.util.ArrayList<>();
            if (off != null) {
                w.add(off);
            }
            String u = unlisted.get();
            if (u != null) {
                w.add(u);
            }
            return w;
        };
        words.get().forEach(w -> org.slf4j.LoggerFactory.getLogger(VarConfiguration.class).warn(w));
        return new com.ash.drishtiplatform.api.kernel.health.HealthFigures() {
            @Override
            public String key() {
                return "varAccessWarnings";
            }

            @Override
            public Object value() {
                return words.get();
            }
        };
    }

    /** {@code /api/v1/admin/health}'s {@code varMaturedWarnings}: per open date, the matured records excluded and the matured trades inside live positions. */
    @Bean
    com.ash.drishtiplatform.api.kernel.health.HealthFigures varMaturedHealth(VarService svc) {
        return new com.ash.drishtiplatform.api.kernel.health.HealthFigures() {
            @Override
            public String key() {
                return "varMaturedWarnings";
            }

            @Override
            public Object value() {
                return svc.maturedWarnings();
            }
        };
    }

    /** Readiness waits for the VaR engine's newest date (CD1, drishti.node.readiness.engines). */
    @Bean
    com.ash.drishtiplatform.framework.server.node.ReadinessGate varNewestDateReady(VarService svc, ObjectProvider<VarEnginePath> enginePath) {
        return VarNodeParts.newestDate(svc, enginePath::getIfAvailable);
    }

    /** Readiness waits for the VaR shards this member owns (CD1, drishti.node.readiness.shards). */
    @Bean
    com.ash.drishtiplatform.framework.server.node.ReadinessGate varShardsReady(VarService svc) {
        return VarNodeParts.shards(svc);
    }

    /** The VaR shards in the drain before a stop (CD2). */
    @Bean
    com.ash.drishtiplatform.framework.server.node.Drainable varShardsDrain(VarService svc) {
        return VarNodeParts.drain(svc);
    }

    /**
     * The VaR engine as a compute engine (docs/guides/ADMIN_GUIDE.md): the registry turns it on and off; off, its dates, answers,
     * views and refusals are released (as Admin, Caches' purge of var) and every request answers 404 DRS-1020. Regulatory VaR is part of it.
     */
    @Bean
    public com.ash.drishtiplatform.framework.server.engines.BasicEngine varComputeEngine(VarService svc, VarCaches caches) {
        com.ash.drishtiplatform.framework.server.engines.BasicEngine eng = new com.ash.drishtiplatform.framework.server.engines.BasicEngine("var")
                .onStop(() -> caches.purge("all", null))
                .memory(svc::openHeapBytesUsed)
                .dates(() -> svc.openDates().size())
                .threads("drishti-m-banking-var-");
        svc.running(() -> eng.on(() -> svc.props().enabled()));
        return eng;
    }

    /** The VaR engine's caches in Admin, Caches (2.9.7). */
    @Bean
    public VarCaches varCaches(VarService svc) {
        return new VarCaches(svc);
    }

    /** The rules of the first loaded pack with a {@code positions:} section (the market-risk pack), else the server's setting. */
    static Supplier<PositionRules> rules(VarProperties props, ObjectProvider<PackRegistry> packs) {
        return () -> {
            PackRegistry r = packs.getIfAvailable();
            if (r != null) {
                for (Pack p : r.packs()) {
                    if (p.manifest().get("positions") instanceof Map<?, ?> m) {
                        return PositionRules.of(m);
                    }
                }
            }
            return props.positions().toRules();
        };
    }

    /** Why VaR moved (VAR_GUIDE.md section 3.11, RO1): the explanation of a VaR change between two business dates. */
    @Bean
    VarExplain varExplain(VarService svc, VarExplainProperties props, ObjectProvider<VarEnginePath> engine) {
        return new VarExplain(svc, props, new EngineVectors(engine.getIfAvailable()));   // i9a step 10: the engine's vectors on var.route=engine
    }

    /** Explain a VaR figure (kind var, the one Explain of THIN_CONSOLE_DESIGN.md section 8.3): formula, inputs and lineage, why it moved, workbook. */
    @Bean
    com.ash.drishtiplatform.api.kernel.explain.Explainer varNumberExplainer(VarService svc, VarViews views, VarExplain explain,
            ObjectProvider<VarEnginePath> engine) {
        return new VarNumberExplainer(svc, views, explain).engine(engine.getIfAvailable());   // i9a step 10: the engine's on var.route=engine
    }

    @Bean
    VarViews varViews(VarService svc, VarParametricProperties parametric, com.ash.drishtiplatform.banking.RiskLimits limits, com.ash.drishtiplatform.framework.common.Scope scope) {
        VarViews v = new VarViews(svc).parametric(new VarParametric(parametric)).limits(limits);
        scope.hold(VarResultEngine.install(v));                                    // the computed kind var-result (the reactive connector var-engine)
        return v;
    }

    /** VaR's vectors for Arrow Flight ({@code form: measure}, docs/guides/INTEGRATION_GUIDE.md): the engine's figures, read as the person. */
    @Bean
    com.ash.drishtiplatform.framework.server.flight.FlightForm varFlightForm(VarService svc, VarViews views, ObjectProvider<VarEnginePath> engine) {
        return new VarFlightForm(svc, views, new EngineVectors(engine.getIfAvailable()));   // i9a step 10: the engine's on var.route=engine
    }

    /** The desktop source {@code var.scenario-pnl} (VAR_GUIDE.md section 9, "Desktop analysis"): positions and their vectors, read as the person. */
    @Bean
    com.ash.drishtiplatform.api.kernel.preview.DesktopSource varDesktopSource(VarService svc,
            ObjectProvider<com.ash.drishtiplatform.framework.server.data.DataViewService> data) {
        return VarDesktopSource.over(svc, (kind, column) -> {                 // desktop: never through each column's stored sources
            var d = data.getIfAvailable();
            return d != null && d.desktopRule(kind).never(column);
        });
    }

    @Bean(destroyMethod = "close")
    VarOfficial varOfficial(VarService svc, VarViews views, VarProperties props, ObjectProvider<LoadService> loads,
            ObjectProvider<com.ash.drishtiplatform.framework.engine.source.SourceRegistry> sources,
            ObjectProvider<com.ash.drishtiplatform.api.kernel.services.Engines> engines, ObjectProvider<VarEnginePath> enginePath,
            com.ash.drishtiplatform.api.kernel.services.ModuleExecutors executors,
            ObjectProvider<com.ash.drishtiplatform.api.kernel.services.Kernel> kernel) {
        var off = props.official();                                      // a folder or s3://, Delta (the default) or Iceberg (2.9.5)
        VarOfficial o = new VarOfficial(svc, views, new VarPublisher(com.ash.drishtiplatform.banking.official.OfficialSink.of(off.format(), off.root(),
                off.storage(), off.retentionYears(),
                com.ash.drishtiplatform.banking.official.OfficialSink.uris("var-official", java.util.List.of(VarPublisher.TABLE,
                        VarPublisher.SYNTHETIC_TABLE), off.root())), off.jsonl()), executors);
        o.engine(enginePath.getIfAvailable());
        o.quality(() -> {                                                // a data hold on an input stops the official publish (DATA_QUALITY.md)
            com.ash.drishtiplatform.api.kernel.services.Kernel k = kernel.getIfAvailable();
            return k == null ? com.ash.drishtiplatform.api.kernel.quality.Quality.NONE : k.quality();
        });                         // i9a step 10: the record's figures the engine's on var.route=engine
        LoadService l = loads.getIfAvailable();
        if (l != null) {
            l.onReady(r -> o.onLoad(r.kind(), r.businessDate()));          // the data-load signal reloads the date, then captures it
            l.onDeleted(r -> o.onDeleted(r.kind(), r.businessDate()));     // a date deleted from the lake: dropped, never captured
        }
        o.onPublished(kind -> {
            // the var-results connector serves the new commit from now on (its cached layout dropped; a failing one tried), then the
            // engines that read the kind (market-risk's var-history: var-official, and var-official-synthetic on a demo server) look at its
            // data version: a session that read the records before this commit is stale by the one staleness path, so backtests,
            // statistics and reports read the published records
            sources.ifAvailable(r -> r.written(kind));
            engines.ifAvailable(e -> e.inputsChanged(kind));
        });
        return o;
    }

    /**
     * The PV topic's windows into the lake (the {@code var-pv-stream} connector, VAR_GUIDE.md section 8.4): each window written to the risk
     * lake (its {@code lake} setting, else drishti.var.official.root, the risk lake's root) with the trades' tables' layout of the loaded
     * pack, then announced as a data-load of the kind (LoadService), so the intraday layer applies it as it applies a file.
     */
    /**
     * Where the PV topic's windows are written: {@code lake: <name>} (a lake of config/lakes/, its root: {@code demo} as the pack ships it),
     * or a folder named directly; unset, the demo lake's.
     */
    static String pvLake(String lake) {
        String ref = lake == null || lake.isBlank() ? "demo" : lake.strip();
        if (com.ash.drishtiplatform.lake.config.Lakes.validName(ref)) {
            return com.ash.drishtiplatform.lake.config.Lakes.current(com.ash.drishtiplatform.framework.lakehost.DrishtiLake.runtime()).get(ref).root();
        }
        return ref;
    }

    @Bean
    Object varPvStreamSinks(VarService svc, VarOfficial official, VarProperties props, ObjectProvider<LoadService> loads,
            ObjectProvider<PackRegistry> packs, com.ash.drishtiplatform.framework.engine.source.SourceRegistry registry, com.ash.drishtiplatform.framework.common.Scope scope,
            com.ash.drishtiplatform.api.kernel.services.ModuleExecutors executors) {
        VarPvStreamPlugin.executors(executors);
        java.util.function.Function<Map<String, String>, VarPvStream> sink = settings -> {
            String root = pvLake(settings.get("lake"));
            if (root == null || root.isBlank()) {
                throw new com.ash.drishtiplatform.api.PluginNotConfigured("var-pv-stream needs settings.lake (the lake the PVs go to: demo)");
            }
            String pack = settings.getOrDefault("pack", "market-risk");
            String topic = settings.getOrDefault("topic", "drishti.risk.pv-updates");
            return new VarPvStream(svc, Path.of(root), (kind, what) -> layout(packs, kind, what), (kind, date, batch, rows) -> {
                LoadService l = loads.getIfAvailable();
                try {
                    if (l != null) {
                        l.announce(pack, new LoadService.Announcement(kind, date.toString(), null, "ready", rows, 0L, "kafka:" + topic, batch,
                                "a window of the PV topic: " + rows + " intraday updates"), VarPvStreamPlugin.NAME);
                        return;
                    }
                } catch (com.ash.drishtiplatform.api.error.DrishtiException e) {
                    // the pack not loaded under that name (another pack serves the kinds): the engine is told directly
                }
                registry.plugins().stream().filter(x -> x.manifest().serves(kind))
                        .forEach(com.ash.drishtiplatform.api.SourcePlugin::refreshVersions);   // the new version seen at once
                official.onLoad(kind, date);
            });
        };
        scope.hold(VarPvStreamPlugin.install(sink, props.intraday().kafka()));   // closing the context takes it back
        return new Object();                                            // a marker: the install is what this bean is for
    }

    /** The promoted columns of a trades' table in the loaded pack's Delta layout ({@code layout.<kind>.columns}); the engine's own else. */
    @SuppressWarnings("unchecked")
    static java.util.List<String> layout(ObjectProvider<PackRegistry> packs, String kind, String what) {
        PackRegistry r = packs == null ? null : packs.getIfAvailable();
        if (r != null) {
            for (Pack p : r.packs()) {
                if (p.manifest().get("connectors") instanceof Map<?, ?> cs) {
                    for (Object c : cs.values()) {
                        if (c instanceof Map<?, ?> cm && cm.get("settings") instanceof Map<?, ?> st && st.get("layout") instanceof Map<?, ?> lay
                                && lay.get(kind) instanceof Map<?, ?> k && k.get(what) instanceof java.util.List<?> l) {
                            return l.stream().map(String::valueOf).toList();
                        }
                    }
                }
            }
        }
        java.util.List<String> out = new java.util.ArrayList<>(java.util.List.of("TRADE_ID"));
        com.ash.drishtiplatform.banking.compute.var.VarBook.TRADE_TEXTS.stream().filter(c -> !c.startsWith("POSITION_") && !c.equals("PV_CURRENCY")).forEach(out::add);
        out.addAll(com.ash.drishtiplatform.banking.compute.var.VarBook.TRADE_NUMBERS);
        out.addAll(VarIntake.OPTIONAL);
        if (kind.equals("scenario-pv")) {
            out.remove("PV");
            out.addAll(VarIntake.PV_COLUMNS);
        }
        return out;
    }

    /** The VaR figures views show (the kernel collects every ViewAugmenter: its own context's beans, a module's through the bridge). */
    @Bean
    VarFigures varFigures(VarService svc, VarViews views, org.springframework.beans.factory.ObjectProvider<VarEnginePath> engine,
            com.ash.drishtiplatform.framework.common.Scope scope) {
        scope.hold(VarResultEngine.installEngine(engine.getIfAvailable()));       // R2: var-result's figures from the engine on var.consumers.route
        return new VarFigures(svc, views, engine.getIfAvailable());   // R2: var.consumers.route
    }

    /** A trade page's Risk links: its P&L vector and its VaR. */
    @Bean
    com.ash.drishtiplatform.api.kernel.view.ViewAugmenter varTradeLinks(VarFigures f) {
        return new VarTradeLinks(f.service());
    }

    /**
     * At start (this context refreshed: the server's, or the module's own when banking loads as a module): the newest date captured
     * officially when it has not been (a lake built while the server was down).
     */
    @EventListener(org.springframework.context.event.ContextRefreshedEvent.class)
    void captureNewest(org.springframework.context.event.ContextRefreshedEvent e) {
        if (!(e.getApplicationContext().getAutowireCapableBeanFactory() instanceof org.springframework.beans.factory.config.SingletonBeanRegistry r)
                || !r.containsSingleton("varService")) {
            return;                                                    // another context's refresh, or the engine not made (lazy)
        }
        VarProperties props = e.getApplicationContext().getBean(VarProperties.class);
        VarService svc = e.getApplicationContext().getBean(VarService.class);
        if (!svc.running()) {
            return;
        }
        // drishti.var.preload-previous-date (config/engines/var.yaml): the business date before the newest opened too, after the newest,
        // so the first "Why it moved" after a start compares two open dates; a date the busy protection refuses is left for the first ask.
        // i9a heap A2: on var.route engine the date before is not opened (only the in-tree "Why it moved" reads it); the newest is still
        // captured at start on both routes: the official record is what the engine reads (var-history) and the pages ask for
        boolean engine = VarService.engineRoute(e.getApplicationContext().getEnvironment());
        boolean previous = !engine && e.getApplicationContext().getEnvironment().getProperty("drishti.var.preload-previous-date", Boolean.class, true);
        if (engine) {
            org.slf4j.LoggerFactory.getLogger(VarConfiguration.class).info("VaR: var.route engine: the date before is not opened at start");
        }
        if (props.official().enabled() && props.official().onStart()) {
            VarOfficial official = e.getApplicationContext().getBean(VarOfficial.class);
            official.later(() -> svc.loader().latest());
            if (previous) {
                official.then(() -> openPrevious(svc));
            }
        } else if (previous) {
            e.getApplicationContext().getBean(com.ash.drishtiplatform.api.kernel.services.ModuleExecutors.class).perTask("var-previous").execute(() -> openPrevious(svc));
        }
    }

    /** Opens the business date before the newest (waiting up to ten minutes for the lake's connectors to list a date); never fails the start. */
    static void openPrevious(VarService svc) {
        org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(VarConfiguration.class);
        try {
            java.time.LocalDate newest = null;
            for (long until = System.nanoTime() + java.time.Duration.ofMinutes(10).toNanos(); newest == null && System.nanoTime() < until; ) {
                newest = svc.loader().latest();
                if (newest == null) {
                    Thread.sleep(2_000);
                }
            }
            java.time.LocalDate before = newest == null ? null : svc.loader().previous(newest);
            if (before == null) {
                log.info("VaR: no business date before the newest to open at start");
                return;
            }
            if (!svc.loader().tier().startWorkHere(before, java.time.Duration.ofMinutes(10))) {
                log.info("VaR: {}, the date before the newest, is opened at start by the Drishti*net member that builds it ahead", before);
                return;
            }
            long t0 = System.nanoTime();
            try (com.ash.drishtiplatform.api.hot.HotScope scope = com.ash.drishtiplatform.api.hot.HotScope.open("var-open previous " + before)) {
                svc.date(before);                                       // one unit of work, one reader scope (i12 H8-4)
            }
            log.info("VaR: {}, the date before the newest, opened at start in {} ms (Why it moved compares it)", before, (System.nanoTime() - t0) / 1_000_000);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException ex) {
            log.info("VaR: the date before the newest was not opened at start (it opens on the first ask): {}", ex.getMessage());
        }
    }

    /** {@code /api/v1/admin/health}'s {@code varOfficialNotMade}: per date, why its official record was not made in the background (Admin, Health). */
    @Bean
    com.ash.drishtiplatform.api.kernel.health.HealthFigures varOfficialNotMadeHealth(VarOfficial official) {
        return new com.ash.drishtiplatform.api.kernel.health.HealthFigures() {
            @Override
            public String key() {
                return "varOfficialNotMade";
            }

            @Override
            public Object value() {
                return official.notMade();
            }
        };
    }
}
