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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.ash.drishtiplatform.api.kernel.security.Principal;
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
import java.util.stream.Stream;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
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
 * Who sees what on the shipped route (VAR_GUIDE.md section 9), with Drishti Risk's own market-risk engine in the server: a viewer limited to DESK-Y by
 * {@code drishti.var.access} gets on every way out what the server's own route gives them, whatever route the request names and whoever asked before,
 * and a viewer without a limit is answered by the engine as before. Every way is asked by a viewer who sees everything first: the caches hold their
 * answers when the limited one asks.
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-intraday-api", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.pnl-vector=risk-lake", "drishti.sources.routes.position=var-positions",
        "drishti.sources.routes.scenario-set=risk-lake", "drishti.sources.routes.var-limit=risk-lake",
        "drishti.var.hierarchies.MGMT.title=Management", "drishti.var.hierarchies.MGMT.levels=DESK > TT_BOOK",
        "drishti.var.hierarchies.MGMT.level-names=desk > book", "drishti.var.hierarchies.MGMT.ids=leaf",
        "drishti.var.hierarchies.MGMT.limits=var-limit", "drishti.var.hierarchies.LEGAL.title=Legal entity",
        "drishti.var.hierarchies.LEGAL.levels=LEGAL_ENTITY", "drishti.var.hierarchies.LEGAL.ids=leaf",
        "drishti.var.hierarchies.LEGAL.limits=var-limit",
        "drishti.sources.routes.scenario-pv=risk-lake",
        "drishti.sources.routes.fx-scenario=risk-lake", "drishti.sources.routes.fx-spot=risk-lake",
        "drishti.var.positions.rules[0].name=securities", "drishti.var.positions.rules[0].groups[0]=Fixed income",
        "drishti.var.positions.rules[0].key[0]=SECURITY_ID",
        "drishti.var.official.on-start=false", "drishti.var.official.publish=false",
        "drishti.module.banking.var.route=engine", "drishti.module.banking.var.consumers.route=engine",
        "drishti.engine-lib.poll-seconds=1", "drishti.var.version-check=1s", "drishti.module.banking.var.hot-dates=8",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.security.roles.desk-y.kinds[0]=*", "drishti.security.roles.desk-y.raw=true", "drishti.var.access.desk-y[MGMT~DESK-Y]=positions",
        "drishti.security.roles.desk-y-rows.kinds[0]=*", "drishti.security.roles.desk-y-rows.raw=true", "drishti.var.access.desk-y-rows[MGMT~DESK-Y]=positions",
        "drishti.security.roles.desk-y-rows.rows.pnl-vector=TRADE_ID <> 'T5'",
        "drishti.engines.mr-cube.enabled=true", "drishti.pivot.max-holistic-cells=20",
        "drishti.module.banking.var.threads=2", "drishti.var.currencies[0]=USD", "drishti.var.tier.close-grace-seconds=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class VarNodeRulesEngineRouteTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-intraday-api");
    }

    static final LocalDate DAY = VarLakeFixture.DAY;
    static final LocalDate BEFORE = DAY.minusDays(1);
    /** The oldest date: its scenario set has a day after it, so the server's own route refuses it and has no date before it; the engine answers it. */
    static final LocalDate OWN_REFUSES = DAY.minusDays(9);
    private static final String VAR = "/api/v1/risk/var";
    static final String RITA = "risk";
    static final String YAN = "desk-y";

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-node-rules-" + System.nanoTime())).toAbsolutePath();
        LocalDate[] days = {DAY, BEFORE, OWN_REFUSES};
        VarIntradayLake.morning(lake, days);
        List<String> whole = VarLakeFixture.wholeTrades().stream().map(VarLakeFixture.Trade::id).toList();
        for (LocalDate d : days) {
            VarIntradayLake.writeVectors(lake, VarIntradayLake.morningVectors(d).stream().filter(v -> whole.contains(v.get("TRADE_ID"))).toList(), "overwrite-dates");
            VarIntradayLake.writePvs(lake, VarIntradayLake.morningPvs(d).subList(0, 1), "overwrite-dates");
        }
        Path work = Files.createDirectories(lake.resolve("_work"));
        List<String> past = VarStressApiTest.days(LocalDate.of(2026, 1, 5), VarLakeFixture.N);
        List<String> ahead = new java.util.ArrayList<>(past.subList(0, past.size() - 1));
        ahead.add(OWN_REFUSES.plusDays(1).toString());
        VarLakeFixture.table(lake, work, "scenario-set", "SCENARIO_SET_ID", java.util.Arrays.stream(days).map(d -> Map.<String, Object>of("SCENARIO_SET_ID", "HS-20",
                "BUSINESS_DATE", d.toString(), "SCENARIO_DATES", d.equals(OWN_REFUSES) ? ahead : past)).toList(), List.of(), null);
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        r.add("drishti.var.tier.dir", () -> lake.resolve("hot").toString());
        Path engines = RiskEngineJars.folder("market");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired VarService svc;
    @Autowired VarHomeMeasures homes;
    @Autowired VarEnginePath enginePath;
    final ObjectMapper json = new ObjectMapper();

    private MockHttpServletResponse as(String role, MockHttpServletRequestBuilder request, LocalDate day, String route) throws Exception {
        MockHttpServletRequestBuilder r = request.param("asOf", day.toString()).header("Authorization", "Bearer " + tokens.mint(role + "-user", List.of(role), 300));
        return mvc.perform(route == null ? r : r.param("path", route)).andReturn().getResponse();
    }

    /** The same request with every figure from the server's own route, also where a request cannot name one. */
    private MockHttpServletResponse own(String role, MockHttpServletRequestBuilder request, LocalDate day) throws Exception {
        return VarEngineAsk.onOwnRoute(new InTreeDate(day, "the test asks the server's own route"), () -> as(role, request, day, null));
    }

    private void engineRuns() throws Exception {
        long end = System.nanoTime() + 90_000_000_000L;
        while (true) {
            MockHttpServletResponse a = as(RITA, get(VAR + "/scope").param("scope", "BANK"), DAY, null);
            if (a.getStatus() == 200) {
                assertThat(json.readTree(a.getContentAsString()).get("path").asText()).isEqualTo("engine");
                return;
            }
            assertThat(System.nanoTime()).as("the engine runs: " + a.getContentAsString()).isLessThan(end);
            Thread.sleep(250);
        }
    }

    private static MockHttpServletRequestBuilder body(String path, String text) {
        return post(path).contentType("application/json").content(text);
    }

    private static final String VIEW = "{\"view\": {\"source\": \"var\", \"date\": \"" + DAY + "\", \"rows\": [\"MGMT.DESK\"], \"columns\": [], \"values\": ["
            + "{\"measure\": \"var()\", \"as\": \"VaR\"}, {\"measure\": \"es()\", \"as\": \"ES\"}, {\"measure\": \"pvar()\", \"as\": \"pVaR\"}], \"options\": {\"scope\": \"BANK\"}}}";

    /** Every way a VaR figure leaves the server over HTTP; the Python SDK and the MCP tools call these. */
    static Map<String, Supplier<MockHttpServletRequestBuilder>> ways() {
        Map<String, Supplier<MockHttpServletRequestBuilder>> out = new LinkedHashMap<>();
        out.put("headline", () -> get(VAR + "/scope").param("scope", "BANK"));
        out.put("headline of their desk", () -> get(VAR + "/scope").param("scope", "DESK:DESK-Y"));
        out.put("headline on another window", () -> get(VAR + "/scope").param("scope", "BANK").param("window", "20"));
        out.put("headline in words", () -> get(VAR + "/scopes/BANK"));
        out.put("10-day, square root", () -> get(VAR + "/scope").param("scope", "BANK").param("horizon", "10d").param("method", "sqrt10"));
        out.put("another confidence", () -> get(VAR + "/scope").param("scope", "BANK").param("confidence", "0.975"));
        out.put("parametric", () -> get(VAR + "/scope").param("scope", "BANK").param("parametric", "true"));
        out.put("path", () -> get(VAR + "/scope/path").param("scope", "BANK"));
        out.put("history", () -> get(VAR + "/scope/history").param("scope", "BANK"));
        out.put("matured", () -> get(VAR + "/scope/matured").param("scope", "BANK"));
        out.put("currencies", () -> get(VAR + "/scope/currencies").param("scope", "BANK"));
        out.put("contributions", () -> get(VAR + "/scope/contributions").param("scope", "BANK"));
        out.put("contributions by trade", () -> get(VAR + "/scope/contributions").param("scope", "BANK").param("by", "trade"));
        out.put("contributions by position", () -> get(VAR + "/scope/contributions").param("scope", "BANK").param("by", "position"));
        out.put("contributions, parametric matrix", () -> get(VAR + "/scope/contributions").param("scope", "BANK").param("by", "trade").param("matrix", "true"));
        out.put("tree", () -> get(VAR + "/tree"));
        out.put("tree of the legal entities", () -> get(VAR + "/tree").param("hierarchy", "LEGAL"));
        out.put("what-if of their trade", () -> body(VAR + "/what-if", "{\"scope\": \"BANK\", \"items\": [{\"copyOf\": \"T5\", \"factor\": -1}]}"));
        out.put("hints of the basket", () -> get(VAR + "/hints").param("q", "DESK"));
        out.put("playground", () -> get(VAR + "/playground").param("scope", "BANK"));
        out.put("playground, parametric", () -> get(VAR + "/playground").param("scope", "BANK").param("measure", "parametric"));
        out.put("playground estimate", () -> get(VAR + "/playground/estimate").param("scope", "BANK"));
        out.put("basket sheet", () -> get(VAR + "/basket/sheet").param("scope", "DESK:DESK-Y"));
        out.put("basket sheet, its figures", () -> body(VAR + "/basket/sheet", "{\"op\": [\"+\"], \"DESK\": [\"DESK-Y\"]}"));
        out.put("explain", () -> get("/api/v1/explain").param("kind", "var").param("scope", "BANK").param("from", BEFORE.toString()).param("to", DAY.toString()).param("date", DAY.toString()));
        out.put("explain the number", () -> get("/api/v1/explain").param("kind", "var").param("scope", "BANK").param("date", DAY.toString()));
        out.put("explain the parametric number", () -> get("/api/v1/explain").param("kind", "var").param("measure", "pvar").param("scope", "BANK").param("date", DAY.toString()));
        out.put("explain why", () -> get("/api/v1/explain").param("kind", "var").param("part", "why").param("scope", "BANK").param("from", BEFORE.toString()).param("to", DAY.toString()));
        out.put("pivot", () -> body("/api/v1/pivot/query", VIEW));
        out.put("cube headline", () -> body("/api/v1/risk/mr/headline", VIEW));
        out.put("cube history", () -> body("/api/v1/risk/mr/history", VIEW));
        out.put("cube what-if", () -> body("/api/v1/risk/mr/what-if", VIEW.substring(0, VIEW.length() - 1) + ", \"items\": [{\"copyOf\": \"T5\", \"factor\": -1}]}"));
        out.put("cube detail", () -> body("/api/v1/risk/mr/detail", VIEW));
        out.put("scenario matrix", () -> get(VAR + "/matrix").param("id", "P1"));
        out.put("scenario matrix file", () -> get(VAR + "/matrix.csv").param("id", "P1"));
        return out;
    }

    /** What only a person who sees the other desk may be told. */
    private static final String[] HIDDEN = {"\"T1\"", "\"T2\"", "TRD:T1", "TRD:T2", "DESK-X", "BOOK-1", "BOOK-2"};

    private String plain(String text) throws Exception {
        if (!text.startsWith("{")) {
            return text;
        }
        JsonNode n = json.readTree(text);
        strip(n);
        return n.toString().replaceAll("\\{\"label\":\"Computed\",\"value\":\"[^\"]*\"\\}", "");      // an explanation's clock
    }

    /** Leaves out which route answered and what two asks never share. */
    private static void strip(JsonNode n) {
        if (n instanceof com.fasterxml.jackson.databind.node.ObjectNode o) {
            o.remove(List.of("path", "computedAt", "computeMs", "providerMs", "ms", "elapsedMs", "cache", "cached", "computed", "provenance", "provenanceShared"));
            if (o.get("warnings") instanceof com.fasterxml.jackson.databind.node.ArrayNode w) {
                for (int i = w.size() - 1; i >= 0; i--) {
                    if (w.get(i).asText().contains("the server's own route")) {
                        w.remove(i);
                    }
                }
                if (w.isEmpty()) {
                    o.remove("warnings");
                }
            }
        }
        n.forEach(VarNodeRulesEngineRouteTest::strip);
    }

    static Stream<String> names() {
        return ways().keySet().stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("names")
    void aLimitedViewerGetsTheirDeskAndNothingElse(String way) throws Exception {
        engineRuns();
        Supplier<MockHttpServletRequestBuilder> request = ways().get(way);
        MockHttpServletResponse everyone = as(RITA, request.get(), DAY, null);
        assertThat(everyone.getStatus()).as("a viewer without a limit is answered: " + everyone.getContentAsString()).isEqualTo(200);
        MockHttpServletResponse expected = own(YAN, request.get(), DAY);
        SoftAssertions all = new SoftAssertions();
        for (String route : new String[] {null, "engine", "in-tree"}) {
            MockHttpServletResponse a = as(YAN, request.get(), DAY, route);
            all.assertThat(a.getStatus()).as("path=" + route + ": " + a.getContentAsString()).isEqualTo(expected.getStatus());
            all.assertThat(plain(a.getContentAsString())).as("path=" + route).isEqualTo(plain(expected.getContentAsString()));
            all.assertThat(a.getContentAsString()).as("path=" + route + " names nothing of the other desk").doesNotContain(HIDDEN);
            all.assertThat(a.getContentAsString()).as("path=" + route + " is not the engine's").doesNotContain("\"path\":\"engine\"");
        }
        all.assertAll();
    }

    /** The figure itself, against a number worked out apart from the routes: their desk's VaR as somebody who sees everything reads it. */
    @Test
    void theirBankIsTheirDesk() throws Exception {
        engineRuns();
        double desk = value(as(RITA, get(VAR + "/scope").param("scope", "DESK:DESK-Y"), DAY, null), "var");
        double bank = value(as(RITA, get(VAR + "/scope").param("scope", "BANK"), DAY, null), "var");
        assertThat(desk).isNotEqualTo(bank);
        for (String route : new String[] {null, "engine", "in-tree"}) {
            assertThat(value(as(YAN, get(VAR + "/scope").param("scope", "BANK"), DAY, route), "var")).as("path=" + route).isEqualTo(desk);
        }
        Principal yan = new Principal("desk-y-user", List.of(YAN));
        Principal rita = new Principal("risk-user", List.of(RITA));
        assertThat(homes.kpi(rita, "VAR", Map.of(), DAY)).as("the Homes, everyone").hasValue(bank);
        assertThat(homes.kpi(yan, "VAR", Map.of(), DAY)).as("the Homes").hasValue(desk);
        assertThat(homes.limits(yan, "VAR", "desk", DAY)).as("the Homes' limits").allSatisfy(r -> assertThat(r.toString()).doesNotContain("DESK-X"));
    }

    private double value(MockHttpServletResponse a, String field) throws Exception {
        assertThat(a.getStatus()).as(a.getContentAsString()).isEqualTo(200);
        return json.readTree(a.getContentAsString()).get(field).asDouble();
    }

    /** A scope of the other desk, a copy of its trade, and what reads the official records of every node are refused. */
    @Test
    void whatIsNotTheirsIsRefusedAsTheServersOwnRouteRefusesIt() throws Exception {
        engineRuns();
        Map<String, Supplier<MockHttpServletRequestBuilder>> refused = new LinkedHashMap<>();
        refused.put("another desk", () -> get(VAR + "/scope").param("scope", "NODE:MGMT~DESK-X"));
        refused.put("another desk's path", () -> get(VAR + "/scope/path").param("scope", "NODE:MGMT~DESK-X"));
        refused.put("another desk's trade", () -> get(VAR + "/scope").param("scope", "TRD:T1"));
        refused.put("a rule over trades", () -> get(VAR + "/scope").param("scope", "WHERE:TRADE_ID == 'T1'"));
        refused.put("a copy of another desk's trade", () -> body(VAR + "/what-if", "{\"scope\": \"BANK\", \"items\": [{\"copyOf\": \"T1\", \"factor\": -1}]}"));
        refused.put("backtesting", () -> get("/api/v1/risk/var/backtesting").param("scope", "BANK"));
        refused.put("statistics", () -> get("/api/v1/risk/var/statistics").param("scope", "BANK"));
        refused.put("reports", () -> get("/api/v1/risk/var/reports"));
        SoftAssertions all = new SoftAssertions();
        for (var e : refused.entrySet()) {
            MockHttpServletResponse expected = own(YAN, e.getValue().get(), DAY);
            for (String route : new String[] {null, "engine"}) {
                MockHttpServletResponse a = as(YAN, e.getValue().get(), DAY, route);
                all.assertThat(a.getStatus()).as(e.getKey() + ", path=" + route + ": " + a.getContentAsString()).isEqualTo(expected.getStatus());
                all.assertThat(plain(a.getContentAsString())).as(e.getKey() + ", path=" + route).isEqualTo(plain(expected.getContentAsString()));
            }
            System.out.println("NODE-RULES refused " + e.getKey() + ": " + expected.getStatus() + " " + expected.getContentAsString());
        }
        all.assertAll();
    }

    /** A capture keeps their desk's figures, and so do its files and its comparison. */
    @Test
    void theirCaptureHoldsTheirDesk() throws Exception {
        engineRuns();
        double desk = value(as(RITA, get(VAR + "/scope").param("scope", "DESK:DESK-Y"), DAY, null), "var");
        for (String route : new String[] {null, "engine"}) {
            MockHttpServletResponse a = as(YAN, body(VAR + "/captures", "{\"scope\": \"BANK\"}"), DAY, route);
            assertThat(a.getStatus()).as(a.getContentAsString()).isEqualTo(201);
            String id = json.readTree(a.getContentAsString()).get("id").asText();
            MockHttpServletResponse kept = as(YAN, get(VAR + "/captures/" + id), DAY, null);
            assertThat(kept.getContentAsString()).doesNotContain(HIDDEN);
            assertThat(json.readTree(kept.getContentAsString()).findValues("var").get(0).asDouble()).as(kept.getContentAsString()).isEqualTo(desk);
            for (String way : List.of("/captures/" + id + "/csv", "/captures/" + id + "/jsonl", "/compare?b=now&a=" + id)) {
                MockHttpServletResponse f = as(YAN, get(VAR + way), DAY, way.startsWith("/compare") ? route : null);
                assertThat(f.getStatus()).as(way + ": " + f.getContentAsString()).isEqualTo(200);
                assertThat(f.getContentAsString()).as(way).doesNotContain(HIDDEN);
            }
        }
    }

    @Autowired VarFigures figures;
    @Autowired VarViews views;

    /** The entity pages, as a request, as one forwarded by another server of the cluster, and as a live view's push: the person's own figures each time. */
    @Test
    void theirEntityPagesShowTheirDesk() throws Exception {
        engineRuns();
        double desk = value(as(RITA, get(VAR + "/scope").param("scope", "DESK:DESK-Y"), DAY, null), "var");
        for (String id : List.of("DESK-Y", "DESK-X", "BANK")) {
            com.ash.drishtiplatform.api.EntityDocument page = new com.ash.drishtiplatform.api.EntityDocument(com.ash.drishtiplatform.api.EntityRef.of("desk", id),
                    com.ash.drishtiplatform.api.DataNode.of(Map.of("DESK", id)), new com.ash.drishtiplatform.api.Provenance("t", 1, java.time.Instant.now(), false, DAY));
            java.util.concurrent.Callable<JsonNode> read = () -> json.readTree(json.writeValueAsString(figures.augment(page,
                    com.ash.drishtiplatform.api.AsOf.of(DAY)).data().unwrap())).get(VarFigures.FIELD);
            JsonNode own = VarEngineAsk.onOwnRoute(new InTreeDate(DAY, "the test asks the server's own route"), () -> caller(YAN, null, read));
            SoftAssertions all = new SoftAssertions();
            all.assertThat(caller(YAN, null, read)).as(id + ", a request").isEqualTo(own);
            all.assertThat(caller(YAN, "node-2", read)).as(id + ", forwarded by another server").isEqualTo(own);
            all.assertThat(com.ash.drishtiplatform.api.compute.Viewer.call(new com.ash.drishtiplatform.api.compute.Viewer("yan", List.of(YAN), ""), read))
                    .as(id + ", a live view").isEqualTo(own);
            if (id.equals("DESK-Y")) {
                all.assertThat(own.get("VAR").asDouble()).isEqualTo(desk);
            }
            JsonNode both = caller("desk-y-rows", null, read);
            all.assertThat(both.get("STATUS").asText()).as(id + ", with a row rule: " + both).isEqualTo("unavailable");
            all.assertThat(both.has("VAR")).isFalse();
            all.assertAll();
        }
    }

    private static <T> T caller(String role, String fromPeer, java.util.concurrent.Callable<T> body) {
        Object[] out = new Object[1];
        com.ash.drishtiplatform.framework.server.net.NetCaller.with(new com.ash.drishtiplatform.framework.server.net.NetCaller.Caller(
                new Principal(role + "-user", List.of(role)), fromPeer, "t"), () -> {
                    try {
                        out[0] = body.call();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                });
        @SuppressWarnings("unchecked") T answer = (T) out[0];
        return answer;
    }

    /** Arrow Flight, both measures, read and live: the figures its schema names and the vectors it sends. */
    @Test
    void theirFlightReadsAreOfTheirDesk() throws Exception {
        engineRuns();
        VarFlightForm flight = new VarFlightForm(svc, views, new EngineVectors(enginePath));
        double desk = value(as(RITA, get(VAR + "/scope").param("scope", "DESK:DESK-Y"), DAY, null), "var");
        double bank = value(as(RITA, get(VAR + "/scope").param("scope", "BANK"), DAY, null), "var");
        Principal rita = new Principal("risk-user", List.of(RITA));
        Principal yan = new Principal("desk-y-user", List.of(YAN));
        Principal both = new Principal("desk-y-rows-user", List.of("desk-y-rows"));
        for (String measure : List.of("var.scenarios", "var.parts")) {
            var ask = new com.ash.drishtiplatform.framework.flight.FlightRequest(com.ash.drishtiplatform.framework.flight.FlightRequest.Form.MEASURE,
                    json.createObjectNode().put("measure", measure).put("scope", "BANK").put("date", DAY.toString()), 0, false, -1);
            assertThat(sent(flight, rita, ask)[0]).as(measure + ", everyone").isEqualTo(Double.toString(bank));
            String[] theirs = sent(flight, yan, ask);
            assertThat(theirs[0]).as(measure).isEqualTo(Double.toString(desk));
            String[] own = VarEngineAsk.onOwnRoute(new InTreeDate(DAY, "the test asks the server's own route"), () -> sent(flight, yan, ask));
            assertThat(theirs).as(measure).isEqualTo(own);
            assertThat(theirs[1]).as(measure).doesNotContain("T1", "T2", "DESK-X");
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> sent(flight, both, ask)).as(measure + ", with a row rule").hasMessageContaining("row rule");
        }
        var live = new com.ash.drishtiplatform.framework.flight.FlightRequest(com.ash.drishtiplatform.framework.flight.FlightRequest.Form.MEASURE,
                json.createObjectNode().put("measure", "var.scenarios").put("scope", "BANK").put("date", DAY.toString()), 0, true, -1);
        assertThat(flight.subscribe(yan, live, 0, 1024).schema().getCustomMetadata().get("drishti.var")).as("the live stream").isEqualTo(Double.toString(desk));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> flight.subscribe(both, live, 0, 1024)).hasMessageContaining("row rule");
    }

    /** The VaR a read's schema names, and its rows as text. */
    private static String[] sent(VarFlightForm flight, Principal p, com.ash.drishtiplatform.framework.flight.FlightRequest ask) {
        try (var source = flight.open(p, ask, 0, 1024); var memory = new org.apache.arrow.memory.RootAllocator();
                var root = org.apache.arrow.vector.VectorSchemaRoot.create(source.schema(), memory)) {
            assertThat(source.next(root)).isTrue();
            return new String[] {source.schema().getCustomMetadata().get("drishti.var"), root.contentToTSVString()};
        }
    }

    /** The workbooks: their desk's, and none for node rules with a row rule. */
    @Test
    void theirWorkbooksHoldTheirDesk() throws Exception {
        engineRuns();
        String sheet = "{\"op\": [\"+\"], \"DESK\": [\"DESK-Y\"]}";
        Map<String, Supplier<MockHttpServletRequestBuilder>> books = Map.of(
                "playground", () -> get(VAR + "/playground.xlsx").param("scope", "BANK").param("count", "all"),
                "basket sheet", () -> body(VAR + "/basket/sheet.xlsx", sheet),
                "explain", () -> get(VAR + "/explain.xlsx").param("scope", "BANK").param("from", BEFORE.toString()).param("to", DAY.toString()));
        for (var e : books.entrySet()) {
            assertThat(as("desk-y-rows", e.getValue().get(), DAY, null).getStatus()).as(e.getKey() + ", with a row rule").isEqualTo(403);
            var started = mvc.perform(e.getValue().get().param("asOf", DAY.toString()).header("Authorization", "Bearer " + tokens.mint("yan", List.of(YAN), 300)))
                    .andReturn();
            if (started.getRequest().isAsyncStarted()) {
                started = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(started)).andReturn();
            }
            assertThat(started.getResponse().getStatus()).as(e.getKey()).isEqualTo(200);
            StringBuilder text = new StringBuilder();
            try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(started.getResponse().getContentAsByteArray()))) {
                while (zip.getNextEntry() != null) {
                    text.append(new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                }
            }
            assertThat(text.toString()).as(e.getKey()).containsAnyOf("DESK-Y", "BOOK-3").doesNotContain("DESK-X", "BOOK-1", "BOOK-2", "TRD:T1", "TRD:T2", ">T1<", ">T2<");
        }
    }

    /** Node rules and a row rule: neither route applies both, so no figure is given. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("names")
    void nodeRulesWithARowRuleAreRefused(String way) throws Exception {
        engineRuns();
        for (String route : new String[] {null, "engine", "in-tree"}) {
            MockHttpServletResponse a = as("desk-y-rows", ways().get(way).get(), DAY, route);
            assertThat(a.getStatus()).as("path=" + route + ": " + a.getContentAsString()).isEqualTo(403);
            assertThat(a.getContentAsString()).doesNotContain(HIDDEN).doesNotContain("\"var\"");
        }
    }

    /** The engine answers the date, the server's own route does not: the limited viewer is told so in words and gets no figure. */
    @Test
    void aDateTheServersOwnRouteRefusesIsRefused() throws Exception {
        engineRuns();
        MockHttpServletResponse everyone = as(RITA, get(VAR + "/scope").param("scope", "BANK"), OWN_REFUSES, null);
        assertThat(everyone.getStatus()).as(everyone.getContentAsString()).isEqualTo(200);
        assertThat(json.readTree(everyone.getContentAsString()).get("path").asText()).isEqualTo("engine");
        for (String route : new String[] {null, "engine"}) {
            MockHttpServletResponse a = as(YAN, get(VAR + "/scope").param("scope", "BANK"), OWN_REFUSES, route);
            assertThat(a.getStatus()).as(a.getContentAsString()).isGreaterThanOrEqualTo(400);
            assertThat(a.getContentAsString()).contains("\"detail\"").doesNotContain("\"var\"");
        }
    }

    /** A viewer without any limit: the engine answers, its figures equal in-tree's, and no date is opened in the server for them. */
    @Test
    void aViewerWithoutALimitIsAnsweredByTheEngineAsBefore() throws Exception {
        engineRuns();
        for (String way : List.of("/scope", "/scope/path", "/scope/contributions")) {
            JsonNode a = json.readTree(as(RITA, get(VAR + way).param("scope", "BANK"), DAY, null).getContentAsString());
            assertThat(a.get("path").asText()).as(way).isEqualTo("engine");
        }
        Principal rita = new Principal("risk-user", List.of(RITA));
        assertThat(enginePath.engine(null, DAY, rita)).isTrue();
        assertThat(enginePath.ownRoute(DAY, rita)).isNull();
        long t = System.nanoTime();
        for (int i = 0; i < 200_000; i++) {
            enginePath.ownRoute(DAY, rita);
        }
        System.out.println("NODE-RULES the question which route answers, a viewer without a limit: " + (System.nanoTime() - t) / 200_000 + " ns");
    }

    /**
     * The VaR classes reach the engine through one door, {@link VarEngineAsk}, which asks whose figures may be the engine's. A class that asks the
     * engine itself goes round the node rules: the shards of a cluster and the limits' thresholds ask none.
     */
    @Test
    void oneClassAsksTheEngine() throws Exception {
        List<String> asks = new java.util.ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of(TestRoots.module(), "src/main/java/com/ash/drishtiplatform/banking"))) {
            for (Path f : files.filter(x -> x.toString().endsWith(".java")).toList()) {
                String source = Files.readString(f);
                if (java.util.regex.Pattern.compile("\\bENGINE, (outputs|List\\.of)|\\.ask\\([^;]*\"market-risk\"").matcher(source).find()
                        && !f.toString().contains("/exposure/")) {
                    asks.add(f.getFileName().toString());
                }
            }
        }
        assertThat(asks).containsExactly("VarEngineAsk.java");
    }

    /** What the host's own engine address gives a limited viewer (printed). */
    @Test
    void probeOfTheHostsEngineAddress() throws Exception {
        engineRuns();
        for (String role : List.of(RITA, YAN)) {
            MockHttpServletResponse a = mvc.perform(body("/api/v1/engines/market-risk/output", "{\"outputs\": [\"node-var\"], \"params\": {}, \"snapshot\": {\"date\": \""
                    + DAY + "\"}}").header("Authorization", "Bearer " + tokens.mint(role + "-user", List.of(role), 300))).andReturn().getResponse();
            System.out.println("HOST-ENGINE " + role + ": " + a.getStatus() + " " + a.getContentAsString().substring(0, Math.min(1500, a.getContentAsString().length())));
            MockHttpServletResponse v = mvc.perform(get("/api/v1/entities/pnl-vector/T1/raw").param("asOf", DAY.toString())
                    .header("Authorization", "Bearer " + tokens.mint(role + "-user", List.of(role), 300))).andReturn().getResponse();
            System.out.println("HOST-VECTOR " + role + ": " + v.getStatus() + " " + v.getContentAsString().substring(0, Math.min(300, v.getContentAsString().length())));
        }
    }
}
