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
package com.ash.drishtiplatform.banking.exposure;

import com.ash.drishtiplatform.api.kernel.view.ViewAugmenter;
import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import com.ash.drishtiplatform.framework.identity.AuditLog;
import com.ash.drishtiplatform.framework.identity.content.ContentStore;
import com.ash.drishtiplatform.framework.server.loads.LoadService;
import com.ash.drishtiplatform.framework.server.security.Entitlements;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

/**
 * The exposure engine's beans (EXPOSURE_GUIDE.md), as VaR's: its settings, the service the API answers from, the computed kind
 * {@code exposure-result} (the reactive connector {@code exposure-engine}), the official end-of-day captures (after the data-load signal
 * of an input, and once at start for the newest date), and the exposure figures the netting-set and counterparty pages show.
 */
@Configuration
public class ExposureConfiguration {

    /** The settings: {@code drishti.ccr.exposure.*}, and the ones the banking module owns from {@code drishti.module.banking.*} (the manifest's settings). */
    @Bean
    public ExposureProperties exposureProperties(org.springframework.core.env.Environment env) {
        ExposureProperties p = com.ash.drishtiplatform.banking.ModuleBound.bind(env, "drishti.ccr.exposure", ExposureProperties.class, java.util.Map.ofEntries(java.util.Map.entry("limit-confidence", "exposure.limit-confidence"), java.util.Map.entry("rank-rule", "exposure.rank-rule")));
        return p;
    }

    /** The context the module runs in; none when a test makes this class itself. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.context.ApplicationContext context;

    /** What the ccr engine computes with against what the exposure settings say: {@code differs} in words, null when they are the same. */
    record EngineAgrees(String differs) {}

    /**
     * The settings that change a figure are named by the ccr engine's file too ({@code engines/ccr.yaml}), so both routes compute the same. Where the engine
     * would compute with another value, its route answers nothing but the reason ({@link ExposureEnginePath}); the server's own route and the rest of
     * Banking are as they were.
     */
    @Bean
    EngineAgrees exposureEngineAgrees(org.springframework.core.env.Environment env, ExposureProperties props) {
        org.springframework.core.env.Environment server = com.ash.drishtiplatform.banking.EngineSettings.server(env, context);
        com.ash.drishtiplatform.banking.EngineSettings.directAdminOnly(server, ExposureEnginePath.ENGINE, props.access().values().stream().anyMatch(l -> !l.isEmpty()),
                "drishti.ccr.exposure.access", ExposureEnginePath.SETTING);
        String why = differs(env, server, props);
        if (why != null) {
            org.slf4j.LoggerFactory.getLogger(ExposureConfiguration.class).atLevel("engine".equalsIgnoreCase(env.getProperty(ExposureEnginePath.SETTING, "in-tree").trim())
                    ? org.slf4j.event.Level.ERROR : org.slf4j.event.Level.WARN).log("exposure: the engine route answers nothing: {}", why);
        }
        return new EngineAgrees(why);
    }

    private static final String LIMIT = "drishti.module.banking.exposure.limit-confidence";
    private static final String SITE_FILE = "config/engines/exposure.yaml";

    /** The first of the settings the engine would not compute with, in words; null when there is none or no such engine file. */
    static String differs(org.springframework.core.env.Environment env, org.springframework.core.env.Environment server, ExposureProperties p) {
        java.util.Map<String, String> options = com.ash.drishtiplatform.banking.EngineSettings.options(server, ExposureEnginePath.ENGINE);
        if (options == null) {
            return null;
        }
        if (p.limitConfidence() > 0.9999) {
            return LIMIT + " is " + p.limitConfidence() + " in " + SITE_FILE + ": the engine " + ExposureEnginePath.ENGINE
                    + " takes at most 0.9999. Write 0.9999 or less there.";
        }
        return java.util.stream.Stream.<java.util.function.Supplier<String>>of(
                () -> differs(env, server, options, LIMIT, p.limitConfidence(), "pfe-confidence", 0.95),
                () -> differs(env, server, options, "drishti.module.banking.exposure.rank-rule", p.rankRule(), "rule", "kth"),
                () -> differs(env, server, options, "drishti.ccr.exposure.collateral-model", p.model().text(), "model", "lagged"),
                () -> notHandedOn(options, "drishti.ccr.exposure.contribution-window", SITE_FILE, p.contributionWindow(), p.contributionWindow(), "pfe-window", "21", "21"),
                () -> notHandedOn(options, "drishti.ccr.exposure.im-model", SITE_FILE, p.imModel(), p.imModel().equals("none") ? "none" : "held", "im-model", "held", "current"),
                () -> {
                    double near = org.springframework.boot.context.properties.bind.Binder.get(env).bind("drishti.risk", com.ash.drishtiplatform.banking.RiskLimits.class)
                            .orElseGet(com.ash.drishtiplatform.banking.RiskLimits::defaults).limitNear();
                    return notHandedOn(options, "drishti.risk.limit-near", "config/engines/var.yaml", near, near, "limit-near", "0.8", "0.8");
                },
                () -> otherKind(com.ash.drishtiplatform.banking.EngineSettings.inputKinds(server, ExposureEnginePath.ENGINE), p.kinds()))
                .map(java.util.function.Supplier::get).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private static String differs(org.springframework.core.env.Environment env, org.springframework.core.env.Environment server, java.util.Map<String, String> options,
            String setting, Object value, String option, Object unset) {
        return com.ash.drishtiplatform.banking.EngineSettings.differs(env, server, ExposureEnginePath.ENGINE, options, setting, SITE_FILE, value, option, unset);
    }

    /**
     * A setting the engine's file does not hand on: what is wrong when the engine would compute with another value, null when both are the same.
     *
     * @param file the file the module's setting is in, for the message
     * @param value what the module made of the setting
     * @param inEngineWords the same in the engine's words
     * @param unset what the engine takes without the option
     * @param shipped the setting's shipped value, the one the engine computes with
     */
    private static String notHandedOn(java.util.Map<String, String> options, String setting, String file, Object value, Object inEngineWords, String option, String unset,
            String shipped) {
        String told = options.get(option);
        if (same(told == null ? unset : told, inEngineWords)) {
            return null;
        }
        String head = setting + " is " + value + " in " + file + " and the engine " + ExposureEnginePath.ENGINE + " would compute with ";
        return told == null ? head + unset + ": it is not told this setting. Write " + setting + ": " + shipped + " there, or set " + ExposureEnginePath.SETTING + ": in-tree."
                : head + (told.isBlank() ? "(empty)" : "'" + told + "'") + ", which config/engines/ccr.yaml sets as drishti.engines.ccr.options." + option
                        + ". Take options." + option + " out of the site's config/engines/ccr.yaml and write " + setting + ": " + shipped + " in " + file + ", or set "
                        + ExposureEnginePath.SETTING + ": in-tree.";
    }

    private static boolean same(String told, Object value) {
        if (!(value instanceof Number n)) {
            return told.equals(value);
        }
        try {
            return Double.parseDouble(told.trim()) == n.doubleValue();
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * The first kind of the settings the engine would not read, in words; null when there is none. The counterparties and their groups are no input of the
     * engine: the server reads them itself on both routes.
     */
    private static String otherKind(java.util.Map<String, java.util.List<String>> inputs, ExposureProperties.Kinds k) {
        String[][] read = {{"run", k.run(), "simulation-run"}, {"paths", k.paths(), "exposure-path"}, {"netting-set", k.nettingSet(), "netting-set"},
                {"netting-set", k.nettingSet(), "netting-set-trade"}, {"csa", k.csa(), "csa"}, {"collateral", k.collateral(), "collateral-balance"},
                {"valuation", k.valuation(), "trade-valuation"}, {"limit", k.limit(), "credit-limit"}, {"limit", k.limit(), "credit-limit-bucket"}};
        for (String[] r : read) {
            java.util.List<String> kinds = inputs.getOrDefault(r[2], java.util.List.of());
            if (!kinds.equals(java.util.List.of(r[1]))) {
                String setting = "drishti.ccr.exposure.kinds." + r[0];
                return setting + " is " + r[1] + " in " + SITE_FILE + " and the engine " + ExposureEnginePath.ENGINE + " would read "
                        + (kinds.isEmpty() ? "no kind" : String.join(", ", kinds)) + ", as config/engines/ccr.yaml has it in drishti.engines.ccr.inputs." + r[2]
                        + ".kinds. Write the same kind in both, or set " + ExposureEnginePath.SETTING + ": in-tree.";
            }
        }
        return null;
    }

    @Bean(destroyMethod = "close")
    ExposureService exposureService(ExposureProperties props, SourceRouter router, Entitlements entitlements, ContentStore store,
            ObjectProvider<AuditLog> audit, ObjectProvider<com.ash.drishtiplatform.banking.var.VarProperties> varProps,
            ObjectProvider<com.ash.drishtiplatform.framework.packs.PackRegistry> packs, ObjectProvider<com.ash.drishtiplatform.framework.server.disk.DiskBudget> disk,
            ObjectProvider<com.ash.drishtiplatform.framework.engine.time.BusinessDates> businessDates, com.ash.drishtiplatform.api.kernel.services.ModuleExecutors executors,
            ObjectProvider<com.ash.drishtiplatform.api.kernel.hot.HotMemory> hot, org.springframework.core.env.Environment env) {
        ExposureLoader loader = new ExposureLoader(router, props, new ExposureTier(props, hot.getObject(), hot.getObject().root(),
                tables(props)).window(com.ash.drishtiplatform.banking.hot.SiteHotDates.of(env, "drishti.ccr.exposure.hot-dates", props.hotDates())).site(env).start().budget(disk.getIfAvailable()));
        com.ash.drishtiplatform.banking.var.VarProperties vp = varProps.getIfAvailable();
        if (vp != null) {                                               // the hierarchies VaR builds (2.9.5): the same nodes here
            loader.hierarchies(com.ash.drishtiplatform.banking.var.Hierarchies.of(vp, packs::getIfAvailable));
        }
        ExposureService svc = new ExposureService(props, loader, new ExposureAccess(props, entitlements), new ExposureOfficialStore(store),
                audit.getIfAvailable(), executors);
        com.ash.drishtiplatform.framework.engine.time.BusinessDates bd = businessDates.getIfAvailable();
        svc.calendar(bd == null ? null : bd.calendar());                 // the pinned dates' calendars (VAR_GUIDE.md section 26.8)
        return svc;
    }

    /** The exposure engine as a compute engine (docs/guides/ADMIN_GUIDE.md): off, its dates and caches are released; its API answers 404. */
    @Bean
    public com.ash.drishtiplatform.framework.server.engines.BasicEngine exposureComputeEngine(ExposureService svc, ExposureCaches caches) {
        com.ash.drishtiplatform.framework.server.engines.BasicEngine eng = new com.ash.drishtiplatform.framework.server.engines.BasicEngine("exposure")
                .onStop(() -> caches.purge("all", null))
                .memory(svc::openHeapBytesUsed)
                .dates(() -> svc.loaded().size())
                .threads("drishti-m-banking-exposure-");
        svc.running(() -> eng.on(() -> svc.props().enabled()));
        return eng;
    }

    /**
     * Readiness waits for the exposure engine's newest date (CD1, drishti.node.readiness.engines): on {@code exposure.route} engine the ccr
     * engine's prepared date, never the in-tree date (i9a heap A1); on in-tree (the rollback) the in-tree newest date opened as before.
     */
    @Bean
    com.ash.drishtiplatform.framework.server.node.ReadinessGate exposureNewestDateReady(ExposureService svc, ObjectProvider<ExposureEnginePath> enginePath) {
        com.ash.drishtiplatform.framework.server.node.NewestDate inTree = new com.ash.drishtiplatform.framework.server.node.NewestDate("exposure",
                com.ash.drishtiplatform.framework.server.node.NewestDate.engine(svc::running, () -> svc.loader().latest(), svc::open, svc::refusedNow,
                        d -> svc.loader().version(d), d -> svc.date(d)));
        return com.ash.drishtiplatform.framework.server.node.NewestDate.routed(() -> {
            ExposureEnginePath p = enginePath.getIfAvailable();
            return p != null && p.engine(null);
        }, () -> {
            ExposureEnginePath p = enginePath.getIfAvailable();
            return p == null ? null : p.preparing();
        }, inTree);
    }

    /** The exposure engine's caches in Admin, Caches (2.9.7). */
    @Bean
    public ExposureCaches exposureCaches(ExposureService svc, org.springframework.core.env.Environment env) {
        return new ExposureCaches(svc, () -> "engine".equalsIgnoreCase(env.getProperty(ExposureEnginePath.SETTING, "in-tree").trim()));
    }

    /** Explain an exposure figure (kind exposure, the one Explain of THIN_CONSOLE_DESIGN.md section 8.3). */
    @Bean
    com.ash.drishtiplatform.api.kernel.explain.Explainer exposureNumberExplainer(ExposureViews views) {
        return new ExposureNumberExplainer(views);
    }

    /** Explain a pre-deal check (kind predeal: the decision, the limit's use, headroom and buckets; EXPOSURE_GUIDE.md section 18.9). */
    @Bean
    com.ash.drishtiplatform.api.kernel.explain.Explainer exposurePreDealExplainer(ExposureService svc, com.ash.drishtiplatform.banking.RiskLimits limits,
            org.springframework.beans.factory.ObjectProvider<com.ash.drishtiplatform.api.kernel.services.Engines> engines) {
        return new ExposurePreDealExplainer(new ExposurePreDeal(svc, new ExposureWhatIf(svc, engines::getIfAvailable), limits));
    }

    @Bean
    ExposureViews exposureViews(ExposureService svc, com.ash.drishtiplatform.banking.RiskLimits limits, com.ash.drishtiplatform.framework.common.Scope scope) {
        ExposureViews v = new ExposureViews(svc, limits);
        scope.hold(ExposureResultEngine.install(v));                               // the computed kind exposure-result (the reactive connector exposure-engine)
        return v;
    }

    @Bean(destroyMethod = "close")
    ExposureOfficial exposureOfficial(ExposureService svc, ExposureProperties props, ObjectProvider<LoadService> loads,
            ObjectProvider<com.ash.drishtiplatform.framework.engine.source.SourceRegistry> sources, ObjectProvider<ExposureEnginePath> enginePath,
            ObjectProvider<com.ash.drishtiplatform.api.kernel.services.Engines> engines, com.ash.drishtiplatform.api.kernel.services.ModuleExecutors executors,
            ObjectProvider<com.ash.drishtiplatform.api.kernel.services.Kernel> kernel) {
        var off = props.official();                                      // a folder or s3://, Delta (the default) or Iceberg (2.9.5)
        ExposureOfficial o = new ExposureOfficial(svc, new ExposurePublisher(com.ash.drishtiplatform.banking.official.OfficialSink.of(off.format(),
                off.root(), off.storage(), off.retentionYears(),
                com.ash.drishtiplatform.banking.official.OfficialSink.uris("ccr-official", java.util.List.of(ExposurePublisher.NODES, ExposurePublisher.CPTY), off.root())), off.jsonl()), executors);
        o.quality(() -> {                                                // a data hold on an input stops the official publish (DATA_QUALITY.md)
            com.ash.drishtiplatform.api.kernel.services.Kernel k = kernel.getIfAvailable();
            return k == null ? com.ash.drishtiplatform.api.kernel.quality.Quality.NONE : k.quality();
        });
        LoadService l = loads.getIfAvailable();
        if (l != null) {
            l.onReady(r -> o.onLoad(r.kind(), r.businessDate()));          // the data-load signal reloads the date, then captures it
            l.onDeleted(r -> o.onDeleted(r.kind(), r.businessDate()));     // a date deleted from the lake: dropped, never captured
            // the load signal tells the engines at once (the connectors were refreshed by the load before its listeners run): the ones that read the
            // kind look at its data version now, not at their next poll (up to 10 s), so a load is seen within the bar (ENGINE_SPEC 9.3 rule 5)
            l.onReady(r -> engines.ifAvailable(e -> e.inputsChanged(r.kind())));
            l.onDeleted(r -> engines.ifAvailable(e -> e.inputsChanged(r.kind())));
        }
        o.onPublished(() -> {                                           // the exposure-results connector serves the new commit from now on
            sources.ifAvailable(r -> r.written(ExposurePublisher.CPTY));
            engines.ifAvailable(e -> e.inputsChanged(ExposurePublisher.CPTY));
        });
        o.engine(enginePath::getIfAvailable);                           // R2: the record's figures from the ccr engine when exposure.route says so
        return o;
    }

    /** The exposure figures views show (the kernel collects every ViewAugmenter: its own context's beans, a module's through the bridge). */
    @Bean
    ExposureFigures exposureFigures(ExposureService svc, ExposureViews views, ExposureEnginePath engine) {
        return new ExposureFigures(svc, views, engine);
    }

    /** A trade page's Risk links: its exposure. */
    @Bean
    ViewAugmenter exposureTradeLinks(ExposureService svc) {
        return new ExposureTradeLinks(svc);
    }

    /**
     * At start (this context refreshed: the server's, or the module's own when banking loads as a module): the newest date captured
     * officially when it has not been (a lake built while the server was down).
     */
    @EventListener(ContextRefreshedEvent.class)
    void captureNewest(ContextRefreshedEvent e) {
        if (!(e.getApplicationContext().getAutowireCapableBeanFactory() instanceof org.springframework.beans.factory.config.SingletonBeanRegistry r)
                || !r.containsSingleton("exposureService")) {
            return;                                                    // another context's refresh, or the engine not made (lazy)
        }
        ExposureProperties props = e.getApplicationContext().getBean(ExposureProperties.class);
        ExposureService svc = e.getApplicationContext().getBean(ExposureService.class);
        if (!svc.running() || !props.official().enabled() || !props.official().onStart()) {
            return;
        }
        e.getApplicationContext().getBean(ExposureOfficial.class).later(() -> svc.loader().latest());
    }

    /** {@code /api/v1/health}'s {@code exposureOfficialNotMade}: per date, why its official record was not made in the background (Admin, Health). */
    @Bean
    com.ash.drishtiplatform.api.kernel.health.HealthFigures exposureOfficialNotMadeHealth(ExposureOfficial official) {
        return new com.ash.drishtiplatform.api.kernel.health.HealthFigures() {
            @Override
            public String key() {
                return "exposureOfficialNotMade";
            }

            @Override
            public Object value() {
                return official.notMade();
            }
        };
    }

    /** The symbolic tables the exposure hot files are built from, the paths first: a date is held when it has paths. */
    static java.util.List<String> tables(ExposureProperties props) {
        ExposureProperties.Kinds k = props.kinds();
        return java.util.List.of(k.paths(), k.run(), k.nettingSet(), k.csa(), k.collateral(), k.counterparty(), k.group(), k.limit(), k.valuation());
    }
}
