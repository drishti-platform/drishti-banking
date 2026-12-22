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
package com.ash.drishtiplatform.banking.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * What Banking's packs serve, asked over HTTP of the lane's packaged server (the exec jar, the modules as {@code .dmod} packages, the one shared lake): the packs
 * and their data-domain sources and Sutras, the pivots and chart panels the generators opt in to, the derived kinds of the counterparty-risk and market-risk packs
 * (net MtM, gross parts, stress P&amp;L by scenario) equal to the stored totals they replace, the "check" panels, the book desk's form, and the About text of the
 * packs' kinds. They were in-process Spring tests of the framework's kernel (BankingPacksTest, ComputedAttributesPagesTest, AboutPacksTest, the form part of
 * FormCheckControllerTest): a module's class loader refuses a test-side application class, so they ask the packaged server instead.
 */
@Tag("module")
@Tag("module-banking")
class BankingPagesHttpTest {

    static PackagedServer server;

    @BeforeAll
    static void start() throws Exception {
        server = PackagedServer.shared(PackagedServer.Profile.ENGINE);
    }

    private static JsonNode panel(JsonNode view, String id) {
        for (JsonNode p : view.path("panels")) {
            if (p.path("id").asText().equals(id)) {
                return p;
            }
        }
        throw new AssertionError("the view of " + view.path("ref") + " has no panel " + id);
    }

    private JsonNode view(String kindAndId) throws Exception {
        return server.get("/api/v1/views/" + kindAndId);
    }

    private JsonNode raw(String kind, String id) throws Exception {
        return server.get("/api/v1/entities/" + kind + "/" + id + "/raw").path("data");
    }

    private static String setId(JsonNode set) {
        for (String key : List.of("NETTING_SET_ID", "NETTING_SET", "ID", "id")) {
            if (set.hasNonNull(key)) {
                return set.path(key).asText();
            }
        }
        throw new AssertionError("a netting set of the counterparty names no id: " + set);
    }

    private static List<String> texts(JsonNode array, String field) {
        List<String> out = new ArrayList<>();
        array.forEach(n -> out.add(field == null ? n.asText() : n.path(field).asText()));
        return out;
    }

    private static List<String> list(JsonNode array) {
        return texts(array, null);
    }

    @Test
    void theBankingPacksSourcesAndSutrasAreLoaded() throws Exception {
        assertThat(texts(server.get("/api/v1/packs"), "name")).contains("core", "market_data", "trading", "market-risk", "counterparty-risk", "endur", "calypso", "murex",
                "ici", "swapone", "wss");
        assertThat(texts(server.get("/api/v1/sources").path("sources"), "name")).contains("reference-store", "market-store", "trade-pages", "risk-store",
                "legal-store", "credit-store", "collateral-store");
        JsonNode sutras = server.get("/api/v1/sutras");
        assertThat(sutras.size()).isGreaterThanOrEqualTo(186);
        assertThat(texts(sutras, "name")).contains("irs-fixfloat", "endur-comswap", "counterparty-trades", "netting-set", "stress-result", "ir-curve", "counterparty");
        assertThat(texts(server.get("/api/v1/command/suggest?q=NSE"), "mnemonic")).contains("NSET");
    }

    /** No Sutra file of Banking's packs has a problem (the problems of another module's Sutras are that module's). */
    @Test
    void noSutraOfBankingsPacksHasAProblem() throws Exception {
        Set<String> mine = new HashSet<>();
        for (String dir : List.of("modules/banking/packs", "modules/trading_systems/packs")) {
            try (Stream<Path> walk = Files.walk(PackagedServer.REPO.resolve(dir))) {
                walk.filter(p -> p.getFileName().toString().endsWith(".sutra.yaml")).forEach(p -> mine.add(p.getFileName().toString()));
            }
        }
        assertThat(mine).hasSizeGreaterThan(150);
        List<String> broken = new ArrayList<>();
        JsonNode problems = server.get("/api/v1/sutras/problems");
        problems.fieldNames().forEachRemaining(f -> {
            if (mine.contains(f.substring(f.lastIndexOf('/') + 1))) {
                broken.add(f + ": " + problems.path(f));
            }
        });
        assertThat(broken).as("Sutra files of Banking with problems").isEmpty();
    }

    /**
     * Pivot (the pivot engine on a panel's rows or a kind) where the generators opt in, with trader-sensible openings: a netting set's and a clearing account's
     * trades by notional, product x maturity bucket; a desk's trades by MTM; a trade's legs side by side; the trade search by MTM, book x currency.
     */
    @Test
    void theGeneratedSutrasAndTheTradeSearchOfferPivotsWhereTheyHelp() throws Exception {
        JsonNode nset = view("netting-set/NS-ALDERSHOT-LDN");
        JsonNode pivot = panel(nset, "trades").path("data").path("pivot");
        assertThat(list(pivot.path("columns"))).contains("MATURITY_BUCKET");
        assertThat(texts(pivot.path("values"), "field")).contains("NOTIONAL");
        assertThat(panel(nset, "exposure").path("data").path("pivot").isMissingNode() || panel(nset, "exposure").path("data").path("pivot").isNull()).isTrue();
        JsonNode catalogue = server.get("/api/v1/pivot/catalogue?source=panel/netting-set/trades/NS-ALDERSHOT-LDN");
        assertThat(texts(catalogue.path("fields"), "name")).contains("MATURITY_BUCKET", "NOTIONAL");
        assertThat(catalogue.path("defaultView").path("columns").get(0).asText()).isEqualTo("MATURITY_BUCKET");
        assertThat(catalogue.path("defaultView").path("values").get(0).path("measure").asText()).isEqualTo("sum(NOTIONAL)");
        JsonNode query = server.post("/api/v1/pivot/query", "{\"source\":\"panel/netting-set/trades/NS-ALDERSHOT-LDN\",\"rows\":[\"MATURITY_BUCKET\"],\"values\":[\"count()\"]}");
        assertThat(query.path("rows").get(0).path("value").asText()).isIn("0-1Y", "1-2Y", "2-5Y", "5-10Y", "10Y+");
        assertThat(list(panel(view("clearing-account/CLR-CME-1"), "trades").path("data").path("pivot").path("rows"))).contains("PRODUCT");
        JsonNode desk = view("desk/DESK-RATES");
        assertThat(list(panel(desk, "positions").path("data").path("pivot").path("columns"))).contains("CURRENCY");
        assertThat(panel(desk, "positions").path("data").path("pivot").path("heat").asBoolean()).isTrue();
        assertThat(panel(view("trade/MX-20000001"), "legs").path("data").path("layout").asText()).isEqualTo("columns");
        JsonNode search = server.get("/api/v1/search?q=" + java.net.URLEncoder.encode("TRD where QUANTITY > 0", java.nio.charset.StandardCharsets.UTF_8));
        assertThat(search.path("pivot").path("source").asText()).isEqualTo("trade");
        assertThat(search.path("pivot").path("view").path("rows").get(0).asText()).isEqualTo("PRODUCT_TYPE");
        assertThat(search.path("pivot").path("view").path("columns").get(0).asText()).isEqualTo("SOURCE_SYSTEM");
        assertThat(list(search.path("pivot").path("fields"))).contains("PORTFOLIO", "SOURCE_SYSTEM", "COUNTERPARTY", "QUANTITY");
    }

    /** Each chart and aggregate kind on the data the generators wrote for it: drawn, with the numbers expected; the timeline's first event is the booking. */
    @Test
    void theChartAndAggregatePanelsHaveTheirData() throws Exception {
        assertThat(panel(view("pnl-explain/PNL-COMM-1"), "explain").path("kind").asText()).isEqualTo("waterfall");
        String[][] cases = {
            {"desk/DESK-RATES", "mtmGrid", "pivot"}, {"desk/DESK-RATES", "tradeCount", "pivot"},
            {"counterparty/CP-ALDERSHOT", "hierarchy", "graph"}, {"equity/EQ-CSCA", "ohlc", "candlestick"}, {"commodity/CMD-BRENT", "ohlc", "candlestick"},
            {"trade/MX-20000001", "ladder", "hbar"}, {"trade/MX-20000001", "events", "timeline"}, {"trade/1000001", "ladder", "hbar"}};
        for (String[] c : cases) {
            JsonNode p = panel(view(c[0]), c[1]);
            assertThat(p.path("kind").asText()).as(c[0] + " " + c[1]).isEqualTo(c[2]);
            assertThat(p.path("empty").asBoolean()).as(c[0] + " " + c[1] + " is empty").isFalse();
        }
        assertThat(panel(view("legal-entity/LE-NY"), "riskReturn").path("kind").asText()).isEqualTo("scatter");
        JsonNode cp = view("counterparty/CP-ALDERSHOT");
        boolean focus = false;
        boolean group = false;
        for (JsonNode n : panel(cp, "hierarchy").path("data").path("nodes")) {
            focus |= n.path("focus").asBoolean() && n.path("id").asText().equals("CP-ALDERSHOT");
            group |= n.path("id").asText().equals("GRP-ALDERSHOT") && n.path("link").path("kind").asText().equals("counterparty-group");
        }
        assertThat(focus).as("the counterparty is the focus of its hierarchy").isTrue();
        assertThat(group).as("its group links to the group page").isTrue();
        JsonNode trade = view("trade/MX-20000001");
        assertThat(panel(trade, "events").path("data").path("events").get(0).path("label").asText()).isEqualTo("BOOKED · deal");
        JsonNode events = panel(trade, "events").path("data").path("events");
        String previous = "";
        for (JsonNode e : events) {                                  // the timeline reads in date order, the producer's order of the event rows notwithstanding
            String date = e.path("date").asText();
            assertThat(date).isGreaterThanOrEqualTo(previous);
            previous = date;
        }
        JsonNode legs = panel(trade, "legs").path("data").path("tabs").get(0);
        assertThat(panel(legs, "leg-notional").path("data").path("step").asBoolean()).isTrue();
    }

    @Test
    void theNettingSetsTotalsDerivedFromTheTradeValuationsEqualTheStoredOnes() throws Exception {
        JsonNode stored = raw("netting-set", "NS-ALDERSHOT-FRA");
        JsonNode d = raw("nset-mtm", "NS-ALDERSHOT-FRA");
        assertThat(d.path("NET_MTM").asDouble()).isCloseTo(stored.path("NET_MTM").asDouble(), within(1e-3));
        assertThat(d.path("TRADE_COUNT").asInt()).isEqualTo(stored.path("TRADE_COUNT").asInt());
        double pos = 0;
        double neg = 0;
        for (JsonNode t : d.path("TRADES")) {
            if (t.path("LIVE").asBoolean()) {
                pos += Math.max(t.path("MTM").asDouble(), 0);
                neg += Math.min(t.path("MTM").asDouble(), 0);
            }
        }
        assertThat(d.path("GROSS_POSITIVE_MTM").asDouble()).isCloseTo(pos, within(1e-3));
        assertThat(d.path("GROSS_NEGATIVE_MTM").asDouble()).isCloseTo(neg, within(1e-3));
        assertThat(d.path("CE_UNCOLLATERALISED").asDouble()).isCloseTo(Math.max(stored.path("NET_MTM").asDouble(), 0), within(1e-3));
        assertThat(d.path("NETTING_BENEFIT").asDouble()).isCloseTo(pos - Math.max(stored.path("NET_MTM").asDouble(), 0), within(1e-3));
        assertThat(d.path("CURRENCY_NOTE").asText()).startsWith("USD");
        assertThat(d.path("BY_PRODUCT_GROUP").get(0).path("label").asText()).isNotBlank();
        JsonNode page = view("netting-set/NS-ALDERSHOT-FRA");
        assertThat(panel(page, "computed").path("empty").asBoolean()).isFalse();
        assertThat(panel(page, "byProductGroup").path("empty").asBoolean()).isFalse();
        assertThat(panel(page, "computed").toString()).doesNotContain("\"error\":\"");
    }

    @Test
    void theCounterpartysTotalsAddItsSetsAndTheExposureNeverNetsAcrossThem() throws Exception {
        JsonNode stored = raw("counterparty", "CP-ALDERSHOT");
        JsonNode d = raw("cpty-mtm", "CP-ALDERSHOT");
        // the counterparty's totals are its sets' derived totals added, and its exposure the sum of each set's positive net MtM (a set never nets
        // against another); the stored copy differs from the derived by the trades past their maturity date on the lake's business date
        double net = 0;
        double ce = 0;
        for (JsonNode s : stored.path("NETTING_SETS")) {
            double set = raw("nset-mtm", setId(s)).path("NET_MTM").asDouble();
            net += set;
            ce += Math.max(set, 0);
        }
        assertThat(d.path("NET_MTM").asDouble()).isCloseTo(net, within(1e-3));
        assertThat(d.path("CE_UNCOLLATERALISED").asDouble()).isCloseTo(ce, within(1e-3));
        assertThat(Math.abs(d.path("NET_MTM").asDouble() - stored.path("NET_MTM").asDouble())).isLessThan(0.01 * Math.abs(stored.path("NET_MTM").asDouble()));
        assertThat(d.path("NETTING_SET_COUNT").asInt()).isEqualTo(stored.path("NETTING_SETS").size());
        JsonNode page = view("counterparty/CP-ALDERSHOT");
        assertThat(panel(page, "computed").path("empty").asBoolean()).isFalse();
        assertThat(panel(page, "computedSets").path("empty").asBoolean()).isFalse();
    }

    @Test
    void theCheckPanelsShowOnTheirPages() throws Exception {
        for (String page : List.of("collateral-balance/COLL-ALDERSHOT-FRA", "credit-limit/LIM-ALDERSHOT")) {   // the supplied SA-CCR figures are the SA-CCR module's (its server test)
            JsonNode p = panel(view(page), "checks");
            assertThat(p.path("empty").asBoolean()).as(page).isFalse();
            assertThat(p.toString()).as(page).doesNotContain("\"error\":\"");
        }
    }

    /** The book desk's form (edit beside, new in a drawer): carried by the page as the viewer may use it, saved as an overlay change that needs an approver. */
    @Test
    void theBookDeskCarriesItsForm() throws Exception {
        JsonNode form = panel(view("portfolio-trades/BOOK-RATES-2?sutra=book-desk"), "trades").path("form");
        assertThat(form.isObject()).as("the form of the trades panel").isTrue();
        assertThat(form.path("key").asText()).isEqualTo("trade_id");
        assertThat(form.path("edit").asText()).isEqualTo("beside");
        assertThat(form.path("new").asText()).isEqualTo("drawer");
        assertThat(form.path("save").path("target").asText()).isEqualTo("overlay");
        assertThat(form.path("save").path("approval").asInt()).isEqualTo(1);
        assertThat(texts(form.path("steps"), "id")).containsExactly("who", "what", "check");
        assertThat(texts(form.path("fields"), "id")).contains("trade_id", "counterparty", "notional", "maturity_date");
    }

    /** The About text of the packs' kinds over the page's explain: a sentence rendered over the document with no failed expression, the glossary of its fields. */
    @Test
    void theAboutTextOfTheKindsRendersOverTheirPagesWithNoFailedExpression() throws Exception {
        List<String> failures = new ArrayList<>();
        for (String page : List.of("trade/MX-20000001", "trade/1000001", "netting-set/NS-ALDERSHOT-FRA", "collateral-balance/COLL-ALDERSHOT-FRA",
                "credit-limit/LIM-ALDERSHOT", "pnl-explain/PNL-COMM-1")) {
            JsonNode explain = server.get("/api/v1/views/" + page + "/explain");
            String text = explain.path("about").path("text").asText();
            if (text.isBlank() || text.contains("⚠") || explain.path("glossary").isEmpty()) {
                failures.add(page + ": " + text);
            }
        }
        assertThat(failures).as("kinds whose About text or glossary is missing or failed").isEmpty();
    }

    /** The folder listing a pack's samples reads: a guard that this class asks of a server that holds Banking's own packages. */
    @Test
    void theServerHoldsBankingsOwnPackages() throws IOException {
        assertThat(PackagedServer.packages()).isDirectory();
        try (Stream<Path> s = Files.list(PackagedServer.packages())) {
            assertThat(s.map(p -> p.getFileName().toString()).toList()).anyMatch(n -> n.startsWith("banking-")).anyMatch(n -> n.startsWith("trading_systems-"));
        }
    }
}
