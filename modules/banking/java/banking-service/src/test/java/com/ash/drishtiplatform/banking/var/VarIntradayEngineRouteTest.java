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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
 * A date's intraday updates (VAR_GUIDE.md section 8.4) on the shipped route, with Drishti Risk's own market-risk engine in the server: the
 * engine holds morning runs only, so a date that has updates is answered in-tree on every route, with the badge, and every other date by the
 * engine. Each test has its own date. The reference is the same request with {@code path=in-tree}.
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
        "drishti.security.roles.runonly.kinds[0]=*", "drishti.security.roles.runonly.raw=true", "drishti.security.roles.runonly.rows.pnl-vector=RUN_KIND = 'FULL'",
        "drishti.security.roles.without-t5.kinds[0]=*", "drishti.security.roles.without-t5.raw=true", "drishti.security.roles.without-t5.rows.pnl-vector=TRADE_ID <> 'T5'",
        "drishti.security.roles.own-limits.kinds[0]=*", "drishti.security.roles.own-limits.raw=true", "drishti.security.roles.own-limits.rows.var-limit=HIERARCHY = 'MGMT'",
        "drishti.security.roles.desk-y.kinds[0]=*", "drishti.security.roles.desk-y.raw=true", "drishti.var.access.desk-y[MGMT~DESK-Y]=positions",
        "drishti.module.banking.var.threads=2", "drishti.var.currencies[0]=USD", "drishti.var.tier.close-grace-seconds=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class VarIntradayEngineRouteTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-intraday-api");
    }

    /** The morning run alone, all day. */
    static final LocalDate QUIET = VarLakeFixture.DAY;
    /** The updates are in the lake before anyone asks. */
    static final LocalDate LOADED = QUIET.minusDays(1);
    /** The updates arrive after the engine has answered the date. */
    static final LocalDate ARRIVING = QUIET.minusDays(2);
    /** The official record of a date with updates. */
    static final LocalDate RECORD = QUIET.minusDays(5);
    static final LocalDate HOMES = QUIET.minusDays(6);
    /** A date with updates, and T7, whose vector of the morning run is one value short. */
    static final LocalDate SHORT = QUIET.minusDays(7);
    /** The updates come as scenario PVs alone. */
    static final LocalDate PVS = QUIET.minusDays(8);
    /** A full run replaces the updates after the date was answered. */
    static final LocalDate AGAIN = QUIET.minusDays(9);
    /** The updates arrive and this server gets no signal of them, as a node of a cluster that missed it. */
    static final LocalDate UNSAID = QUIET.minusDays(12);
    /** Updates in the lake before anyone asks, and the first to ask may not see them. */
    static final LocalDate HIDDEN = QUIET.minusDays(13);
    /** A viewer with a row rule asks before the updates arrive, and after. */
    static final LocalDate LATER = QUIET.minusDays(14);
    /** Updates, and one of another scenario set beside them. */
    static final LocalDate REJECTED_UPDATE = QUIET.minusDays(15);
    /** Answered by the engine, then replaced by a full run with a row nobody can use. */
    static final LocalDate SPOILT = QUIET.minusDays(16);
    /** Answered by the engine, then the rows of a second run beside the first. */
    static final LocalDate DOUBLED = QUIET.minusDays(19);
    /** A date with updates of the desks and one of another scenario set on T3, a trade of DESK-X: that one is rejected. */
    static final LocalDate NAMED = QUIET.minusDays(21);
    /** A date whose morning run holds T1, of DESK-X, twice. */
    static final LocalDate TWICE = QUIET.minusDays(22);
    /** A date whose rows cannot be read when it is first asked. */
    static final LocalDate UNREAD = QUIET.minusDays(26);
    /** Records without VALUE_TYPE, GRAIN and SOURCE_SYSTEM: the engine counts them, the server's own route cannot; its update arrives in the test. */
    static final LocalDate UNMARKED = QUIET.minusDays(28);
    private static final List<String> NO_FIELDS = List.of("T3", "T5");
    private static final String VAR = "/api/v1/risk/var";
    private static final String OWN_ROUTE = "answered by the server's own route: ";
    static Path lake;

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-intraday-engine-" + System.nanoTime())).toAbsolutePath();
        LocalDate[] days = {QUIET, LOADED, ARRIVING, RECORD, HOMES, SHORT, PVS, AGAIN, UNSAID, HIDDEN, LATER, REJECTED_UPDATE, SPOILT, DOUBLED, NAMED, TWICE, UNREAD, UNMARKED};
        VarIntradayLake.morning(lake, days);
        List<String> whole = VarLakeFixture.wholeTrades().stream().map(VarLakeFixture.Trade::id).toList();
        for (LocalDate d : days) {                                      // the engine refuses a vector that is short or holds a null, and CAD has no rates
            VarIntradayLake.writeVectors(lake, VarIntradayLake.morningVectors(d).stream().filter(v -> whole.contains(v.get("TRADE_ID"))
                    || d.equals(SHORT) && "T7".equals(v.get("TRADE_ID"))).peek(v -> {
                        if (d.equals(UNMARKED) && NO_FIELDS.contains(v.get("TRADE_ID"))) {
                            List.of("VALUE_TYPE", "GRAIN", "SOURCE_SYSTEM").forEach(f -> v.put(f, null));
                        }
                    }).toList(), "overwrite-dates");
            VarIntradayLake.writePvs(lake, VarIntradayLake.morningPvs(d).subList(0, 1), "overwrite-dates");
        }
        Path work = Files.createDirectories(lake.resolve("_work"));
        VarLakeFixture.table(lake, work, "scenario-set", "SCENARIO_SET_ID", java.util.Arrays.stream(days).map(d -> Map.<String, Object>of("SCENARIO_SET_ID", "HS-20",
                "BUSINESS_DATE", d.toString(), "SCENARIO_DATES", VarStressApiTest.days(LocalDate.of(2026, 1, 5), VarLakeFixture.N))).toList(), List.of(), null);      // scenario days before every date
        for (LocalDate d : List.of(LOADED, RECORD, HOMES, SHORT, AGAIN, HIDDEN, REJECTED_UPDATE, NAMED)) {
            VarIntradayLake.writeVectors(lake, updates(d), "append");
        }
        Map<String, Object> other = VarIntradayLake.vector(REJECTED_UPDATE, "T5", "BOOK-3", "DESK-Y", "LE-B", "USD", 50, VarLakeFixture.scale(VarLakeFixture.V, 50), "AMENDED",
                "INTRADAY", "B-I2", REJECTED_UPDATE + "T11:00:00Z");
        other.put("SCENARIO_SET_ID", "HS-99");
        VarIntradayLake.writeVectors(lake, List.of(other), "append");
        Map<String, Object> theirs = VarIntradayLake.vector(NAMED, "T3", "BOOK-1", "DESK-X", "LE-A", "EUR", 12, VarLakeFixture.scale(VarLakeFixture.V, 12), "AMENDED",
                "INTRADAY", "B-I2", NAMED + "T11:00:00Z");
        theirs.put("SCENARIO_SET_ID", "HS-99");
        VarIntradayLake.writeVectors(lake, List.of(theirs), "append");
        Map<String, Object> again = VarIntradayLake.morningVectors(TWICE).get(0);
        again.put("VECTOR_ID", "PV-T1-AGAIN");
        VarIntradayLake.writeVectors(lake, List.of(again), "append");
        VarIntradayLake.writePvs(lake, List.of(
                VarIntradayLake.pv(PVS, "P1", "EUR", 1000, VarPvFixture.plus(1000, VarLakeFixture.U, 40), "INTRADAY", "B-I1", PVS + "T10:00:00Z", "HS-20")), "append");
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        r.add("drishti.var.tier.dir", () -> lake.resolve("hot").toString());
        Path engines = RiskEngineJars.folder("market");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    /** T1 amended, T2 cancelled, N1 new. */
    private static List<Map<String, Object>> updates(LocalDate d) {
        String at = d + "T10:00:00Z";
        Map<String, Object> t1 = VarIntradayLake.vector(d, "T1", "BOOK-1", "DESK-X", "LE-A", "USD", 150, VarLakeFixture.scale(VarLakeFixture.U, 150), "AMENDED", "INTRADAY", "B-I1", at);
        Map<String, Object> t2 = VarIntradayLake.vector(d, "T2", "BOOK-1", "DESK-X", "LE-A", "USD", -40, null, "CANCELLED", "INTRADAY", "B-I1", at);
        for (Map<String, Object> t : List.of(t1, t2)) {                 // the same security: the same position as in the morning
            t.put("PRODUCT_GROUP", "Fixed income");
            t.put("PRODUCT_TYPE", "GOVT_BOND");
            t.put("SECURITY_ID", "SEC-A");
        }
        return List.of(t1, t2,
                VarIntradayLake.vector(d, "N1", "BOOK-3", "DESK-Y", "LE-B", "USD", -30, VarLakeFixture.scale(VarLakeFixture.V, -30), "NEW", "INTRADAY", "B-I1", at));
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired VarService svc;
    @Autowired VarOfficial official;
    @Autowired VarHomeMeasures homes;
    @Autowired VarViews views;
    @Autowired VarFacts facts;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean VarEnginePath enginePath;
    final ObjectMapper json = new ObjectMapper();
    static final Principal RITA = new Principal("rita", List.of("risk"));

    private JsonNode send(java.util.function.Supplier<MockHttpServletRequestBuilder> request, LocalDate day, String route) throws Exception {
        long end = System.nanoTime() + 90_000_000_000L;
        while (true) {                                                  // the engine starts in the background
            MockHttpServletRequestBuilder req = request.get().param("asOf", day.toString()).header("Authorization", "Bearer " + tokens.mint("rita", List.of("risk"), 300));
            if (route != null) {
                req = req.param("path", route);
            }
            MockHttpServletResponse a = mvc.perform(req).andReturn().getResponse();
            if (a.getStatus() < 300) {
                return json.readTree(a.getContentAsString());
            }
            assertThat(a.getContentAsString()).as("an answer, or the engine still starting, or the date still prepared: ask again").containsAnyOf("not running here", "\"busy\":true");
            assertThat(System.nanoTime()).as("the engine runs").isLessThan(end);
            Thread.sleep(250);
        }
    }

    private JsonNode headline(LocalDate day, String route) throws Exception {
        return send(() -> get(VAR + "/scope").param("scope", "BANK"), day, route);
    }

    /** Every route of the page: its name and its request. */
    private static Map<String, java.util.function.Supplier<MockHttpServletRequestBuilder>> routes() {
        Map<String, java.util.function.Supplier<MockHttpServletRequestBuilder>> out = new java.util.LinkedHashMap<>();
        out.put("headline", () -> get(VAR + "/scope").param("scope", "BANK"));
        out.put("headline of a desk", () -> get(VAR + "/scope").param("scope", "DESK:DESK-Y"));
        out.put("headline of the new trade", () -> get(VAR + "/scope").param("scope", "TRD:N1"));
        out.put("headline on another window", () -> get(VAR + "/scope").param("scope", "BANK").param("window", "20"));
        out.put("10-day headline", () -> get(VAR + "/scope").param("scope", "BANK").param("horizon", "10d"));
        out.put("path", () -> get(VAR + "/scope/path").param("scope", "BANK"));
        out.put("history", () -> get(VAR + "/scope/history").param("scope", "BANK"));
        out.put("contributions", () -> get(VAR + "/scope/contributions").param("scope", "BANK"));
        out.put("contributions by trade", () -> get(VAR + "/scope/contributions").param("scope", "BANK").param("by", "trade"));
        out.put("tree", () -> get(VAR + "/tree"));
        out.put("what-if", () -> post(VAR + "/what-if").contentType("application/json").content("{\"scope\": \"BANK\", \"items\": [{\"copyOf\": \"T1\", \"factor\": -1}]}"));
        return out;
    }

    private void everyRouteIsTheInTreeAnswer(LocalDate day) throws Exception {
        org.assertj.core.api.SoftAssertions all = new org.assertj.core.api.SoftAssertions();
        for (var e : routes().entrySet()) {
            try {
                JsonNode before;
                JsonNode asked;
                JsonNode after = plain(send(e.getValue(), day, "in-tree"));
                int tries = 0;
                do {                                                    // a record another load's signal makes meanwhile changes the backtest: compared between two equal answers
                    before = after;
                    asked = plain(send(e.getValue(), day, null));
                    after = plain(send(e.getValue(), day, "in-tree"));
                } while (!before.equals(after) && ++tries < 5);
                all.assertThat(asked).as(e.getKey() + " on " + day).isEqualTo(after);
            } catch (AssertionError refused) {
                all.fail(e.getKey() + " on " + day + ": " + refused.getMessage());
            }
        }
        all.assertAll();
    }

    /** An answer without what says which route gave it: its {@code path} and the warning that names the reason. */
    private static JsonNode plain(JsonNode answer) {
        com.fasterxml.jackson.databind.node.ObjectNode a = answer.deepCopy();
        a.remove("path");
        if (a.get("provenance") instanceof com.fasterxml.jackson.databind.node.ObjectNode p) {
            p.remove("computedAt");
        }
        a.findParents("computeMs").forEach(n -> ((com.fasterxml.jackson.databind.node.ObjectNode) n).remove("computeMs"));
        if (a.get("warnings") instanceof com.fasterxml.jackson.databind.node.ArrayNode w) {
            for (int i = w.size() - 1; i >= 0; i--) {
                if (w.get(i).asText().startsWith(OWN_ROUTE)) {
                    w.remove(i);
                }
            }
            if (w.isEmpty()) {
                a.remove("warnings");
            }
        }
        return a;
    }

    private static void badge(JsonNode headline) {
        assertThat(headline.at("/intraday/trades").asInt()).as("the badge counts T1, T2 and N1: " + headline.get("intraday")).isEqualTo(3);
        assertThat(headline.at("/intraday/added").asInt()).isEqualTo(1);
        assertThat(headline.at("/intraday/cancelled").asInt()).isEqualTo(1);
    }

    @Test
    void cancelAmendAndNewTradeEqualTheInTreeAnswer() throws Exception {
        headline(QUIET, null);                                          // the engine runs
        everyRouteIsTheInTreeAnswer(LOADED);
        badge(headline(LOADED, null));
    }

    @Test
    void updateAfterTheFirstAskIsServedAtOnce() throws Exception {
        JsonNode morning = headline(ARRIVING, null);
        assertThat(morning.get("path").asText()).as("the engine answers the morning run").isEqualTo("engine");
        String before = svc.loader().version(ARRIVING);
        VarIntradayLake.writeVectors(lake, updates(ARRIVING), "append");
        long until = System.nanoTime() + 20_000_000_000L;
        while (svc.loader().version(ARRIVING).equals(before) && System.nanoTime() < until) {
            Thread.sleep(50);
        }
        official.onLoad("pnl-vector", ARRIVING);
        JsonNode after = headline(ARRIVING, null);
        badge(after);
        assertThat(after.get("var")).as("not the morning figure").isNotEqualTo(morning.get("var"));
        everyRouteIsTheInTreeAnswer(ARRIVING);
    }

    @Test
    void officialRecordOfADateWithUpdatesIsTheMorningRun() throws Exception {
        headline(QUIET, null);                                          // the engine runs
        record(QUIET);
        record(RECORD);
        Map<?, ?> quiet = (Map<?, ?>) svc.official().index(QUIET, VarDate.USD).orElseThrow().get("nodes");
        Map<?, ?> nodes = (Map<?, ?>) svc.official().index(RECORD, VarDate.USD).orElseThrow().get("nodes");
        assertThat(nodes.keySet()).isEqualTo(quiet.keySet());
        for (Object n : nodes.keySet()) {
            for (String f : List.of("var", "es")) {
                assertThat(((Map<?, ?>) nodes.get(n)).get(f)).as(n + " " + f + ": the same morning run").isEqualTo(((Map<?, ?>) quiet.get(n)).get(f));
            }
        }
    }

    private void record(LocalDate day) throws Exception {
        long end = System.nanoTime() + 60_000_000_000L;
        while (true) {
            Map<String, Object> out = official.capture(day);
            if (!"skipped".equals(out.get("status"))) {
                return;
            }
            assertThat(System.nanoTime()).as("the record is made: " + out.get("reason")).isLessThan(end);
            Thread.sleep(250);
        }
    }

    @Test
    void dateWithoutUpdatesIsAnsweredByTheEngine() throws Exception {
        JsonNode a = headline(QUIET, null);
        assertThat(a.get("path").asText()).isEqualTo("engine");
        assertThat(a.get("intraday").isNull()).isTrue();
        JsonNode inTree = headline(QUIET, "in-tree");
        assertThat(a.get("var")).isEqualTo(inTree.get("var"));
        assertThat(a.get("es")).isEqualTo(inTree.get("es"));
    }

    @Test
    void consumersRouteOnADateWithUpdatesEqualsInTree() throws Exception {
        headline(QUIET, null);                                          // the engine runs
        Map<String, Object> inTree = views.headline(RITA, "BANK", HOMES);
        Map<String, String> fields = Map.of("VAR", "var", "ES", "es", "LIM_USE", "limitUse");
        for (var m : fields.entrySet()) {
            assertThat(homes.kpi(RITA, m.getKey(), Map.of(), HOMES)).as(m.getKey()).hasValue(((Number) inTree.get(m.getValue())).doubleValue());
        }
        Object desk = ((List<?>) views.tree(RITA, null, HOMES).get("nodes")).stream().map(n -> (Map<?, ?>) n)
                .filter(n -> String.valueOf(n.get("id")).endsWith("DESK-Y")).findFirst().orElseThrow().get("var");
        assertThat(homes.limits(RITA, "VAR", "desk", HOMES)).as("DESK-Y with the new trade")
                .anySatisfy(r -> assertThat(r.value()).isEqualTo(((Number) desk).doubleValue()));
    }

    @Test
    void scenarioPvFormTheSame() throws Exception {
        headline(QUIET, null);                                          // the engine runs
        everyRouteIsTheInTreeAnswer(PVS);
        JsonNode a = headline(PVS, null);
        assertThat(a.at("/intraday/trades").asInt()).as("P1 amended: " + a.get("intraday")).isEqualTo(1);
        assertThat(a.get("path").asText()).isEqualTo("in-tree");
        assertThat(a.get("warnings").toString()).contains(OWN_ROUTE);
    }

    /** The next full run is one run again: the engine answers it, with its new figure. */
    @Test
    void aFullRunDropsTheMarkAndTheEngineAnswersAgain() throws Exception {
        headline(QUIET, null);                                          // the engine runs
        badge(headline(AGAIN, null));
        List<String> whole = VarLakeFixture.wholeTrades().stream().map(VarLakeFixture.Trade::id).toList();
        VarIntradayLake.writeVectors(lake, VarIntradayLake.morningVectors(AGAIN).stream().filter(v -> whole.contains(v.get("TRADE_ID"))).toList(), "overwrite-dates");
        long until = System.nanoTime() + 60_000_000_000L;
        JsonNode a = headline(AGAIN, null);
        while (!"engine".equals(a.path("path").asText()) && System.nanoTime() < until) {
            Thread.sleep(250);
            a = headline(AGAIN, null);
        }
        assertThat(a.get("path").asText()).as("the engine again").isEqualTo("engine");
        assertThat(a.get("intraday").isNull()).isTrue();
        assertThat(a.get("var")).isEqualTo(headline(QUIET, null).get("var"));
    }

    /**
     * A newer load never leaves the figure of the load before standing: a load with a trade twice is refused; a load with a row that cannot be used is
     * answered without it, and says so.
     */
    @Test
    void theFigureOfTheLoadBeforeIsNotGivenForALoadThatCannotBeUsed() throws Exception {
        List<String> whole = VarLakeFixture.wholeTrades().stream().map(VarLakeFixture.Trade::id).toList();
        Map<LocalDate, JsonNode> before = new java.util.LinkedHashMap<>();
        for (LocalDate d : List.of(SPOILT, DOUBLED)) {
            before.put(d, headline(d, null));
            assertThat(before.get(d).get("path").asText()).isEqualTo("engine");
        }
        VarIntradayLake.writeVectors(lake, VarIntradayLake.morningVectors(SPOILT).stream().filter(v -> whole.contains(v.get("TRADE_ID")) || "T7".equals(v.get("TRADE_ID")))
                .toList(), "overwrite-dates");
        VarIntradayLake.writeVectors(lake, List.of(VarIntradayLake.vector(DOUBLED, "T5", "BOOK-3", "DESK-Y", "LE-B", "USD", 80, VarLakeFixture.scale(VarLakeFixture.V, 80),
                "AMENDED", "FULL", "B-SECOND", DOUBLED + "T09:00:00Z")), "append");
        org.assertj.core.api.SoftAssertions all = new org.assertj.core.api.SoftAssertions();
        for (LocalDate d : before.keySet()) {
            long from = System.nanoTime();
            String text;
            do {
                Thread.sleep(250);
                text = as("risk", get(VAR + "/scope").param("scope", "BANK"), d, null).getContentAsString();
            } while ((d.equals(SPOILT) ? !text.contains("are left out of the figures") : text.contains("\"path\":\"engine\"")) && System.nanoTime() - from < 30_000_000_000L);
            if (d.equals(SPOILT)) {
                all.assertThat(text).as(d + ": the new load without its row, said").contains("are left out of the figures").contains("T7")
                        .contains("\"trades\":" + whole.size());
            } else {
                all.assertThat(text).as(d + ": the engine's figure of the load before, 30 s after the new one").doesNotContain("\"path\":\"engine\"");
            }
        }
        all.assertAll();
    }

    /** A date with updates and a row of the morning run that cannot be used: the official record is made of the others and says which was left out. */
    @Test
    void officialRecordOfAMarkedDateWithARejectedRowSaysItIsLeftOut() throws Exception {
        headline(QUIET, null);                                          // the engine runs
        Map<String, Object> out = official.capture(SHORT);
        assertThat(out.get("status")).as(String.valueOf(out)).isNotEqualTo("skipped");
        assertThat(String.valueOf(svc.official().index(SHORT, VarDate.USD).orElseThrow().get("rowsLeftOut"))).contains("1 records of the morning run").contains("T7");
    }

    @Test
    void nodeWithoutTheSignalAnswersTheUpdatedFigure() throws Exception {
        assertThat(headline(UNSAID, null).get("path").asText()).as("the engine answers the morning run").isEqualTo("engine");
        String before = svc.loader().version(UNSAID);
        VarIntradayLake.writeVectors(lake, updates(UNSAID), "append");
        long until = System.nanoTime() + 20_000_000_000L;
        while (svc.loader().version(UNSAID).equals(before)) {
            assertThat(System.nanoTime()).as("the lake shows the updates").isLessThan(until);
            Thread.sleep(50);
        }
        Thread.sleep(1_100);                                            // the versions are read once a second
        JsonNode a = headline(UNSAID, null);
        assertThat(a.get("path").asText()).as("never the engine's morning figure: " + a).isEqualTo("in-tree");
        badge(a);
        everyRouteIsTheInTreeAnswer(UNSAID);
    }

    // ------------------------------------------------------------------------------------------------------- viewers who may not see every trade

    /** A date without updates, the look for them read or not (too slow, unreadable): the engine's answer, the same figures as the server's own, nobody refused. */
    @Test
    void aDateWithoutUpdatesIsAnsweredTheSameWhetherTheLookReadsOrNot() throws Exception {
        headline(QUIET, null);                                          // the engine runs
        org.mockito.Mockito.doReturn(false).when(enginePath).hasUpdates(org.mockito.ArgumentMatchers.eq(UNREAD), org.mockito.ArgumentMatchers.any());
        for (LocalDate day : List.of(QUIET, UNREAD)) {
            JsonNode a = headline(day, null);
            JsonNode own = headline(day, "in-tree");
            assertThat(a.get("path").asText()).isEqualTo("engine");
            assertThat(own.path("path").asText()).isNotEqualTo("engine");
            for (String f : List.of("var", "es", "limit", "trades")) {
                assertThat(a.get(f)).as(day + " " + f).isEqualTo(own.get(f));
            }
            assertThat(a.get("intraday").isNull()).isTrue();
            assertThat(own.get("intraday").isNull()).isTrue();
            assertThat(as("runonly", get(VAR + "/scope").param("scope", "BANK"), day, null).getStatus()).as("a viewer with a row rule, " + day).isEqualTo(200);
        }
        org.mockito.Mockito.doCallRealMethod().when(enginePath).hasUpdates(org.mockito.ArgumentMatchers.eq(UNREAD), org.mockito.ArgumentMatchers.any());
        // rows that cannot be read at all: none seen, not refused
        VarService unreadable = org.mockito.Mockito.mock(VarService.class, org.mockito.Mockito.RETURNS_DEEP_STUBS);
        org.mockito.Mockito.when(unreadable.loader().router().columnar("pnl-vector")).thenReturn(java.util.Set.of("RUN_KIND"));
        org.mockito.Mockito.when(unreadable.loader().router().columns(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenThrow(new IllegalStateException("the store is away"));
        var beans = new org.springframework.beans.factory.support.StaticListableBeanFactory(Map.of("svc", unreadable));
        assertThat(new VarEnginePath(beans.getBeanProvider(com.ash.drishtiplatform.api.kernel.services.Engines.class), new org.springframework.mock.env.MockEnvironment(),
                beans.getBeanProvider(VarService.class), beans.getBeanProvider(com.ash.drishtiplatform.banking.RiskLimits.class))
                        .hasUpdates(QUIET, List.of("pnl-vector"))).isFalse();
    }

    /** A row rule on an input beside the trades, here the limits: that input would be cut and the others whole, so no route answers such a viewer. */
    @Test
    void aRowRuleOnTheLimitsAloneIsARowRule() throws Exception {
        headline(QUIET, null);
        for (LocalDate day : List.of(QUIET, LOADED)) {
            for (String route : new String[] {null, "engine", "in-tree"}) {
                MockHttpServletResponse a = as("own-limits", get(VAR + "/scope").param("scope", "BANK"), day, route);
                assertThat(a.getStatus()).as(day + ", path=" + route + ": " + a.getContentAsString()).isEqualTo(403);
                assertThat(a.getContentAsString()).contains("row rule on the kind var-limit", "drishti.var.access").doesNotContain("\"var\"");
            }
        }
    }

    /** The trade's page: its base PV and the names of its vectors come from the vector kinds, so a viewer with a row rule on one isn't shown them. */
    @Test
    void theTradePageShowsNoVectorOfAViewerWithARowRule() throws Exception {
        svc.date(QUIET);
        for (String role : List.of("risk", "runonly")) {
            var doc = new com.ash.drishtiplatform.api.EntityDocument(new com.ash.drishtiplatform.api.EntityRef("trade", "T1"),
                    com.ash.drishtiplatform.api.DataNode.of(Map.of("TRADE_ID", "T1")), null, false);
            String page = String.valueOf(com.ash.drishtiplatform.api.compute.Viewer.call(new com.ash.drishtiplatform.api.compute.Viewer(role, List.of(role), ""),
                    () -> new VarTradeLinks(svc).augment(doc, com.ash.drishtiplatform.api.AsOf.of(QUIET)).data().unwrap()));
            if (role.equals("risk")) {
                assertThat(page).contains("BASE_PV", "PNL_VECTOR_ID", "VAR_RESULT_ID");
            } else {
                assertThat(page).contains("(a row rule)").doesNotContain("BASE_PV", "TRADE_CURRENCY", "PNL_VECTOR_ID", "VAR_RESULT_ID");
            }
        }
    }

    /**
     * What a limited person set up and the server runs later (an alert on a pivot, a scheduled run, a Rūpaka dataset, a fact of a page) has no request: the
     * person is the one it was set up by, the figures are theirs and no text names a trade of another desk.
     */
    @Test
    void workRunLaterForALimitedPersonIsTheirs() throws Exception {
        headline(QUIET, null);
        Principal yan = new Principal("yan", List.of("desk-y"));
        JsonNode desk = json.valueToTree(facts.get(yan, QUIET, "/scope", Map.of("scope", "BANK")));
        JsonNode asked = json.readTree(as("desk-y", get(VAR + "/scope").param("scope", "BANK"), QUIET, null).getContentAsString());
        assertThat(desk.get("var").asDouble()).isEqualTo(asked.get("var").asDouble()).isNotEqualTo(headline(QUIET, null).get("var").asDouble());
        VarPivotProvider pivot = new VarPivotProvider(svc);
        com.ash.drishtiplatform.api.analytics.preview.Viewer later = new com.ash.drishtiplatform.api.analytics.preview.Viewer("yan", yan);
        for (org.assertj.core.api.ThrowableAssert.ThrowingCallable run : List.<org.assertj.core.api.ThrowableAssert.ThrowingCallable>of(
                () -> facts.get(yan, TWICE, "/scope", Map.of("scope", "BANK")), () -> pivot.catalogue(later, "var", TWICE.toString()))) {
            assertThatThrownBy(run).hasMessageContaining("DRS-52").satisfies(e -> assertThat(e.getMessage()).doesNotContain("T1", "DESK-X", "BOOK-1", "PV-T"));
        }
        assertThatThrownBy(() -> pivot.catalogue(new com.ash.drishtiplatform.api.analytics.preview.Viewer("rita", RITA), "var", TWICE.toString()))
                .as("a person who sees every trade is told which").hasMessageContaining("T1");
    }

    private static final String NOT_FOR_YOUR_VIEW = "VaR for such a view is not available for this date";

    private MockHttpServletResponse as(String role, MockHttpServletRequestBuilder request, LocalDate day, String route) throws Exception {
        MockHttpServletRequestBuilder req = request.param("asOf", day.toString()).header("Authorization", "Bearer " + tokens.mint(role, List.of(role), 300));
        return mvc.perform(route == null ? req : req.param("path", route)).andReturn().getResponse();
    }

    /** No figure, the cause and the limit in words, and neither a trade's name nor a count. */
    private static void refused(MockHttpServletResponse a, String what) throws Exception {
        String text = a.getContentAsString();
        assertThat(a.getStatus()).as(what + ": " + text).isEqualTo(403);
        assertThat(text).as(what).contains("it has intraday updates").contains(NOT_FOR_YOUR_VIEW).doesNotContain("\"var\"", "T1", "T2", "T5", "N1", "B-I1");
    }

    /** The engine route does not count the trade the rule hides; the in-tree route, which would count it, is refused by name (VAR_GUIDE.md section 9). */
    @Test
    void aRowRuleIsAppliedByTheEngineAndTheInTreeRouteIsRefused() throws Exception {
        JsonNode everyone = headline(QUIET, "in-tree");
        headline(QUIET, null);                                          // the engine runs
        MockHttpServletResponse inTree = as("without-t5", get(VAR + "/scope").param("scope", "BANK"), QUIET, "in-tree");
        assertThat(inTree.getStatus()).as(inTree.getContentAsString()).isEqualTo(403);
        assertThat(inTree.getContentAsString()).contains(NOT_FOR_YOUR_VIEW).doesNotContain("\"var\"");
        MockHttpServletResponse engine = as("without-t5", get(VAR + "/scope").param("scope", "BANK"), QUIET, null);
        assertThat(engine.getStatus()).as(engine.getContentAsString()).isEqualTo(200);
        JsonNode fewer = json.readTree(engine.getContentAsString());
        assertThat(fewer.get("path").asText()).isEqualTo("engine");
        assertThat(fewer.get("var")).as("engine: T5 is not counted").isNotEqualTo(everyone.get("var"));
    }

    /** The first to ask for the date may not see its updates: the engine would not refuse them, and they get no figure, on any route. */
    @Test
    void aViewerWhoseRowRuleHidesTheUpdateGetsNoFigure() throws Exception {
        headline(QUIET, null);                                          // the engine runs
        for (var e : routes().entrySet()) {
            refused(as("runonly", e.getValue().get(), HIDDEN, null), e.getKey());
        }
        refused(as("runonly", post(VAR + "/captures").contentType("application/json").content("{\"scope\": \"BANK\"}"), HIDDEN, null), "a capture");
        Principal runonly = new Principal("runonly", List.of("runonly"));
        assertThat(homes.kpi(runonly, "VAR", Map.of(), HIDDEN)).as("the Homes panel").isEmpty();
        assertThat(homes.limits(runonly, "VAR", "desk", HIDDEN)).isEmpty();
        everyRouteIsTheInTreeAnswer(HIDDEN);                            // and everyone else the server's own answer
        badge(headline(HIDDEN, null));
    }

    /** A figure given before the updates arrived is not given again afterwards. */
    @Test
    void aViewerWithARowRuleGetsNoFigureOfBeforeTheUpdate() throws Exception {
        headline(LATER, null);
        MockHttpServletResponse before = as("runonly", get(VAR + "/scope").param("scope", "BANK"), LATER, null);
        assertThat(before.getStatus()).as(before.getContentAsString()).isEqualTo(200);
        String version = svc.loader().version(LATER);
        VarIntradayLake.writeVectors(lake, updates(LATER), "append");
        long until = System.nanoTime() + 20_000_000_000L;
        while (svc.loader().version(LATER).equals(version)) {
            assertThat(System.nanoTime()).as("the lake shows the updates").isLessThan(until);
            Thread.sleep(50);
        }
        official.onLoad("pnl-vector", LATER);
        for (var e : routes().entrySet()) {
            refused(as("runonly", e.getValue().get(), LATER, null), e.getKey());
        }
    }

    /** The node rules hold on the server's own route: such a viewer gets their desk's figures, the updates applied. */
    @Test
    void aViewerLimitedByNodeIsAnsweredOverTheirDesk() throws Exception {
        headline(QUIET, null);                                          // the engine runs
        MockHttpServletResponse a = as("desk-y", get(VAR + "/scope").param("scope", "BANK"), LOADED, null);
        assertThat(a.getStatus()).as(a.getContentAsString()).isEqualTo(200);
        JsonNode desk = json.readTree(a.getContentAsString());
        assertThat(desk.get("path").asText()).isEqualTo("in-tree");
        assertThat(desk.get("var")).isEqualTo(send(() -> get(VAR + "/scope").param("scope", "DESK:DESK-Y"), LOADED, "in-tree").get("var"));
        assertThat(desk.get("warnings").toString()).contains(OWN_ROUTE + "it has intraday updates");   // node limits no longer divert to the server's own route
    }

    /** The server's own route leaves a row of the morning run out, as the engine does: every route answers and names it. */
    @Test
    void fallbackDateWithARejectedMorningRowIsLeftOutAndNamedOnScreen() throws Exception {
        headline(QUIET, null);                                          // the engine runs
        for (var e : routes().entrySet()) {
            MockHttpServletResponse a = as("risk", e.getValue().get(), SHORT, null);
            assertThat(a.getStatus()).as(e.getKey() + " " + a.getContentAsString()).isLessThan(300);
            assertThat(a.getContentAsString() + a.getHeaders("X-Drishti-Warning")).as(e.getKey()).contains("T7").contains("are left out of the figures");
        }
        MockHttpServletResponse asked = as("risk", get(VAR + "/scope").param("scope", "BANK"), SHORT, "in-tree");
        assertThat(asked.getStatus()).as(asked.getContentAsString()).isEqualTo(200);
        assertThat(asked.getContentAsString()).contains("T7").contains("are left out of the figures");
    }

    /**
     * The engine answers a date whose records partly lack VALUE_TYPE, GRAIN and SOURCE_SYSTEM; then one update arrives, and the server's own route leaves
     * those records out. Page, file and record say how many rows are left out and why.
     */
    @Test
    void recordsOnlyTheEngineCountsAreNotLeftOutSilentlyAfterAnUpdate() throws Exception {
        JsonNode morning = headline(UNMARKED, null);
        assertThat(morning.get("path").asText()).isEqualTo("engine");
        assertThat(morning.get("var")).as("the engine counts every trade").isEqualTo(headline(QUIET, null).get("var"));
        MockHttpServletResponse inTree = as("risk", get(VAR + "/scope").param("scope", "BANK"), UNMARKED, "in-tree");
        assertThat(inTree.getStatus()).as(inTree.getContentAsString()).isEqualTo(200);
        assertThat(inTree.getContentAsString()).contains(NO_FIELDS.size() + " of ").contains("are left out of the figures").contains("VALUE_TYPE");
        assertThat(headline(UNMARKED, null).get("path").asText()).as("the engine again, with the server's own date open").isEqualTo("engine");
        String before = svc.loader().version(UNMARKED);
        VarIntradayLake.writeVectors(lake, updates(UNMARKED), "append");
        long until = System.nanoTime() + 20_000_000_000L;
        while (svc.loader().version(UNMARKED).equals(before) && System.nanoTime() < until) {
            Thread.sleep(50);
        }
        official.onLoad("pnl-vector", UNMARKED);
        SoftAssertions all = new SoftAssertions();
        Map<String, java.util.function.Supplier<MockHttpServletRequestBuilder>> asked = routes();
        asked.put("capture", () -> post(VAR + "/captures").contentType("application/json").content("{\"scope\": \"BANK\"}"));
        for (var e : asked.entrySet()) {
            MockHttpServletResponse a = as("risk", e.getValue().get(), UNMARKED, null);
            all.assertThat(a.getStatus()).as(e.getKey() + ": " + a.getContentAsString()).isLessThan(300);
            all.assertThat(a.getContentAsString() + a.getHeaders("X-Drishti-Warning")).as(e.getKey()).contains(NO_FIELDS.size() + " of ", "VALUE_TYPE", "are left out of the figures");
        }
        Map<String, Object> record = official.capture(UNMARKED);
        all.assertThat(record.get("status")).as("the official record: " + record).isNotEqualTo("skipped");
        all.assertThat(String.valueOf(svc.official().index(UNMARKED, VarDate.USD).map(i -> i.get("rowsLeftOut")).orElse(null))).contains(NO_FIELDS.size() + " records", "VALUE_TYPE");
        all.assertAll();
    }

    /** A rejected update refuses nothing: it is shown with its count, and the others are applied. */
    @Test
    void fallbackDateWithoutRejectedRowsIsAnsweredInTree() throws Exception {
        headline(QUIET, null);                                          // the engine runs
        everyRouteIsTheInTreeAnswer(REJECTED_UPDATE);
        JsonNode a = headline(REJECTED_UPDATE, null);
        badge(a);
        assertThat(a.get("path").asText()).isEqualTo("in-tree");
        assertThat(a.at("/intraday/rejections").size()).as("the update of another scenario set: " + a).isPositive();
    }

    /**
     * The index of a finished date is made once and kept with the engine's answer: asked again outside a web request (a scheduled preparation, another
     * person's request), where nothing is held on the request, it is the same one. Too heavy for the host's answer cache it would be made at every ask.
     */
    @Test
    void theIndexOfAFinishedDateIsMadeOnceForTwoAsks() throws Exception {
        headline(QUIET, null);                                          // the engine runs
        var request = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();      // every test method has a web request of its own, which would hold the index itself
        try {
            assertThat(org.springframework.web.context.request.RequestContextHolder.getRequestAttributes()).as("outside a web request").isNull();
            EngineScopeBook first = enginePath.index(RITA, QUIET, VarDate.USD);
            assertThat(first).isNotNull();
            assertThat(enginePath.index(RITA, QUIET, VarDate.USD)).as("the second ask").isSameAs(first);
        } finally {
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(request);
        }
    }

    /** What a text must not name to a viewer of DESK-Y alone: the other desk, its books, its trades and their rows. */
    private static final String[] THEIRS = {"T1", "T2", "T3", "T7", "PV-T", "DESK-X", "BOOK-1", "BOOK-2"};

    /** A reader of one desk is told how many rows of a date are left out and why, never which: those are another desk's. */
    @Test
    void textsNameNoTradeOfAnotherDesk() throws Exception {
        headline(QUIET, null);                                          // the engine runs
        // a time holds T1 and T2 too (from 10 o'clock): in JSON between quotes, in a CSV without them
        java.util.regex.Pattern clock = java.util.regex.Pattern.compile("\"[^\"]*\\d{4}-\\d\\d-\\d\\dT\\d\\d:[^\"]*\"|\\d{4}-\\d\\d-\\d\\dT\\d\\d:[0-9:.]+Z");
        Map<String, java.util.function.Supplier<MockHttpServletRequestBuilder>> ways = new java.util.LinkedHashMap<>();
        ways.put("headline", () -> get(VAR + "/scope").param("scope", "BANK"));
        ways.put("contributions", () -> get(VAR + "/scope/contributions").param("scope", "BANK").param("by", "trade"));
        ways.put("tree", () -> get(VAR + "/tree"));
        ways.put("explain", () -> get("/api/v1/explain").param("kind", "var").param("scope", "BANK").param("from", NAMED.toString()).param("to", PVS.toString()).param("date", PVS.toString()));
        ways.put("status", () -> get(VAR + "/status"));
        org.assertj.core.api.SoftAssertions all = new org.assertj.core.api.SoftAssertions();
        for (var w : ways.entrySet()) {
            MockHttpServletResponse a = as("desk-y", w.getValue().get(), NAMED, null);
            all.assertThat(a.getStatus()).as(w.getKey() + " " + a.getContentAsString()).isEqualTo(200);
            all.assertThat(clock.matcher(a.getContentAsString()).replaceAll("")).as(w.getKey()).doesNotContain(THEIRS);
        }
        String seen = as("risk", ways.get("headline").get(), NAMED, null).getContentAsString();
        all.assertThat(seen).as("a person who sees every trade is told which").contains("T3").contains("HS-99");
        all.assertThat(as("desk-y", ways.get("headline").get(), NAMED, null).getContentAsString()).as("the count and the code").contains("1 row of the date left out");

        // a capture: the desk's own, and one taken by a person who sees every trade
        for (String owner : List.of("desk-y", "risk")) {
            MockHttpServletResponse made = as(owner, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(VAR + "/captures").contentType("application/json")
                    .content("{\"scope\": \"DESK:DESK-Y\"}"), NAMED, null);
            all.assertThat(made.getStatus()).as(made.getContentAsString()).isEqualTo(201);
            String id = json.readTree(made.getContentAsString()).path("id").asText();
            for (String form : List.of("", "/csv")) {
                MockHttpServletResponse read = as("desk-y", get(VAR + "/captures/" + id + form), NAMED, null);
                all.assertThat(clock.matcher(read.getContentAsString()).replaceAll("")).as("the capture of " + owner + form + " (" + read.getStatus() + ")").doesNotContain(THEIRS);
            }
        }

        // a row that cannot be used is left out and said; a trade twice refuses the date
        for (LocalDate d : List.of(SHORT, TWICE)) {
            MockHttpServletResponse a = as("desk-y", ways.get("headline").get(), d, null);
            all.assertThat(a.getStatus()).as(d + " " + a.getContentAsString()).isEqualTo(d.equals(SHORT) ? 200 : 422);
            all.assertThat(clock.matcher(a.getContentAsString()).replaceAll("")).as("refusal of " + d).doesNotContain(THEIRS);
            String told = as("risk", ways.get("headline").get(), d, null).getContentAsString();
            all.assertThat(told).as("a person who sees every trade is told which, " + d).contains(d.equals(SHORT) ? "T7" : "T1");
        }
        all.assertAll();
    }
}
