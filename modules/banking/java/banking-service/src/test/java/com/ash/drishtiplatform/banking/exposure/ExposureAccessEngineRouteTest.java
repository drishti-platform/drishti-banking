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

import com.ash.drishtiplatform.banking.SiteFiles;
import com.ash.drishtiplatform.banking.official.RiskEngineJars;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.framework.server.security.TokenVerifier;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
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
 * Who sees what of the exposure on the shipped route (EXPOSURE_GUIDE.md section 9), with Drishti Risk's own ccr engine in the server: a viewer
 * limited to one counterparty by {@code drishti.ccr.exposure.access} gets on every way out the figures the server's own route gives them, with no
 * path, {@code path=engine} and {@code path=in-tree}, and no name, figure or count of the other counterparty. Every way is asked by a viewer who sees
 * everything first, so that the caches hold their answers when the limited one asks.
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
        "drishti.security.roles.alfa.kinds[0]=*", "drishti.security.roles.alfa.raw=true", "drishti.ccr.exposure.access.alfa[CP-ALFA]=trades",
        "drishti.security.roles.alfa-sums.kinds[0]=*", "drishti.security.roles.alfa-sums.raw=true", "drishti.ccr.exposure.access.alfa-sums[CP-ALFA]=aggregate",
        "drishti.security.roles.alfa-masked.kinds[0]=*", "drishti.security.roles.alfa-masked.raw=false", "drishti.ccr.exposure.access.alfa-masked[CP-ALFA]=trades",
        "drishti.security.roles.curves.kinds[0]=curve",
        "drishti.security.roles.pages-only.kinds[0]=counterparty", "drishti.security.roles.pages-only.kinds[1]=netting-set", "drishti.security.roles.pages-only.raw=true",
        "drishti.security.roles.one-set.kinds[0]=*", "drishti.security.roles.one-set.raw=true", "drishti.ccr.exposure.access.one-set[NS-ALFA1]=trades",
        "drishti.security.roles.alfa-none.kinds[0]=*", "drishti.security.roles.alfa-none.raw=true", "drishti.ccr.exposure.access.alfa-none[CP-ALFA]=trades",
        "drishti.ccr.exposure.access.alfa-none[CP-BETA]=none",
        "drishti.security.roles.alfa-records.kinds[0]=*", "drishti.security.roles.alfa-records.raw=true", "drishti.ccr.exposure.access.alfa-records[CP-ALFA]=trades",
        "drishti.security.roles.alfa-records.rows.counterparty=COUNTERPARTY_ID = 'CP-OTHER'", "drishti.security.roles.alfa-records.rows.counterparty-group=GROUP_ID = 'GRP-2'",
        "drishti.security.roles.mixed.kinds[0]=*", "drishti.security.roles.mixed.raw=true", "drishti.ccr.exposure.access.mixed[CP-ALFA]=trades",
        "drishti.ccr.exposure.access.mixed[CP-BETA]=aggregate",
        "drishti.security.roles.nothing.kinds[0]=*", "drishti.security.roles.nothing.raw=true", "drishti.ccr.exposure.access.nothing[CP-BETA]=none",
        "drishti.security.roles.alfa-closed.kinds=exposure-path,simulation-run,netting-set,csa,collateral-balance,trade-valuation,counterparty,counterparty-group,credit-limit",
        "drishti.security.roles.alfa-closed.raw=true", "drishti.ccr.exposure.access.alfa-closed[CP-ALFA]=trades",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import({PinnedBusinessDate.class, SaCcrStandIn.class})
class ExposureAccessEngineRouteTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("exposure-pre-deal-api");
    }

    /** The server's today (PinnedBusinessDate): the Homes read it and no other date. */
    private static final LocalDate DAY = LocalDate.of(2026, 10, 2);
    private static final String EXP = "/api/v1/risk/exposure";
    private static final String EVERYONE = "risk";
    private static final List<String> LIMITED = List.of("alfa", "alfa-sums", "alfa-masked", "alfa-none", "alfa-records");
    /** No path, and both paths named. */
    private static final String[] ROUTES = {null, "engine", "in-tree"};
    /** Every id and name of the counterparty outside the limited roles' view holds one of these. */
    private static final List<String> HIDDEN = List.of("BETA", "Beta");

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "exposure-access-engine-" + System.nanoTime())).toAbsolutePath();
        write(lake);
        r.add("test-connectors.ccr-lake.root", lake::toString);
        r.add("drishti.ccr.exposure.official.root", lake::toString);
        Path engines = RiskEngineJars.folder("ccr");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    /**
     * Two counterparties of one legal entity and one connected group, on one run: CP-ALFA with the sets and trades of the hand-made lake
     * ({@link ExposureLakeFixture}), CP-BETA with two sets of other amounts and a third the run does not cover; a credit limit each.
     */
    static void write(Path lake) throws Exception {
        ExposureLakeFixture.write(lake, DAY, 1, null, true);             // the run's record and its grid
        Path work = lake.resolve("_work");
        String run = "XR-" + DAY + "-01";
        String batch = "XB-" + DAY + "-01";
        double m = ExposureLakeFixture.M;
        List<Map<String, Object>> rows = new ArrayList<>();
        double[] none = new double[ExposureLakeFixture.P];
        for (int k = 0; k < 6; k++) {
            int i = k / 2;
            boolean primary = k % 2 == 1;
            double[] a = primary ? ExposureLakeFixture.A[i] : ExposureLakeFixture.L[i];
            double[] b = primary ? ExposureLakeFixture.B[i] : none;
            double[] c = primary ? ExposureLakeFixture.C[i] : none;
            rows.add(trade(run, batch, "ALFA-A", "NS-ALFA1", "CP-ALFA", "DESK-ALFA", k, ExposureLakeFixture.scale(a, m)));
            rows.add(trade(run, batch, "ALFA-B", "NS-ALFA1", "CP-ALFA", "DESK-ALFA", k, ExposureLakeFixture.scale(b, m)));
            rows.add(trade(run, batch, "ALFA-C", "NS-ALFA2", "CP-ALFA", "DESK-ALFA", k, ExposureLakeFixture.scale(c, m)));
            rows.add(trade(run, batch, "BETA-D", "NS-BETA1", "CP-BETA", "DESK-BETA", k, ExposureLakeFixture.scale(a, 7.31 * m)));
            rows.add(trade(run, batch, "BETA-E", "NS-BETA2", "CP-BETA", "DESK-BETA", k, ExposureLakeFixture.scale(c, 5.17 * m)));
        }
        ExposureLakeFixture.table(lake, work, "exposure-path", "PATH_ROW_ID", rows, List.of("TRADE_ID", "NETTING_SET", "COUNTERPARTY", "LEGAL_ENTITY", "DESK",
                "TT_BOOK", "ASSET_CLASS", "PRODUCT", "SOURCE_SYSTEM", "MATURITY_DATE", "NOTIONAL", "GRID_INDEX", "GRID_DATE", "RUN_ID", "BATCH_ID", "STATUS"), "MTM");
        ExposureLakeFixture.table(lake, work, "netting-set", "NETTING_SET_ID", List.of(
                ExposureLakeFixture.set(DAY, "NS-ALFA1", "CP-ALFA", "LE-A", "CSA-1", "COLL-X", List.of(ExposureLakeFixture.member("ALFA-A", 0.21 * m),
                        ExposureLakeFixture.member("ALFA-B", 0.13 * m))),
                ExposureLakeFixture.set(DAY, "NS-ALFA2", "CP-ALFA", "LE-A", null, null, List.of(ExposureLakeFixture.member("ALFA-C", 0.4 * m))),
                ExposureLakeFixture.set(DAY, "NS-BETA1", "CP-BETA", "LE-A", null, null, List.of(ExposureLakeFixture.member("BETA-D", 3.19 * m))),
                ExposureLakeFixture.set(DAY, "NS-BETA2", "CP-BETA", "LE-A", null, null, List.of(ExposureLakeFixture.member("BETA-E", 2.23 * m))),
                ExposureLakeFixture.set(DAY, "NS-BETA3", "CP-BETA", "LE-A", null, null, List.of(ExposureLakeFixture.member("BETA-F", 1.57 * m)))), List.of(), null);
        ExposureLakeFixture.table(lake, work, "counterparty", "COUNTERPARTY_ID", List.of(Map.of("COUNTERPARTY_ID", "CP-ALFA", "BUSINESS_DATE", DAY.toString(),
                "NAME", "Alpha Fund"), Map.of("COUNTERPARTY_ID", "CP-BETA", "BUSINESS_DATE", DAY.toString(), "NAME", "Beta Bank")), List.of(), null);
        ExposureLakeFixture.table(lake, work, "counterparty-group", "GROUP_ID", List.of(Map.of("GROUP_ID", "GRP-1", "BUSINESS_DATE", DAY.toString(), "MEMBERS",
                List.of(Map.of("ID", "CP-ALFA"), Map.of("ID", "CP-BETA")))), List.of(), null);
        ExposureLakeFixture.table(lake, work, "credit-limit", "LIMIT_ID", List.of(limit("LIM-ALFA", "CP-ALFA", 3.2 * m), limit("LIM-BETA", "CP-BETA", 61.7 * m)),
                List.of(), null);
    }

    private static Map<String, Object> trade(String run, String batch, String id, String set, String cp, String desk, int k, double[] mtm) {
        return ExposureLakeFixture.path(DAY, run, batch, id, set, cp, "LE-A", desk, desk.replace("DESK", "BOOK"), k, mtm);
    }

    private static Map<String, Object> limit(String id, String cp, double amount) {
        return Map.of("LIMIT_ID", id, "BUSINESS_DATE", DAY.toString(), "COUNTERPARTY", cp, "MEASURE", "PFE 95", "LIMIT", amount, "BUCKETS",
                List.of(Map.of("BUCKET", "3M-1Y", "LIMIT", amount * 1.5)));
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired com.ash.drishtiplatform.framework.packs.ConnectorFiles connectors;
    @Autowired com.ash.drishtiplatform.framework.server.connectors.ConnectorManager manager;
    @Autowired ExposureHomeMeasures home;
    @Autowired ExposureEnginePath enginePath;
    @Autowired ExposureService service;
    @Autowired ExposureFigures figures;
    @Autowired com.ash.drishtiplatform.framework.server.flight.ServerFlightBackend flight;
    final ObjectMapper json = new ObjectMapper();

    private MockHttpServletResponse as(String role, MockHttpServletRequestBuilder request, String route) throws Exception {
        MockHttpServletRequestBuilder r = request.param("asOf", DAY.toString()).header("Authorization", "Bearer " + tokens.mint(role + "-user", List.of(role), 300));
        return mvc.perform(route == null ? r : r.param("path", route)).andReturn().getResponse();
    }

    private static MockHttpServletRequestBuilder body(String path, String text) {
        return post(path).contentType("application/json").content(text);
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

    /** Every way an exposure figure leaves the server over HTTP with a path of its own; the Python SDK and the MCP tools call these. */
    static Map<String, Supplier<MockHttpServletRequestBuilder>> ways() {
        Map<String, Supplier<MockHttpServletRequestBuilder>> out = new LinkedHashMap<>();
        for (String s : List.of("BANK", "LE:LE-A", "GROUP:GRP-1", "CPTY:CP-ALFA", "NSET:NS-ALFA1", "NSET:NS-ALFA2", "TRD:ALFA-A")) {
            out.put("summary of " + s, () -> get(EXP + "/scope").param("scope", s));
            out.put("summary in words of " + s, () -> get(EXP + "/scopes/" + s));
            out.put("profile of " + s, () -> get(EXP + "/scope/profile").param("scope", s));
            out.put("profile, every grid date, of " + s, () -> get(EXP + "/scope/profile").param("scope", s).param("dates", "all"));
            out.put("profile file of " + s, () -> get(EXP + "/scope/profile").param("scope", s).param("format", "csv"));
            out.put("profile lines of " + s, () -> get(EXP + "/scope/profile").param("scope", s).param("format", "jsonl"));
            out.put("distribution of " + s, () -> get(EXP + "/scope/distribution").param("scope", s).param("bands", "true"));
            for (String by : List.of("child", "netting-set", "counterparty", "legal-entity", "trade", "asset")) {
                out.put("parts by " + by + " of " + s, () -> get(EXP + "/scope/contributions").param("scope", s).param("by", by));
            }
            out.put("trades' lines of " + s, () -> get(EXP + "/scope/contributions").param("scope", s).param("by", "trade").param("figure", "EE")
                    .param("alone", "true").param("profile", "true"));
            out.put("what-if, a new trade, in " + s, () -> body(EXP + "/what-if", "{\"scope\": \"" + s + "\", \"method\": \"addon\", \"candidates\": "
                    + "[{\"tradeId\": \"NEW\", \"assetClass\": \"FX\", \"notional\": 10000000, \"maturityDate\": \"2027-10-02\", \"mtm\": 0}]}"));
            out.put("what-if, a copy of their trade, in " + s, () -> body(EXP + "/what-if", "{\"scope\": \"" + s + "\", \"method\": \"paths\", \"candidates\": "
                    + "[{\"tradeId\": \"NEW\", \"paths\": {\"copyOf\": \"ALFA-B\", \"factor\": 2}}]}"));
        }
        out.put("another confidence", () -> get(EXP + "/scope").param("scope", "BANK").param("q", "0.75"));
        out.put("no collateral", () -> get(EXP + "/scope").param("scope", "BANK").param("collateral", "none"));
        out.put("tree", () -> get(EXP + "/tree"));
        out.put("tree at another confidence", () -> get(EXP + "/tree").param("q", "0.75"));
        out.put("pre-deal, their trade", () -> body(EXP + "/predeal", "{\"command\": \"PREDEAL CP-ALFA LIKE ALFA-A\"}"));
        out.put("pre-deal, a new trade", () -> body(EXP + "/predeal", "{\"command\": \"PREDEAL CP-ALFA RATES 10M 5Y\"}"));
        out.put("official record", () -> get(EXP + "/official"));
        out.put("captures", () -> get(EXP + "/captures"));
        return out;
    }

    /** The same ways asked for another counterparty by name: {@code BETA}, the one they may not see, or {@code GAMA}, one the date does not hold. */
    static Map<String, Supplier<MockHttpServletRequestBuilder>> others(String b) {
        Map<String, Supplier<MockHttpServletRequestBuilder>> out = new LinkedHashMap<>();
        for (String t : List.of("CPTY:CP-BETA", "NSET:NS-BETA1", "NSET:NS-BETA3", "TRD:BETA-D", "DESK:DESK-BETA")) {
            String s = t.replace("BETA", b);
            out.put("summary of " + t, () -> get(EXP + "/scope").param("scope", s));
            out.put("profile file of " + t, () -> get(EXP + "/scope/profile").param("scope", s).param("format", "csv"));
            out.put("distribution of " + t, () -> get(EXP + "/scope/distribution").param("scope", s));
            out.put("parts by trade of " + t, () -> get(EXP + "/scope/contributions").param("scope", s).param("by", "trade"));
            out.put("what-if in " + t, () -> body(EXP + "/what-if", "{\"scope\": \"" + s + "\", \"method\": \"addon\", \"candidates\": "
                    + "[{\"tradeId\": \"NEW\", \"assetClass\": \"FX\", \"notional\": 10000000, \"maturityDate\": \"2027-10-02\", \"mtm\": 0}]}"));
        }
        out.put("what-if, a copy of the other's trade", () -> body(EXP + "/what-if", "{\"scope\": \"CPTY:CP-ALFA\", \"method\": \"paths\", \"candidates\": "
                + "[{\"tradeId\": \"NEW\", \"paths\": {\"copyOf\": \"BETA-D\"}}]}".replace("BETA", b)));
        out.put("pre-deal with the other", () -> body(EXP + "/predeal", "{\"command\": \"PREDEAL CP-BETA LIKE BETA-D\"}".replace("BETA", b)));
        out.put("pre-deal with the other, a new trade", () -> body(EXP + "/predeal", "{\"command\": \"PREDEAL CP-BETA RATES 10M 5Y\"}".replace("BETA", b)));
        out.put("pre-deal like the other's trade", () -> body(EXP + "/predeal", "{\"command\": \"PREDEAL CP-ALFA LIKE BETA-D\"}".replace("BETA", b)));
        return out;
    }

    /** What tells the two routes' answers of one viewer apart, whoever asks: who answered, when and from what; the exact doubles beside the whole units. */
    private static final Set<String> ROUTE = Set.of("path", "provenance", "computedAt", "checkId", "engine", "note", "figuresFrom");
    /**
     * Where the two routes' answers differ in form for a viewer who sees everything too: a count and a mean one route leaves out, a trade's label, the
     * wording of a pre-deal check's reasons. None of them is a figure of the exposure; every other key is compared.
     */
    private static final java.util.regex.Pattern FORM = java.util.regex.Pattern.compile("/trades|/collateral/atPeak/collateralMean|/label|/reason|/reasons/.*");

    private Map<String, String> figures(MockHttpServletResponse a) throws Exception {
        Map<String, String> out = new TreeMap<>();
        String text = a.getContentAsString();
        if (!text.startsWith("{") && !text.startsWith("[")) {
            out.put("", text);
        } else if (a.getContentType() != null && a.getContentType().contains("json") && !a.getContentType().contains("jsonl") && !a.getContentType().contains("ndjson")) {
            walk("", json.readTree(text), out);
        } else {
            out.put("", text);
        }
        return out;
    }

    private static void walk(String at, JsonNode n, Map<String, String> out) {
        if (n.isObject()) {
            n.fields().forEachRemaining(f -> {
                if (!ROUTE.contains(f.getKey()) && !f.getKey().endsWith("Exact")) {
                    walk(at + "/" + f.getKey(), f.getValue(), out);
                }
            });
        } else if (n.isArray()) {
            out.put(at + "/size", String.valueOf(n.size()));
            for (int i = 0; i < n.size(); i++) {
                walk(at + "/" + i, n.get(i), out);
            }
        } else if (n.isNumber()) {
            out.put(at, java.math.BigDecimal.valueOf(n.asDouble()).setScale(6, java.math.RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString());
        } else if (!n.isNull()) {
            out.put(at, n.asText());
        }
    }

    /** A data version as a member's whole value, {@code "<store or file>=<16 hex characters>"}: its checksum is sometimes all digits and is no amount. */
    private static final java.util.regex.Pattern VERSION = java.util.regex.Pattern.compile("(?<=:)\"[\\w./-]+=[0-9a-f]{16}\"(?=[,}])");

    /** The amounts an answer holds, in whole units; small numbers are counts, shares and times every answer may hold. */
    private static Set<String> amounts(String text) {
        Set<String> out = new TreeSet<>();
        var m = java.util.regex.Pattern.compile("(?<![\\w.-])-?\\d{5,}(?![\\w-])").matcher(VERSION.matcher(text).replaceAll("\"\""));
        while (m.find()) {
            out.add(m.group().replace("-", ""));
        }
        return out;
    }

    /** Only a data version is left out: the same digits anywhere else, and an amount beside a version, are found. */
    @Test
    void anAmountIsFoundEverywhereButInADataVersion() {
        assertThat(amounts("{\"collateral-balance\":\"ccr-lake=0622633495434245\",\"f\":\"a/b.csv=1234567890123456\"}")).isEmpty();
        String digits = "0622633495434245";
        for (String text : List.of("{\"v\":" + digits + "}", "{\"v\":\"" + digits + "\"}", "{\"v\":\"of ccr-lake=" + digits + "\"}", "{\"v\":\"ccr-lake=" + digits + " held\"}",
                "{\"ccr-lake=" + digits + "\":1}", "[\"ccr-lake=" + digits + "\"]", "ccr-lake=" + digits, "{\"v\":\"=" + digits + "\"}")) {
            assertThat(amounts(text)).as(text).containsExactly(digits);
        }
        assertThat(amounts("{\"v\":\"ccr-lake=062263349543424\"}")).as("15 digits").containsExactly("062263349543424");
        assertThat(amounts("{\"v\":\"ccr-lake=06226334954342451\"}")).as("17 digits").containsExactly("06226334954342451");
        assertThat(amounts("{\"s\":\"ccr-lake=0622633495434245\",\"mtm\":-1250000}")).containsExactly("1250000");
    }

    static Stream<String> names() {
        return ways().keySet().stream();
    }

    static Stream<String> otherNames() {
        return others("BETA").keySet().stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("names")
    void aLimitedViewerGetsTheirCounterpartyAndNothingElse(String way) throws Exception {
        check(way, ways().get(way), HIDDEN);
    }

    /** What they may not see is answered as what the date does not hold: the same status and the same words, on every route. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("otherNames")
    void theOtherCounterpartyAskedByNameIsAsUnknown(String way) throws Exception {
        engineRuns();
        for (String route : ROUTES) {
            as(EVERYONE, others("BETA").get(way).get(), route);                    // the caches hold everyone's answer first
        }
        SoftAssertions soft = new SoftAssertions();
        List<String> roles = new ArrayList<>(LIMITED);
        roles.add("nothing");
        for (String role : roles) {
            for (String route : ROUTES) {
                MockHttpServletResponse hidden = as(role, others("BETA").get(way).get(), route);
                MockHttpServletResponse unknown = as(role, others("GAMA").get(way).get(), route);
                String who = role + ", path=" + route;
                soft.assertThat(hidden.getStatus()).as(who + ": " + hidden.getContentAsString() + " and " + unknown.getContentAsString()).isEqualTo(unknown.getStatus());
                soft.assertThat(words(hidden)).as(who).isEqualTo(words(unknown).replace("GAMA", "BETA"));
                soft.assertThat(hidden.getContentAsString()).as(who).doesNotContain("Beta Bank", "LIM-BETA", "BOOK-BETA");
            }
        }
        soft.assertAll();
    }

    /** An answer's text without what names the request itself: its time, its trace and its own number. */
    private String words(MockHttpServletResponse a) throws Exception {
        return a.getContentAsString().replaceAll("\"(computedAt|timestamp|traceId|requestId|checkId|loadedAt|tookMs|ms)\":(\"[^\"]*\"|[0-9.]+)", "");
    }

    private void check(String way, Supplier<MockHttpServletRequestBuilder> request, List<String> hidden) throws Exception {
        engineRuns();
        Map<String, MockHttpServletResponse> everyone = new LinkedHashMap<>();
        Set<String> all = new TreeSet<>();
        for (String route : ROUTES) {
            MockHttpServletResponse a = as(EVERYONE, request.get(), route);
            everyone.put(String.valueOf(route), a);
            all.addAll(amounts(a.getContentAsString()));
        }
        SoftAssertions soft = new SoftAssertions();
        for (String role : LIMITED) {
            MockHttpServletResponse own = as(role, request.get(), "in-tree");
            Map<String, String> expected = figures(own);
            Set<String> notTheirs = new TreeSet<>(all);
            notTheirs.removeAll(amounts(own.getContentAsString()));
            for (String route : ROUTES) {
                MockHttpServletResponse a = as(role, request.get(), route);
                String text = a.getContentAsString();
                String who = role + ", path=" + route;
                soft.assertThat(a.getStatus()).as(who + ": " + text).isEqualTo(own.getStatus());
                for (String h : hidden) {
                    soft.assertThat(text.contains(h)).as(who + " is told " + h + ": " + text).isFalse();
                }
                Set<String> theirs = amounts(text);
                theirs.retainAll(notTheirs);
                soft.assertThat(theirs).as(who + ": amounts only the viewer of everything gets").isEmpty();
                if (a.getStatus() == own.getStatus()) {
                    Map<String, String> got = figures(a);
                    got.keySet().removeIf(k -> FORM.matcher(k).matches());
                    expected.keySet().removeIf(k -> FORM.matcher(k).matches());
                    soft.assertThat(got).as(who + ": the server's own route's figures").isEqualTo(expected);
                }
                if (role.equals("alfa-masked")) {
                    soft.assertThat(text.contains("Alpha Fund")).as(who + " is told a masked name: " + text).isFalse();
                }
            }
        }
        for (String route : ROUTES) {
            MockHttpServletResponse a = as("curves", request.get(), route);
            soft.assertThat(a.getStatus()).as("a role that may not open the paths, path=" + route + ": " + a.getContentAsString()).isIn(403, 404);
            soft.assertThat(amounts(a.getContentAsString())).as("and no figure").isEmpty();
        }
        soft.assertAll();
    }

    /** A request without a path of its own, as everyone and then as each limited role: what they may not be told is not in the answer. */
    private MockHttpServletResponse hides(SoftAssertions soft, String way, String role, Supplier<MockHttpServletRequestBuilder> request, String route,
            Set<String> theirs) throws Exception {
        Set<String> notTheirs = amounts(as(EVERYONE, request.get(), route).getContentAsString());
        notTheirs.removeAll(theirs);
        MockHttpServletResponse a = as(role, request.get(), route);
        String text = a.getContentAsString();
        String who = way + ", " + role + ", path=" + route;
        for (String h : HIDDEN) {
            soft.assertThat(text.contains(h)).as(who + " is told " + h + ": " + text).isFalse();
        }
        Set<String> seen = amounts(text);
        seen.retainAll(notTheirs);
        soft.assertThat(seen).as(who + ": amounts only the viewer of everything gets").isEmpty();
        soft.assertThat(role.equals("alfa-masked") && text.contains("Alpha Fund")).as(who + " is told a masked name: " + text).isFalse();
        return a;
    }

    private JsonNode ok(MockHttpServletResponse a) throws Exception {
        assertThat(a.getStatus()).as(a.getContentAsString()).isBetween(200, 299);
        return json.readTree(a.getContentAsString());
    }

    /** The amounts of the role's own counterparty and bank on the server's own route. */
    private Set<String> theirs(String role) throws Exception {
        Set<String> out = amounts(as(role, get(EXP + "/tree"), "in-tree").getContentAsString());
        for (String s : List.of("BANK", "CPTY:CP-ALFA")) {
            out.addAll(amounts(as(role, get(EXP + "/scope").param("scope", s), "in-tree").getContentAsString()));
        }
        return out;
    }

    /** The exposure behind the credit officer's Home: the peak PFE, how many counterparties, how many near their limit, and the table of counterparties. */
    @Test
    void theHomeCountsTheirCounterpartyAlone() throws Exception {
        engineRuns();
        var everyone = principal(EVERYONE);
        assertThat(home.kpi(everyone, "CPTY", Map.of(), DAY)).hasValue(2);
        assertThat(home.limits(everyone, "EXPOSURE", "counterparty", DAY)).extracting("name").containsExactlyInAnyOrder("CP-ALFA", "CP-BETA");
        SoftAssertions soft = new SoftAssertions();
        for (String role : LIMITED) {
            var p = principal(role);
            double bank = ok(as(role, get(EXP + "/scope").param("scope", "BANK"), "in-tree")).get("peakPfe").asDouble();
            soft.assertThat(home.kpi(p, "PFE", Map.of(), DAY)).as(role + ": the Home's peak PFE").hasValue(bank);
            soft.assertThat(home.kpi(p, "CPTY", Map.of(), DAY)).as(role + ": counterparties").hasValue(1);
            soft.assertThat(home.kpi(p, "CPTY_NOLIMIT", Map.of(), DAY)).as(role + ": without a limit").hasValue(0);
            soft.assertThat(home.limits(p, "EXPOSURE", "counterparty", DAY).toString()).as(role + ": the table").contains("CP-ALFA").doesNotContain("BETA");
            soft.assertThat(home.values(p, "EXPOSURE", "counterparty", DAY).toString()).as(role + ": the values").contains("CP-ALFA").doesNotContain("BETA");
        }
        for (String role : List.of("curves", "nothing")) {
            soft.assertThat(home.limits(principal(role), "EXPOSURE", "counterparty", DAY)).as(role + " sees no exposure").isEmpty();
            soft.assertThat(home.kpi(principal(role), "CPTY", Map.of(), DAY)).as(role + " sees no exposure").isEmpty();
        }
        soft.assertAll();
    }

    private static com.ash.drishtiplatform.api.kernel.security.Principal principal(String role) {
        return new com.ash.drishtiplatform.api.kernel.security.Principal(role + "-user", List.of(role), null);
    }

    /**
     * The proxy what-if and the pre-deal check ask the SA-CCR module as the caller, never as the server: a viewer limited to one counterparty gets
     * their counterparty's answer through the module, on both paths, and nothing of the other: the other counterparty is refused in words.
     */
    @Test
    void aLimitedCallersWhatIfAsksTheModuleAsThemAndSeesTheirCounterpartyAlone() throws Exception {
        engineRuns();
        String cand = "[{\"tradeId\": \"NEW\", \"assetClass\": \"FX\", \"notional\": 10000000, \"maturityDate\": \"2027-10-02\", \"mtm\": 0}]";
        SoftAssertions soft = new SoftAssertions();
        for (String route : ROUTES) {
            SaCcrStandIn.ASKED.clear();
            MockHttpServletResponse mine = as("alfa", body(EXP + "/what-if", "{\"scope\": \"CPTY:CP-ALFA\", \"method\": \"addon\", \"candidates\": " + cand + "}"), route);
            soft.assertThat(mine.getStatus()).as("path=" + route + ": " + mine.getContentAsString()).isEqualTo(200);
            soft.assertThat(mine.getContentAsString()).as("path=" + route).contains("CP-ALFA").doesNotContain("BETA", "Beta");
            soft.assertThat(SaCcrStandIn.ASKED).as("path=" + route + ": the module is asked as the caller").isNotEmpty()
                    .allSatisfy(p -> assertThat(p.roles()).containsExactly("alfa"));
            SaCcrStandIn.ASKED.clear();
            MockHttpServletResponse deal = as("alfa", body(EXP + "/predeal", "{\"command\": \"PREDEAL CP-ALFA RATES 10M 5Y\"}"), route);
            soft.assertThat(deal.getStatus()).as("pre-deal, path=" + route + ": " + deal.getContentAsString()).isEqualTo(200);
            soft.assertThat(deal.getContentAsString()).as("pre-deal, path=" + route).doesNotContain("BETA", "Beta");
            soft.assertThat(SaCcrStandIn.ASKED).as("pre-deal, path=" + route).isNotEmpty().allSatisfy(p -> assertThat(p.roles()).containsExactly("alfa"));
            SaCcrStandIn.ASKED.clear();
            MockHttpServletResponse other = as("alfa", body(EXP + "/what-if", "{\"scope\": \"CPTY:CP-BETA\", \"method\": \"addon\", \"candidates\": " + cand + "}"), route);
            soft.assertThat(other.getStatus()).as("the other, path=" + route + ": " + other.getContentAsString()).isNotEqualTo(200);
            soft.assertThat(other.getContentAsString()).as("the other, path=" + route).doesNotContain("Beta Bank", "LIM-BETA", "BOOK-BETA");
            soft.assertThat(SaCcrStandIn.ASKED).as("the other, path=" + route + ": the module only ever as the caller")
                    .allSatisfy(p -> assertThat(p.roles()).containsExactly("alfa"));
        }
        soft.assertAll();
    }

    /** One counterparty trade by trade and the other as figures: the whole bank's figures, and no netting set or trade of the other. */
    @Test
    void aCounterpartyAtAggregateGivesItsFiguresAlone() throws Exception {
        engineRuns();
        SoftAssertions soft = new SoftAssertions();
        for (String route : ROUTES) {
            for (Map.Entry<String, Supplier<MockHttpServletRequestBuilder>> w : ways().entrySet()) {
                String text = as("mixed", w.getValue().get(), route).getContentAsString();
                soft.assertThat(text).as(w.getKey() + ", path=" + route).doesNotContain("NS-BETA", "BETA-D", "BETA-E", "BETA-F", "BOOK-BETA");
            }
            JsonNode all = ok(as(EVERYONE, get(EXP + "/scope").param("scope", "BANK"), route));
            JsonNode mixed = ok(as("mixed", get(EXP + "/scope").param("scope", "BANK"), route));
            for (String f : List.of("ce", "epe", "eepe", "peakEe", "peakPfe", "eadImm")) {
                soft.assertThat(mixed.path(f).asDouble()).as("path=" + route + ": the bank's " + f).isEqualTo(all.path(f).asDouble());
            }
        }
        soft.assertAll();
    }

    /** A counterparty at {@code aggregate} alone: no way out names its netting sets or its trades when they do not name them themselves. */
    @Test
    void figuresOnlyNamesNoNettingSetAndNoTrade() throws Exception {
        engineRuns();
        SoftAssertions soft = new SoftAssertions();
        for (String route : ROUTES) {
            for (Map.Entry<String, Supplier<MockHttpServletRequestBuilder>> w : ways().entrySet()) {
                if (w.getKey().contains("ALFA1") || w.getKey().contains("ALFA2") || w.getKey().contains("ALFA-A") || w.getKey().contains("their trade")) {
                    continue;                                           // the question itself names one
                }
                String text = as("alfa-sums", w.getValue().get(), route).getContentAsString();
                soft.assertThat(text).as(w.getKey() + ", path=" + route).doesNotContain("NS-ALFA", "ALFA-A\"", "ALFA-B", "ALFA-C", "BOOK-ALFA");
            }
        }
        soft.assertAll();
    }

    /** The host's own routes to the engine know no levels: a role with levels is refused there. */
    @Test
    void theEnginesOwnRoutesAreForAdministrators() throws Exception {
        engineRuns();
        for (String role : List.of("alfa", "alfa-sums", "one-set")) {
            for (var ask : List.of(post("/api/v1/engines/ccr/output").contentType("application/json")
                    .content("{\"outputs\": [\"counterparty-summary\"], \"snapshot\": {\"date\": \"" + DAY + "\"}}"), get("/api/v1/engines/ccr/outputs/counterparty-summary"))) {
                var a = mvc.perform(ask.header("Authorization", "Bearer " + tokens.mint(role + "-user", List.of(role), 300))).andReturn().getResponse();
                assertThat(a.getStatus()).as(role + " " + a.getContentAsString()).isEqualTo(403);
                assertThat(a.getContentAsString()).as(role).contains("ENG-4003").doesNotContain("CP-", "NS-");
            }
        }
    }

    /** A level {@code none} alone: there is no exposure for them, and no name of it. */
    @Test
    void aRoleAtNoneIsToldNothing() throws Exception {
        engineRuns();
        SoftAssertions soft = new SoftAssertions();
        for (String route : ROUTES) {
            for (Map.Entry<String, Supplier<MockHttpServletRequestBuilder>> w : ways().entrySet()) {
                MockHttpServletResponse a = as("nothing", w.getValue().get(), route);
                String text = a.getContentAsString();
                soft.assertThat(text).as(w.getKey() + ", path=" + route).doesNotContain("BETA", "Beta", "Alpha Fund", "LIM-", "BOOK-");
                if (!w.getKey().contains("new trade") && !w.getKey().contains("copy")) {       // their own question's amounts
                    soft.assertThat(amounts(text)).as(w.getKey() + ", path=" + route + ": " + text).isEmpty();
                }
            }
        }
        soft.assertAll();
    }

    /** The numbers of netting sets an answer gives are the viewer's own; the load's counts stay, its lines are theirs alone; the status names nothing. */
    @Test
    void theProvenanceIsTheViewersOwn() throws Exception {
        engineRuns();
        SoftAssertions soft = new SoftAssertions();
        for (String route : ROUTES) {
            JsonNode t = ok(as("alfa", get(EXP + "/tree"), route));
            soft.assertThat(t.path("nettingSetsKnown").asInt()).as("path=" + route + ": known").isEqualTo(2);
            soft.assertThat(t.path("nettingSetsWithPaths").asInt()).as("path=" + route + ": with paths").isEqualTo(2);
            JsonNode all = ok(as(EVERYONE, get(EXP + "/tree"), route));
            JsonNode sums = ok(as("alfa-sums", get(EXP + "/tree"), route)).at("/groups/0/children/0");
            soft.assertThat(sums.path("nettingSets").asInt()).as("figures only, path=" + route + ": the count of the netting sets").isEqualTo(2);
            soft.assertThat(sums.path("children").size()).as("figures only, path=" + route + ": no row of them").isZero();
            soft.assertThat(all.path("nettingSetsKnown").asInt()).as("everyone, path=" + route + ": known").isEqualTo(5);
            soft.assertThat(all.path("nettingSetsWithPaths").asInt()).as("everyone, path=" + route + ": with paths").isEqualTo(4);
        }
        JsonNode full = ok(as(EVERYONE, get(EXP + "/scope").param("scope", "BANK"), "in-tree")).at("/provenance/intake");
        JsonNode own = ok(as("alfa", get(EXP + "/scope").param("scope", "BANK"), "in-tree")).at("/provenance/intake");
        soft.assertThat(full.path("setsWithoutPathsListed").toString()).as("everyone is told the netting set").contains("NS-BETA3");
        soft.assertThat(own.path("setsWithoutPaths").asInt()).as("the count").isEqualTo(1);
        soft.assertThat(own.path("setsWithoutPathsListed").toString()).as("no name").isEqualTo("[\"" + ExposureAccess.MORE + "\"]");
        for (String role : List.of("alfa", "alfa-sums", "nothing")) {
            String status = as(role, get(EXP + "/status"), null).getContentAsString();
            soft.assertThat(status).as(role + ": the status").contains("setsWithoutPaths").doesNotContain("BETA");
        }
        soft.assertAll();
    }

    /** The second lock: the engine path itself refuses a viewer who sees some netting sets only as figures. */
    @Test
    void theEnginePathRefusesWhoSeesOnlyFigures() throws Exception {
        engineRuns();
        for (String role : List.of("alfa-sums", "mixed")) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> enginePath.scope(principal(role), "BANK", DAY, new ExposureEnginePath.Measures(null, null)))
                    .isInstanceOf(com.ash.drishtiplatform.api.error.DrishtiException.class).hasMessageContaining("only as figures");
        }
        assertThat(enginePath.scope(principal("alfa"), "BANK", DAY, new ExposureEnginePath.Measures(null, null))).containsKey("peakPfe");
    }

    /** Captures written before the access levels were kept with them: shown without what their reader may not see, or not at all. */
    @Test
    void aCaptureOfAnEarlierReleaseIsFilteredForItsReader() throws Exception {
        engineRuns();
        SoftAssertions soft = new SoftAssertions();
        String own = old("alfa", "CPTY:CP-ALFA", "counterparty", List.of("NS-ALFA1", "NS-ALFA2"), "only their counterparties", List.of());
        String wide = old("alfa", "CPTY:CP-ALFA", "counterparty", List.of("NS-ALFA1", "NS-BETA1"), "only their counterparties", List.of());
        String shared = old(EVERYONE, "CPTY:CP-ALFA", "counterparty", List.of("NS-ALFA1", "NS-ALFA2"), "every counterparty", List.of("role:alfa"));
        // what it lists is what its maker was shown, not what its figures cover: of more than one counterparty it is shown to no one with levels
        for (String scope : List.of("GROUP:GRP-1 group", "LE:LE-A legal-entity", "BANK bank", "DESK:DESK-ALFA desk")) {
            String id = old("alfa", scope.split(" ")[0], scope.split(" ")[1], List.of("NS-ALFA1", "NS-ALFA2"), "only their counterparties", List.of());
            soft.assertThat(as("alfa", get(EXP + "/captures/" + id), null).getStatus()).as(scope).isEqualTo(404);
            soft.assertThat(as("alfa", get(EXP + "/captures"), null).getContentAsString()).as(scope).doesNotContain(id);
            soft.assertThat(as(EVERYONE, get(EXP + "/captures/" + old(EVERYONE, scope.split(" ")[0], scope.split(" ")[1], List.of("NS-ALFA1"), "every counterparty", List.of())),
                    null).getStatus()).as(scope + ", without levels").isEqualTo(200);
        }
        String half = old("one-set", "CPTY:CP-ALFA", "counterparty", List.of("NS-ALFA1"), "only their counterparties", List.of());
        soft.assertThat(as("one-set", get(EXP + "/captures/" + half), null).getStatus()).as("one set of the counterparty's two in view").isEqualTo(404);
        String theirSet = old("one-set", "NSET:NS-ALFA1", "netting-set", List.of(), "only their counterparties", List.of());
        soft.assertThat(as("one-set", get(EXP + "/captures/" + theirSet), null).getStatus()).as("their netting set's").isEqualTo(200);
        for (String way : List.of("", "/csv", "/jsonl")) {
            MockHttpServletResponse a = as("alfa", get(EXP + "/captures/" + own + way), null);
            soft.assertThat(a.getStatus()).as(own + way).isEqualTo(200);
            soft.assertThat(a.getContentAsString()).as(own + way).doesNotContain("BETA");
            for (String id : List.of(wide, shared)) {
                soft.assertThat(as("alfa", get(EXP + "/captures/" + id + way), null).getStatus()).as(id + way).isEqualTo(404);
            }
        }
        JsonNode kept = ok(as("alfa", get(EXP + "/captures/" + own), null));
        soft.assertThat(kept.path("peakPfe").asDouble()).as("the figure as captured").isEqualTo(123456);
        soft.assertThat(kept.path("byNettingSet").size()).as("their netting sets").isEqualTo(2);
        soft.assertThat(kept.at("/provenance/resolved/0").asText()).isEqualTo("group GRP-1: CP-ALFA");
        soft.assertThat(kept.at("/provenance/intake/incomplete").toString()).contains("ALFA-X (NS-ALFA1)", ExposureAccess.MORE);
        soft.assertThat(kept.at("/provenance/intake/t0Departures").asInt()).as("the count").isEqualTo(1);
        String list = as("alfa", get(EXP + "/captures"), null).getContentAsString();
        soft.assertThat(list).as("their list").contains(own).doesNotContain(wide, shared);
        soft.assertThat(as(EVERYONE, get(EXP + "/captures/" + shared), null).getContentAsString()).as("everyone reads it as made").contains("BETA-D");
        soft.assertAll();
    }

    /** A capture as an earlier release wrote it: the whole date's intake in its provenance, no access levels. */
    private String old(String role, String canonical, String kind, List<String> sets, String view, List<String> sharedWith) {
        Map<String, Object> intake = new LinkedHashMap<>();
        intake.put("rejected", 1);
        intake.put("rejections", List.of("DRS-5203 BETA-D #3: the vector holds a null or NaN value at path 1"));
        intake.put("incompleteTrades", 2);
        intake.put("incomplete", List.of("BETA-F (NS-BETA1)", "ALFA-X (NS-ALFA1)"));
        intake.put("t0Departures", 1);
        intake.put("t0", List.of("BETA-D: paths' mean 7310000 at 2026-10-02, MtM today 3190000"));
        intake.put("setsWithoutPaths", 1);
        intake.put("setsWithoutPathsListed", List.of("NS-BETA3"));
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("owner", role + "-user");
        c.put("sharedWith", sharedWith);
        c.put("scope", canonical);
        c.put("canonical", canonical);
        c.put("kind", kind);
        c.put("label", canonical);
        c.put("businessDate", DAY.toString());
        c.put("capturedAt", "2026-10-02T10:00:00Z");
        c.put("peakPfe", role.equals(EVERYONE) ? 654321 : 123456);
        c.put("profile", List.of());
        c.put("byNettingSet", sets.stream().map(x -> Map.<String, Object>of("nettingSet", x, "label", x, "peakPfe", 100)).toList());
        c.put("members", List.of("ALFA-A", "ALFA-B", "ALFA-C"));
        c.put("provenance", new LinkedHashMap<>(Map.of("view", view, "resolved", List.of("group GRP-1: CP-ALFA, CP-BETA"), "intake", intake)));
        return service.official().capture(principal(role), c, DAY.toString());
    }

    /** The answers kept: a capture of everything is not theirs to read, their own holds their counterparty, and so do its files and its comparison. */
    @Test
    void whatIsKeptHoldsTheirCounterparty() throws Exception {
        engineRuns();
        SoftAssertions soft = new SoftAssertions();
        for (String route : new String[] {null, "engine", "in-tree"}) {
            String full = ok(as(EVERYONE, body(EXP + "/captures", "{\"scope\": \"BANK\"}"), route)).get("id").asText();
            for (String role : LIMITED) {
                Set<String> theirs = theirs(role);
                for (String way : List.of("/captures/" + full, "/captures/" + full + "/csv", "/captures/" + full + "/jsonl", "/compare?b=now&a=" + full)) {
                    soft.assertThat(hides(soft, way, role, () -> get(EXP + way), way.startsWith("/compare") ? route : null, theirs).getStatus()).as(role + ", everyone's " + way)
                            .isEqualTo(404);
                }
                JsonNode expected = ok(as(role, get(EXP + "/scope").param("scope", "BANK"), "in-tree"));
                String id = ok(as(role, body(EXP + "/captures", "{\"scope\": \"BANK\"}"), route)).get("id").asText();
                JsonNode kept = ok(hides(soft, "their capture", role, () -> get(EXP + "/captures/" + id), null, theirs));
                for (String f : List.of("ce", "epe", "eepe", "peakEe", "peakPfe", "eadImm")) {
                    soft.assertThat(kept.path(f).asDouble()).as(role + ", path=" + route + ": the capture's " + f).isEqualTo(expected.get(f).asDouble());
                }
                soft.assertThat(kept.path("byNettingSet").size()).as(role + ", path=" + route + ": the capture's netting sets: " + kept.path("byNettingSet"))
                        .isEqualTo(expected.path("byNettingSet").size());
                for (String way : List.of("/captures", "/captures/" + id + "/csv", "/captures/" + id + "/jsonl")) {
                    soft.assertThat(hides(soft, way, role, () -> get(EXP + way), null, theirs).getStatus()).as(way).isEqualTo(200);
                }
                soft.assertThat(hides(soft, "their comparison", role, () -> get(EXP + "/compare").param("a", id).param("b", "now"), route, theirs).getStatus())
                        .as("their comparison").isEqualTo(200);
            }
        }
        soft.assertAll();
    }

    /** The exposure block of a record's page as the role is given it. */
    private String page(String role, String ref) throws Exception {
        String[] id = ref.split("/");
        var doc = new com.ash.drishtiplatform.api.EntityDocument(com.ash.drishtiplatform.api.EntityRef.of(id[0], id[1]),
                com.ash.drishtiplatform.api.DataNode.of(Map.of("ID", id[1])), null, false);
        return com.ash.drishtiplatform.api.compute.Viewer.call(new com.ash.drishtiplatform.api.compute.Viewer(role + "-user", List.of(role), ""),
                () -> String.valueOf(figures.augment(doc, com.ash.drishtiplatform.api.AsOf.of(DAY)).data()));
    }

    private static List<String> concat(String first, List<String> rest) {
        List<String> out = new java.util.ArrayList<>(List.of(first));
        out.addAll(rest);
        return out;
    }

    /** The computed kind exposure-result, as a site declares it (a reactive connector on the engine). */
    static final String EXPOSURE_ENGINE = """
                plugin: reactive
                mode: reactive
                kinds:
                  exposure-result:
                    compute: exposure-result
                    params:
                      q: { type: decimal, default: 0.95, min: 0.5, max: 0.9999 }
                    result: { required: [SCOPE, STATUS, PROFILE], types: { EPE: number, PEAK_PFE: number } }
                engine: { type: java, class: com.ash.drishtiplatform.banking.exposure.ExposureResultEngine, version: "1.0" }
                triggers:
                  - { on: data-version, kinds: [exposure-path], affects: all }
                limits: { wait: 5s }
                """;

    /** What reads exposure without a path of its own: Explain, the computed kind exposure-result, the netting-set and counterparty pages. */
    @Test
    void whatReadsExposureElsewhereShowsTheirCounterpartyAlone() throws Exception {
        engineRuns();
        SiteFiles.write(connectors, "exposure-engine", EXPOSURE_ENGINE);
        manager.scan();
        try {
            SoftAssertions soft = new SoftAssertions();
            for (String role : LIMITED) {
                Set<String> theirs = theirs(role);
                double bank = ok(as(role, get(EXP + "/scope").param("scope", "BANK"), "in-tree")).get("peakPfe").asDouble();
                for (String measure : List.of("peak-pfe", "ce", "epe", "eepe", "peak-ee", "ead")) {
                    JsonNode x = ok(hides(soft, "explain " + measure, role, () -> get("/api/v1/explain").param("kind", "exposure").param("measure", measure).param("scope", "BANK")
                            .param("date", DAY.toString()), null, theirs));
                    if (measure.equals("peak-pfe")) {
                        soft.assertThat(x.path("value").asDouble()).as(role + ": explained").isEqualTo(bank);
                    }
                }
                JsonNode r = ok(hides(soft, "exposure-result", role, () -> body("/api/v1/compute/exposure-engine/exposure-result", "{\"id\": \"BANK\", \"asOf\": \"" + DAY
                        + "\", \"params\": {}, \"wait\": 10000}"), null, theirs));
                soft.assertThat(r.at("/result/PROVENANCE/INTAKE").has("REJECTIONS") || r.at("/result/PROVENANCE/INTAKE").has("SETS_WITHOUT_PATHS_LISTED"))
                        .as(role + ": the result keeps counts, no line: " + r.at("/result/PROVENANCE/INTAKE")).isFalse();
                soft.assertThat(r.at("/result/PEAK_PFE").asDouble()).as(role + ": exposure-result: " + r).isEqualTo(bank);
            }
            for (String role : LIMITED) {                               // what the counterparty and netting-set pages show (EXPOSURE_ENGINE)
                for (String ref : List.of("counterparty/CP-BETA", "netting-set/NS-BETA1")) {
                    soft.assertThat(page(EVERYONE, ref)).as("everyone's page " + ref).contains("PEAK_PFE");
                    soft.assertThat(page(role, ref)).as(role + ": the page " + ref).contains("STATUS").doesNotContain("PEAK_PFE");
                }
                soft.assertThat(page(role, "counterparty/CP-ALFA")).as(role + ": their page").contains("PEAK_PFE").doesNotContain("BETA");
            }
            String compute = "{\"id\": \"BANK\", \"asOf\": \"" + DAY + "\", \"params\": {}, \"wait\": 10000}";
            soft.assertThat(ok(as(EVERYONE, body("/api/v1/compute/exposure-engine/exposure-result", compute), null)).toString()).as("what is kept for everyone")
                    .contains("SETS_WITHOUT_PATHS").doesNotContain("SETS_WITHOUT_PATHS_LISTED", "NS-BETA3");
            // the setting that closes the computed kind to a role: its name is not in drishti.security.roles.<role>.kinds; exposure itself still answers
            MockHttpServletResponse open = as("alfa-closed", get(EXP + "/scope").param("scope", "BANK"), null);
            soft.assertThat(open.getStatus()).as("exposure, the kind closed: " + open.getContentAsString()).isEqualTo(200);
            for (Supplier<MockHttpServletRequestBuilder> w : List.<Supplier<MockHttpServletRequestBuilder>>of(
                    () -> body("/api/v1/compute/exposure-engine/exposure-result", compute), () -> get("/api/v1/views/exposure-result/BANK"),
                    () -> get("/api/v1/entities/exposure-result/BANK"))) {
                MockHttpServletResponse a = as("alfa-closed", w.get(), null);
                soft.assertThat(a.getStatus()).as("the kind closed: " + a.getContentAsString()).isIn(403, 404);
            }
            soft.assertAll();
        } finally {
            SiteFiles.delete(connectors, "exposure-engine");
            manager.scan();
        }
    }

    static Stream<String> gridCells() {
        return com.ash.drishtiplatform.banking.AccessGrid.cells("theAccessGridsExposureCells");
    }

    /**
     * The access grid's exposure cells (tests/access/access_grid.tsv) against this one server: the limited roles (a counterparty, its figures
     * only, a netting set) and the two of the "none" class (a level none alone; a role that opens counterparties and netting sets, never the
     * exposure kinds).
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("gridCells")
    void theAccessGridsExposureCells(String cell) throws Exception {
        engineRuns();
        SoftAssertions soft = new SoftAssertions();
        String beta = Long.toString((long) ok(as(EVERYONE, get(EXP + "/scope").param("scope", "CPTY:CP-BETA"), null)).get("peakPfe").asDouble());
        switch (cell) {
            case "exposure.live-stream.limited", "exposure.live-stream.none" -> {
                List<String> roles = cell.endsWith("none") ? List.of("nothing", "pages-only") : LIMITED;
                for (String role : roles) {                             // a live view's push: the page computed as its viewer (Viewer), as each change arrives
                    for (String ref : List.of("counterparty/CP-BETA", "netting-set/NS-BETA1")) {
                        soft.assertThat(page(role, ref)).as(role + ": the live page " + ref).doesNotContain("PEAK_PFE", beta);
                    }
                    if (cell.endsWith("none")) {
                        soft.assertThat(page(role, "counterparty/CP-ALFA")).as(role + ": the live page of CP-ALFA").doesNotContain("PEAK_PFE");
                    }
                    MockHttpServletResponse a = as(role, get("/api/v1/engines/ccr/outputs/counterparty-summary/live").param("date", DAY.toString()), null);
                    soft.assertThat(a.getStatus()).as(role + ": the engine's live route: " + a.getContentAsString()).isIn(403, 404);
                    soft.assertThat(a.getContentAsString()).as(role).doesNotContain("CP-", "NS-");
                }
            }
            case "exposure.ask-ai.limited", "exposure.ask-ai.none" -> {
                List<String> roles = cell.endsWith("none") ? List.of("nothing", "pages-only") : LIMITED;
                for (String role : roles) {                             // what Ask hands the model: the asker's own page explanation (AskService)
                    for (String ref : List.of("counterparty/CP-BETA", "netting-set/NS-BETA1", "counterparty/CP-ALFA")) {
                        MockHttpServletResponse a = as(role, get("/api/v1/views/" + ref + "/explain"), null);
                        soft.assertThat(a.getStatus()).as(role + " " + ref + ": " + a.getContentAsString()).isIn(200, 403, 404);
                        soft.assertThat(a.getContentAsString()).as(role + " " + ref).doesNotContain(beta);
                    }
                }
            }
            case "exposure.flight.limited", "exposure.flight.none" -> {
                List<String> roles = cell.endsWith("none") ? List.of("nothing", "pages-only") : LIMITED;
                SiteFiles.write(connectors, "exposure-engine", EXPOSURE_ENGINE);
                manager.scan();
                try {
                    for (String role : concat("risk", roles)) {         // Flight's KIND form over the computed kind, as a client reads it
                        var caller = new com.ash.drishtiplatform.framework.flight.FlightBackend.Caller(role + "-user", null, "t", Set.of(role),
                                Set.of(com.ash.drishtiplatform.framework.server.flight.ServerFlightBackend.SCOPE));
                        String offered = flight.catalogue(caller).toString();
                        var ask = new com.ash.drishtiplatform.framework.flight.FlightRequest(com.ash.drishtiplatform.framework.flight.FlightRequest.Form.KIND,
                                json.createObjectNode().put("kind", "exposure-result").put("on", DAY.toString()), -1, false, -1);
                        String read;
                        try (var source = flight.open(caller, flight.resolve(caller, ask), 0); var memory = new org.apache.arrow.memory.RootAllocator();
                                var root = org.apache.arrow.vector.VectorSchemaRoot.create(source.schema(), memory)) {
                            StringBuilder rows = new StringBuilder();
                            while (source.next(root)) {
                                rows.append(root.contentToTSVString());
                            }
                            read = rows.toString();
                        } catch (RuntimeException e) {
                            read = "refused: " + e.getMessage();
                        }
                        // the KIND form reads stored datasets: the computed kind is refused to every role, the one that sees every counterparty included
                        soft.assertThat(read).as(role + ": the kind exposure-result over Flight").startsWith("refused: DRS-1002").doesNotContain("BETA", beta);
                        soft.assertThat(offered).as(role + ": the catalogue").doesNotContain("exposure-result", "BETA");
                        if (cell.endsWith("none")) {
                            soft.assertThat(read).as(role).doesNotContain("PEAK_PFE\t", "ALFA");
                        }
                    }
                } finally {
                    SiteFiles.delete(connectors, "exposure-engine");
                    manager.scan();
                }
            }
            default -> throw new AssertionError("the grid names an exposure cell this test has no check for: " + cell);
        }
        soft.assertAll();
    }
}
