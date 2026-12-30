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

import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.framework.server.security.TokenVerifier;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * VAR_GUIDE.md section 9, the three answers a limited viewer gets, on the scope's headline and the basket sheet, for every limited role of the
 * fixture ({@code desk-y}: DESK-Y at positions level; {@code division-head}: DESK-X in aggregate) over the tiny lake of {@link VarLakeFixture}:
 * an id outside the viewer's entries answers byte for byte as an id the date does not have (timings aside); an id the viewer sees only in
 * aggregate is refused with {@code 403 DRS-5002} and no figure; and no refusal names an id. {@link VarOutOfViewEngineRouteTest} runs them
 * again on the engine route.
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-deleted-date", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.pnl-vector=risk-lake", "drishti.sources.routes.position=var-positions",
        "drishti.sources.routes.scenario-set=risk-lake", "drishti.sources.routes.var-limit=risk-lake", "drishti.sources.routes.fx-scenario=risk-lake",
        "drishti.var.hierarchies.MGMT.title=Management", "drishti.var.hierarchies.MGMT.levels=DESK > TT_BOOK",
        "drishti.var.hierarchies.MGMT.level-names=desk > book", "drishti.var.hierarchies.MGMT.ids=leaf",
        "drishti.var.hierarchies.MGMT.limits=var-limit", "drishti.var.hierarchies.LEGAL.title=Legal entity",
        "drishti.var.hierarchies.LEGAL.levels=LEGAL_ENTITY", "drishti.var.hierarchies.LEGAL.ids=leaf",
        "drishti.var.hierarchies.LEGAL.limits=var-limit",
        "drishti.sources.routes.var-result=var-engine",
        "drishti.var.positions.rules[0].name=securities", "drishti.var.positions.rules[0].groups[0]=Fixed income",
        "drishti.var.positions.rules[0].key[0]=SECURITY_ID",
        "drishti.var.official.on-start=false",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.security.roles.desk-y.kinds[0]=*", "drishti.security.roles.desk-y.raw=true", "drishti.var.access.desk-y[MGMT~DESK-Y]=positions",
        "drishti.security.roles.division-head.kinds[0]=*", "drishti.security.roles.division-head.raw=true",
        "drishti.var.access.division-head[MGMT~DESK-X]=aggregate",
        "drishti.module.banking.var.threads=2", "drishti.var.tier.close-grace-seconds=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class VarOutOfViewTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-deleted-date");
    }

    static Path lake;

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-out-of-view-lake-" + System.nanoTime())).toAbsolutePath();
        VarLakeFixture.write(lake);
        VarPvFixture.writeRates(lake, VarLakeFixture.DAY);                 // the scenario FX the engine route reads for the fixture's EUR trades
        // a DESK-X position its source system sends whole (position grain), with its trades named; a zero P&L leaves every figure as it was
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("VECTOR_ID", "PV-" + WHOLE_POSITION);
        p.put("POSITION_ID", WHOLE_POSITION);
        p.put("GRAIN", "POSITION");
        p.put("SOURCE_SYSTEM", "WSS");
        p.put("TRADE_IDS", List.of(IN_WHOLE_POSITION, "TW-2"));
        p.put("BUSINESS_DATE", VarLakeFixture.DAY.toString());
        p.put("SCENARIO_SET_ID", "HS-20");
        p.put("BATCH_ID", "B-" + VarLakeFixture.DAY + "-01");
        p.put("LEGAL_ENTITY", "LE-A");
        p.put("DIVISION", "DIV-M");
        p.put("DESK", "DESK-X");
        p.put("TT_BOOK", "BOOK-2");
        p.put("PRODUCT_GROUP", "Rates");
        p.put("PRODUCT_TYPE", "IRS");
        p.put("CURRENCY", "USD");
        p.put("TRADE_STATUS", "VALIDATED");
        p.put("MATURITY_DATE", "2030-01-15");
        p.put("STATUS", "ok");
        p.put("REPORTING_CCY", "USD");
        p.put("PNL", new double[VarLakeFixture.N]);
        VarLakeFixture.table(lake, lake.resolve("_work"), "pnl-vector", "VECTOR_ID", List.of(p), List.of("TRADE_ID", "LEGAL_ENTITY", "DIVISION",
                "DESK", "TT_BOOK", "PRODUCT_GROUP", "PRODUCT_TYPE", "CURRENCY", "TRADE_STATUS", "MATURITY_DATE", "STATUS", "REPORTING_CCY",
                "SCENARIO_SET_ID", "BATCH_ID"), "PNL", "append");
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
    }

    /** A DESK-X position sent whole by its source system, and one of the trades it names. */
    static final String WHOLE_POSITION = "PW-X";
    static final String IN_WHOLE_POSITION = "TW-1";

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired VarService systemBasketsOf;
    final ObjectMapper json = new ObjectMapper();

    /** The keys that are timings or ids of one request: they differ between any two asks and tell nothing of the rows. */
    static final Set<String> TIMINGS = Set.of("computeMs", "computedAt", "cache", "loadedMs", "requestId");
    /** What no refusal to a limited viewer may hold: the fixture's trade, counterparty and position ids. */
    static final List<String> IDS = List.of("T1", "T3", "T5", "CP-1", "CP-2", "POS-", "PW-X");

    /** Every answer of the class that is a refusal: each is checked for ids. */
    final List<String> refusals = new ArrayList<>();

    @BeforeEach
    void systemBaskets() {
        VarLakeFixture.systemBaskets(systemBasketsOf);
    }

    private String as(String user, String role) {
        return "Bearer " + tokens.mint(user, List.of(role), 300);
    }

    /** The scope's headline as {@code auth}; {@code asked} is the id the caller typed (a refusal may say back the caller's own word). */
    private MockHttpServletResponse scope(String scope, String asked, String auth) throws Exception {
        MockHttpServletResponse r = mvc.perform(get("/api/v1/risk/var/scope").param("scope", scope).param("asOf", VarLakeFixture.DAY.toString())
                .header("Authorization", auth)).andReturn().getResponse();
        keep(r, asked);
        return r;
    }

    private MockHttpServletResponse sheet(Map<String, Object> sheet, String asked, String auth) throws Exception {
        MockHttpServletResponse r = mvc.perform(post("/api/v1/risk/var/basket/sheet").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(sheet))).andReturn().getResponse();
        keep(r, asked);
        return r;
    }

    private void keep(MockHttpServletResponse r, String asked) throws Exception {
        if (r.getStatus() >= 400) {
            refusals.add(r.getStatus() + " " + r.getContentAsString().replace(asked, "<ID>"));
        }
    }

    private static Map<String, Object> sheet(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    /** The answer with the asked id replaced by one token and the timings taken out: what is left must be the same bytes. */
    private String normal(MockHttpServletResponse r, String id) throws Exception {
        String body = r.getContentAsString().replace(id, "<ID>");
        JsonNode n = json.readTree(body);
        strip(n);
        return r.getStatus() + " " + json.writeValueAsString(n);
    }

    private static void strip(JsonNode n) {
        if (n instanceof ObjectNode o) {
            o.remove(TIMINGS);
            o.elements().forEachRemaining(VarOutOfViewTest::strip);
        } else if (n != null && n.isArray()) {
            n.forEach(VarOutOfViewTest::strip);
        }
    }

    private void sameAsUnknownOnTheScope(String auth, String word, String outside, String unknown) throws Exception {
        String a = normal(scope(word + ":" + outside, outside, auth), outside);
        String b = normal(scope(word + ":" + unknown, unknown, auth), unknown);
        assertThat(a).as(word + ":" + outside + " answers as " + word + ":" + unknown).isEqualTo(b);
    }

    private void sameAsUnknownInHints(String auth, String outside, String unknown) throws Exception {
        String a = normal(hints("TRD:" + outside, outside, auth), outside);
        String b = normal(hints("TRD:" + unknown, unknown, auth), unknown);
        assertThat(a).as("hints TRD:" + outside + " answer as TRD:" + unknown).isEqualTo(b);
    }

    private MockHttpServletResponse hints(String q, String asked, String auth) throws Exception {
        MockHttpServletResponse r = mvc.perform(get("/api/v1/risk/var/hints").param("q", q).param("asOf", VarLakeFixture.DAY.toString())
                .header("Authorization", auth)).andReturn().getResponse();
        keep(r, asked);
        return r;
    }

    private void sameAsUnknownInAWhatIf(String auth, String outside, String unknown) throws Exception {
        String a = normal(whatIf(outside, auth), outside);
        String b = normal(whatIf(unknown, auth), unknown);
        assertThat(a).as("what-if of TRD:" + outside + " answers as TRD:" + unknown).isEqualTo(b);
    }

    private MockHttpServletResponse whatIf(String trade, String auth) throws Exception {
        MockHttpServletResponse r = mvc.perform(post("/api/v1/risk/var/what-if").param("asOf", VarLakeFixture.DAY.toString())
                .header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(sheet("scope", "DESK:DESK-Y", "items", List.of(sheet("copyOf", "TRD:" + trade, "factor", 1)))))).andReturn().getResponse();
        keep(r, trade);
        return r;
    }

    private void sameAsUnknownOnTheSheet(String auth, String column, String outside, String unknown) throws Exception {
        String a = normal(sheet(sheet(column, List.of(outside)), outside, auth), outside);
        String b = normal(sheet(sheet(column, List.of(unknown)), unknown, auth), unknown);
        assertThat(a).as("sheet " + column + " " + outside + " answers as " + unknown).isEqualTo(b);
    }

    @Test
    void anIdOutsideTheViewAnswersAsAnUnknownId() throws Exception {
        String yan = as("yan", "desk-y");
        String dora = as("dora", "division-head");
        // desk-y sees DESK-Y one by one: DESK-X's trade, counterparty, desk and position are ids the date does not have
        sameAsUnknownOnTheScope(yan, "TRD", "T1", "T-NONE");
        sameAsUnknownOnTheScope(yan, "CPTY", "CP-1", "CP-NOPE");
        sameAsUnknownOnTheScope(yan, "DESK", "DESK-X", "NOPE");
        sameAsUnknownOnTheScope(yan, "POS", VarLakeFixture.POS_A, "POS-NOPE");
        // a DESK-X trade that is not live (cancelled), and one in a DESK-X position sent whole: the words of an id the date does not have
        for (String outside : List.of("T6", IN_WHOLE_POSITION)) {
            sameAsUnknownOnTheScope(yan, "TRD", outside, "T-NONE");
            sameAsUnknownOnTheSheet(yan, "TRD", outside, "T-NONE");
            sameAsUnknownInHints(yan, outside, "T-NONE");
            sameAsUnknownInAWhatIf(yan, outside, "T-NONE");
        }
        sameAsUnknownOnTheScope(yan, "POS", WHOLE_POSITION, "POS-NOPE");
        // division-head sees DESK-X in aggregate and nothing of DESK-Y
        sameAsUnknownOnTheScope(dora, "TRD", "T5", "T-NONE");
        sameAsUnknownOnTheScope(dora, "CPTY", "CP-2", "CP-NOPE");
        sameAsUnknownOnTheScope(dora, "DESK", "DESK-Y", "NOPE");
        sameAsUnknownOnTheScope(dora, "POS", VarLakeFixture.POS_D, "POS-NOPE");
        // the basket sheet: the same, cell by cell
        sameAsUnknownOnTheSheet(yan, "TRD", "T1", "T-NONE");
        sameAsUnknownOnTheSheet(yan, "POS", VarLakeFixture.POS_A, "POS-NOPE");
        sameAsUnknownOnTheSheet(yan, "CPTY", "CP-1", "CP-NOPE");
        sameAsUnknownOnTheSheet(yan, "DESK", "DESK-X", "NOPE");
        sameAsUnknownOnTheSheet(dora, "TRD", "T5", "T-NONE");
        sameAsUnknownOnTheSheet(dora, "POS", VarLakeFixture.POS_D, "POS-NOPE");
        sameAsUnknownOnTheSheet(dora, "CPTY", "CP-2", "CP-NOPE");
        sameAsUnknownOnTheSheet(dora, "DESK", "DESK-Y", "NOPE");
        noRefusalNamesAnId();
    }

    private void refusedWithoutAFigure(MockHttpServletResponse r, String what) throws Exception {
        assertThat(r.getStatus()).as(what + ": " + r.getContentAsString()).isEqualTo(403);
        JsonNode n = json.readTree(r.getContentAsString());
        assertThat(n.path("code").asText()).as(what).isEqualTo("DRS-5002");
        for (String f : List.of("sumOfParts", "var", "es", "trades")) {
            assertThat(n.has(f)).as(what + " holds no " + f).isFalse();
        }
    }

    @Test
    void aTradeSeenInAggregateIsRefusedWithoutAFigure() throws Exception {
        String dora = as("dora", "division-head");
        // the sheet: no standalone VaR of a part seen in aggregate (plus or minus)
        refusedWithoutAFigure(sheet(sheet("TRD", List.of("T1")), "T1", dora), "sheet TRD T1");
        refusedWithoutAFigure(sheet(sheet("POS", List.of(VarLakeFixture.POS_A)), VarLakeFixture.POS_A, dora), "sheet POS A");
        refusedWithoutAFigure(sheet(sheet("CPTY", List.of("CP-1")), "CP-1", dora), "sheet CPTY CP-1");
        refusedWithoutAFigure(sheet(sheet("wholeBank", true, "op", List.of("-"), "TRD", List.of("T1")), "T1", dora), "whole bank minus T1");
        // the scope: the same three words and a basket-type system basket holding DESK-X trades
        refusedWithoutAFigure(scope("TRD:T1", "T1", dora), "scope TRD:T1");
        refusedWithoutAFigure(scope("POS:" + VarLakeFixture.POS_A, VarLakeFixture.POS_A, dora), "scope POS A");
        refusedWithoutAFigure(scope("CPTY:CP-1", "CP-1", dora), "scope CPTY:CP-1");
        refusedWithoutAFigure(scope("PORT:PF-MIX", "PF-MIX", dora), "scope PORT:PF-MIX");
        refusedWithoutAFigure(scope("BANK - TRD:T1", "T1", dora), "scope BANK - TRD:T1");
        assertThat(refusals).hasSize(9);
        // and what the viewer sees in aggregate still computes as a node
        MockHttpServletResponse desk = scope("DESK:DESK-X", "DESK-X", dora);
        assertThat(desk.getStatus()).isEqualTo(200);
        assertThat(json.readTree(desk.getContentAsString()).get("var").asDouble()).isEqualTo(390);
        noRefusalNamesAnId();
    }

    @Test
    void atPositionsLevelTheViewerGetsTheFigures() throws Exception {
        String yan = as("yan", "desk-y");
        MockHttpServletResponse t5 = scope("TRD:T5", "T5", yan);
        assertThat(t5.getStatus()).as(t5.getContentAsString()).isEqualTo(200);
        assertThat(json.readTree(t5.getContentAsString()).get("var").asDouble()).isEqualTo(450);
        MockHttpServletResponse mix = scope("PORT:PF-MIX", "PF-MIX", yan);
        assertThat(mix.getStatus()).as(mix.getContentAsString()).isEqualTo(200);
        assertThat(json.readTree(mix.getContentAsString()).get("var").asDouble()).as("their DESK-Y part of the system basket").isEqualTo(450);
        MockHttpServletResponse s = sheet(sheet("TRD", List.of("T5")), "T5", yan);
        assertThat(s.getStatus()).isEqualTo(200);
        assertThat(json.readTree(s.getContentAsString()).get("sumOfParts").asDouble()).isEqualTo(450);
    }

    /** VAR_GUIDE.md section 9: a refusal to a limited viewer names no trade, counterparty or position. */
    private void noRefusalNamesAnId() {
        for (String r : refusals) {
            for (String id : IDS) {
                assertThat(r).as("a refusal names no id").doesNotContain(id);
            }
        }
    }
}
