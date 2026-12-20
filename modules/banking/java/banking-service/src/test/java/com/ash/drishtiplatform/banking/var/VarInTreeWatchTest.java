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
 * The server's own route when the lake's data of an open date changes: while the new version loads, the answer says so; when it cannot be loaded, the answer
 * says so and nothing is made to keep of the version before (a capture, a workbook, a file, a Home's figure).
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
        "drishti.var.official.on-start=false", "drishti.module.banking.var.route=in-tree",
        "drishti.var.version-check=10s",                                 // a new try says "loading" again: longer than the asks after the failure
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true", "drishti.homes.roles.risk=watched",
        "drishti.security.roles.cut.kinds[0]=*", "drishti.security.roles.cut.raw=true", "drishti.security.roles.cut.rows.pnl-vector=TRADE_ID <> 'T1'",
        "drishti.security.roles.by-node.kinds[0]=*", "drishti.security.roles.by-node.raw=true", "drishti.security.roles.by-node.rows.trade=DESK = 'DESK-Y'",
        "drishti.module.banking.var.threads=2", "drishti.var.currencies[0]=USD",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class VarInTreeWatchTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-intraday-api");
    }

    private static final String VAR = "/api/v1/risk/var";
    private static final String HEADER = "X-Drishti-Warning";
    static Path lake;
    /** The Homes' today, whose new version cannot be loaded; the day before it, whose new version can. */
    private static final LocalDate DAY = LocalDate.of(2026, 10, 2);
    private static final LocalDate BEFORE = DAY.minusDays(1);
    /** Dates whose records lack their VALUE_TYPE: every one of them, and one. */
    private static final LocalDate NONE_LEFT = DAY.minusDays(7);
    private static final LocalDate ONE_OUT = DAY.minusDays(8);

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-in-tree-watch-" + System.nanoTime())).toAbsolutePath();
        VarIntradayLake.whole = true;                                   // no record that is left out, which would be said too
        try {
            VarIntradayLake.morning(lake, BEFORE, DAY, NONE_LEFT, ONE_OUT);
            for (LocalDate d : List.of(NONE_LEFT, ONE_OUT)) {
                List<Map<String, Object>> vectors = VarIntradayLake.morningVectors(d);
                List<Map<String, Object>> pvs = VarIntradayLake.morningPvs(d).subList(0, 1);
                (d.equals(ONE_OUT) ? vectors.subList(0, 1) : java.util.stream.Stream.concat(vectors.stream(), pvs.stream()).toList()).forEach(v -> v.put("VALUE_TYPE", null));
                VarIntradayLake.writeVectors(lake, vectors, "overwrite-dates");
                VarIntradayLake.writePvs(lake, pvs, "overwrite-dates");
            }
        } finally {
            VarIntradayLake.whole = false;
        }
        VarLakeFixture.table(lake, Files.createDirectories(lake.resolve("_work")), "scenario-set", "SCENARIO_SET_ID", java.util.stream.Stream.of(BEFORE, DAY, NONE_LEFT, ONE_OUT)
                .map(d -> Map.<String, Object>of("SCENARIO_SET_ID", "HS-20", "BUSINESS_DATE", d.toString(), "SCENARIO_DATES",
                        VarStressApiTest.days(LocalDate.of(2026, 1, 5), VarLakeFixture.N))).toList(), List.of(), null);      // scenario days before every date
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        Path homes = Files.createDirectories(lake.resolve("homes"));
        Path shipped = Path.of(TestRoots.module()).toAbsolutePath().resolve("../../homes").normalize();
        Files.writeString(homes.resolve("watched.measures.yaml"), Files.readString(shipped.resolve("quant.measures.yaml")).replace("home: quant", "home: watched"));
        Files.writeString(homes.resolve("watched.home.yaml"), "home: watched\ntitle: Watched\ndescription: a test\nmodules: []\ntemplate: home@1\narrange: allow\n"
                + "measures: watched.measures.yaml\nlayout: one\nlayouts:\n  one:\n    columns: [12]\n    areas: [ \"a\" ]\n    panels:\n      a: [ desk-limits ]\n");
        r.add("drishti.homes.dir", homes::toString);
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired VarHomeMeasures homes;
    @Autowired com.ash.drishtiplatform.framework.server.home.HomeCatalogue catalogue;
    final ObjectMapper json = new ObjectMapper();

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return as("risk", request);
    }

    private MockHttpServletResponse as(String role, MockHttpServletRequestBuilder request) throws Exception {
        var started = mvc.perform(request.header("Authorization", "Bearer " + tokens.mint("rita", List.of(role), 300))).andReturn();
        if (started.getRequest().isAsyncStarted()) {
            started = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(started)).andReturn();
        }
        return started.getResponse();
    }

    private MockHttpServletResponse scope(LocalDate day) throws Exception {
        return send(get(VAR + "/scope").param("scope", "BANK").param("asOf", day.toString()));
    }

    private MockHttpServletResponse capture(LocalDate day) throws Exception {
        return send(post(VAR + "/captures").contentType("application/json").content("{\"scope\": \"BANK\", \"asOf\": \"" + day + "\"}").param("asOf", day.toString()));
    }

    private MockHttpServletRequestBuilder workbook() {
        return get(VAR + "/explain.xlsx").param("scope", "BANK").param("from", BEFORE.toString()).param("to", DAY.toString());
    }

    private static Map<String, Object> trade(LocalDate day, String desk) {
        return VarIntradayLake.vector(day, "T77", "BOOK-1", desk, "LE-A", "USD", 1, VarLakeFixture.scale(VarLakeFixture.U, 1), "VALIDATED", "FULL",
                "B-" + day + "-01", day + "T06:00:00Z");
    }

    private JsonNode kpis() throws Exception {
        MockHttpServletResponse a = send(get("/api/v1/homes/watched/tables/home_kpis"));
        assertThat(a.getStatus()).as(a.getContentAsString() + catalogue.faults()).isEqualTo(200);
        return json.readTree(a.getContentAsString()).get("rows");
    }

    /** Records that cannot be used: one is left out, and the answer and the stored capture say so; a date of nothing else has no figure, never one of 0. */
    @Test
    void recordsThatCannotBeUsedAreSaidAndNoneLeftIsRefused() throws Exception {
        MockHttpServletResponse one = scope(ONE_OUT);
        assertThat(one.getStatus()).as(one.getContentAsString()).isEqualTo(200);
        assertThat(one.getContentAsString()).contains("1 of ").contains("records of the morning run of " + ONE_OUT + " are left out");
        assertThat(one.getHeader(HEADER)).matches("1 of [0-9]+ records of the morning run of " + ONE_OUT + " are left out.*no VALUE_TYPE.*");
        assertThat(as("by-node", get(VAR + "/scope").param("scope", "BANK").param("asOf", ONE_OUT.toString())).getHeader(HEADER)).as("who does not see every trade")
                .isEqualTo(VarEngineAsk.LEFT_OUT);
        MockHttpServletResponse file = send(get(VAR + "/matrix.csv").param("id", "T5").param("asOf", ONE_OUT.toString()));
        assertThat(file.getStatus()).as(file.getContentAsString()).isEqualTo(200);
        assertThat(file.getHeader(HEADER)).as("a file").contains("are left out");
        MockHttpServletResponse made = capture(ONE_OUT);
        assertThat(made.getStatus()).as(made.getContentAsString()).isEqualTo(201);
        JsonNode stored = json.readTree(send(get(VAR + "/captures/" + json.readTree(made.getContentAsString()).get("id").asText())).getContentAsString());
        assertThat(stored.path("warnings").toString()).as("the stored capture").contains("are left out of the figures");
        for (MockHttpServletResponse a : List.of(scope(NONE_LEFT), capture(NONE_LEFT), send(get(VAR + "/scope").param("scope", "DESK:DESK-Y").param("asOf", NONE_LEFT.toString())))) {
            assertThat(a.getStatus()).as(a.getContentAsString()).isEqualTo(422);
            assertThat(a.getContentAsString()).contains("none of the records of its morning run can be used").contains("VALUE_TYPE").doesNotContain("\"var\"");
        }
    }

    /** The server's own route applies no row rule of the vectors: a person with one is refused on every way, and one with a rule on the trades reads figures by node. */
    @Test
    void aRowRuleOnTheVectorsGivesNoFigure() throws Exception {
        String at = BEFORE.toString();
        for (var e : Map.<String, java.util.function.Supplier<MockHttpServletRequestBuilder>>of(
                "scope", () -> get(VAR + "/scope").param("scope", "BANK").param("asOf", at),
                "headline", () -> get(VAR + "/scopes/BANK").param("asOf", at),
                "contributions", () -> get(VAR + "/scope/contributions").param("scope", "BANK").param("by", "child").param("asOf", at),
                "matrix", () -> get(VAR + "/matrix.csv").param("id", "T1").param("asOf", at),
                "playground", () -> get(VAR + "/playground.xlsx").param("scope", "BANK").param("count", "all").param("asOf", at),
                "explain", this::workbook,
                "capture", () -> post(VAR + "/captures").contentType("application/json").content("{\"scope\": \"BANK\", \"asOf\": \"" + at + "\"}")).entrySet()) {
            MockHttpServletResponse a = as("cut", e.getValue().get());
            assertThat(a.getStatus()).as(e.getKey() + ": " + a.getContentAsString()).isEqualTo(403);
            assertThat(a.getContentAsString()).as(e.getKey()).doesNotContain("\"var\"");
        }
        MockHttpServletResponse byNode = as("by-node", get(VAR + "/scope").param("scope", "BANK").param("asOf", at));
        assertThat(byNode.getStatus()).as(byNode.getContentAsString()).isEqualTo(200);
    }

    /** A version that can be loaded: the answer made while it loads says so, and a capture is taken. */
    @Test
    void aVersionBeingLoadedIsSaidAndNothingIsRefused() throws Exception {
        assertThat(scope(BEFORE).getHeader(HEADER)).as("the newest").isNull();
        VarIntradayLake.writeVectors(lake, List.of(trade(BEFORE, "DESK-X")), "append");
        long end = System.nanoTime() + 60_000_000_000L;
        MockHttpServletResponse a = capture(BEFORE);
        while (a.getHeader(HEADER) == null) {                           // the first ask that sees the new version starts its load
            assertThat(a.getStatus()).as(a.getContentAsString()).isEqualTo(201);
            assertThat(System.nanoTime()).as("the change is seen").isLessThan(end);
            Thread.sleep(200);
            a = capture(BEFORE);
        }
        assertThat(a.getStatus()).as(a.getContentAsString()).isEqualTo(201);
        assertThat(a.getHeader(HEADER)).contains("the lake's data of " + BEFORE + " changed").contains("a new version is loading");
        assertThat(a.getContentAsString()).contains("a new version is loading");
        while (scope(BEFORE).getHeader(HEADER) != null) {
            assertThat(System.nanoTime()).as("the new version is loaded").isLessThan(end);
            Thread.sleep(200);
        }
    }

    /** A version that cannot be loaded (a book under two desks): the figures of the version before say so, and nothing is made to keep of them. */
    @Test
    void ofAVersionThatCouldNotBeLoadedNothingIsKept() throws Exception {
        Principal rita = new Principal("rita", List.of("risk"));
        JsonNode first = json.readTree(scope(DAY).getContentAsString());
        assertThat(send(workbook()).getStatus()).isEqualTo(200);
        MockHttpServletResponse kept = capture(DAY);
        assertThat(kept.getStatus()).as(kept.getContentAsString()).isEqualTo(201);
        assertThat(homes.kpi(rita, "VAR", Map.of(), DAY)).isPresent();
        assertThat(kpis().toString()).contains("Firm VaR");
        VarIntradayLake.writeVectors(lake, List.of(trade(DAY, "DESK-Y")), "append");
        long end = System.nanoTime() + 60_000_000_000L;
        MockHttpServletResponse a = scope(DAY);
        while (a.getHeader(HEADER) == null || !a.getHeader(HEADER).contains("could not be loaded")) {
            assertThat(System.nanoTime()).as("the failed load is said: " + a.getHeader(HEADER)).isLessThan(end);
            Thread.sleep(200);
            a = scope(DAY);
        }
        JsonNode said = json.readTree(a.getContentAsString());
        assertThat(said.get("var")).as("the figure of the version before").isEqualTo(first.get("var"));
        assertThat(said.get("warnings").toString()).contains("could not be loaded");
        assertThat(a.getHeader(HEADER)).as("the cause can name a row: not in the header").doesNotContain("BOOK-1");
        assertThat(capture(DAY).getStatus()).as("a capture").isEqualTo(422);
        for (var e : Map.<String, MockHttpServletRequestBuilder>of("workbook", workbook(),
                "playground", get(VAR + "/playground.xlsx").param("scope", "BANK").param("count", "all").param("asOf", DAY.toString()),
                "csv", get(VAR + "/matrix.csv").param("id", "T1").param("asOf", DAY.toString())).entrySet()) {
            MockHttpServletResponse f = send(e.getValue());
            assertThat(f.getStatus()).as(e.getKey() + ": " + f.getContentAsString()).isEqualTo(422);
            assertThat(f.getHeader("Content-Disposition")).as(e.getKey() + ": the refusal is not saved as the file").isNull();
        }
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();       // the test thread's one request keeps its answers: a Home is asked anew
        for (String m : List.of("VAR", "ES", "PNL_DAY")) {
            assertThat(homes.kpi(rita, m, Map.of(), DAY)).as(m).isEmpty();
        }
        assertThat(kpis().toString()).as("the Home answers without the tile").doesNotContain("Firm VaR");
        assertThat(send(get("/api/v1/homes/view").param("home", "watched")).getStatus()).as("the page is drawn").isEqualTo(200);
    }
}
