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
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * A site's own {@code limit-confidence}, {@code rank-rule} and {@code collateral-model} on the shipped route: an answer that names none of them is
 * the engine's at the site's values, equal to the server's own route, and a value the engine does not take stops the start.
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
@Import(PinnedBusinessDate.class)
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

    /** What the engine is told in this server: the shipped file's three lines, with this site's values. */
    @Test
    void theEnginesFileHandsThemOn() {
        assertThat(com.ash.drishtiplatform.banking.EngineSettings.options(env, "ccr")).containsEntry("pfe-confidence", "0.75").containsEntry("rule", "interpolated")
                .containsEntry("model", "none");
        assertThat(com.ash.drishtiplatform.banking.EngineSettings.options(env, "no-such-engine")).isNull();
        // the bean of the settings reads that file at the start: a value over the engine's range does not pass it on the engine route
        var sources = ((org.springframework.core.env.ConfigurableEnvironment) env).getPropertySources();
        for (String route : List.of("engine", "in-tree")) {
            sources.addFirst(new org.springframework.core.env.MapPropertySource("bad", Map.of("drishti.module.banking.exposure.limit-confidence", "0.99995", ROUTE, route)));
            try {
                if (route.equals("engine")) {
                    assertThatThrownBy(() -> new ExposureConfiguration().exposureProperties(env)).hasMessageContaining(LIMIT).hasMessageContaining("at most 0.9999");
                } else {
                    assertThatCode(() -> new ExposureConfiguration().exposureProperties(env)).doesNotThrowAnyException();
                }
            } finally {
                sources.remove("bad");
            }
        }
    }

    private static final String ROUTE = "drishti.module.banking.exposure.route";
    private static final String LIMIT = "drishti.module.banking.exposure.limit-confidence";
    private static final String RULE = "drishti.module.banking.exposure.rank-rule";
    private static final String MODEL = "drishti.ccr.exposure.collateral-model";

    /** This server's own start with other settings: the bean of the settings reads the shipped engine file under them. */
    private void start(String... settings) {
        Map<String, Object> m = new java.util.HashMap<>();
        for (int i = 0; i < settings.length; i += 2) {
            m.put(settings[i], settings[i + 1]);
        }
        var sources = ((org.springframework.core.env.ConfigurableEnvironment) env).getPropertySources();
        sources.addFirst(new org.springframework.core.env.MapPropertySource("other", m));
        try {
            new ExposureConfiguration().exposureProperties(env);
        } finally {
            sources.remove("other");
        }
    }

    /** The engine takes the text as the site wrote it: another spelling stops the start on its route, and the message says what to write. */
    @Test
    void aSpellingTheEngineDoesNotTakeStopsTheStart() {
        for (String[] w : new String[][] {{RULE, "KTH", "kth"}, {RULE, "kth-worst", "kth"}, {RULE, "Interp", "interpolated"}, {RULE, "", "kth"},
                {MODEL, "None", "none"}, {LIMIT, "1.2", "0.95"}}) {
            assertThatThrownBy(() -> start(w[0], w[1])).as(w[0] + ": " + w[1]).hasMessageContaining(w[0]).hasMessageContaining(w[1].isEmpty() ? "(empty)" : "'" + w[1] + "'")
                    .hasMessageContaining("config/engines/exposure.yaml").hasMessageContaining("Write " + w[2] + " there");
            if (!w[0].equals(LIMIT)) {
                assertThatCode(() -> start(w[0], w[1], ROUTE, "in-tree")).as("the server's own route reads it").doesNotThrowAnyException();
            }
        }
        assertThatCode(() -> start(RULE, "kth", MODEL, "current", LIMIT, "0.9750")).doesNotThrowAnyException();
        assertThatThrownBy(() -> start(RULE, "median")).rootCause().hasMessageContaining(RULE).hasMessageContaining("median");
    }

    /** A module runs in a context of its own; the engine host read the file with the server's environment, and that is the one the check reads. */
    @Test
    void theCheckReadsWhatTheServerKnows() {
        try (var server = new org.springframework.context.support.GenericApplicationContext();
                var module = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            server.refresh();
            module.setParent(server);
            module.refresh();
            module.getEnvironment().getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource("the module's own", Map.of(RULE, "interpolated")));
            assertThat(com.ash.drishtiplatform.banking.EngineSettings.server(module.getEnvironment(), module)).isSameAs(server.getEnvironment());
            assertThat(com.ash.drishtiplatform.banking.EngineSettings.server(module.getEnvironment(), module).getProperty(RULE)).isNull();
        }
    }

    /** The environment of another site with this server's settings and a {@code ccr.yaml} of its own. */
    private org.springframework.core.env.Environment siteWith(Path dir, String ccr) throws Exception {
        Files.writeString(dir.resolve("ccr.yaml"), ccr);
        var other = new org.springframework.core.env.StandardEnvironment();
        ((org.springframework.core.env.ConfigurableEnvironment) env).getPropertySources().forEach(other.getPropertySources()::addLast);
        other.getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource("site", Map.of("DRISHTI_ENGINES_DIR", dir.toString())));
        return other;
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
    void anotherValueInTheSitesEngineFileStopsTheStart() {
        MockEnvironment env = new MockEnvironment();
        env.setProperty(ROUTE, "in-tree");
        ExposureProperties p = new ExposureConfiguration().exposureProperties(env);
        assertThatCode(() -> ExposureConfiguration.engineAgrees(p, Map.of())).as("the engine's own defaults are the shipped values").doesNotThrowAnyException();
        assertThatCode(() -> ExposureConfiguration.engineAgrees(p, Map.of("pfe-confidence", "0.950", "rule", "kth", "model", "lagged"))).doesNotThrowAnyException();
        assertThatThrownBy(() -> ExposureConfiguration.engineAgrees(p, Map.of("model", "none"))).hasMessageContaining("config/engines/ccr.yaml")
                .hasMessageContaining("options.model: none").hasMessageContaining(MODEL + " is lagged").hasMessageContaining("config/engines/exposure.yaml");
        assertThatThrownBy(() -> ExposureConfiguration.engineAgrees(p, Map.of("pfe-confidence", "0.99"))).hasMessageContaining(LIMIT + " is 0.95");
        assertThatThrownBy(() -> ExposureConfiguration.engineAgrees(p, Map.of("rule", "interpolated"))).hasMessageContaining(RULE + " is kth");
        env.setProperty(LIMIT, "0.975");
        ExposureProperties other = new ExposureConfiguration().exposureProperties(env);
        assertThatThrownBy(() -> ExposureConfiguration.engineAgrees(other, Map.of())).as("not handed on at all").hasMessageContaining("has no").hasMessageContaining("compute with 0.95");
    }
}
