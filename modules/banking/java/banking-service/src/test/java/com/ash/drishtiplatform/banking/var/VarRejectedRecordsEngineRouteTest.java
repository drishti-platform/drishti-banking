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

import com.ash.drishtiplatform.banking.official.RiskEngineJars;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.framework.server.security.TokenVerifier;
import com.ash.drishtiplatform.lake.tck.TestRoots;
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
 * Records of the morning run the server cannot use, on a site whose route is the engine: what the server computes itself (a request that names {@code
 * path=in-tree}) gives no figure of such a date on any way out, and says how many records and which field, to a viewer who sees every trade only; the
 * newest date, asked by its name or by none, lacks the field on half of its records, the date before it on all. A viewer limited by node rules stays on
 * the engine route (VaR guide, section 9: node limits are applied by the engine), answered as a viewer without rules on the same route.
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-intraday-api", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.pnl-vector=risk-lake", "drishti.sources.routes.position=var-positions",
        "drishti.sources.routes.scenario-set=risk-lake", "drishti.sources.routes.var-limit=risk-lake", "drishti.sources.routes.desk=risk-lake",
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
        "drishti.engines.mr-cube.enabled=true", "drishti.pivot.max-holistic-cells=20",
        "drishti.module.banking.var.threads=2", "drishti.var.currencies[0]=USD", "drishti.var.tier.close-grace-seconds=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class VarRejectedRecordsEngineRouteTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-intraday-api");
    }

    /** The newest date: half of its records lack VALUE_TYPE. */
    private static final LocalDate HALF = VarLakeFixture.DAY;
    private static final LocalDate ALL = HALF.minusDays(1);
    private static final LocalDate WHOLE = HALF.minusDays(2);
    private static final String VAR = "/api/v1/risk/var";
    private static final Map<LocalDate, Integer> LACKING = new LinkedHashMap<>();

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-rejected-" + System.nanoTime())).toAbsolutePath();
        LocalDate[] days = {HALF, ALL, WHOLE};
        VarIntradayLake.morning(lake, days);
        List<String> whole = VarLakeFixture.wholeTrades().stream().map(VarLakeFixture.Trade::id).toList();
        for (LocalDate d : days) {
            List<Map<String, Object>> vectors = VarIntradayLake.morningVectors(d).stream().filter(v -> whole.contains(v.get("TRADE_ID"))).toList();
            List<Map<String, Object>> pvs = VarIntradayLake.morningPvs(d).subList(0, 1);
            int lacking = 0;
            for (int i = 0; i < vectors.size(); i++) {
                if (d.equals(ALL) || d.equals(HALF) && i % 2 == 0) {
                    vectors.get(i).put("VALUE_TYPE", null);
                    lacking++;
                }
            }
            if (d.equals(ALL)) {
                pvs.get(0).put("VALUE_TYPE", null);
                lacking++;
            }
            LACKING.put(d, lacking);
            VarIntradayLake.writeVectors(lake, vectors, "overwrite-dates");
            VarIntradayLake.writePvs(lake, pvs, "overwrite-dates");
        }
        VarLakeFixture.table(lake, Files.createDirectories(lake.resolve("_work")), "scenario-set", "SCENARIO_SET_ID", java.util.Arrays.stream(days).map(d -> Map.<String, Object>of(
                "SCENARIO_SET_ID", "HS-20", "BUSINESS_DATE", d.toString(), "SCENARIO_DATES", VarStressApiTest.days(LocalDate.of(2026, 1, 5), VarLakeFixture.N))).toList(), List.of(), null);
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        r.add("drishti.var.tier.dir", () -> lake.resolve("hot").toString());
        Path engines = RiskEngineJars.folder("market");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired VarHomeMeasures homes;
    final ObjectMapper json = new ObjectMapper();

    private MockHttpServletResponse as(String role, MockHttpServletRequestBuilder request, LocalDate day, String route) throws Exception {
        MockHttpServletRequestBuilder r = request.header("Authorization", "Bearer " + tokens.mint(role + "-user", List.of(role), 300));
        r = day == null ? r : r.param("asOf", day.toString());
        return mvc.perform(route == null ? r : r.param("path", route)).andReturn().getResponse();
    }

    private void engineRuns() throws Exception {
        long end = System.nanoTime() + 90_000_000_000L;
        MockHttpServletResponse a = as("risk", get(VAR + "/scope").param("scope", "BANK"), WHOLE, null);
        while (a.getStatus() != 200) {
            assertThat(System.nanoTime()).as("the engine runs: " + a.getContentAsString()).isLessThan(end);
            Thread.sleep(250);
            a = as("risk", get(VAR + "/scope").param("scope", "BANK"), WHOLE, null);
        }
        assertThat(json.readTree(a.getContentAsString()).get("path").asText()).isEqualTo("engine");
    }

    private static Map<String, Supplier<MockHttpServletRequestBuilder>> ways(LocalDate day) {
        Map<String, Supplier<MockHttpServletRequestBuilder>> out = new LinkedHashMap<>();
        out.put("page", () -> get(VAR + "/scope").param("scope", "BANK"));
        out.put("page of the desk", () -> get(VAR + "/scope").param("scope", "DESK:DESK-Y"));
        out.put("contributions", () -> get(VAR + "/scope/contributions").param("scope", "BANK"));
        out.put("tree", () -> get(VAR + "/tree"));
        out.put("CSV", () -> get(VAR + "/matrix.csv").param("id", "BANK"));
        out.put("playground", () -> get(VAR + "/playground").param("scope", "BANK"));
        out.put("basket sheet", () -> get(VAR + "/basket/sheet").param("scope", "DESK:DESK-Y"));
        out.put("capture", () -> post(VAR + "/captures").contentType("application/json").content("{\"scope\": \"BANK\"}"));
        return out;
    }

    /**
     * Answered without the records, and said: the count and the first, with its reason, to a viewer who sees every trade; neither to any other. A date
     * none of whose records can be used has no figure.
     */
    private void refused(SoftAssertions all, String as, MockHttpServletResponse a, int lacking, boolean names) throws Exception {
        String text = a.getContentAsString() + a.getHeaders("X-Drishti-Warning");
        if (as.contains("basket sheet")) {                              // the scope's members, no figure: answered, also of a date without one
            all.assertThat(a.getStatus()).as(as + ": " + text).isEqualTo(200);
            return;
        }
        if (as.contains(ALL.toString())) {
            all.assertThat(a.getStatus()).as(as + ": " + text).isEqualTo(422);
            all.assertThat(text).as(as).contains("DRS-5203").contains("none of the records of its morning run can be used").contains(lacking + " row(s)").doesNotContain("\"var\"");
            all.assertThat(a.getHeader("Content-Disposition")).as(as).isNull();
            return;
        }
        all.assertThat(a.getStatus()).as(as + ": " + text).isLessThan(300);
        if (!names) {
            String said = a.getHeaders("X-Drishti-Warning") + (a.getContentAsString().startsWith("{")
                    ? String.valueOf(json.readTree(a.getContentAsString()).path("warnings")) : "");
            all.assertThat(said).as(as + ": no trade is named").doesNotContainPattern("\\b[TP]\\d\\b");
        }
        if (names) {
            all.assertThat(text).as(as).contains(lacking + " of ").contains("are left out of the figures").contains("VALUE_TYPE");
        } else {
            all.assertThat(text).as(as).contains(com.ash.drishtiplatform.banking.EngineNotes.LEFT_OUT).doesNotContain(lacking + " of ");
        }
    }

    /**
     * A viewer limited to DESK-Y by node rules is answered by the engine when the request names no route or the engine, as a viewer without limits
     * (contract: node limits are applied by the engine, on the same dates and the same {@code path}), and is never told which record was left out
     * (the date's own counts are everybody's); by the server's own route when it names {@code path=in-tree}, as a viewer without limits is.
     */
    private void asTheWholeViewer(SoftAssertions all, String as, MockHttpServletResponse desk, MockHttpServletResponse whole, int lacking) throws Exception {
        String text = desk.getContentAsString() + desk.getHeaders("X-Drishti-Warning");
        all.assertThat(desk.getStatus()).as(as + ": " + text).isEqualTo(whole.getStatus());
        if (desk.getContentAsString().startsWith("{") && whole.getContentAsString().startsWith("{")) {
            all.assertThat(json.readTree(desk.getContentAsString()).path("path").asText()).as(as).isEqualTo(json.readTree(whole.getContentAsString()).path("path").asText());
        }
        String said = desk.getHeaders("X-Drishti-Warning") + (desk.getContentAsString().startsWith("{")
                ? String.valueOf(json.readTree(desk.getContentAsString()).path("warnings")) : "");
        all.assertThat(said).as(as + ": no trade is named").doesNotContainPattern("\\b[TP]\\d\\b");
        // the date's statements (how many rows, why) are everybody's; which record, never: the first left-out record is named to the whole viewer only
        all.assertThat(text).as(as + ": no record named").doesNotContainPattern("the first: DRS-\\d+ [TP]\\d").doesNotContain(lacking + " of " + (lacking * 2) + " records");
    }

    @Test
    void theServersOwnRouteLeavesOutTheRecordsItCannotUseAndSaysSo() throws Exception {
        engineRuns();
        SoftAssertions all = new SoftAssertions();
        for (LocalDate day : new LocalDate[] {HALF, ALL, null}) {
            int lacking = LACKING.get(day == null ? HALF : day);
            for (var way : ways(day).entrySet()) {
                for (String route : new String[] {null, "engine"}) {
                    MockHttpServletResponse a = as("desk-y", way.getValue().get(), day, route);
                    asTheWholeViewer(all, "desk-y, " + way.getKey() + ", " + day + ", path=" + route, a, as("risk", way.getValue().get(), day, route), lacking);
                }
                refused(all, "desk-y, " + way.getKey() + ", " + day + ", path=in-tree", as("desk-y", way.getValue().get(), day, "in-tree"), lacking, false);
                refused(all, "risk, " + way.getKey() + ", " + day, as("risk", way.getValue().get(), day, "in-tree"), lacking, true);
            }
            if (day != null) {
                String view = "{\"view\": {\"source\": \"var\", \"date\": \"" + day + "\", \"rows\": [\"MGMT.DESK\"], \"columns\": [], \"values\": ["
                        + "{\"measure\": \"var()\", \"as\": \"VaR\"}], \"options\": {\"scope\": \"BANK\"}}}";
                MockHttpServletResponse cube = as("desk-y", post("/api/v1/pivot/query").contentType("application/json").content(view), day, null);
                // the MR cube gives the same figures; it carries no warnings of its own
                all.assertThat(cube.getStatus()).as("desk-y, pivot, " + day + ": " + cube.getContentAsString()).isEqualTo(day.equals(ALL) ? 422 : 200);
            }
        }
        all.assertThat(as("desk-y", get(VAR + "/scope").param("scope", "BANK"), WHOLE, null).getStatus()).as("a whole date").isEqualTo(200);
        all.assertAll();
    }
}
