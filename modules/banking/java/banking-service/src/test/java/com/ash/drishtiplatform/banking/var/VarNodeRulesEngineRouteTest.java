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
 * answers when the limited one asks. The site's hierarchies are the engine file's options (engines/market-risk.yaml), so both routes build one
 * tree; {@link #likeOwn} is the one oracle against the server's own route.
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-intraday-api", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.pnl-vector=risk-lake", "drishti.sources.routes.position=var-positions",
        "drishti.sources.routes.scenario-set=risk-lake", "drishti.sources.routes.var-limit=risk-lake", "drishti.sources.routes.desk=risk-lake",
        "drishti.var.hierarchies.MGMT.title=Management", "drishti.var.hierarchies.MGMT.levels=DIVISION > DESK > TT_BOOK",
        "drishti.var.hierarchies.MGMT.level-names=division > desk > book", "drishti.var.hierarchies.MGMT.ids=leaf",
        "drishti.var.hierarchies.MGMT.limits=var-limit", "drishti.var.hierarchies.LEGAL.title=Legal entities",
        "drishti.var.hierarchies.LEGAL.levels=LEGAL_ENTITY > DESK > TT_BOOK", "drishti.var.hierarchies.LEGAL.level-names=legal-entity > desk > book",
        "drishti.var.hierarchies.LEGAL.ids=path", "drishti.var.hierarchies.LEGAL.limits=var-limit",
        "drishti.var.root-names.MGMT=Drishti Bank", "drishti.var.root-names.LEGAL=Drishti Bank",          // as the engine's options (engines/market-risk.yaml)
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
        "drishti.security.roles.desk-y-rows.rows.pnl-vector=TRADE_ID <> 'T1'",
        "drishti.security.roles.trades-y.kinds[0]=*", "drishti.security.roles.trades-y.raw=true", "drishti.security.roles.trades-y.rows.trade=DESK = 'DESK-Y'",
        "drishti.security.roles.positions-y.kinds[0]=*", "drishti.security.roles.positions-y.raw=true", "drishti.security.roles.positions-y.rows.position=DESK = 'DESK-Y'",
        "drishti.security.roles.trades-y-node.kinds[0]=*", "drishti.security.roles.trades-y-node.raw=true", "drishti.security.roles.trades-y-node.rows.trade=DESK = 'DESK-Y'",
        "drishti.var.access.trades-y-node[MGMT~DESK-Y]=positions",
        "drishti.security.roles.desk-y-records.kinds[0]=*", "drishti.security.roles.desk-y-records.raw=true", "drishti.var.access.desk-y-records[MGMT~DESK-Y]=positions",
        "drishti.security.roles.desk-y-records.rows.desk=DESK_ID = 'DESK-Y'",
        "drishti.security.roles.desk-y-sum.kinds[0]=*", "drishti.security.roles.desk-y-sum.raw=true", "drishti.var.access.desk-y-sum[MGMT~DESK-Y]=aggregate",
        "drishti.security.roles.vectors.kinds[0]=*", "drishti.security.roles.vectors.raw=true", "drishti.security.roles.vectors.rows.pnl-vector=TRADE_ID <> 'T1'",
        "drishti.security.roles.vectors-trades.kinds[0]=*", "drishti.security.roles.vectors-trades.raw=true",
        "drishti.security.roles.vectors-trades.rows.pnl-vector=TRADE_ID <> 'T1'", "drishti.security.roles.vectors-trades.rows.trade=DESK = 'DESK-Y'",
        "drishti.security.roles.no-var.kinds[0]=trade", "drishti.security.roles.no-var.kinds[1]=desk", "drishti.security.roles.no-var.raw=true",
        "drishti.sources.routes.position-sensitivity=frtb-files", "drishti.frtb.factor-kind=" + VarNodeRulesEngineRouteTest.FRTB_FACTORS,
        "drishti.sources.routes." + VarNodeRulesEngineRouteTest.FRTB_FACTORS + "=frtb-files", "drishti.security.redact[0]=LEGAL_ENTITY",
        "drishti.security.roles.sens-y.kinds[0]=*", "drishti.security.roles.sens-y.raw=true", "drishti.security.roles.sens-y.rows.position-sensitivity=DESK = 'DESK-Y'",
        "drishti.security.roles.masked.kinds[0]=*", "drishti.security.roles.masked.raw=false",
        "drishti.engines.mr-cube.enabled=true", "drishti.pivot.max-holistic-cells=20",
        "drishti.module.banking.var.threads=2", "drishti.var.currencies[0]=USD", "drishti.var.tier.close-grace-seconds=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class VarNodeRulesEngineRouteTest {

    static {
        Path file = com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-intraday-api").resolve("risk-lake.yaml");
        try {                                                           // the desks' own records are served, so the nodes have names
            Files.writeString(file, Files.readString(file).replace("  - fx-spot\n", "  - fx-spot\n  - desk\n"));
            Files.writeString(file.resolveSibling("frtb-files.yaml"), "plugin: file\nkinds:\n  - position-sensitivity\n  - " + VarNodeRulesEngineRouteTest.FRTB_FACTORS
                    + "\nsettings:\n  rescan-seconds: \"3600\"\n  root: \"${test-connectors.frtb-files.root}\"\n");   // FRTB over the same trades (the grid's FRTB cells)
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    static final LocalDate DAY = VarLakeFixture.DAY;
    static final LocalDate BEFORE = DAY.minusDays(1);
    /** The oldest date: its scenario set has a day after it, so the server's own route refuses it and has no date before it; the engine answers it. */
    static final LocalDate OWN_REFUSES = DAY.minusDays(9);
    /** Two dates that are two lakes for one viewer: the same in every row of DESK-Y, different in the other desk's trades (changed, doubled). */
    static final LocalDate TWIN_A = DAY.minusDays(6);
    static final LocalDate TWIN_B = DAY.minusDays(5);
    /** A third twin: {@link #TWIN_A} without the other desk's T1, the first row (so on TWIN_A that desk has one trade more, ahead of theirs). */
    static final LocalDate TWIN_C = DAY.minusDays(7);                     // a business day (DAY - 4 is a Saturday)
    private static final String VAR = "/api/v1/risk/var";
    static final String RITA = "risk";
    static final String YAN = "desk-y";

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-node-rules-" + System.nanoTime())).toAbsolutePath();
        LocalDate[] days = {DAY, BEFORE, OWN_REFUSES, TWIN_A, TWIN_B, TWIN_C};
        VarIntradayLake.morning(lake, days);
        List<String> whole = VarLakeFixture.wholeTrades().stream().map(VarLakeFixture.Trade::id).toList();
        for (LocalDate d : days) {
            VarIntradayLake.writeVectors(lake, VarIntradayLake.morningVectors(d).stream().filter(v -> whole.contains(v.get("TRADE_ID")))
                    .map(VarNodeRulesEngineRouteTest::divided).toList(), "overwrite-dates");
            VarIntradayLake.writePvs(lake, VarIntradayLake.morningPvs(d).subList(0, 1).stream().map(VarNodeRulesEngineRouteTest::divided).toList(), "overwrite-dates");
        }
        VarIntradayLake.writeVectors(lake, VarIntradayLake.morningVectors(TWIN_B).stream().filter(v -> whole.contains(v.get("TRADE_ID")))
                .map(VarNodeRulesEngineRouteTest::otherDeskMoved).map(VarNodeRulesEngineRouteTest::divided).toList(), "overwrite-dates");
        VarIntradayLake.writeVectors(lake, VarIntradayLake.morningVectors(TWIN_C).stream().filter(v -> whole.contains(v.get("TRADE_ID"))
                && !"T1".equals(v.get("TRADE_ID"))).map(VarNodeRulesEngineRouteTest::divided).toList(), "overwrite-dates");
        Path work = Files.createDirectories(lake.resolve("_work"));
        List<String> past = VarStressApiTest.days(LocalDate.of(2026, 1, 5), VarLakeFixture.N);
        List<String> ahead = new java.util.ArrayList<>(past.subList(0, past.size() - 1));
        ahead.add(OWN_REFUSES.plusDays(1).toString());
        VarLakeFixture.table(lake, work, "scenario-set", "SCENARIO_SET_ID", java.util.Arrays.stream(days).map(d -> Map.<String, Object>of("SCENARIO_SET_ID", "HS-20",
                "BUSINESS_DATE", d.toString(), "SCENARIO_DATES", d.equals(OWN_REFUSES) ? ahead : past)).toList(), List.of(), null);
        VarLakeFixture.table(lake, work, "desk", "DESK_ID", java.util.Arrays.stream(days).flatMap(d -> Stream.of(
                Map.<String, Object>of("DESK_ID", "DESK-X", "BUSINESS_DATE", d.toString(), "NAME", "Xenon desk", "HEAD", "Harriet Head"),
                Map.<String, Object>of("DESK_ID", "DESK-Y", "BUSINESS_DATE", d.toString(), "NAME", "Yankee desk", "HEAD", "Henry Head"))).toList(), List.of(), null);
        r.add("test-connectors.risk-lake.root", lake::toString);
        Path frtb = frtbFiles(lake.resolve("frtb-files"));
        r.add("test-connectors.frtb-files.root", frtb::toString);
        r.add("drishti.var.official.root", lake::toString);
        r.add("drishti.var.tier.dir", () -> lake.resolve("hot").toString());
        Path engines = RiskEngineJars.folder("market");
        r.add("drishti.engine-lib.path", engines::toString);
        for (int i = 0; i < SIGNATURES; i++) {                         // 30 roles, each limited to another set of nodes: 30 signatures on one date
            String role = "sig-" + i;
            r.add("drishti.security.roles." + role + ".kinds[0]", () -> "*");
            r.add("drishti.security.roles." + role + ".raw", () -> "true");
            for (int k = 0; k < SIGNATURE_NODES.size(); k++) {
                if (((i + 1) >> k & 1) == 1) {
                    String level = k % 2 == 0 ? "positions" : "aggregate";
                    r.add("drishti.var.access." + role + "[" + SIGNATURE_NODES.get(k) + "]", () -> level);
                }
            }
        }
        for (String kind : CLOSED.keySet()) {
            r.add("drishti.security.roles.only-" + kind + ".kinds[0]", () -> "*");
            r.add("drishti.security.roles.only-" + kind + ".raw", () -> "true");
            r.add("drishti.security.roles.only-" + kind + ".rows." + kind, () -> CLOSED.get(kind));
        }
    }

    /** A vector of {@link #TWIN_B}: the other desk's trades T1 and T3 three times their P&L, T2 twice; every row of DESK-Y as on {@link #TWIN_A}. */
    /** A row of the other desk in its own division, DIV-X (every DESK-Y row stays in DIV-M): BANK splits into a division of theirs and one wholly not. */
    private static Map<String, Object> divided(Map<String, Object> v) {
        if ("DESK-Y".equals(v.get("DESK"))) {
            return v;
        }
        Map<String, Object> out = new LinkedHashMap<>(v);
        out.put("DIVISION", "DIV-X");
        return out;
    }

    private static Map<String, Object> otherDeskMoved(Map<String, Object> v) {
        double times = switch (String.valueOf(v.get("TRADE_ID"))) {
            case "T1", "T3" -> 3;
            case "T2" -> 2;
            default -> 1;
        };
        if (times == 1 || !(v.get("PNL") instanceof double[] pnl)) {
            return v;
        }
        Map<String, Object> out = new LinkedHashMap<>(v);
        out.put("PNL", java.util.Arrays.stream(pnl).map(x -> x * times).toArray());
        return out;
    }

    /** How many distinct limited signatures one date carries in {@link #thirtyLimitedSignaturesStayUnderTheBudget}. */
    static final int SIGNATURES = 30;
    /** The nodes the 30 roles are made of: each role a distinct subset (its number plus one, in binary). */
    static final List<String> SIGNATURE_NODES = List.of("MGMT~DESK-X", "MGMT~DESK-Y", "MGMT~BOOK-1", "MGMT~BOOK-3", "LEGAL~LE-B");

    /** The factor dictionary's kind for FRTB here: the VaR engine reads risk-factor, and its figures stay as they were without one. */
    static final String FRTB_FACTORS = "frtb-test-factor";

    /** Five GIRR sensitivity records of the demo, one for each of the trades T1 to T5 (their desks, books and entities), and their factors. */
    static Path frtbFiles(Path root) throws java.io.IOException {
        Path day = Files.createDirectories(root.resolve(DAY.toString()));
        Path data = Path.of(com.ash.drishtiplatform.lake.tck.TestRoots.repo(), "testdata", "market-risk");
        Map<String, VarLakeFixture.Trade> trades = new LinkedHashMap<>();
        VarLakeFixture.wholeTrades().stream().filter(t -> List.of("T1", "T2", "T3", "T4", "T5").contains(t.id())).forEach(t -> trades.put(t.id(), t));
        List<String> lines = new java.util.ArrayList<>();
        java.util.Set<String> factors = new java.util.HashSet<>();
        var it = trades.values().iterator();
        for (Map<String, Object> rec : gz(data.resolve("position-sensitivity"))) {
            @SuppressWarnings("unchecked") List<Map<String, Object>> sens = (List<Map<String, Object>>) rec.get("SENSITIVITIES");
            if (!it.hasNext() || !"DESK-RATES".equals(rec.get("DESK")) || !sens.stream().allMatch(x -> "GIRR".equals(x.get("RISK_CLASS")) && "USD".equals(x.get("CURRENCY")))) {
                continue;
            }
            VarLakeFixture.Trade t = it.next();
            Map<String, Object> r = new LinkedHashMap<>(rec);
            r.put("id", "SENS-" + t.id());
            r.put("SENSITIVITY_ID", "SENS-" + t.id());
            r.put("GRAIN", "TRADE");
            r.put("POSITION_ID", null);
            r.put("TRADE_ID", t.id());
            r.put("TRADE_IDS", List.of(t.id()));
            r.put("DESK", t.desk());
            r.put("TT_BOOK", t.book());
            r.put("LEGAL_ENTITY", t.le());
            lines.add(JSON.writeValueAsString(r));
            sens.forEach(x -> factors.add(String.valueOf(x.get("RISK_FACTOR"))));
        }
        Files.write(day.resolve("position-sensitivity.jsonl"), lines);
        List<String> dict = new java.util.ArrayList<>();
        for (Map<String, Object> f : gz(data.resolve("risk-factor"))) {
            if (factors.contains(String.valueOf(f.get("RISK_FACTOR")))) {
                Map<String, Object> r = new LinkedHashMap<>(f);
                r.put("id", String.valueOf(f.get("RISK_FACTOR")).replace("/", "~"));
                dict.add(JSON.writeValueAsString(r));
            }
        }
        Files.write(day.resolve(FRTB_FACTORS + ".jsonl"), dict);
        return root;
    }

    private static final ObjectMapper JSON = new ObjectMapper();

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> gz(Path dir) throws java.io.IOException {
        List<Map<String, Object>> out = new java.util.ArrayList<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path f : files.filter(x -> x.toString().endsWith(".jsonl.gz")).sorted().toList()) {
                try (var r = new java.io.BufferedReader(new java.io.InputStreamReader(new java.util.zip.GZIPInputStream(Files.newInputStream(f)),
                        java.nio.charset.StandardCharsets.UTF_8))) {
                    for (String line = r.readLine(); line != null; line = r.readLine()) {
                        out.add(JSON.readValue(line, Map.class));
                    }
                }
            }
        }
        return out;
    }

    /** The kinds whose row rule leaves no VaR figure, the engine's inputs beside the trades, with a rule on each. */
    private static final Map<String, String> CLOSED = new java.util.TreeMap<>(Map.of("scenario-set", "SCENARIO_SET_ID = 'HS-20'", "fx-scenario", "CURRENCY = 'EUR'",
            "var-limit", "HIERARCHY = 'MGMT'", "var-official", "NODE_ID = 'BANK'", "desk-pnl", "DESK = 'DESK-Y'", "pnl-history", "DESK = 'DESK-Y'",
            "risk-factor", "CURRENCY = 'EUR'"));

    static Stream<String> closedKinds() {
        return CLOSED.keySet().stream();
    }

    /** A rule that cuts one input and leaves the others whole: no figure, on no way and no route. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("closedKinds")
    void aRowRuleOnAnyOtherInputLeavesNoFigure(String kind) throws Exception {
        engineRuns();
        SoftAssertions all = new SoftAssertions();
        for (var e : ways().entrySet()) {
            for (String route : new String[] {null, "in-tree"}) {
                MockHttpServletResponse a = as("only-" + kind, e.getValue().get(), DAY, route);
                all.assertThat(a.getStatus()).as(e.getKey() + ", path=" + route + ": " + a.getContentAsString()).isEqualTo(403);
                all.assertThat(a.getContentAsString()).as(e.getKey()).doesNotContain("\"var\"").contains("row rule on the kind " + kind, "drishti.var.access");
            }
        }
        all.assertAll();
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

    /**
     * The one oracle against the server's own route. Always: no word of the other desk, and the own route's status. An answer of the in-tree path
     * is byte-equal to the own route's; an engine answer ({@link #engineAnswer}: it computes with the engine's words and key order) carries the same
     * numeric figures under the same keys.
     */
    private void likeOwn(SoftAssertions all, String w, MockHttpServletResponse a, MockHttpServletResponse own, String route) throws Exception {
        String text = a.getContentAsString();
        all.assertThat(text).as(w + " names nothing of the other desk").doesNotContain(HIDDEN);
        all.assertThat(a.getStatus()).as(w + ": " + text).isEqualTo(own.getStatus());
        String mine = plain(text);
        String theirs = plain(own.getContentAsString());
        if (mine.equals(theirs)) {
            return;
        }
        if (!engineAnswer(text)) {
            all.assertThat(mine).as(w + ", the in-tree path").isEqualTo(theirs);
            return;
        }
        Map<String, Double> x = figures(json.readTree(text));
        Map<String, Double> y = figures(json.readTree(own.getContentAsString()));
        all.assertThat(x.keySet()).as(w + ", no figure the own route does not give").isSubsetOf(y.keySet());
        java.util.Set<String> lacks = new java.util.TreeSet<>(y.keySet());
        lacks.removeAll(x.keySet());
        all.assertThat(lacks).as(w + ", the figures the engine leaves out").isSubsetOf(ENGINE_LEAVES_OUT);
        x.forEach((k, v) -> all.assertThat(v).as(w + ", the figure " + k).isEqualTo(y.get(k)));
    }

    /**
     * An answer of the engine, by its own field: {@code path}; an explanation, which has none, by its {@code origin}; the cube's what-if by its
     * {@code engine}.
     */
    private boolean engineAnswer(String text) throws Exception {
        if (!text.startsWith("{")) {
            return false;
        }
        JsonNode n = json.readTree(text);
        return "engine".equals(n.path("path").asText()) || n.path("origin").asText().contains("(market-risk engine")
                || n.path("engine").asText().startsWith("the market-risk engine");
    }

    /**
     * The only figures an engine answer may lack: on a lens other than the shipped one it leaves a node's breakdown null. Both are numbers of the
     * own route's answer itself ({@code children}: how many child nodes; {@code sumStandalone}: their standalone VaRs summed), so leaf paths.
     */
    private static final java.util.Set<String> ENGINE_LEAVES_OUT = java.util.Set.of("/children", "/sumStandalone");

    /** The numeric leaves of an answer by their JSON path, without what {@link #strip} leaves out. */
    private static Map<String, Double> figures(JsonNode n) {
        strip(n);
        Map<String, Double> out = new LinkedHashMap<>();
        figures(n, "", out);
        return out;
    }

    private static void figures(JsonNode n, String at, Map<String, Double> out) {
        if (n.isNumber()) {
            out.put(at, n.asDouble());
        } else if (n.isObject()) {
            n.fields().forEachRemaining(f -> figures(f.getValue(), at + "/" + f.getKey(), out));
        } else if (n.isArray()) {
            for (int i = 0; i < n.size(); i++) {
                figures(n.get(i), at + "/" + i, out);
            }
        }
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
    private static final String[] HIDDEN = {"\"T1\"", "\"T2\"", "TRD:T1", "TRD:T2", "DESK-X", "BOOK-1", "BOOK-2", "Xenon desk", "Head\"", "DIV-X"};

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
            likeOwn(all, "path=" + route, as(YAN, request.get(), DAY, route), expected, route);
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

    /**
     * A scope of the other desk, a copy of its trade, and what reads the official records of every node. Those with an unknown twin are answered on
     * each route exactly as the twin (status and words, the asked id masked), so nothing says the scope exists; a figure, if any, is 0. The rest are
     * refused as the server's own route refuses them.
     */
    @Test
    void whatIsNotTheirsIsRefusedAsTheServersOwnRouteRefusesIt() throws Exception {
        engineRuns();
        String copy = "{\"scope\": \"BANK\", \"items\": [{\"copyOf\": \"%s\", \"factor\": -1}]}";
        Map<String, String[]> twins = new LinkedHashMap<>();                  // the ask's scope, an unknown one, and the way
        twins.put("another desk", new String[] {"NODE:MGMT~DESK-X", "NODE:MGMT~DESK-Q", "/scope"});
        twins.put("another desk's path", new String[] {"NODE:MGMT~DESK-X", "NODE:MGMT~DESK-Q", "/scope/path"});
        twins.put("another desk's trade", new String[] {"TRD:T1", "TRD:TQ", "/scope"});
        twins.put("a rule over trades", new String[] {"WHERE:TRADE_ID == 'T1'", "WHERE:TRADE_ID == 'TQ'", "/scope"});
        twins.put("a copy of another desk's trade", new String[] {"T1", "TQ", "/what-if"});
        Map<String, Supplier<MockHttpServletRequestBuilder>> refused = new LinkedHashMap<>();
        refused.put("backtesting", () -> get("/api/v1/risk/var/backtesting").param("scope", "BANK"));
        refused.put("statistics", () -> get("/api/v1/risk/var/statistics").param("scope", "BANK"));
        refused.put("reports", () -> get("/api/v1/risk/var/reports"));
        SoftAssertions all = new SoftAssertions();
        for (var e : twins.entrySet()) {
            String[] t = e.getValue();
            java.util.function.Function<String, MockHttpServletRequestBuilder> ask = scope -> t[2].equals("/what-if")
                    ? body(VAR + t[2], copy.formatted(scope)) : get(VAR + t[2]).param("scope", scope);
            for (String route : new String[] {null, "engine", "in-tree"}) {
                MockHttpServletResponse a = as(YAN, ask.apply(t[0]), DAY, route);
                MockHttpServletResponse unknown = as(YAN, ask.apply(t[1]), DAY, route);
                String w = e.getKey() + ", path=" + route;
                all.assertThat(a.getStatus()).as(w + ": " + a.getContentAsString()).isEqualTo(unknown.getStatus());
                all.assertThat(masked(a.getContentAsString(), t[0])).as(w + ": as one that does not exist").isEqualTo(masked(unknown.getContentAsString(), t[1]));
                if (a.getStatus() == 200) {
                    JsonNode n = json.readTree(a.getContentAsString());
                    all.assertThat(n.path("var").asDouble()).as(w + ", no figure").isZero();
                    all.assertThat(n.path("es").asDouble()).as(w + ", no figure").isZero();
                }
                all.assertThat(masked(a.getContentAsString(), t[0])).as(w).doesNotContain(HIDDEN);
            }
        }
        for (var e : refused.entrySet()) {
            MockHttpServletResponse expected = own(YAN, e.getValue().get(), DAY);
            for (String route : new String[] {null, "engine"}) {
                likeOwn(all, e.getKey() + ", path=" + route, as(YAN, e.getValue().get(), DAY, route), expected, route);
            }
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
            JsonNode both = caller("desk-y-rows", null, read);                 // a row rule as well: the engine's intersection, the desk's page
            all.assertThat(both).as(id + ", with a row rule").isEqualTo(caller(YAN, null, read));
            all.assertThat(both.toString().replace(id, "<asked>")).as(id + ", with a row rule").doesNotContain(HIDDEN);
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

    /** Arrow Flight, both measures, read and live: the figures its schema names and the vectors it sends; with a row rule as well, the engine's intersection. */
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
            assertThat(sent(flight, both, ask)).as(measure + ", with a row rule: the engine's intersection").isEqualTo(theirs);
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> VarEngineAsk.onOwnRoute(new InTreeDate(DAY, "the test asks the server's own route"),
                    () -> sent(flight, both, ask))).as(measure + ", with a row rule on the server's own route").hasMessageContaining("row rule");
        }
        var live = new com.ash.drishtiplatform.framework.flight.FlightRequest(com.ash.drishtiplatform.framework.flight.FlightRequest.Form.MEASURE,
                json.createObjectNode().put("measure", "var.scenarios").put("scope", "BANK").put("date", DAY.toString()), 0, true, -1);
        assertThat(flight.subscribe(yan, live, 0, 1024).schema().getCustomMetadata().get("drishti.var")).as("the live stream").isEqualTo(Double.toString(desk));
        assertThat(flight.subscribe(both, live, 0, 1024).schema().getCustomMetadata().get("drishti.var")).as("the live stream, with a row rule").isEqualTo(Double.toString(desk));
    }

    /** The VaR a read's schema names, and its rows as text. */
    private static String[] sent(VarFlightForm flight, Principal p, com.ash.drishtiplatform.framework.flight.FlightRequest ask) {
        try (var source = flight.open(p, ask, 0, 1024); var memory = new org.apache.arrow.memory.RootAllocator();
                var root = org.apache.arrow.vector.VectorSchemaRoot.create(source.schema(), memory)) {
            assertThat(source.next(root)).isTrue();
            return new String[] {source.schema().getCustomMetadata().get("drishti.var"), root.contentToTSVString()};
        }
    }

    /**
     * The workbooks: their desk's. With a row rule as well: the explanation's (the engine's intersection, their desk's again); none of the
     * playground and the basket sheet (only the in-tree book answers those).
     */
    @Test
    void theirWorkbooksHoldTheirDesk() throws Exception {
        engineRuns();
        String sheet = "{\"op\": [\"+\"], \"DESK\": [\"DESK-Y\"]}";
        Map<String, Supplier<MockHttpServletRequestBuilder>> books = Map.of(
                "playground", () -> get(VAR + "/playground.xlsx").param("scope", "BANK").param("count", "all"),
                "basket sheet", () -> body(VAR + "/basket/sheet.xlsx", sheet),
                "explain", () -> get(VAR + "/explain.xlsx").param("scope", "BANK").param("from", BEFORE.toString()).param("to", DAY.toString()));
        for (var e : books.entrySet()) {
            for (String role : e.getKey().equals("explain") ? List.of(YAN, "desk-y-rows") : List.of(YAN)) {
                var started = mvc.perform(e.getValue().get().param("asOf", DAY.toString()).header("Authorization", "Bearer " + tokens.mint(role + "-user", List.of(role), 300)))
                        .andReturn();
                if (started.getRequest().isAsyncStarted()) {
                    started = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(started)).andReturn();
                }
                assertThat(started.getResponse().getStatus()).as(e.getKey() + ", " + role).isEqualTo(200);
                StringBuilder text = new StringBuilder();
                try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(started.getResponse().getContentAsByteArray()))) {
                    while (zip.getNextEntry() != null) {
                        text.append(new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                    }
                }
                assertThat(text.toString()).as(e.getKey() + ", " + role).containsAnyOf("DESK-Y", "BOOK-3", "DIV-M")     // DIV-M: the division above their desk
                        .doesNotContain("DESK-X", "BOOK-1", "BOOK-2", "TRD:T1", "TRD:T2", ">T1<", ">T2<");
            }
            if (!e.getKey().equals("explain")) {
                MockHttpServletResponse refused = as("desk-y-rows", e.getValue().get(), DAY, null);
                assertThat(refused.getStatus()).as(e.getKey() + ", with a row rule").isEqualTo(403);
                assertThat(refused.getContentAsString()).as(e.getKey() + ", with a row rule").contains("a row rule").doesNotContain(HIDDEN);
            }
        }
    }

    /**
     * Node rules and a row rule on the vectors: the engine applies both (their intersection: desk Y without trade T1 is desk Y), so wherever the engine
     * answers, the answer is exactly what the desk's viewer reads (the explanation and the cube answer from the engine whatever route is named). A shape
     * only the in-tree book answers ({@link #IN_TREE_ONLY}), and the server's own route, cannot apply the row rule and refuse in fixed words.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("names")
    void nodeRulesWithARowRuleAreTheEnginesIntersection(String way) throws Exception {
        engineRuns();
        MockHttpServletResponse desk = as(YAN, ways().get(way).get(), DAY, "engine");
        SoftAssertions all = new SoftAssertions();
        for (String route : new String[] {null, "engine", "in-tree"}) {
            MockHttpServletResponse a = as("desk-y-rows", ways().get(way).get(), DAY, route);
            String w = "path=" + route;
            all.assertThat(a.getContentAsString()).as(w).doesNotContain(HIDDEN);
            if (IN_TREE_ONLY.contains(way) || ("in-tree".equals(route) && !ENGINE_ANY_ROUTE.contains(way))) {
                all.assertThat(a.getStatus()).as(w + ": " + a.getContentAsString()).isEqualTo(403);
                all.assertThat(a.getContentAsString()).as(w).contains("DRS-5002").contains("a row rule").doesNotContain("\"var\"");
            } else {
                all.assertThat(a.getStatus()).as(w + ": " + a.getContentAsString()).isEqualTo(desk.getStatus());
                all.assertThat(plain(a.getContentAsString())).as(w).isEqualTo(plain(desk.getContentAsString()));
            }
        }
        all.assertAll();
    }

    /** The ways only the in-tree book answers (the engine route hands them to it): a row-rule viewer is refused there in fixed words. */
    static final java.util.Set<String> IN_TREE_ONLY = java.util.Set.of("headline in words", "matured", "currencies", "hints of the basket", "playground",
            "playground, parametric", "playground estimate", "basket sheet", "basket sheet, its figures", "scenario matrix", "scenario matrix file");

    /** The ways the engine answers whatever route the request names (the explanation, the pivot and the cube). */
    static final java.util.Set<String> ENGINE_ANY_ROUTE = java.util.Set.of("explain", "explain the number", "explain the parametric number", "explain why",
            "pivot", "cube headline", "cube history", "cube what-if", "cube detail");

    /** A limited viewer is refused a date exactly when everyone is: the engine answers them a date the server's own route cannot. */
    @Test
    void aLimitedViewerTakesTheEnginesDates() throws Exception {
        engineRuns();
        MockHttpServletResponse everyone = as(RITA, get(VAR + "/scope").param("scope", "DESK:DESK-Y"), OWN_REFUSES, null);
        assertThat(everyone.getStatus()).as(everyone.getContentAsString()).isEqualTo(200);
        assertThat(json.readTree(everyone.getContentAsString()).get("path").asText()).isEqualTo("engine");
        for (String route : new String[] {null, "engine"}) {
            MockHttpServletResponse a = as(YAN, get(VAR + "/scope").param("scope", "BANK"), OWN_REFUSES, route);
            assertThat(a.getStatus()).as(a.getContentAsString()).isEqualTo(200);
            assertThat(value(a, "var")).as("path=" + route).isEqualTo(value(everyone, "var"));
            assertThat(a.getContentAsString()).doesNotContain(HIDDEN);
        }
    }

    /** What a limited viewer is never told: a count of the trades outside their view, on any route (it moves with another desk's trades). */
    @Test
    void noCountOfTheTradesOutside() throws Exception {
        engineRuns();
        SoftAssertions all = new SoftAssertions();
        for (String role : List.of(YAN, "desk-y-sum", "desk-y-rows")) {
            for (String route : new String[] {null, "engine", "in-tree"}) {
                MockHttpServletResponse a = as(role, get(VAR + "/scope").param("scope", "BANK"), DAY, route);
                if (a.getStatus() != 200) {
                    continue;                                           // the row rule's in-tree refusal
                }
                JsonNode top = json.readTree(a.getContentAsString());
                JsonNode n = top.has("hidden") ? top : top.path("provenance");   // the answer carries them in its provenance block
                all.assertThat(n.path("hidden").asInt(-1)).as(role + ", path=" + route).isZero();
                all.assertThat(n.path("view").asText()).as(role + ", path=" + route).isEqualTo("restricted by node").doesNotContainPattern("[0-9]");
            }
        }
        all.assertAll();
    }

    /**
     * Another desk's node or trade is answered exactly as one the date does not have (the same status, code and words once the asked id is masked),
     * on every route, for a viewer at positions and at aggregate level: a 0 would say the node exists, a refusal that the trade does.
     */
    @Test
    void anotherDesksNodeOrTradeIsAnUnknownOne() throws Exception {
        engineRuns();
        SoftAssertions all = new SoftAssertions();
        String[][] pairs = {{"NODE:MGMT~DESK-X", "NODE:MGMT~DESK-Q"}, {"DESK:DESK-X", "DESK:DESK-Q"}, {"NODE:MGMT~BOOK-1", "NODE:MGMT~BOOK-Q"}, {"TRD:T1", "TRD:TQ"},
                {"DESK:DESK-Y + DESK:DESK-X", "DESK:DESK-Y + DESK:DESK-Q"}};
        for (String role : List.of(YAN, "desk-y-sum")) {
            for (String way : List.of("/scope", "/scope/path", "/scope/contributions")) {
                for (String[] two : pairs) {
                    for (String route : new String[] {null, "engine", "in-tree"}) {
                        MockHttpServletResponse hidden = as(role, get(VAR + way).param("scope", two[0]), DAY, route);
                        MockHttpServletResponse unknown = as(role, get(VAR + way).param("scope", two[1]), DAY, route);
                        String w = role + " " + way + " " + two[0] + " path=" + route;
                        all.assertThat(hidden.getStatus()).as(w).isEqualTo(unknown.getStatus());
                        all.assertThat(masked(hidden.getContentAsString(), two[0])).as(w).isEqualTo(masked(unknown.getContentAsString(), two[1]));
                    }
                }
            }
            MockHttpServletResponse copy = as(role, body(VAR + "/what-if", "{\"scope\": \"BANK\", \"items\": [{\"copyOf\": \"T1\", \"factor\": -1}]}"), DAY, null);
            MockHttpServletResponse none = as(role, body(VAR + "/what-if", "{\"scope\": \"BANK\", \"items\": [{\"copyOf\": \"TQ\", \"factor\": -1}]}"), DAY, null);
            all.assertThat(copy.getStatus()).as(role + ", a copy of another desk's trade").isEqualTo(none.getStatus());
            all.assertThat(masked(copy.getContentAsString(), "T1")).as(role + ", a copy").isEqualTo(masked(none.getContentAsString(), "TQ"));
        }
        all.assertAll();
    }

    /** An answer with the asked scope's ids masked (X for the other desk's, Q for the unknown ones) and what two asks never share left out. */
    private String masked(String text, String scope) throws Exception {
        String out = plain(text);
        for (String id : scope.replaceAll("[A-Z]+:", " ").replace("+", " ").trim().split("\\s+")) {
            String last = id.contains("~") ? id.substring(id.indexOf('~') + 1) : id;
            out = out.replace(id, "<asked>").replace(last, "<asked>");
        }
        return out.replace("DESK-Y + <asked>", "DESK-Y + <asked>");
    }

    /**
     * One member set, one membership hash on both routes (a capture made on one is compared on the other); and a capture of a viewer who sees
     * everything is, to a limited viewer, exactly as one that does not exist, in every form.
     */
    @Test
    void oneMemberHashOnBothRoutesAndNoCaptureOfAWiderViewer() throws Exception {
        engineRuns();
        SoftAssertions all = new SoftAssertions();
        for (String role : List.of(RITA, YAN, "desk-y-sum")) {
            for (String scope : List.of("BANK", "DESK:DESK-Y")) {
                JsonNode engine = json.readTree(as(role, get(VAR + "/scope").param("scope", scope), DAY, "engine").getContentAsString());
                JsonNode inTree = json.readTree(as(role, get(VAR + "/scope").param("scope", scope), DAY, "in-tree").getContentAsString());
                all.assertThat(engine.path("provenance").path("membershipHash").asText()).as(role + " " + scope + ": a hash").isNotEmpty()
                        .isEqualTo(inTree.path("provenance").path("membershipHash").asText());
            }
        }
        String id = json.readTree(as(RITA, body(VAR + "/captures", "{\"scope\": \"BANK\"}"), DAY, null).getContentAsString()).get("id").asText();
        for (String f : List.of("", "/csv?part=components", "/jsonl?part=components")) {
            for (String role : List.of(YAN, "desk-y-sum", "desk-y-rows")) {
                MockHttpServletResponse theirs = as(role, get(VAR + "/captures/" + id + f), DAY, null);
                MockHttpServletResponse none = as(role, get(VAR + "/captures/CAP-NONE" + f), DAY, null);
                all.assertThat(theirs.getStatus()).as(role + " " + f + ": " + theirs.getContentAsString()).isEqualTo(none.getStatus()).isEqualTo(404);
                all.assertThat(theirs.getContentAsString().replace(id, "<id>")).as(role + " " + f).isEqualTo(none.getContentAsString().replace("CAP-NONE", "<id>"));
            }
        }
        MockHttpServletResponse compare = as(YAN, get(VAR + "/compare").param("a", id).param("b", "now"), DAY, null);
        all.assertThat(compare.getStatus()).as("a compare with it: " + compare.getContentAsString()).isEqualTo(404);
        all.assertThat(compare.getContentAsString()).doesNotContain(HIDDEN);
        all.assertThat(json.readTree(as(YAN, get(VAR + "/captures"), DAY, null).getContentAsString()).toString()).as("not listed").doesNotContain(id);
        all.assertAll();
    }

    /**
     * Non-interference: lakes that differ only in the other desk's trades ({@link #TWIN_A}; {@link #TWIN_B} its values moved; {@link #TWIN_C} one trade
     * fewer, ahead of theirs) give a limited viewer byte-equal answers on every route and way, the membership hash included (the date, the data
     * versions and the clock left out), while the viewer who sees everything reads different banks.
     */
    @Test
    void theOtherDesksTradesChangeNothingALimitedViewerReads() throws Exception {
        engineRuns();
        Map<String, Supplier<MockHttpServletRequestBuilder>> asks = new LinkedHashMap<>();
        for (String scope : List.of("BANK", "DESK:DESK-Y", "NODE:MGMT~DESK-X", "TRD:T1", "TRD:T5")) {
            asks.put(scope, () -> get(VAR + "/scope").param("scope", scope));
            asks.put(scope + " path", () -> get(VAR + "/scope/path").param("scope", scope));
            asks.put(scope + " contributions", () -> get(VAR + "/scope/contributions").param("scope", scope));
        }
        asks.put("tree", () -> get(VAR + "/tree"));
        asks.put("history of BANK", () -> get(VAR + "/scope/history").param("scope", "BANK"));
        asks.put("matured of BANK", () -> get(VAR + "/scope/matured").param("scope", "BANK"));
        asks.put("a copy of T1", () -> body(VAR + "/what-if", "{\"scope\": \"BANK\", \"items\": [{\"copyOf\": \"T1\", \"factor\": -1}]}"));
        assertThat(value(as(RITA, get(VAR + "/scope").param("scope", "BANK"), TWIN_A, null), "var"))
                .as("the two lakes differ for who sees everything").isNotEqualTo(value(as(RITA, get(VAR + "/scope").param("scope", "BANK"), TWIN_B, null), "var"));
        assertThat(value(as(RITA, get(VAR + "/scope").param("scope", "BANK"), TWIN_A, null), "var"))     // T1's vector is the first row of TWIN_A only
                .as("T1's row moves the bank for who sees everything").isNotEqualTo(value(as(RITA, get(VAR + "/scope").param("scope", "BANK"), TWIN_C, null), "var"));
        SoftAssertions all = new SoftAssertions();
        for (String role : List.of(YAN, "desk-y-sum", "desk-y-rows")) {
            for (var e : asks.entrySet()) {
                for (String route : new String[] {null, "engine", "in-tree"}) {
                    MockHttpServletResponse a = as(role, e.getValue().get(), TWIN_A, route);
                    for (LocalDate other : List.of(TWIN_B, TWIN_C)) {
                        MockHttpServletResponse b = as(role, e.getValue().get(), other, route);
                        String w = role + " " + e.getKey() + " path=" + route + " on " + (other.equals(TWIN_B) ? "values moved" : "a trade gained");
                        all.assertThat(b.getStatus()).as(w).isEqualTo(a.getStatus());
                        all.assertThat(twin(b.getContentAsString(), other)).as(w).isEqualTo(twin(a.getContentAsString(), TWIN_A));
                    }
                }
            }
        }
        for (String route : new String[] {null, "engine", "in-tree"}) {
            all.assertThat(json.readTree(as(YAN, get(VAR + "/scope").param("scope", "BANK"), TWIN_C, route).getContentAsString()).path("provenance")
                    .path("membershipHash").isTextual()).as("the membership hash is compared, path=" + route).isTrue();
        }
        all.assertAll();
    }

    /** An answer of one twin date with its date, data versions and clock left out. */
    private String twin(String text, LocalDate day) throws Exception {
        String out = plain(text).replace(day.toString(), "<date>");
        if (!out.startsWith("{")) {
            return out;
        }
        JsonNode n = json.readTree(out);
        unversioned(n);
        JsonNode provenance = json.readTree(text).path("provenance");        // kept: none of these may move with the other desk's rows
        if (n instanceof com.fasterxml.jackson.databind.node.ObjectNode o) {
            for (String f : List.of("membershipHash", "hidden", "view")) {
                if (!provenance.path(f).isMissingNode()) {
                    o.set("provenance." + f, provenance.get(f));
                }
            }
        }
        return n.toString();
    }

    private static void unversioned(JsonNode n) {
        if (n instanceof com.fasterxml.jackson.databind.node.ObjectNode o) {
            o.remove(List.of("version", "dataVersion", "versions", "inputs", "vectors", "batchIds", "loadedMs", "builtAt", "openedAt"));
        }
        n.forEach(VarNodeRulesEngineRouteTest::unversioned);
    }

    /** Two people with the same roles share one copy of the date's index (the host's cache, keyed by the visibility signature, not the person). */
    @Test
    void twoPeopleWithTheSameRolesShareOneIndex() throws Exception {
        engineRuns();
        EngineScopeBook one = enginePath.indexAsked(new Principal("yan-1", List.of(YAN)), DAY, "USD");
        EngineScopeBook two = enginePath.indexAsked(new Principal("yan-2", List.of(YAN)), DAY, "USD");
        assertThat(two).isSameAs(one);
        assertThat(enginePath.indexAsked(new Principal("sum-1", List.of("desk-y-sum")), DAY, "USD")).as("other grants: another copy").isNotSameAs(one);
    }

    /**
     * Thirty distinct limited signatures on one date: each is answered (the engine's books and the host's cached indexes sit under the one memory
     * budget, the idle ones dropped first), and the viewer who sees everything is never refused meanwhile.
     */
    @Test
    void thirtyLimitedSignaturesStayUnderTheBudget() throws Exception {
        engineRuns();
        SoftAssertions all = new SoftAssertions();
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < SIGNATURES; i++) {
                MockHttpServletResponse a = as("sig-" + i, get(VAR + "/scope").param("scope", "BANK"), DAY, null);
                all.assertThat(a.getStatus()).as("sig-" + i + ": " + a.getContentAsString()).isEqualTo(200);
                MockHttpServletResponse full = as(RITA, get(VAR + "/scope").param("scope", "BANK"), DAY, null);
                all.assertThat(full.getStatus()).as("everyone, after sig-" + i + ": " + full.getContentAsString()).isEqualTo(200);
            }
        }
        all.assertAll();
    }

    /** The server asks the engine as itself only to build a date ahead and for the official captures: no other caller of the server's door. */
    @Test
    void onlyTheDatesPreparationAndTheOfficialCapturesAskAsTheServer() throws Exception {
        java.util.regex.Pattern asServer = java.util.regex.Pattern.compile("[(,]\\s*EngineVectors\\.SYSTEM\\s*[,)]");
        Map<String, Integer> by = new java.util.TreeMap<>();
        try (Stream<Path> files = Files.walk(Path.of(TestRoots.module(), "src/main/java/com/ash/drishtiplatform/banking"))) {
            for (Path f : files.filter(x -> x.toString().endsWith(".java")).toList()) {
                var m = asServer.matcher(Files.readString(f));
                while (m.find()) {
                    by.merge(f.getFileName().toString(), 1, Integer::sum);
                }
            }
        }
        assertThat(by.keySet()).containsExactlyInAnyOrder("VarEngineAsk.java", "VarOfficial.java");
        String ask = Files.readString(Path.of(TestRoots.module(), "src/main/java/com/ash/drishtiplatform/banking/var/VarEngineAsk.java"));
        java.util.regex.Matcher m = asServer.matcher(ask);
        while (m.find()) {
            int method = ask.lastIndexOf("\n    void ", m.start());
            assertThat(ask.substring(method, ask.indexOf('(', method))).as("the one ask as the server in VarEngineAsk").endsWith("prepareAhead");
        }
    }

    /** Two people at once, one limited and one who sees everything, 200 asks each interleaved: each gets their own answer every time. */
    @Test
    void twoPeopleAtOnceGetTheirOwnAnswers() throws Exception {
        engineRuns();
        String yanOne = plain(as(YAN, get(VAR + "/scope").param("scope", "BANK"), DAY, null).getContentAsString());
        String ritaOne = plain(as(RITA, get(VAR + "/scope").param("scope", "BANK"), DAY, null).getContentAsString());
        assertThat(yanOne).isNotEqualTo(ritaOne);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        try {
            List<java.util.concurrent.Future<String>> wrong = new java.util.ArrayList<>();
            for (int i = 0; i < 400; i++) {
                String role = i % 2 == 0 ? YAN : RITA;
                String expected = i % 2 == 0 ? yanOne : ritaOne;
                wrong.add(pool.submit(() -> {
                    String got = plain(as(role, get(VAR + "/scope").param("scope", "BANK"), DAY, null).getContentAsString());
                    return got.equals(expected) ? null : role + ": " + got;
                }));
            }
            for (var f : wrong) {
                assertThat(f.get(120, java.util.concurrent.TimeUnit.SECONDS)).isNull();
            }
        } finally {
            pool.shutdownNow();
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
    }

    /**
     * Today's answers of the cases the node limits move into the engine (status, code, words, {@code hidden}) on every route, for each kind of
     * viewer, beside a truly unknown node and trade: written to {@code target/var-hidden-cases.tsv}, the "before" of the release notes.
     */
    @Test
    void theHiddenCasesAsAnsweredToday() throws Exception {
        engineRuns();
        Map<String, Supplier<MockHttpServletRequestBuilder>> cases = new LinkedHashMap<>();
        for (String scope : List.of("BANK", "NODE:MGMT~DESK-Y", "NODE:MGMT~DESK-X", "NODE:MGMT~DESK-Q", "DESK:DESK-X", "DESK:DESK-Q", "TRD:T5", "TRD:T1", "TRD:TQ")) {
            cases.put("scope " + scope, () -> get(VAR + "/scope").param("scope", scope));
        }
        cases.put("tree", () -> get(VAR + "/tree"));
        for (String t : List.of("T5", "T1", "TQ")) {
            cases.put("copy of " + t, () -> body(VAR + "/what-if", "{\"scope\": \"BANK\", \"items\": [{\"copyOf\": \"" + t + "\", \"factor\": -1}]}"));
        }
        List<String> lines = new java.util.ArrayList<>(List.of("role\tcase\tdate\tpath\tstatus\tcode\thidden\tview\tvar\tnames DESK-X\twords"));
        for (String role : List.of(RITA, YAN, "desk-y-sum", "trades-y-node", "trades-y")) {
            for (LocalDate day : List.of(DAY, OWN_REFUSES)) {
                for (var e : cases.entrySet()) {
                    if (day.equals(OWN_REFUSES) && !e.getKey().equals("scope BANK")) {
                        continue;
                    }
                    for (String route : new String[] {null, "engine", "in-tree"}) {
                        MockHttpServletResponse a = as(role, e.getValue().get(), day, route);
                        String text = a.getContentAsString();
                        JsonNode n = text.startsWith("{") ? json.readTree(text) : json.createObjectNode();
                        lines.add(String.join("\t", role, e.getKey(), day.equals(DAY) ? "day" : "own-refuses", String.valueOf(route), String.valueOf(a.getStatus()),
                                n.path("code").asText(n.path("error").asText("")), n.path("hidden").asText(""), n.path("view").asText(""),
                                n.path("var").asText(""), String.valueOf(text.contains("DESK-X") || text.contains("Xenon")), n.path("detail").asText(n.path("message").asText("")).replace('\t', ' ').replace('\n', ' ')));
                    }
                }
            }
        }
        Files.write(Path.of(TestRoots.module(), "target", "var-hidden-cases.tsv"), lines);
        assertThat(lines).hasSizeGreaterThan(1);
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
        List<String> asServer = new java.util.ArrayList<>();
        List<String> grants = new java.util.ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of(TestRoots.module(), "src/main/java/com/ash/drishtiplatform/banking"))) {
            for (Path f : files.filter(x -> x.toString().endsWith(".java")).toList()) {
                String source = Files.readString(f);
                if (source.contains(".askAsServer(")) {
                    asServer.add(f.getFileName().toString());           // every row and every node: the server's own asks, in the one door
                }
                if (source.contains(".grants(VarEngineAsk.ENGINE") || source.contains(".grants(ENGINE") || source.contains(".grants(\"market-risk\"")) {
                    grants.add(f.getFileName().toString());             // the person's nodes: read from the kernel's one home, in one place
                }
            }
        }
        assertThat(asServer).containsExactly("VarEngineAsk.java");
        assertThat(grants).containsExactly("VarConfiguration.java");
    }

    /** What names or shows a single trade or position. */
    private static final java.util.regex.Pattern SINGLE = java.util.regex.Pattern.compile("\"(T[1-9]|P1|SEC-[A-D])\"|(TRD|POS):[A-Z0-9]|\\bT[1-9]\\b|\"kind\":\"(position|trade)\"");

    /** The ways that show single trades or positions, of a trade the row rule leaves (T5) and of one it hides (T1). */
    private static Map<String, Supplier<MockHttpServletRequestBuilder>> singles() {
        Map<String, Supplier<MockHttpServletRequestBuilder>> out = new LinkedHashMap<>();
        for (String by : List.of("trade", "position", "attribute:TRADE_ID")) {
            out.put("contributions by " + by, () -> get(VAR + "/scope/contributions").param("scope", "BANK").param("by", by));
        }
        out.put("parametric matrix by trade", () -> get(VAR + "/scope/contributions").param("scope", "BANK").param("by", "trade").param("matrix", "true"));
        out.put("cube detail by trade", () -> body("/api/v1/risk/mr/detail", VIEW.substring(0, VIEW.length() - 1) + ", \"coords\": {\"TRADE\": \"T5\"}}"));
        for (String t : List.of("T5", "T1")) {
            for (String scope : List.of("TRD:" + t, "WHERE:TRADE_ID == '" + t + "'", "BANK - TRD:" + t, "CPTY:" + (t.equals("T5") ? "CP-2" : "CP-1"))) {
                out.put("scope " + scope, () -> get(VAR + "/scope").param("scope", scope));
                out.put("path of " + scope, () -> get(VAR + "/scope/path").param("scope", scope));
            }
            out.put("a copy of " + t, () -> body(VAR + "/what-if", "{\"scope\": \"BANK\", \"items\": [{\"copyOf\": \"" + t + "\", \"factor\": -1}]}"));
        }
        return out;
    }

    /** A row rule on trades or positions alone: the figures of the nodes, by the server's own route, and no single trade or position on any way out. */
    @ParameterizedTest(name = "{0}")
    @org.junit.jupiter.params.provider.ValueSource(strings = {"trades-y", "positions-y", "trades-y-node"})
    void aRowRuleOnSingleTradesOrPositionsLeavesTheFiguresByNode(String role) throws Exception {
        engineRuns();
        SoftAssertions all = new SoftAssertions();
        String whole = role.equals("trades-y-node") ? "DESK:DESK-Y" : "BANK";
        for (String route : new String[] {null, "engine", "in-tree"}) {
            MockHttpServletResponse a = as(role, get(VAR + "/scope").param("scope", "BANK"), DAY, route);
            all.assertThat(value(a, "var")).as("path=" + route).isEqualTo(value(as(RITA, get(VAR + "/scope").param("scope", whole), DAY, "in-tree"), "var"));
            all.assertThat(json.readTree(a.getContentAsString()).path("path").asText()).as("path=" + route).isNotEqualTo("engine");
        }
        for (String desk : List.of("DESK-Y", "DESK-X")) {
            MockHttpServletResponse a = as(role, get(VAR + "/scope").param("scope", "DESK:" + desk), DAY, null);
            if (!role.equals("trades-y-node") || desk.equals("DESK-Y")) {
                all.assertThat(value(a, "var")).as(desk).isEqualTo(value(as(RITA, get(VAR + "/scope").param("scope", "DESK:" + desk), DAY, "in-tree"), "var"));
            }
        }
        for (var e : ways().entrySet()) {
            MockHttpServletResponse a = as(role, e.getValue().get(), DAY, null);
            all.assertThat(a.getStatus()).as(e.getKey() + ": " + a.getContentAsString()).isIn(200, 403);
            all.assertThat(named(a, a.getContentAsString())).as(e.getKey() + ", " + a.getStatus() + ": " + a.getContentAsString()).isEmpty();
        }
        files(all, role);
        closed(all, role);
        all.assertAll();
    }

    /**
     * Node names come from the desks' own records, read by the server: a row rule on them limits the records and leaves VaR as it is. The node levels say
     * which nodes, and so which names, a person gets; of a record nothing but the name comes out. Another desk named in a scope is what no desk is.
     */
    @Test
    void theNodeLevelsSayWhichNamesVarShows() throws Exception {
        engineRuns();
        SoftAssertions all = new SoftAssertions();
        for (String route : new String[] {null, "in-tree"}) {
            all.assertThat(as(RITA, get(VAR + "/tree"), DAY, route).getContentAsString()).as("everyone").contains("Xenon desk", "Yankee desk").doesNotContain("Head\"");
            all.assertThat(as("desk-y-records", get(VAR + "/tree"), DAY, route).getContentAsString()).as("their desk").contains("Yankee desk");
        }
        Map<String, Supplier<MockHttpServletRequestBuilder>> asked = new LinkedHashMap<>(ways());
        for (String q : List.of("desk", "xenon", "book", "LE", "MGMT")) {
            asked.put("the hints of " + q, () -> get(VAR + "/hints").param("q", q));
        }
        asked.put("where they sit", () -> get(VAR + "/scope").param("scope", "BOOK:BOOK-3"));
        asked.put("currencies", () -> get(VAR + "/currencies"));
        asked.put("status", () -> get(VAR + "/status"));
        for (var e : asked.entrySet()) {
            as(RITA, e.getValue().get(), DAY, null);                    // the shared lists are made for somebody who sees everything
            for (String role : List.of(YAN, "desk-y-records")) {
                for (String route : new String[] {null, "in-tree"}) {
                    MockHttpServletResponse a = as(role, e.getValue().get(), DAY, route);
                    all.assertThat(a.getContentAsString() + a.getHeaderNames().stream().map(a::getHeaders).toList()).as(role + ", " + e.getKey() + ", path=" + route)
                            .doesNotContain(HIDDEN);
                }
            }
        }
        for (String way : List.of("/scope", "/scope/path", "/scope/contributions", "/scope/history", "/playground")) {
            for (String[] two : new String[][] {{"DESK:DESK-X", "DESK:DESK-Q"}, {"NODE:MGMT~BOOK-1", "NODE:MGMT~BOOK-Q"}, {"LE:LE-A", "LE:LE-Q"},
                    {"DESK:DESK-Y + DESK:DESK-X", "DESK:DESK-Y + DESK:DESK-Q"}}) {
                for (String route : new String[] {null, "in-tree"}) {
                    MockHttpServletResponse a = as("desk-y-records", get(VAR + way).param("scope", two[0]), DAY, route);
                    MockHttpServletResponse b = as("desk-y-records", get(VAR + way).param("scope", two[1]), DAY, route);
                    all.assertThat(a.getStatus()).as(way + " of " + two[0]).isEqualTo(b.getStatus());
                    all.assertThat(plain(a.getContentAsString())).as(way + " of " + two[0] + ", path=" + route).doesNotContain("Xenon")
                            .isEqualTo(plain(b.getContentAsString()).replace("DESK-Q", "DESK-X").replace("BOOK-Q", "BOOK-1").replace("LE-Q", "LE-A"));
                }
            }
        }
        VarFlightForm flight = new VarFlightForm(svc, views, new EngineVectors(enginePath));
        for (String role : List.of(YAN, "desk-y-records")) {
            Principal p = new Principal(role + "-user", List.of(role));
            for (String measure : List.of("var.scenarios", "var.parts")) {
                for (String[] two : new String[][] {{"BANK", "BANK"}, {"DESK:DESK-X", "DESK:DESK-Q"}, {"LE:LE-A", "LE:LE-Q"}, {"NODE:MGMT~BOOK-1", "NODE:MGMT~BOOK-Q"}}) {
                    java.util.function.Function<String, String> read = scope -> {
                        var ask = new com.ash.drishtiplatform.framework.flight.FlightRequest(com.ash.drishtiplatform.framework.flight.FlightRequest.Form.MEASURE,
                                json.createObjectNode().put("measure", measure).put("scope", scope).put("date", DAY.toString()), 0, false, -1);
                        try (var source = flight.open(p, ask, 0, 1024)) {
                            return source.schema().toJson() + String.join(" ", sent(flight, p, ask));
                        } catch (com.ash.drishtiplatform.api.error.DrishtiException refused) {
                            return String.valueOf(refused.getMessage());
                        }
                    };
                    String none = read.apply(two[1]).replace("DESK-Q", "DESK-X").replace("LE-Q", "LE-A").replace("BOOK-Q", "BOOK-1");
                    for (String text : List.of(read.apply(two[0]), VarEngineAsk.onOwnRoute(new InTreeDate(DAY, "the test asks the server's own route"), () -> read.apply(two[0])))) {
                        if (two[0].equals(two[1])) {
                            all.assertThat(text).as(role + ", Flight " + measure).doesNotContain(HIDDEN);
                        } else {
                            all.assertThat(text).as(role + ", Flight " + measure + " of " + two[0] + ": as one that does not exist").isEqualTo(none);
                        }
                    }
                }
            }
        }
        for (String[] c : new String[][] {{"NODE:MGMT~DIV-M", "Yankee desk"}, {"BANK", "DIV-M"}}) {   // parts: their desk; their division only
            MockHttpServletResponse made = as("desk-y-records", body(VAR + "/captures", "{\"scope\": \"" + c[0] + "\"}"), DAY, null);
            String id = json.readTree(made.getContentAsString()).get("id").asText();
            for (String f : List.of("/captures/" + id, "/captures/" + id + "/csv?part=components", "/captures/" + id + "/jsonl?part=components", "/compare?b=now&a=" + id)) {
                all.assertThat(as("desk-y-records", get(VAR + f), DAY, null).getContentAsString()).as(c[0] + " " + f).contains(c[1]).doesNotContain(HIDDEN);
            }
        }
        all.assertAll();
    }

    /** A capture of a role at aggregate level: its trades are counted, also in one an earlier release wrote with the list; it is no scope and a compare names none. */
    @Test
    void aCaptureInAggregateListsNoTrades() throws Exception {
        engineRuns();
        MockHttpServletResponse made = as("desk-y-sum", body(VAR + "/captures", "{\"scope\": \"DESK:DESK-Y\"}"), DAY, null);
        assertThat(made.getStatus()).as(made.getContentAsString()).isEqualTo(201);
        String id = json.readTree(made.getContentAsString()).get("id").asText();
        JsonNode now = json.readTree(as("desk-y-sum", get(VAR + "/captures/" + id), DAY, null).getContentAsString());
        Map<String, Object> old = json.convertValue(now, new com.fasterxml.jackson.core.type.TypeReference<>() {});
        old.remove(VarCaptures.NO_MEMBERS);
        old.put("members", List.of("T3", "T4", "T5"));                  // as 1.4.0 wrote it
        String before = svc.saved().capture(new Principal("desk-y-sum-user", List.of("desk-y-sum")), old, DAY.toString());
        SoftAssertions all = new SoftAssertions();
        for (String c : List.of(id, before)) {
            for (String f : List.of("", "/csv", "/jsonl")) {
                MockHttpServletResponse a = as("desk-y-sum", get(VAR + "/captures/" + c + f), DAY, null);
                all.assertThat(a.getStatus()).as(c + f).isEqualTo(200);
                all.assertThat(named(a, a.getContentAsString())).as(c + f).isEmpty();
            }
            JsonNode a = json.readTree(as("desk-y-sum", get(VAR + "/captures/" + c), DAY, null).getContentAsString());
            all.assertThat(a.path("memberCount").asInt()).as(c + ": counted").isPositive();
            for (String route : new String[] {null, "in-tree"}) {
                all.assertThat(as("desk-y-sum", get(VAR + "/scope").param("scope", "CAPTURE:" + c), DAY, route).getStatus()).as(c + " as a scope").isIn(400, 403);
                MockHttpServletResponse compare = as("desk-y-sum", get(VAR + "/compare").param("a", c).param("b", "now"), DAY, route);
                all.assertThat(compare.getStatus()).as(compare.getContentAsString()).isEqualTo(200);
                all.assertThat(named(compare, compare.getContentAsString())).as("a compare with now").isEmpty();
            }
        }
        all.assertAll();
        String mine = json.readTree(as(YAN, body(VAR + "/captures", "{\"scope\": \"DESK:DESK-Y\"}"), DAY, null).getContentAsString()).get("id").asText();
        assertThat(json.readTree(as(YAN, get(VAR + "/captures/" + mine), DAY, null).getContentAsString()).get("members")).as("positions level: listed").isNotEmpty();
    }

    /** The single trades and positions an answer names, in its text and in its headers. */
    private static List<String> named(MockHttpServletResponse a, String text) {
        StringBuilder all = new StringBuilder(text);
        a.getHeaderNames().forEach(h -> all.append('\n').append(a.getHeaders(h)));
        return SINGLE.matcher(all).results().map(java.util.regex.MatchResult::group).distinct().toList();
    }

    /** The files: the workbooks, and a capture with its exports. A refusal is as good as a file that names no trade. */
    private void files(SoftAssertions all, String role) throws Exception {
        Map<String, Supplier<MockHttpServletRequestBuilder>> files = new LinkedHashMap<>();
        files.put("playground.xlsx", () -> get(VAR + "/playground.xlsx").param("scope", "BANK").param("count", "all"));
        files.put("sheet.xlsx", () -> body(VAR + "/basket/sheet.xlsx", "{\"op\": [\"+\"], \"DESK\": [\"DESK-Y\"]}"));
        files.put("explain.xlsx", () -> get(VAR + "/explain.xlsx").param("scope", "BANK").param("from", BEFORE.toString()).param("to", DAY.toString()));
        MockHttpServletResponse made = as(role, body(VAR + "/captures", "{\"scope\": \"BANK\"}"), DAY, null);
        all.assertThat(made.getStatus()).as("a capture: " + made.getContentAsString()).isIn(201, 403);
        if (made.getStatus() == 201) {
            String id = json.readTree(made.getContentAsString()).get("id").asText();
            for (String f : List.of("", "/csv", "/jsonl")) {
                files.put("capture" + f, () -> get(VAR + "/captures/" + id + f));
            }
        }
        for (var e : files.entrySet()) {
            var started = mvc.perform(e.getValue().get().param("asOf", DAY.toString()).header("Authorization", "Bearer " + tokens.mint(role + "-user", List.of(role), 300)))
                    .andReturn();
            if (started.getRequest().isAsyncStarted()) {
                started = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(started)).andReturn();
            }
            MockHttpServletResponse a = started.getResponse();
            StringBuilder text = new StringBuilder(e.getKey().endsWith(".xlsx") && a.getStatus() == 200 ? "" : a.getContentAsString());
            if (text.isEmpty()) {
                try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(a.getContentAsByteArray()))) {
                    while (zip.getNextEntry() != null) {
                        text.append(new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                    }
                }
            }
            all.assertThat(a.getStatus()).as(e.getKey()).isIn(200, 403);
            all.assertThat(named(a, text.toString().replaceAll("[a-z]+=\"[A-Z]{1,2}[0-9]+(:[A-Z]{1,2}[0-9]+)?\"", ""))).as(e.getKey() + ", " + a.getStatus()).isEmpty();   // a cell's address (T5) is no trade
        }
    }

    private void closed(SoftAssertions all, String role) throws Exception {
        for (var e : singles().entrySet()) {
            for (String route : new String[] {null, "engine"}) {
                MockHttpServletResponse a = as(role, e.getValue().get(), DAY, route);
                all.assertThat(a.getStatus()).as(e.getKey() + ", path=" + route + ": " + a.getContentAsString()).isEqualTo(403);
                all.assertThat(a.getContentAsString()).as(e.getKey()).contains("row rule");
            }
        }
    }

    /** With a row rule on the vectors as well the engine stays the route: its figures by node as without the rule on trades, and no single trade or position. */
    @Test
    void aRowRuleOnTradesAndOnTheVectorsIsTheEnginesByNode() throws Exception {
        engineRuns();
        SoftAssertions all = new SoftAssertions();
        for (String scope : List.of("BANK", "DESK:DESK-X", "DESK:DESK-Y", "BOOK:BOOK-1")) {
            for (String way : List.of("/scope", "/scope/path")) {
                JsonNode a = json.readTree(as("vectors-trades", get(VAR + way).param("scope", scope), DAY, null).getContentAsString());
                JsonNode b = json.readTree(as("vectors", get(VAR + way).param("scope", scope), DAY, null).getContentAsString());
                all.assertThat(a.path("path").asText()).as(scope + way + ": " + a).isEqualTo("engine");
                all.assertThat(a.get("var")).as(scope + way).isEqualTo(b.get("var"));
                all.assertThat(a.get("es")).as(scope + way).isEqualTo(b.get("es"));
            }
        }
        for (String part : List.of("explain", "explain the number", "explain why")) {
            MockHttpServletResponse a = as("vectors", ways().get(part).get(), DAY, null);
            all.assertThat(a.getStatus()).as(part + " of a scope with a hidden trade: " + a.getContentAsString()).isEqualTo(403);
            all.assertThat(a.getContentAsString()).as(part).contains("row rule").doesNotContain("T1");
        }
        Supplier<MockHttpServletRequestBuilder> book = () -> get(VAR + "/explain.xlsx").param("from", BEFORE.toString()).param("to", DAY.toString());
        MockHttpServletResponse file = as("vectors", book.get().param("scope", "BANK"), DAY, null);
        all.assertThat(file.getStatus()).as("the Explain workbook: " + file.getContentAsString()).isEqualTo(403);
        all.assertThat(file.getContentAsString()).contains("row rule").doesNotContain("T1");
        MockHttpServletResponse theirs = as("vectors", book.get().param("scope", "DESK:DESK-Y"), DAY, null);
        all.assertThat(theirs.getStatus()).as("a scope without a hidden trade: " + theirs.getStatus()).isEqualTo(200);
        all.assertThat(value(as("vectors", get(VAR + "/scope").param("scope", "BANK"), DAY, null), "var")).as("the engine applies the rule on the vectors")
                .isNotEqualTo(value(as(RITA, get(VAR + "/scope").param("scope", "BANK"), DAY, null), "var"));
        for (var e : ways().entrySet()) {
            MockHttpServletResponse a = as("vectors-trades", e.getValue().get(), DAY, null);
            all.assertThat(a.getStatus()).as(e.getKey() + ": " + a.getContentAsString()).isIn(200, 403);
            all.assertThat(named(a, a.getContentAsString())).as(e.getKey() + ", " + a.getStatus() + ": " + a.getContentAsString()).isEmpty();
        }
        files(all, "vectors-trades");
        closed(all, "vectors-trades");
        all.assertAll();
    }

    /** The host's own engine routes know no node rules: administrators only, for a viewer with node rules and for one without. */
    @Test
    void theEnginesOwnAddressAnswersAdministratorsOnly() throws Exception {
        engineRuns();
        String ask = "{\"outputs\": [\"node-var\"], \"params\": {}, \"snapshot\": {\"date\": \"" + DAY + "\"}}";
        for (String role : List.of(YAN, RITA)) {
            for (Supplier<MockHttpServletRequestBuilder> way : List.<Supplier<MockHttpServletRequestBuilder>>of(
                    () -> body("/api/v1/engines/market-risk/output", ask), () -> get("/api/v1/engines/market-risk/outputs/node-var").param("date", DAY.toString()),
                    () -> get("/api/v1/engines/market-risk/outputs/node-var/live").param("date", DAY.toString()))) {
                MockHttpServletResponse a = as(role, way.get(), DAY, null);
                assertThat(a.getStatus()).as(role + ": " + a.getContentAsString()).isEqualTo(403);
                assertThat(a.getContentAsString()).contains("ENG-4003").doesNotContain("\"tables\"", "MGMT~");
            }
        }
        MockHttpServletResponse admin = as("admin", body("/api/v1/engines/market-risk/output", ask), DAY, null);
        assertThat(admin.getStatus()).as(admin.getContentAsString()).isEqualTo(200);
        assertThat(admin.getContentAsString()).contains("MGMT~BANK");
    }

    /** The role of the grid's "none" class: it opens trades and desks, never the VaR kind. */
    static final String NONE = "no-var";

    static Stream<String> gridCells() {
        return com.ash.drishtiplatform.banking.AccessGrid.cells("theAccessGridsVarCells");
    }

    /** The access grid's VaR cells (tests/access/access_grid.tsv), each against this one server: a limited viewer (desk DESK-Y) and a role without the kind. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("gridCells")
    void theAccessGridsVarCells(String cell) throws Exception {
        engineRuns();
        SoftAssertions all = new SoftAssertions();
        switch (cell) {
            case "var.page.none" -> {
                for (String id : List.of("DESK-Y", "BANK")) {
                    com.ash.drishtiplatform.api.EntityDocument page = new com.ash.drishtiplatform.api.EntityDocument(com.ash.drishtiplatform.api.EntityRef.of("desk", id),
                            com.ash.drishtiplatform.api.DataNode.of(Map.of("DESK", id)), new com.ash.drishtiplatform.api.Provenance("t", 1, java.time.Instant.now(), false, DAY));
                    JsonNode f = caller(NONE, null, () -> json.readTree(json.writeValueAsString(figures.augment(page,
                            com.ash.drishtiplatform.api.AsOf.of(DAY)).data().unwrap())).get(VarFigures.FIELD));
                    all.assertThat(f.path("STATUS").asText()).as(id + ": " + f).isEqualTo("unavailable");
                    all.assertThat(f.has("VAR")).as(id).isFalse();
                    all.assertThat(f.path("NOTE").asText()).as(id + ": in words").contains("may not");
                }
            }
            case "var.json-api.none" -> {
                for (var e : ways().entrySet()) {
                    MockHttpServletResponse a = as(NONE, e.getValue().get(), DAY, null);
                    String text = a.getContentAsString();
                    all.assertThat(text).as(e.getKey()).doesNotContain(HIDDEN).doesNotContain("DESK-Y", "\"T5\"", "2026-09-2");
                    if (a.getStatus() == 200) {                                 // a way that names nothing of VaR (the basket's hints) may answer empty
                        all.assertThat(text).as(e.getKey() + ": no figure").doesNotContainPattern("\\d{4,}");
                    } else {
                        all.assertThat(a.getStatus()).as(e.getKey() + ": " + text).isEqualTo(403);
                        all.assertThat(text).as(e.getKey() + ": in words").contains("may not");
                    }
                }
            }
            case "var.file-export.none" -> {
                Map<String, Supplier<MockHttpServletRequestBuilder>> files = new LinkedHashMap<>();
                files.put("playground.xlsx", () -> get(VAR + "/playground.xlsx").param("scope", "BANK").param("count", "all"));
                files.put("sheet.xlsx", () -> body(VAR + "/basket/sheet.xlsx", "{\"op\": [\"+\"], \"DESK\": [\"DESK-Y\"]}"));
                files.put("explain.xlsx", () -> get(VAR + "/explain.xlsx").param("scope", "BANK").param("from", BEFORE.toString()).param("to", DAY.toString()));
                files.put("matrix.csv", () -> get(VAR + "/matrix.csv").param("id", "P1"));
                for (var e : files.entrySet()) {
                    MockHttpServletResponse a = as(NONE, e.getValue().get(), DAY, null);
                    all.assertThat(a.getStatus()).as(e.getKey() + ": " + a.getContentAsString()).isEqualTo(403);
                }
            }
            case "var.print-pdf.limited", "var.print-pdf.none" -> {
                String role = cell.endsWith("none") ? NONE : YAN;
                for (Supplier<MockHttpServletRequestBuilder> way : List.<Supplier<MockHttpServletRequestBuilder>>of(() -> get(VAR + "/reports"),
                        () -> post(VAR + "/reports/annual-report-var/runs").param("period", BEFORE + ".." + DAY),
                        () -> get(VAR + "/reports/annual-report-var/runs/" + BEFORE + ".." + DAY),
                        () -> get(VAR + "/reports/annual-report-var/runs/" + BEFORE + ".." + DAY + "/file").param("format", "pdf"),
                        () -> get(VAR + "/reports/annual-report-var/runs/" + BEFORE + ".." + DAY + "/file").param("format", "pdf").param("draft", "true"),
                        () -> get(VAR + "/reports/annual-report-var/runs/" + BEFORE + ".." + DAY + "/file").param("format", "csv"))) {
                    MockHttpServletResponse a = as(role, way.get(), DAY, null);
                    all.assertThat(a.getStatus()).as(role + ": " + a.getContentAsString()).isEqualTo(403);
                    all.assertThat(a.getContentAsString()).doesNotContain(HIDDEN).doesNotContain("%PDF");
                }
            }
            case "var.live-stream.limited" -> {
                MockHttpServletResponse a = as(YAN, body("/api/v1/pivot/live", VIEW), DAY, null);
                all.assertThat(a.getStatus()).as("a live pivot: " + a.getContentAsString()).isIn(200, 403);
                all.assertThat(a.getContentAsString()).doesNotContain(HIDDEN);
                Principal yan = new Principal("desk-y-user", List.of(YAN));
                var live = new com.ash.drishtiplatform.framework.flight.FlightRequest(com.ash.drishtiplatform.framework.flight.FlightRequest.Form.MEASURE,
                        json.createObjectNode().put("measure", "var.scenarios").put("scope", "BANK").put("date", DAY.toString()), 0, true, -1);
                double desk = value(as(RITA, get(VAR + "/scope").param("scope", "DESK:DESK-Y"), DAY, null), "var");
                all.assertThat(new VarFlightForm(svc, views, new EngineVectors(enginePath)).subscribe(yan, live, 0, 1024).schema().getCustomMetadata()
                        .get("drishti.var")).as("the live Flight stream").isEqualTo(Double.toString(desk));
            }
            case "var.live-stream.none" -> {
                MockHttpServletResponse a = as(NONE, body("/api/v1/pivot/live", VIEW), DAY, null);
                all.assertThat(a.getStatus()).as("a live pivot: " + a.getContentAsString()).isEqualTo(403);
                var live = new com.ash.drishtiplatform.framework.flight.FlightRequest(com.ash.drishtiplatform.framework.flight.FlightRequest.Form.MEASURE,
                        json.createObjectNode().put("measure", "var.scenarios").put("scope", "BANK").put("date", DAY.toString()), 0, true, -1);
                VarFlightForm flight = new VarFlightForm(svc, views, new EngineVectors(enginePath));
                all.assertThatThrownBy(() -> flight.subscribe(new Principal("no-var-user", List.of(NONE)), live, 0, 1024)).as("the live Flight stream")
                        .hasMessageContaining("may not");
            }
            case "var.flight.none" -> {
                VarFlightForm flight = new VarFlightForm(svc, views, new EngineVectors(enginePath));
                Principal none = new Principal("no-var-user", List.of(NONE));
                for (String measure : List.of("var.scenarios", "var.parts")) {
                    var ask = new com.ash.drishtiplatform.framework.flight.FlightRequest(com.ash.drishtiplatform.framework.flight.FlightRequest.Form.MEASURE,
                            json.createObjectNode().put("measure", measure).put("scope", "BANK").put("date", DAY.toString()), 0, false, -1);
                    all.assertThatThrownBy(() -> sent(flight, none, ask)).as(measure).hasMessageContaining("may not");
                }
            }
            case "var.ask-ai.limited", "var.ask-ai.none" -> {
                String role = cell.endsWith("none") ? NONE : YAN;
                double other = value(as(RITA, get(VAR + "/scope").param("scope", "DESK:DESK-X"), DAY, null), "var");
                double mine = value(as(RITA, get(VAR + "/scope").param("scope", "DESK:DESK-Y"), DAY, null), "var");
                for (String id : List.of("DESK-X", "DESK-Y")) {           // what Ask hands the model: the asker's own page explanation (AskService)
                    MockHttpServletResponse a = as(role, get("/api/v1/views/desk/" + id + "/explain"), DAY, null);
                    String text = a.getContentAsString();
                    all.assertThat(a.getStatus()).as(id + ": " + text).isIn(200, 403);
                    all.assertThat(text).as(id).doesNotContain(digits(other));
                    if (role.equals(NONE)) {
                        all.assertThat(text).as(id).doesNotContain(digits(mine));
                    }
                }
            }
            case "var.official.limited" -> {                                    // another person's capture of the whole bank, read by the limited viewer
                MockHttpServletResponse made = as(RITA, body(VAR + "/captures", "{\"scope\": \"BANK\"}"), DAY, null);
                all.assertThat(made.getStatus()).as(made.getContentAsString()).isEqualTo(201);
                String id = json.readTree(made.getContentAsString()).get("id").asText();
                for (String way : List.of("/captures/" + id, "/captures/" + id + "/csv", "/captures/" + id + "/jsonl", "/compare?b=now&a=" + id, "/captures", "/official")) {
                    MockHttpServletResponse a = as(YAN, get(VAR + way), DAY, null);
                    all.assertThat(a.getStatus()).as(way + ": " + a.getContentAsString()).isIn(200, 403, 404);
                    all.assertThat(a.getContentAsString()).as(way).doesNotContain(HIDDEN);
                }
            }
            case "var.official.none" -> {
                MockHttpServletResponse made = as(RITA, body(VAR + "/captures", "{\"scope\": \"BANK\"}"), DAY, null);
                String id = json.readTree(made.getContentAsString()).get("id").asText();
                all.assertThat(as(NONE, body(VAR + "/captures", "{\"scope\": \"BANK\"}"), DAY, null).getStatus()).as("a capture").isEqualTo(403);
                for (String way : List.of("/captures", "/captures/" + id, "/captures/" + id + "/csv", "/captures/" + id + "/jsonl", "/compare?b=now&a=" + id, "/official")) {
                    MockHttpServletResponse a = as(NONE, get(VAR + way), DAY, null);
                    all.assertThat(a.getStatus()).as(way + ": " + a.getContentAsString()).isEqualTo(403);
                }
            }
            default -> throw new AssertionError("the grid names a VaR cell this test has no check for: " + cell);
        }
        all.assertAll();
    }

    static Stream<String> frtbCells() {
        return com.ash.drishtiplatform.banking.AccessGrid.cells("theAccessGridsFrtbCells");
    }

    private static final String FRTB = "/api/v1/risk/frtb";
    /** FRTB's names outside desk DESK-Y: the trades T1 to T4, their desk and books. */
    private static final String[] FRTB_HIDDEN = {"\"T1\"", "\"T2\"", "\"T3\"", "\"T4\"", "SENS-T1", "SENS-T2", "SENS-T3", "SENS-T4", "DESK-X", "BOOK-1", "BOOK-2"};

    /** The ways FRTB figures leave over HTTP: what the FRTB page draws (the playground) and the API beside it. */
    private static Map<String, Supplier<MockHttpServletRequestBuilder>> frtbWays(boolean page) {
        Map<String, Supplier<MockHttpServletRequestBuilder>> out = new LinkedHashMap<>();
        out.put("playground", () -> get(FRTB + "/playground").param("scope", "BANK"));
        if (page) {
            return out;
        }
        out.put("capital", () -> get(FRTB + "/sa").param("scope", "BANK"));
        out.put("capital of desk X", () -> get(FRTB + "/sa").param("scope", "DESK:DESK-X"));
        out.put("steps", () -> get(FRTB + "/sa/explain").param("scope", "BANK").param("class", "GIRR"));
        for (String by : List.of("DESK", "TT_BOOK", "LEGAL_ENTITY")) {
            out.put("parts by " + by, () -> get(FRTB + "/sa/contributions").param("scope", "BANK").param("by", by));
            out.put("sensitivities by " + by, () -> get("/api/v1/risk/sensitivities").param("scope", "BANK").param("by", by));
        }
        return out;
    }

    /** The roles of the grid's FRTB cells: their class, and whether FRTB answers them at all. */
    private static final Map<String, Boolean> FRTB_LIMITED = new LinkedHashMap<>(Map.of(YAN, true, "trades-y", false, "sens-y", false, "masked", true));

    /** The access grid's FRTB cells, on this server's VaR book and five sensitivity records of the trades T1 to T5 (frtb-files). */
    @ParameterizedTest(name = "{0}")
    @MethodSource("frtbCells")
    void theAccessGridsFrtbCells(String cell) throws Exception {
        engineRuns();
        SoftAssertions all = new SoftAssertions();
        JsonNode mine = json.readTree(as(RITA, get(FRTB + "/sa").param("scope", "DESK:DESK-Y"), DAY, null).getContentAsString());
        JsonNode bank = json.readTree(as(RITA, get(FRTB + "/sa").param("scope", "BANK"), DAY, null).getContentAsString());
        assertThat(bank.path("total").asDouble()).as("FRTB has figures here: " + bank).isNotEqualTo(mine.path("total").asDouble());
        String way = cell.split("\\.")[1];
        boolean none = cell.endsWith(".none");
        switch (way) {
            case "page", "json-api" -> {
                for (var e : frtbWays(way.equals("page")).entrySet()) {
                    if (none) {
                        MockHttpServletResponse a = as(NONE, e.getValue().get(), DAY, null);
                        all.assertThat(a.getStatus()).as(e.getKey() + ": " + a.getContentAsString()).isEqualTo(403);
                        continue;
                    }
                    for (var r : FRTB_LIMITED.entrySet()) {
                        MockHttpServletResponse a = as(r.getKey(), e.getValue().get(), DAY, null);
                        String text = a.getContentAsString();
                        all.assertThat(a.getStatus()).as(r.getKey() + ", " + e.getKey() + ": " + text).isEqualTo(r.getValue() ? 200 : 403);
                        if (r.getKey().equals(YAN) && e.getKey().equals("capital of desk X")) {      // a desk outside their view: nothing of it
                            all.assertThat(json.readTree(text).path("total").asDouble()).as("desk X for them").isZero();
                        } else if (r.getKey().equals(YAN)) {
                            all.assertThat(text).as(r.getKey() + ", " + e.getKey()).doesNotContain(FRTB_HIDDEN);
                            if (e.getKey().equals("capital")) {
                                all.assertThat(json.readTree(text).path("total").asDouble()).as("their bank is their desk").isEqualTo(mine.path("total").asDouble());
                            }
                        }
                        if (r.getKey().equals("masked")) {
                            all.assertThat(text).as(r.getKey() + ", " + e.getKey()).doesNotContain("LE-A", "LE-B");
                        }
                    }
                }
            }
            case "file-export" -> {
                Supplier<MockHttpServletRequestBuilder> book = () -> get(FRTB + "/playground.xlsx").param("scope", "BANK").param("saveRecipe", "false");
                for (String role : none ? List.of(NONE) : List.copyOf(FRTB_LIMITED.keySet())) {
                    var started = mvc.perform(book.get().param("asOf", DAY.toString()).header("Authorization", "Bearer " + tokens.mint(role + "-user", List.of(role), 300)))
                            .andReturn();
                    if (started.getRequest().isAsyncStarted()) {
                        started = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(started)).andReturn();
                    }
                    MockHttpServletResponse a = started.getResponse();
                    boolean answered = !none && FRTB_LIMITED.get(role);
                    all.assertThat(a.getStatus()).as(role + ": " + (a.getStatus() == 200 ? "" : a.getContentAsString())).isEqualTo(answered ? 200 : 403);
                    if (a.getStatus() == 200) {
                        StringBuilder text = new StringBuilder();
                        try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(a.getContentAsByteArray()))) {
                            while (zip.getNextEntry() != null) {
                                text.append(new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                            }
                        }
                        all.assertThat(text.toString()).as(role + ": the workbook").doesNotContain(role.equals(YAN) ? FRTB_HIDDEN : new String[] {"LE-A", "LE-B"});
                    }
                }
            }
            case "ask-ai" -> {                                                  // Ask about a sensitivity record: the asker must open its kind in full first
                for (String role : none ? List.of(NONE) : List.of("sens-y")) {
                    for (String id : List.of("SENS-T1", "SENS-T5")) {
                        MockHttpServletResponse a = as(role, body("/api/v1/views/position-sensitivity/" + id + "/ask", "{\"question\": \"What is the largest sensitivity?\"}"), DAY, null);
                        all.assertThat(a.getStatus()).as(role + " " + id + ": " + a.getContentAsString()).isEqualTo(403);
                        all.assertThat(a.getContentAsString()).doesNotContain("IR/CURVE");
                    }
                }
                if (!none) {
                    MockHttpServletResponse a = as("masked", get("/api/v1/views/position-sensitivity/SENS-T1/explain"), DAY, null);
                    all.assertThat(a.getStatus()).as("masked: " + a.getContentAsString()).isIn(200, 404);
                    all.assertThat(a.getContentAsString()).as("masked: what Ask would read").doesNotContain("LE-A");
                }
            }
            default -> throw new AssertionError("the grid names an FRTB cell this test has no check for: " + cell);
        }
        all.assertAll();
    }

    /** A figure's whole units as text (a figure under 1,000 is never looked for: too likely to stand for something else). */
    private static String[] digits(double v) {
        long n = (long) Math.abs(v);
        return n < 1000 ? new String[] {"\u0000"} : new String[] {Long.toString(n), String.format(java.util.Locale.ROOT, "%,d", n)};
    }
}
