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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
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
 * A person with a row rule ({@code drishti.security.roles.<role>.rows}) and the exposure (EXPOSURE_GUIDE.md section 9), on the shipped route with Drishti Risk's
 * own ccr engine in the server: refused when the rule is on a kind the figures are computed from, figures only when it is on single trades.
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
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long", "drishti.security.redact[0]=NAME",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.security.roles.paths.kinds[0]=*", "drishti.security.roles.paths.raw=true", "drishti.security.roles.paths.rows.exposure-path=COUNTERPARTY = 'CP-ALFA'",
        "drishti.security.roles.trades.kinds[0]=*", "drishti.security.roles.trades.raw=true", "drishti.security.roles.trades.rows.trade=DESK = 'DESK-ALFA'",
        "drishti.security.roles.trades-levels.kinds[0]=*", "drishti.security.roles.trades-levels.raw=true", "drishti.security.roles.trades-levels.rows.trade=DESK = 'DESK-ALFA'", "drishti.ccr.exposure.access.trades-levels[CP-ALFA]=trades",
        "drishti.security.roles.both.kinds[0]=*", "drishti.security.roles.both.raw=true", "drishti.security.roles.both.rows.trade=DESK = 'DESK-ALFA'", "drishti.security.roles.both.rows.netting-set=COUNTERPARTY = 'CP-ALFA'",
        "drishti.security.roles.sets.kinds[0]=*", "drishti.security.roles.sets.raw=true", "drishti.security.roles.sets.rows.netting-set=NETTING_SET_ID in ('NS-ALFA1', 'NS-ALFA2')",
        "drishti.security.roles.sets-sums.kinds[0]=*", "drishti.security.roles.sets-sums.raw=true",
        "drishti.security.roles.sets-sums.rows.netting-set=COUNTERPARTY = 'CP-ALFA'", "drishti.ccr.exposure.access.sets-sums[LE-A]=aggregate",
        "drishti.security.roles.positions.kinds[0]=*", "drishti.security.roles.positions.raw=true", "drishti.security.roles.positions.rows.position=DESK = 'DESK-ALFA'",
        "drishti.security.roles.names.kinds[0]=*", "drishti.security.roles.names.raw=true", "drishti.security.roles.names.rows.counterparty=COUNTERPARTY_ID = 'CP-ALFA'",
        "drishti.security.roles.names.rows.counterparty-group=GROUP_ID = 'GRP-2'",
        "drishti.security.roles.curves.kinds[0]=curve",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class ExposureRowRuleEngineRouteTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("exposure-pre-deal-api");
    }

    /** The server's today (PinnedBusinessDate): the Homes read it and no other date. */
    private static final LocalDate DAY = LocalDate.of(2026, 10, 2);
    private static final String EXP = "/api/v1/risk/exposure";
    private static final String EVERYONE = "risk";
    /** No path, and both paths named. */
    private static final String[] ROUTES = {null, "engine", "in-tree"};

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "exposure-row-rule-" + System.nanoTime())).toAbsolutePath();
        ExposureAccessEngineRouteTest.write(lake);
        r.add("test-connectors.ccr-lake.root", lake::toString);
        r.add("drishti.ccr.exposure.official.root", lake::toString);
        Path engines = RiskEngineJars.folder("ccr");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired ExposureHomeMeasures home;
    final ObjectMapper json = new ObjectMapper();

    private MockHttpServletResponse as(String role, MockHttpServletRequestBuilder request, String route) throws Exception {
        MockHttpServletRequestBuilder r = request.param("asOf", DAY.toString()).header("Authorization", "Bearer " + tokens.mint(role + "-user", List.of(role), 300));
        return mvc.perform(route == null ? r : r.param("path", route)).andReturn().getResponse();
    }

    /** The engine starts and prepares the date in the background: every test waits for its first answer. */
    private void engineRuns() throws Exception {
        long end = System.nanoTime() + 120_000_000_000L;
        while (true) {
            MockHttpServletResponse a = as(EVERYONE, get(EXP + "/scope").param("scope", "BANK"), null);
            if (a.getStatus() == 200) {
                assertThat(json.readTree(a.getContentAsString()).path("path").asText()).as("the shipped route is the engine's").isEqualTo("engine");
                return;
            }
            assertThat(System.nanoTime()).as("the engine runs: " + a.getContentAsString()).isLessThan(end);
            Thread.sleep(250);
        }
    }

    private static final List<String> REFUSED = List.of("paths", "sets", "sets-sums", "both");
    private static final List<String> CAPPED = List.of("trades", "positions", "trades-levels");

    private static Map<String, Supplier<MockHttpServletRequestBuilder>> ways() {
        Map<String, Supplier<MockHttpServletRequestBuilder>> out = new LinkedHashMap<>(ExposureAccessEngineRouteTest.ways());
        out.put("a counterparty", () -> get(EXP + "/scope").param("scope", "CPTY:CP-BETA"));
        out.put("retention", () -> get(EXP + "/retention"));
        out.put("comparison", () -> get(EXP + "/compare").param("a", "XCAP-1").param("b", "now"));
        return out;
    }

    private static MockHttpServletRequestBuilder capture() {
        return post(EXP + "/captures").contentType("application/json").content("{\"scope\": \"BANK\"}");
    }

    /** A rule on a kind the figures are computed from, alone or beside levels or a rule on trades: exposure is refused in words, on every way and route. */
    @Test
    void aRuleOnWhatTheFiguresAreComputedFromIsRefused() throws Exception {
        engineRuns();
        SoftAssertions soft = new SoftAssertions();
        Map<String, Supplier<MockHttpServletRequestBuilder>> ways = ways();
        ways.put("capture", ExposureRowRuleEngineRouteTest::capture);
        for (String role : REFUSED) {
            for (String route : ROUTES) {
                for (var w : ways.entrySet()) {
                    MockHttpServletResponse a = as(role, w.getValue().get(), route);
                    String who = role + ", " + w.getKey() + ", path=" + route + ": " + a.getContentAsString();
                    soft.assertThat(a.getStatus()).as(who).isEqualTo(403);
                    if (!w.getKey().equals("official record")) {
                        soft.assertThat(a.getContentAsString()).as(who).contains("row rule", role.equals("paths") ? "exposure-path" : "netting-set", "drishti.ccr.exposure.access");
                    }
                    soft.assertThat(a.getContentAsString()).as(who).doesNotContain("CP-BETA", "Beta Bank", "NS-BETA", "BETA-D", "IdeaProjects");
                }
            }
            var p = new com.ash.drishtiplatform.api.kernel.security.Principal(role + "-user", List.of(role), null);
            soft.assertThat(home.limits(p, "EXPOSURE", "counterparty", DAY)).as(role + ": the Home's table").isEmpty();
            soft.assertThat(home.kpi(p, "PFE", Map.of(), DAY)).as(role + ": the Home's peak PFE").isEmpty();
        }
        soft.assertAll();
    }

    /** A rule on single trades alone: the figures by counterparty and above are everyone's, and no way names a netting set or a trade. */
    @Test
    void aRuleOnTradesLeavesTheFiguresAndNoTrade() throws Exception {
        engineRuns();
        SoftAssertions soft = new SoftAssertions();
        for (String role : CAPPED) {
            for (String route : ROUTES) {
                for (var w : ways().entrySet()) {
                    if (w.getKey().contains("ALFA1") || w.getKey().contains("ALFA2") || w.getKey().contains("ALFA-A") || w.getKey().contains("their trade")) {
                        continue;                                       // the question itself names one
                    }
                    MockHttpServletResponse a = as(role, w.getValue().get(), route);
                    soft.assertThat(a.getContentAsString()).as(role + ", " + w.getKey() + ", path=" + route)
                            .doesNotContain("NS-ALFA", "NS-BETA", "ALFA-A\"", "ALFA-B", "ALFA-C", "BETA-D", "BETA-E", "BETA-F", "BOOK-");
                }
                for (String scope : role.equals("trades-levels") ? List.of("CPTY:CP-ALFA") : List.of("BANK", "LE:LE-A", "GROUP:GRP-1", "CPTY:CP-ALFA", "CPTY:CP-BETA")) {
                    JsonNode all = json.readTree(as(EVERYONE, get(EXP + "/scope").param("scope", scope), route).getContentAsString());
                    JsonNode mine = json.readTree(as(role, get(EXP + "/scope").param("scope", scope), route).getContentAsString());
                    for (String f : List.of("ce", "epe", "eepe", "peakEe", "peakPfe", "eadImm")) {
                        soft.assertThat(all.path(f).isNumber()).as(scope + " " + f + " is in everyone's answer").isTrue();
                        soft.assertThat(mine.path(f).asDouble(-1)).as(role + ", " + scope + ", path=" + route + ": " + f).isEqualTo(all.path(f).asDouble());
                    }
                }
            }
        }
        soft.assertAll();
    }

    /** A rule on the counterparties' records or their groups limits those records alone: without exposure levels every figure and name is shown. */
    @Test
    void aRuleOnTheCounterpartiesLimitsTheirRecordsAlone() throws Exception {
        engineRuns();
        for (String route : ROUTES) {
            for (String scope : List.of("BANK", "GROUP:GRP-1", "CPTY:CP-BETA", "NSET:NS-BETA1")) {
                JsonNode all = json.readTree(as(EVERYONE, get(EXP + "/scope").param("scope", scope), route).getContentAsString());
                JsonNode mine = json.readTree(as("names", get(EXP + "/scope").param("scope", scope), route).getContentAsString());
                for (String f : List.of("label", "peakPfe", "epe")) {
                    assertThat(all.path(f).isMissingNode()).as(scope + " " + f).isFalse();
                    assertThat(mine.path(f)).as(scope + ", path=" + route + ": " + f).isEqualTo(all.path(f));
                }
            }
        }
    }

    /** A trade the rule shows and one it hides are answered alike: refused or not found, in the same words. */
    @Test
    void aTradeTheRuleShowsIsAnsweredAsOneItHides() throws Exception {
        engineRuns();
        SoftAssertions soft = new SoftAssertions();
        Map<String, Supplier<MockHttpServletRequestBuilder>> shown = new LinkedHashMap<>();
        Map<String, Supplier<MockHttpServletRequestBuilder>> hidden = new LinkedHashMap<>();
        for (boolean show : new boolean[] {true, false}) {
            String t = show ? "ALFA-A" : "BETA-D";
            var to = show ? shown : hidden;
            to.put("summary", () -> get(EXP + "/scope").param("scope", "TRD:" + t));
            to.put("profile file", () -> get(EXP + "/scope/profile").param("scope", "TRD:" + t).param("format", "csv"));
            to.put("desk", () -> get(EXP + "/scope").param("scope", show ? "DESK:DESK-ALFA" : "DESK:DESK-BETA"));
            to.put("copy", () -> post(EXP + "/what-if").contentType("application/json").content("{\"scope\": \"BANK\", \"method\": \"paths\", \"candidates\": "
                    + "[{\"tradeId\": \"NEW\", \"paths\": {\"copyOf\": \"" + t + "\"}}]}"));
            to.put("template", () -> post(EXP + "/predeal").contentType("application/json").content("{\"command\": \"PREDEAL CP-ALFA LIKE " + t + "\"}"));
        }
        for (String role : List.of("trades", "positions")) {
            for (String route : ROUTES) {
                for (String way : shown.keySet()) {
                    MockHttpServletResponse a = as(role, shown.get(way).get(), route);
                    MockHttpServletResponse b = as(role, hidden.get(way).get(), route);
                    String who = role + ", " + way + ", path=" + route;
                    soft.assertThat(a.getStatus()).as(who + ": " + a.getContentAsString()).isIn(403, 404);
                    soft.assertThat(b.getStatus()).as(who).isEqualTo(a.getStatus());
                    soft.assertThat(words(b).replace("BETA-D", "ALFA-A")).as(who).isEqualTo(words(a));
                }
            }
        }
        soft.assertAll();
    }

    private static String words(MockHttpServletResponse a) throws Exception {
        return a.getContentAsString().replaceAll("\"(timestamp|traceId|requestId)\":(\"[^\"]*\"|[0-9.]+)", "");
    }

    /** Their own capture is read back as figures; everyone's is not theirs. */
    @Test
    void theirCaptureHoldsFiguresOnly() throws Exception {
        engineRuns();
        SoftAssertions soft = new SoftAssertions();
        for (String role : CAPPED) {
            for (String route : ROUTES) {
                MockHttpServletResponse made = as(role, capture(), route);
                soft.assertThat(made.getStatus()).as(role + ": " + made.getContentAsString()).isEqualTo(201);
                MockHttpServletResponse kept = as(role, get(EXP + "/captures/" + json.readTree(made.getContentAsString()).path("id").asText()), null);
                soft.assertThat(kept.getStatus()).as(role + ": " + kept.getContentAsString()).isEqualTo(200);
                soft.assertThat(kept.getContentAsString()).as(role).contains("\"peakPfe\"").doesNotContain("NS-ALFA", "NS-BETA", "ALFA-A", "BETA-D", "every netting set");
            }
        }
        soft.assertAll();
    }

    /** The status is every role's to ask: who sees everything is given the load's lines, the others its counts. */
    @Test
    void theStatusGivesTheLinesToWhoSeesEverything() throws Exception {
        engineRuns();
        as(EVERYONE, get(EXP + "/scope").param("scope", "BANK"), "in-tree");
        assertThat(as(EVERYONE, get(EXP + "/status"), null).getContentAsString()).contains("\"rejections\"", "\"incomplete\"", "\"t0\"", "NS-BETA3");
        for (String role : List.of("paths", "sets", "both", "trades", "trades-levels", "curves")) {
            assertThat(as(role, get(EXP + "/status"), null).getContentAsString()).as(role).contains("\"setsWithoutPaths\"").doesNotContain("BETA", "ALFA", "\"rejections\"");
        }
    }
}
