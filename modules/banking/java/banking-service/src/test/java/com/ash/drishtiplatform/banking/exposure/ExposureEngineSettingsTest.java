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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.ash.drishtiplatform.banking.official.RiskEngineJars;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.framework.server.security.TokenVerifier;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * A site's own {@code limit-confidence}, {@code rank-rule} and {@code collateral-model} on the shipped route: an answer that names none of them is
 * the engine's at the site's values, equal to the server's own route, and where the engine would compute with another value its route gives the reason and no figure.
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/exposure-pre-deal-api", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.simulation-run=ccr-lake", "drishti.sources.routes.exposure-path=ccr-lake",
        "drishti.sources.routes.netting-set=ccr-lake", "drishti.sources.routes.csa=ccr-lake", "drishti.sources.routes.collateral-balance=ccr-lake",
        "drishti.sources.routes.counterparty=ccr-lake", "drishti.sources.routes.counterparty-group=ccr-lake",
        "drishti.sources.routes.credit-limit=ccr-lake", "drishti.sources.routes.exposure-result=exposure-engine",
        "drishti.ccr.exposure.official.on-start=false", "drishti.ccr.exposure.close-grace-seconds=0", "drishti.var.official.on-start=false",
        "drishti.module.banking.exposure.route=engine", "drishti.engine-lib.poll-seconds=1",
        "drishti.module.banking.exposure.limit-confidence=0.75", "drishti.module.banking.exposure.rank-rule=interpolated", "drishti.ccr.exposure.collateral-model=none",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import({PinnedBusinessDate.class, com.ash.drishtiplatform.banking.OlderLoadNote.class})
class ExposureEngineSettingsTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("exposure-pre-deal-api");
    }

    private static final String EXP = "/api/v1/risk/exposure";

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "exposure-engine-settings-" + System.nanoTime())).toAbsolutePath();
        ExposureAccessEngineRouteTest.write(lake);
        r.add("test-connectors.ccr-lake.root", lake::toString);
        r.add("drishti.ccr.exposure.official.root", lake::toString);
        Path engines = RiskEngineJars.folder("ccr");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired ExposureEnginePath enginePath;
    @Autowired org.springframework.core.env.Environment env;
    final ObjectMapper json = new ObjectMapper();

    private JsonNode ask(MockHttpServletRequestBuilder req, String route) throws Exception {
        long end = System.nanoTime() + 90_000_000_000L;
        req.header("Authorization", "Bearer " + tokens.mint("rita", List.of("risk"), 300));
        if (route != null) {
            req.param("path", route);
        }
        while (true) {
            MockHttpServletResponse a = mvc.perform(req).andReturn().getResponse();
            if (a.getStatus() == 200) {
                return json.readTree(a.getContentAsString());
            }
            assertThat(a.getStatus()).as(a.getContentAsString()).isEqualTo(503);
            assertThat(System.nanoTime()).as("the engine runs: " + a.getContentAsString()).isLessThan(end);
            Thread.sleep(250);
        }
    }

    private static void same(SoftAssertions soft, String what, JsonNode engine, JsonNode inTree, String... at) {
        for (String f : at) {
            soft.assertThat(inTree.at(f).isMissingNode()).as(what + " " + f + " is in the answer").isFalse();
            soft.assertThat(engine.at(f)).as(what + " " + f).isEqualTo(inTree.at(f));
        }
    }

    @Test
    void anAnswerThatNamesNothingIsAtTheSitesSettings() throws Exception {
        SoftAssertions soft = new SoftAssertions();
        for (String scope : List.of("BANK", "CPTY:CP-ALFA", "CPTY:CP-BETA", "NSET:NS-ALFA1")) {
            JsonNode engine = ask(get(EXP + "/scope").param("scope", scope), null);
            JsonNode inTree = ask(get(EXP + "/scope").param("scope", scope), "in-tree");
            soft.assertThat(engine.get("path").asText()).as(scope).isEqualTo("engine");
            soft.assertThat(engine.get("confidence").asDouble()).as(scope + ": the label").isEqualTo(0.75);
            same(soft, scope, engine, inTree, "/confidence", "/collateralModel", "/epe", "/eepe", "/eadImm", "/peakEe", "/peakPfe", "/peakPfeDate", "/profile/0/pfe",
                    "/profile/1/pfe", "/profile/2/pfe", "/profile/0/ee", "/profile/1/ee", "/profile/2/ee");
            if (scope.startsWith("CPTY")) {
                same(soft, scope, engine, inTree, "/limit/used", "/limit/use", "/limit/status");
            }
            JsonNode p = ask(get(EXP + "/scope/profile").param("scope", scope), null);
            JsonNode q = ask(get(EXP + "/scope/profile").param("scope", scope), "in-tree");
            same(soft, scope + " profile", p, q, "/profile/0/pfe", "/profile/1/pfe", "/profile/2/pfe", "/profile/1/ee");
            JsonNode c = ask(get(EXP + "/scope/contributions").param("scope", scope), null);
            JsonNode d = ask(get(EXP + "/scope/contributions").param("scope", scope), "in-tree");
            same(soft, scope + " contributions", c, d, "/date", "/rows/0/key", "/rows/0/value");
        }
        soft.assertAll();
    }

    /** Each setting moves the figures of this lake: equal routes would prove nothing otherwise. */
    @Test
    void eachSettingMatters() throws Exception {
        JsonNode site = ask(get(EXP + "/scope").param("scope", "CPTY:CP-ALFA"), null);
        assertThat(ask(get(EXP + "/scope").param("scope", "CPTY:CP-ALFA").param("q", "0.95"), null).get("peakPfe")).isNotEqualTo(site.get("peakPfe"));
        assertThat(ask(get(EXP + "/scope").param("scope", "CPTY:CP-ALFA").param("collateral", "lagged"), null).get("eepe")).isNotEqualTo(site.get("eepe"));
        JsonNode bank = ask(get(EXP + "/scope").param("scope", "BANK"), null);          // 4 paths: the k-th of both is the worst path
        assertThat(bank.at("/profile/0/pfe95")).as("interpolated between the paths, not one of them").isNotEqualTo(bank.at("/profile/0/pfe99"));
        assertThat(site.toString()).contains("PFE interpolated");
    }

    @Test
    void theHomesTableAndThePreDealCheckAreToo() throws Exception {
        JsonNode scope = ask(get(EXP + "/scope").param("scope", "CPTY:CP-ALFA"), "in-tree");
        var row = enginePath.counterparties(new com.ash.drishtiplatform.api.kernel.security.Principal("rita", List.of("risk"), null), LocalDate.of(2026, 10, 2), new ExposureEnginePath.Measures(null, null)).stream()
                .filter(x -> "CP-ALFA".equals(x.get("id"))).findFirst().orElseThrow();
        assertThat(((Number) row.get("peakPfe")).longValue()).isEqualTo(scope.get("peakPfe").asLong());
        assertThat(((Number) row.get("eepe")).longValue()).isEqualTo(scope.get("eepe").asLong());
        String body = "{\"command\": \"PREDEAL CP-ALFA LIKE ALFA-A\"}";
        JsonNode engine = ask(post(EXP + "/predeal").contentType("application/json").content(body), null);
        JsonNode inTree = ask(post(EXP + "/predeal").contentType("application/json").content(body), "in-tree");
        SoftAssertions soft = new SoftAssertions();
        same(soft, "pre-deal", engine, inTree, "/decision", "/limit/before", "/limit/after", "/limit/status", "/exposure/base/peakPfe", "/exposure/with/peakPfe");
        soft.assertAll();
    }

    @Autowired ExposureHomeMeasures home;
    @Autowired ExposureFigures pages;

    /** A newer load the engine could not open: the answers and the pages say so, a tile, which has no place for words, shows no figure. */
    @Test
    void theFiguresOfTheLoadBeforeSaySo() throws Exception {
        ask(get(EXP + "/scope").param("scope", "CPTY:CP-ALFA"), null);
        var rita = new com.ash.drishtiplatform.api.kernel.security.Principal("rita", List.of("risk"), null);
        LocalDate day = LocalDate.of(2026, 10, 2);
        assertThat(home.kpi(rita, "PFE", Map.of(), day)).isPresent();
        assertThat(home.values(rita, "EXPOSURE", "counterparty", day)).isNotEmpty();
        assertThat(note(day)).startsWith("computed by the exposure engine");
        com.ash.drishtiplatform.banking.OlderLoadNote.with(com.ash.drishtiplatform.banking.OlderLoadNote.PREPARING, () -> {
            assertThat(home.kpi(rita, "PFE", Map.of(), day)).as("a load on its way").isPresent();
            assertThat(note(day)).startsWith("not of the newest load");
            return null;
        });
        com.ash.drishtiplatform.banking.OlderLoadNote.with(com.ash.drishtiplatform.banking.OlderLoadNote.FAILED, () -> {
            assertThat(home.kpi(rita, "PFE", Map.of(), day)).isEmpty();
            assertThat(home.kpi(rita, "CPTY", Map.of(), day)).isEmpty();
            assertThat(home.values(rita, "EXPOSURE", "counterparty", day)).isEmpty();
            assertThat(home.limits(rita, "EXPOSURE", "counterparty", day)).isEmpty();
            assertThat(note(day)).startsWith("not of the newest load, which the engine could not open");
            assertThat(ask(get(EXP + "/scope").param("scope", "CPTY:CP-ALFA"), null).toString()).contains("not of the newest load, which the engine could not open");
            return null;
        });
    }

    /** The note the counterparty page draws. */
    private String note(LocalDate day) throws Exception {
        var ref = new com.ash.drishtiplatform.api.EntityRef("counterparty", "CP-ALFA");
        var doc = new com.ash.drishtiplatform.api.EntityDocument(ref, new com.ash.drishtiplatform.api.DataNode.Obj(Map.of()), null, false);
        return com.ash.drishtiplatform.api.compute.Viewer.call(new com.ash.drishtiplatform.api.compute.Viewer("rita", List.of("risk"), ""), () -> ((com.ash.drishtiplatform.api.DataNode.Obj) pages.augment(doc, com.ash.drishtiplatform.api.AsOf.of(day)).data()).get("EXPOSURE_ENGINE") instanceof com.ash.drishtiplatform.api.DataNode.Obj f
                ? f.get("NOTE").toString().replaceFirst("^.*?(?=(not of|computed by))", "") : "");
    }

    /** What the engine is told in this server: the shipped file's three lines, with this site's values. */
    @Test
    void theEnginesFileHandsThemOn() {
        assertThat(com.ash.drishtiplatform.banking.EngineSettings.options(env, "ccr")).containsEntry("pfe-confidence", "0.75").containsEntry("rule", "interpolated")
                .containsEntry("model", "none");
        assertThat(com.ash.drishtiplatform.banking.EngineSettings.options(env, "no-such-engine")).isNull();
        assertThat(differs(LIMIT, "0.99995")).contains(LIMIT).contains("at most 0.9999").contains("config/engines/exposure.yaml");
    }

    private static final String ROUTE = "drishti.module.banking.exposure.route";
    private static final String LIMIT = "drishti.module.banking.exposure.limit-confidence";
    private static final String RULE = "drishti.module.banking.exposure.rank-rule";
    private static final String MODEL = "drishti.ccr.exposure.collateral-model";

    private static org.springframework.core.env.StandardEnvironment over(org.springframework.core.env.Environment env, Map<String, Object> settings) {
        var other = new org.springframework.core.env.StandardEnvironment();
        ((org.springframework.core.env.ConfigurableEnvironment) env).getPropertySources().stream().filter(x -> !x.getName().equals("configurationProperties") && !other.getPropertySources().contains(x.getName()))
                .forEach(other.getPropertySources()::addLast);
        other.getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource("other", settings));
        org.springframework.boot.context.properties.source.ConfigurationPropertySources.attach(other);
        return other;
    }

    private static String differs(org.springframework.core.env.Environment module, org.springframework.core.env.Environment server) {
        return ExposureConfiguration.differs(module, server, new ExposureConfiguration().exposureProperties(module));
    }

    /** What this server says with other settings over its own: the shipped engine file read under them. */
    private String differs(String... settings) {
        Map<String, Object> m = new java.util.HashMap<>();
        for (int i = 0; i < settings.length; i += 2) {
            m.put(settings[i], settings[i + 1]);
        }
        var other = over(env, m);
        return differs(other, other);
    }

    /** The engine takes the text as the site wrote it: for another spelling the message names the file, the key, the value and the value to write. */
    @Test
    void aSpellingTheEngineDoesNotTakeIsSaid() {
        for (String[] w : new String[][] {{RULE, "KTH", "kth"}, {RULE, "kth-worst", "kth"}, {RULE, "Interp", "interpolated"}, {RULE, "INTERPOLATED", "interpolated"},
                {RULE, "", "kth"}, {RULE, "median", "kth"}, {MODEL, "None", "none"}, {LIMIT, "1.2", "0.95"}}) {
            assertThat(differs(w[0], w[1])).as(w[0] + ": " + w[1]).contains(w[0] + " is " + (w[1].isEmpty() ? "(empty)" : "'" + w[1] + "'"))
                    .contains("config/engines/exposure.yaml").contains("Write " + w[2] + " there");
        }
    }

    /** The documented words, and a number written another way. */
    @Test
    void whatTheEngineTakesIsFine() {
        for (String rule : List.of("kth", "interpolated")) {
            for (String model : List.of("lagged", "current", "none")) {
                for (String limit : List.of("0.95", "0.950", ".95", "0.9750", "0.9999")) {
                    assertThat(differs(RULE, rule, MODEL, model, LIMIT, limit)).as(rule + " " + model + " " + limit).isNull();
                }
            }
        }
    }

    private static final String WINDOW = "drishti.ccr.exposure.contribution-window";
    private static final String MARGIN = "drishti.ccr.exposure.im-model";
    private static final String NEAR = "drishti.risk.limit-near";
    private static final String KINDS = "drishti.ccr.exposure.kinds.";

    /** The settings as shipped refuse nothing, whether the environment names them or not. */
    @Test
    void theShippedSettingsRefuseNothing() throws Exception {
        assertThat(env.getProperty(WINDOW) + " " + env.getProperty(MARGIN) + " " + env.getProperty(NEAR)).as("the module's files are read here").isEqualTo("21 current 0.8");
        assertThat(differs(LIMIT, "0.95", RULE, "kth", MODEL, "lagged")).isNull();
        var none = new org.springframework.core.env.StandardEnvironment();
        assertThat(new ExposureConfiguration().exposureProperties(none).contributionWindow()).isEqualTo(21);
        assertThat(ExposureConfiguration.differs(none, over(env, Map.of(LIMIT, "0.95", RULE, "kth", MODEL, "lagged")), new ExposureConfiguration().exposureProperties(none))).isNull();
    }

    /** One of the engine's own words or numbers for a setting it is not told: the message names the setting, both values and the ways out. */
    private void notTold(String setting, String file, String other, String engines, String shipped) {
        assertThat(differs(setting, other)).as(setting + ": " + other).contains(setting + " is " + other + " in " + file).contains("would compute with " + engines + ":")
                .contains("Write " + setting + ": " + shipped + " there").contains(ROUTE + ": in-tree");
    }

    @Test
    void anotherContributionWindowIsSaid() throws Exception {
        notTold(WINDOW, "config/engines/exposure.yaml", "15", "21", "21");
        assertThat(differs(WINDOW, "21")).isNull();
        assertThat(differs(WINDOW, "0")).as("Banking reads it as 21").isNull();
        var site = siteWith(com.ash.drishtiplatform.framework.server.TestRun.dir("site-engines/exposure-window"), "drishti:\n  engines:\n    ccr:\n      options:\n        pfe-window: 15\n");
        assertThat(differs(site, site)).contains(WINDOW + " is 21").contains("would compute with '15'").contains("drishti.engines.ccr.options.pfe-window");
    }

    @Test
    void anotherInitialMarginModelIsSaid() {
        notTold(MARGIN, "config/engines/exposure.yaml", "none", "held", "current");
        assertThat(differs(MARGIN, "None")).as("Banking reads it as none").contains("would compute with held");
        for (String held : List.of("current", "Current", "")) {
            assertThat(differs(MARGIN, held)).as("the margin held today: '" + held + "'").isNull();
        }
    }

    @Test
    void anotherNearShareIsSaid() {
        notTold(NEAR, "config/engines/var.yaml", "0.9", "0.8", "0.8");
        for (String same : List.of("0.8", "0.80", ".8", "80e-2")) {
            assertThat(differs(NEAR, same)).as(same).isNull();
        }
    }

    /** Every kind the engine reads; the counterparties and their groups the server reads itself on both routes. */
    @Test
    void anotherKindIsSaid() throws Exception {
        for (String[] k : new String[][] {{"run", "simulation-run"}, {"paths", "exposure-path"}, {"netting-set", "netting-set"}, {"csa", "csa"}, {"collateral", "collateral-balance"},
                {"valuation", "trade-valuation"}, {"limit", "credit-limit"}}) {
            assertThat(differs(KINDS + k[0], "our-own")).as(k[0]).contains(KINDS + k[0] + " is our-own in config/engines/exposure.yaml").contains("would read " + k[1] + ",")
                    .contains("drishti.engines.ccr.inputs." + k[1] + ".kinds").contains(ROUTE + ": in-tree");
            assertThat(differs(KINDS + k[0], k[1])).as(k[0]).isNull();
        }
        assertThat(differs(KINDS + "counterparty", "our-own", KINDS + "group", "our-own")).isNull();
        Path dir = com.ash.drishtiplatform.framework.server.TestRun.dir("site-engines/exposure-kinds");
        var one = siteWith(dir, "drishti:\n  engines:\n    ccr:\n      inputs:\n        netting-set-trade: { kinds: [ our-own ], field: TRADES }\n");
        assertThat(differs(one, one)).as("the engine's file alone").contains(KINDS + "netting-set is netting-set").contains("inputs.netting-set-trade.kinds");
        siteWith(dir, "drishti:\n  engines:\n    ccr:\n      inputs:\n        csa: { kinds: [ our-own ], as-of: on-or-before }\n");
        var both = over(env, Map.of("DRISHTI_ENGINES_DIR", dir.toString(), KINDS + "csa", "our-own"));
        assertThat(differs(both, both)).as("both files name it").isNull();
    }

    /** A module runs in a context of its own; the engine host reads the file with the server's environment, so a value only the module holds is said. */
    @Test
    void aValueOnlyTheModuleHoldsIsSaid() {
        var module = over(env, Map.of(RULE, "kth"));
        assertThat(differs(module, env)).contains(RULE + " is 'kth' in a place the engine ccr cannot read").contains("would compute with 'interpolated'")
                .contains("Write " + RULE + ": kth in config/engines/exposure.yaml").doesNotContain("ccr.yaml");
        try (var server = new org.springframework.context.support.GenericApplicationContext();
                var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            server.refresh();
            context.setParent(server);
            context.refresh();
            assertThat(com.ash.drishtiplatform.banking.EngineSettings.server(context.getEnvironment(), context)).isSameAs(server.getEnvironment());
            assertThat(com.ash.drishtiplatform.banking.EngineSettings.server(server.getEnvironment(), server)).isSameAs(server.getEnvironment());
        }
    }

    /** Where they differ the engine route gives the reason and no figure; the server's own route answers as before. */
    @Test
    void theEngineRouteGivesTheReasonAndNoFigure() throws Exception {
        String why = differs(RULE, "Interp");
        var agrees = new org.springframework.beans.factory.support.StaticListableBeanFactory(Map.of("agrees", new ExposureConfiguration.EngineAgrees(why)));
        try {
            enginePath.agrees(agrees.getBeanProvider(ExposureConfiguration.EngineAgrees.class));
            for (String at : List.of("/scope", "/scope/profile", "/scope/contributions", "/scope/distribution", "/tree")) {
                var a = mvc.perform(get(EXP + at).param("scope", "CPTY:CP-ALFA").header("Authorization", "Bearer " + tokens.mint("rita", List.of("risk"), 300))).andReturn().getResponse();
                assertThat(a.getStatus()).as(at).isEqualTo(503);
                assertThat(json.readTree(a.getContentAsString()).get("detail").asText()).as(at).contains(RULE).contains("Write interpolated there");
            }
            assertThat(enginePath.running()).as("the pages ask, and show the reason").isTrue();
            assertThat(ask(get(EXP + "/scope").param("scope", "CPTY:CP-ALFA"), "in-tree").path("path").asText("")).isNotEqualTo("engine");
        } finally {
            enginePath.agrees(context.getBeanProvider(ExposureConfiguration.EngineAgrees.class));
        }
        assertThat(ask(get(EXP + "/scope").param("scope", "CPTY:CP-ALFA"), null).get("path").asText()).isEqualTo("engine");
    }

    @Autowired org.springframework.context.ApplicationContext context;

    /** The values Banking holds for an option the file does not name are the engine's own defaults, and a word the engine does not know is none of its words. */
    @Test
    void theEnginesOwnDefaultsAreTheOnesTheCheckHolds() throws Exception {
        Map<String, Object> options = new java.util.HashMap<>();
        try (var jars = Files.list(RiskEngineJars.folder("ccr"))) {
            for (Path jar : jars.filter(x -> x.toString().endsWith(".jar")).toList()) {
                try (var zip = new java.util.zip.ZipFile(jar.toFile())) {
                    for (var e : java.util.Collections.list(zip.entries())) {
                        if (e.getName().endsWith("ccr.engine.yaml")) {
                            String text = new String(zip.getInputStream(e).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                            String block = text.substring(text.indexOf("\noptions:\n"), text.indexOf("\nparams:\n"));
                            for (String line : block.lines().filter(l -> l.matches("  (pfe-confidence|rule|model|pfe-window|im-model|limit-near): \\{.*")).toList()) {    // one line an option
                                options.putAll(new org.yaml.snakeyaml.Yaml().<Map<String, Object>>load(line));
                            }
                        }
                    }
                }
            }
        }
        assertThat(options).as("the engine's declaration in its JAR").hasSize(6);
        assertThat(((Map<?, ?>) options.get("pfe-window")).get("default")).isEqualTo(21);
        assertThat(((Map<?, ?>) options.get("limit-near")).get("default")).isEqualTo(0.8);
        assertThat(((Map<?, ?>) options.get("im-model")).get("default")).isEqualTo("held");
        assertThat(((Map<?, ?>) options.get("im-model")).get("options")).isEqualTo(List.of("held", "none"));
        assertThat(((Map<?, ?>) options.get("pfe-confidence")).get("default")).isEqualTo(0.95);
        assertThat(((Map<?, ?>) options.get("rule")).get("default")).isEqualTo("kth");
        assertThat(((Map<?, ?>) options.get("model")).get("default")).isEqualTo("lagged");
        assertThat(((Map<?, ?>) options.get("rule")).get("options")).isEqualTo(List.of("kth", "interpolated"));
        assertThat(((Map<?, ?>) options.get("model")).get("options")).isEqualTo(List.of("lagged", "current", "none"));
        for (String o : List.of("rule", "model")) {
            assertThat(((Map<?, ?>) options.get(o)).get("type")).as("the host refuses a word that is not one of them").isEqualTo("enum");
        }
        var shipped = over(env, Map.of(LIMIT, "0.95", RULE, "kth", MODEL, "lagged"));
        for (String o : List.of("pfe-confidence", "rule", "model")) {
            assertThat(com.ash.drishtiplatform.banking.EngineSettings.differs(shipped, shipped, "ccr", Map.of(), o.equals("pfe-confidence") ? LIMIT : o.equals("rule") ? RULE : MODEL,
                    "config/engines/exposure.yaml", ((Map<?, ?>) options.get(o)).get("default"), o, ((Map<?, ?>) options.get(o)).get("default"))).isNull();
        }
    }

    /** The environment of another site with this server's settings and a {@code ccr.yaml} of its own. */
    private org.springframework.core.env.Environment siteWith(Path dir, String ccr) throws Exception {
        Files.writeString(dir.resolve("ccr.yaml"), ccr);
        return over(env, Map.of("DRISHTI_ENGINES_DIR", dir.toString()));
    }

    private static String old() throws Exception {
        try (var in = ExposureEngineSettingsTest.class.getResourceAsStream("/site-engines/ccr-1.4.0.yaml")) {
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    /** An upgraded site keeps its copy of the {@code ccr.yaml} of Banking 1.4.0, which names none of the three options: the shipped lines under it hand them on. */
    @Test
    void anOlderEngineFileOfTheSiteLeavesThemHandedOn() throws Exception {
        Path dir = com.ash.drishtiplatform.framework.server.TestRun.dir("site-engines/exposure-upgraded");
        var other = siteWith(dir, old());
        assertThat(com.ash.drishtiplatform.framework.packs.PackPaths.scan(other, "engines").stream().filter(l -> l.name().equals("ccr.yaml")).map(l -> l.path().toString()))
                .as("the module's file, then the site's").hasSize(2).last().asString().contains("exposure-upgraded");
        assertThat(com.ash.drishtiplatform.banking.EngineSettings.options(other, "ccr")).containsEntry("pfe-confidence", "0.75").containsEntry("rule", "interpolated")
                .containsEntry("model", "none");
        assertThat(differs(other, other)).as("and the rest of the older file agrees").isNull();
    }

    /** Limits of the module beside open engine routes do not start. */
    @Test
    void limitsNeedTheEnginesOwnRoutesClosed() throws Exception {
        String levels = "drishti.ccr.exposure.access";
        String access = "        visibility: row-rules";
        assertThat(old()).contains(access);
        Path dir = com.ash.drishtiplatform.framework.server.TestRun.dir("site-engines/exposure-direct");
        for (String open : List.of("all", "\"\"", "Admin")) {
            var other = siteWith(dir, old().replace(access, "        direct: " + open + "\n" + access));
            assertThatThrownBy(() -> com.ash.drishtiplatform.banking.EngineSettings.directAdminOnly(other, "ccr", true, levels, ROUTE)).as(open)
                    .hasMessageContaining("config/engines/ccr.yaml").hasMessageContaining("access.direct").hasMessageContaining("direct: admin").hasMessageContaining(levels);
            assertThatCode(() -> com.ash.drishtiplatform.banking.EngineSettings.directAdminOnly(other, "ccr", false, levels, ROUTE)).as("nobody is limited").doesNotThrowAnyException();
        }
        var closed = siteWith(dir, old().replace(access, "        direct: admin\n" + access));
        assertThatCode(() -> com.ash.drishtiplatform.banking.EngineSettings.directAdminOnly(closed, "ccr", true, levels, ROUTE)).doesNotThrowAnyException();
        assertThatCode(() -> com.ash.drishtiplatform.banking.EngineSettings.directAdminOnly(env, "no-such-engine", true, levels, ROUTE)).doesNotThrowAnyException();
    }

    /** A site's own {@code ccr.yaml} that says another value than the module's setting: the message names the file, the key and the value. */
    @Test
    void anotherValueInTheSitesEngineFileIsSaid() throws Exception {
        Path dir = com.ash.drishtiplatform.framework.server.TestRun.dir("site-engines/exposure-own-options");
        String head = "drishti:\n  engines:\n    ccr:\n      options:\n        ";
        for (String[] w : new String[][] {{"model: current", MODEL + " is none"}, {"pfe-confidence: 0.99", LIMIT + " is 0.75"}, {"rule: kth", RULE + " is interpolated"}}) {
            var site = siteWith(dir, head + w[0] + "\n");
            assertThat(differs(site, site)).contains("config/engines/ccr.yaml").contains("drishti.engines.ccr.options." + w[0].replace(": ", ": '") + "'").contains(w[1])
                    .contains("config/engines/exposure.yaml");
        }
        var same = siteWith(dir, head + "pfe-confidence: 0.750\n");
        assertThat(differs(same, same)).isNull();
        assertThat(com.ash.drishtiplatform.banking.EngineSettings.differs(env, env, "ccr", Map.of(), LIMIT, "config/engines/exposure.yaml", 0.75, "pfe-confidence", 0.95))
                .as("not named at all").contains("has no").contains("compute with 0.95");
    }
}
