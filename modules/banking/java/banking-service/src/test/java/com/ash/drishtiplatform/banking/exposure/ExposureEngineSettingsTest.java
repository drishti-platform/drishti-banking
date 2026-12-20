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
                    assertThatThrownBy(() -> new ExposureConfiguration().exposureProperties(env)).hasMessageContaining("at most 0.9999");
                } else {
                    assertThatCode(() -> new ExposureConfiguration().exposureProperties(env)).doesNotThrowAnyException();
                }
            } finally {
                sources.remove("bad");
            }
        }
    }

    private static void start(Map<String, String> site, Map<String, String> engine) {
        MockEnvironment env = new MockEnvironment();
        env.setProperty(ROUTE, "in-tree");                               // the check alone below: the engine's options are given
        site.forEach(env::setProperty);
        ExposureConfiguration.engineAgrees(env, new ExposureConfiguration().exposureProperties(env), engine);
    }

    private static final String ROUTE = "drishti.module.banking.exposure.route";

    @Test
    void aValueTheEngineWouldNotComputeWithStopsTheStart() {
        String limit = "drishti.module.banking.exposure.limit-confidence";
        String rule = "drishti.module.banking.exposure.rank-rule";
        String model = "drishti.ccr.exposure.collateral-model";
        assertThatCode(() -> start(Map.of(), Map.of())).as("the engine's own defaults are the shipped values").doesNotThrowAnyException();
        assertThatCode(() -> start(Map.of(limit, "0.975", rule, "interpolated", model, "none"), Map.of("pfe-confidence", "0.975", "rule", "interpolated", "model", "none")))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> start(Map.of(limit, "0.975"), Map.of())).hasMessageContaining(limit + " is 0.975").hasMessageContaining("compute with 0.95");
        assertThatThrownBy(() -> start(Map.of(limit, "1.2"), Map.of("pfe-confidence", "1.2"))).as("read as 0.95").hasMessageContaining("read as 0.95");
        assertThatThrownBy(() -> start(Map.of(limit, "0.99995"), Map.of("pfe-confidence", "0.99995"))).as("more than the engine takes").hasMessageContaining("at most 0.9999");
        assertThatThrownBy(() -> start(Map.of(rule, "Interp"), Map.of("rule", "Interp"))).hasMessageContaining(rule).hasMessageContaining("read as interpolated");
        assertThatThrownBy(() -> start(Map.of(rule, "median"), Map.of("rule", "median"))).hasMessageContaining("read as kth");
        assertThatThrownBy(() -> start(Map.of(model, "current"), Map.of())).hasMessageContaining(model).hasMessageContaining("compute with lagged");
    }
}
