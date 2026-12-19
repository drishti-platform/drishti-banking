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

import com.ash.drishtiplatform.lake.tck.TestRoots;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ash.drishtiplatform.quant.var.VarCalc;
import com.ash.drishtiplatform.quant.var.VarMath;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.framework.server.security.TokenVerifier;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The scenario window and the confidences (VAR_GUIDE.md section 18.5). With {@code drishti.module.banking.var.window: 25} a date whose set holds
 * 40 scenarios is computed on its newest 25: equal, for the bank and every node, to a date whose set holds only those 25 (its rows cut to
 * them at load); the provenance says the window; a window or a confidence asked per request recomputes the headline, labelled and never
 * official; at 95% the rank is ceil(N x 0.05); a window below 20 or a confidence outside (0.5, 1) is refused at start.
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-mr-cube-cap", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.pnl-vector=risk-lake", "drishti.sources.routes.position=var-positions",
        "drishti.sources.routes.scenario-set=risk-lake", "drishti.sources.routes.var-limit=risk-lake",
        "drishti.var.hierarchies.MGMT.title=Management", "drishti.var.hierarchies.MGMT.levels=DESK > TT_BOOK",
        "drishti.var.hierarchies.MGMT.level-names=desk > book", "drishti.var.hierarchies.MGMT.ids=leaf",
        "drishti.var.hierarchies.MGMT.limits=var-limit", "drishti.var.hierarchies.LEGAL.title=Legal entity",
        "drishti.var.hierarchies.LEGAL.levels=LEGAL_ENTITY", "drishti.var.hierarchies.LEGAL.ids=leaf",
        "drishti.var.hierarchies.LEGAL.limits=var-limit",
        "drishti.module.banking.var.window=25",
        "drishti.var.official.on-start=false", "drishti.var.official.publish=false", "drishti.var.currencies=USD",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.module.banking.var.threads=2", "drishti.var.tier.close-grace-seconds=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class VarWindowApiTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-mr-cube-cap");
    }

    /** A set of 40 scenarios. */
    static final LocalDate LONG = VarLakeFixture.DAY;
    /** A set of only the newest 25 of them, the rows cut to them. */
    static final LocalDate SHORT = LONG.plusDays(1);
    static final int M = 40;
    static final int W = 25;
    static Path lake;

    static List<String> dates() {
        List<String> out = new ArrayList<>();
        LocalDate d = LocalDate.of(2026, 7, 1);
        while (out.size() < M) {
            if (d.getDayOfWeek().getValue() < 6) {
                out.add(d.toString());
            }
            d = d.plusDays(1);
        }
        return out;
    }

    static double[] vector(String id, int n) {
        java.util.SplittableRandom r = new java.util.SplittableRandom(id.hashCode());
        double[] v = new double[M];
        for (int j = 0; j < M; j++) {
            v[j] = Math.round(r.nextGaussian() * 1000);
        }
        return java.util.Arrays.copyOfRange(v, M - n, M);
    }

    static void write(LocalDate day, int n, String set) throws Exception {
        VarLakeFixture.write(lake, day, 1.0, false, false);              // the hierarchy, the portfolios
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String[] t : new String[][] {{"T1", "BOOK-1", "DESK-X", "LE-A"}, {"T3", "BOOK-1", "DESK-X", "LE-A"}, {"T4", "BOOK-2", "DESK-X",
                "LE-A"}, {"T5", "BOOK-3", "DESK-Y", "LE-B"}}) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("VALUE_TYPE", "PNL");
            d.put("GRAIN", "TRADE");
            d.put("TRADE_ID", t[0]);
            d.put("CURRENCY", "USD");
            d.put("SOURCE_SYSTEM", "MUREX");
            d.put("VECTOR_ID", "PV-" + t[0]);
            d.put("BUSINESS_DATE", day.toString());
            d.put("SCENARIO_SET_ID", set);
            d.put("BATCH_ID", "B-" + day + "-01");
            d.put("LEGAL_ENTITY", t[3]);
            d.put("DIVISION", "DIV-M");
            d.put("DESK", t[2]);
            d.put("TT_BOOK", t[1]);
            d.put("PORTFOLIO", t[1]);
            d.put("PRODUCT_GROUP", "Rates");
            d.put("PRODUCT_TYPE", "IRS");
            d.put("COUNTERPARTY", "CP-1");
            d.put("DIRECTION", "LONG");
            d.put("QUANTITY", 1.0);
            d.put("PV", 1000.0);
            d.put("TRADE_STATUS", "VALIDATED");
            d.put("MATURITY_DATE", "2030-01-15");
            d.put("STATUS", "ok");
            d.put("REPORTING_CCY", "USD");
            d.put("PNL", vector(t[0], n));
            rows.add(d);
        }
        Path work = Files.createDirectories(lake.resolve("_work"));
        VarLakeFixture.table(lake, work, "pnl-vector", "VECTOR_ID", rows, List.of("TRADE_ID", "LEGAL_ENTITY", "DIVISION", "DESK", "TT_BOOK",
                "PORTFOLIO", "PRODUCT_GROUP", "PRODUCT_TYPE", "COUNTERPARTY", "DIRECTION", "QUANTITY", "PV", "TRADE_STATUS", "MATURITY_DATE",
                "STATUS", "REPORTING_CCY", "SCENARIO_SET_ID", "BATCH_ID"), "PNL");
        List<String> all = dates();
        VarLakeFixture.table(lake, work, "scenario-set", "SCENARIO_SET_ID", List.of(Map.of("SCENARIO_SET_ID", set, "BUSINESS_DATE",
                day.toString(), "SCENARIO_DATES", all.subList(M - n, M))), List.of(), null);
    }

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-window-lake-"+ System.nanoTime())).toAbsolutePath();
        write(LONG, M, "HS-40");
        write(SHORT, W, "HS-25");
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        r.add("drishti.var.tier.dir", () -> lake.resolve("hot").toString());
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired VarService svc;
    final ObjectMapper json = new ObjectMapper();

    private JsonNode ask(String url, String scope, LocalDate day) throws Exception {
        var req = get(url).param("scope", scope).param("asOf", day.toString()).header("Authorization", "Bearer " + tokens.mint("rita",
                List.of("risk"), 300));
        return json.readTree(mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void theNewestNScenariosOfALongerSetEqualASetOfOnlyThose() throws Exception {
        assertThat(svc.date(LONG).book().width()).isEqualTo(W);
        for (String node : svc.date(SHORT).book().nodes().keySet()) {
            JsonNode a = ask("/api/v1/risk/var/scope/path?size=1", "NODE:" + node, LONG);
            JsonNode e = ask("/api/v1/risk/var/scope/path?size=1", "NODE:" + node, SHORT);
            assertThat(a.get("var").asDouble()).as(node).isEqualTo(e.get("var").asDouble());
            assertThat(a.get("es").asDouble()).as(node).isEqualTo(e.get("es").asDouble());
            assertThat(a.get("series").toString()).as(node).isEqualTo(e.get("series").toString());
        }
        JsonNode bank = ask("/api/v1/risk/var/scope", "BANK", LONG);
        assertThat(bank.get("scenarios").asInt()).isEqualTo(W);
        assertThat(bank.get("k").asInt()).isEqualTo(VarMath.rank(W, 0.99));
        assertThat(bank.at("/provenance/scenarioWindow/note").asText()).isEqualTo("newest 25 of 40 scenarios (" + dates().get(M - W) + " … "
                + dates().get(M - 1) + ")");
        assertThat(ask("/api/v1/risk/var/scope", "BANK", SHORT).at("/provenance/scenarioWindow/note").asText()).startsWith("all 25 scenarios");
    }

    @Test
    void aWindowOrAConfidenceAskedPerRequestIsLabelledAndNeverOfficial() throws Exception {
        JsonNode b = ask("/api/v1/risk/var/scope?window=20&confidence=0.95", "BANK", LONG);
        double[] v = svc.scoped(null, "NODE:MGMT~BANK", LONG, null).vector();
        VarCalc.Measures m = new VarCalc(0.95, 0.975, svc.calc().rule(), svc.calc().window(), svc.calc().scaleToVar())
                .measures(java.util.Arrays.copyOfRange(v, v.length - 20, v.length));
        assertThat(b.get("var").asDouble()).isCloseTo(m.var(), within(0.5));
        assertThat(b.get("k").asInt()).isEqualTo(1);                                    // ceil(20 x 0.05)
        assertThat(b.get("confidence").asDouble()).isEqualTo(0.95);
        assertThat(b.at("/override/official").asBoolean()).isFalse();
        assertThat(b.at("/override/note").asText()).contains("newest 20 of 25").contains("95.0%");
        assertThat(ask("/api/v1/risk/var/scope?window=60", "BANK", LONG).at("/override/warning").asText()).contains("all of them used");
        var bad = get("/api/v1/risk/var/scope").param("scope", "BANK").param("confidence", "1.2").header("Authorization", "Bearer "
                + tokens.mint("rita", List.of("risk"), 300));
        assertThat(json.readTree(mvc.perform(bad).andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString())
                .get("detail").asText()).contains("not in (0.5, 1)");
    }

    @Test
    void theRankFollowsTheConfidenceAndBadSettingsAreRefusedAtStart() {
        assertThat(VarMath.rank(509, 0.95)).isEqualTo(26);                              // ceil(509 x 0.05): the demo set at 95%
        assertThat(VarMath.rank(250, 0.99)).isEqualTo(3);                               // the 3rd worst of 250
        assertThat(VarMath.rank(250, 0.975)).isEqualTo(7);                              // ES: the mean of the 7 worst
        assertThatThrownBy(() -> VarProperties.checkWindow("10", "drishti.module.banking.var.window")).hasMessageContaining("below 20");
        assertThatThrownBy(() -> VarProperties.checkWindow("two years", "drishti.module.banking.var.window")).hasMessageContaining("neither all");
        assertThatThrownBy(() -> VarProperties.checkConfidence(1.0, "drishti.module.banking.var.confidence")).hasMessageContaining("not in (0.5, 1)");
        assertThatThrownBy(() -> VarProperties.checkConfidence(0.4, "drishti.module.banking.var.es-confidence")).hasMessageContaining("not in (0.5, 1)");
        assertThat(VarProperties.checkWindow(" ALL ", "x")).isEqualTo("all");
        // the hot file's digest has the window in it: a change is never masked by a file built before
        LocalDate d = LONG;
        assertThat(VarTier.digest(d, "v", "h", "HS-40|window=25", "r")).isNotEqualTo(VarTier.digest(d, "v", "h", "HS-40", "r"));
    }

    @Test
    void theSmoothedTailRuleIsAPerViewChoiceWithItsOwnNumbersAndNeverTheOfficialOnes() throws Exception {
        double[] v = svc.scoped(null, "NODE:MGMT~BANK", LONG, null).vector();
        JsonNode before = ask("/api/v1/risk/var/scope?confidence=0.95", "BANK", LONG);
        JsonNode s = ask("/api/v1/risk/var/scope?confidence=0.95&rankRule=smoothed&tailDecay=0.6", "BANK", LONG);
        double expect = VarMath.var(java.util.Arrays.copyOfRange(v, v.length - W, v.length), 0.95, VarMath.RankRule.SMOOTHED, 0.6);
        assertThat(s.get("var").asDouble()).isCloseTo(expect, within(0.5));
        assertThat(s.get("var").asDouble()).isGreaterThanOrEqualTo(before.get("var").asDouble() - 0.5);
        assertThat(s.get("var").asDouble()).isNotEqualTo(before.get("var").asDouble());
        // the standard view is the same bits after a smoothed one was asked (a cache key per rule), and without any rule parameter
        JsonNode after = ask("/api/v1/risk/var/scope?confidence=0.95", "BANK", LONG);
        assertThat(after.get("var").asDouble()).isEqualTo(before.get("var").asDouble());
        assertThat(after.get("es").asDouble()).isEqualTo(before.get("es").asDouble());
        // the decay defaults to the setting; outside 0.20 to 0.80 and non-numbers are refused in words, never clamped
        assertThat(ask("/api/v1/risk/var/scope?confidence=0.95&rankRule=smoothed", "BANK", LONG).get("var").asDouble())
                .isCloseTo(VarMath.var(java.util.Arrays.copyOfRange(v, v.length - W, v.length), 0.95, VarMath.RankRule.SMOOTHED, 0.5), within(0.5));
        for (String bad : new String[] {"rankRule=smoothed&tailDecay=0.19", "rankRule=smoothed&tailDecay=0.81", "rankRule=smoothed&tailDecay=NaN",
                "rankRule=smoothed&tailDecay=abc", "rankRule=bogus", "tailDecay=0.5"}) {
            var req = get("/api/v1/risk/var/scope?confidence=0.95&" + bad).param("scope", "BANK").header("Authorization", "Bearer " + tokens.mint("rita", List.of("risk"), 300));
            String detail = json.readTree(mvc.perform(req).andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString()).get("detail").asText();
            assertThat(detail).as(bad).containsAnyOf("0.2", "standard or smoothed", "belongs to");
        }
        assertThatThrownBy(() -> new VarProperties(null, null, null, "smoothed", null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null)).hasMessageContaining("per-view choice");
    }

    /** The page's request: raw call with query text; the body as a tree. */
    private JsonNode raw(String url, int expect) throws Exception {
        var req = get(url).header("Authorization", "Bearer " + tokens.mint("rita", List.of("risk"), 300));
        return json.readTree(mvc.perform(req).andExpect(status().is(expect)).andReturn().getResponse().getContentAsString());
    }

    /** An answer without the fields that change from call to call ({@code computeMs} is the answer's own wall-clock: the engine's name for it, with the older names). */
    private static JsonNode steady(JsonNode n) {
        JsonNode c = n.deepCopy();
        strip(c);
        return c;
    }

    private static void strip(JsonNode n) {
        if (n instanceof com.fasterxml.jackson.databind.node.ObjectNode o) {
            // wall-clock fields are never compared: each present one must be a number >= 0, then it leaves the comparison
            for (String k : new java.util.ArrayList<>(java.util.stream.StreamSupport.stream(java.util.Spliterators.spliteratorUnknownSize(o.fieldNames(), 0), false).toList())) {
                if (k.endsWith("Ms") || k.equals("ms") || k.equals("computedAt")) {
                    if (k.endsWith("Ms") || k.equals("ms")) {
                        assertThat(o.get(k).isNumber() && o.get(k).asLong() >= 0).as(k).isTrue();
                    }
                    o.remove(k);
                }
            }
        }
        n.forEach(VarWindowApiTest::strip);
    }

    @Test
    void theTailPointOnTheVarApiIsTheCubesRuleAndStandardIsUntouched() throws Exception {
        String d = "&asOf=" + LONG;
        JsonNode st = raw("/api/v1/risk/var/status", 200);
        assertThat(st.get("tailDecay").asDouble()).isEqualTo(0.5);
        assertThat(st.get("tailDecayMin").asDouble()).isEqualTo(0.2);
        assertThat(st.get("tailDecayMax").asDouble()).isEqualTo(0.8);
        // Standard: the parameter names the same rule as no parameter, to the byte; the lens carries no rule
        JsonNode plain = raw("/api/v1/risk/var/scope?scope=BANK&confidence=0.95" + d, 200);
        JsonNode named = raw("/api/v1/risk/var/scope?scope=BANK&confidence=0.95&rankRule=standard" + d, 200);
        assertThat(plain.findValues("computeMs")).as("the answer names its own compute time: the one field that differs from call to call").isNotEmpty()
                .allSatisfy(ms -> assertThat(ms.asLong()).isGreaterThanOrEqualTo(0));
        assertThat(steady(named)).isEqualTo(steady(plain));
        assertThat(plain.at("/lens").has("rankRule")).isFalse();
        assertThat(plain.at("/lens").has("tailDecay")).isFalse();
        // Smoothed: (L2 + 0.35 x L1) / 1.35 over the two worst days (k = 2: 25 days at 95%)
        JsonNode worst = raw("/api/v1/risk/var/scope/path?scope=BANK&confidence=0.95" + d, 200).get("worst");
        double l1 = -worst.get(0).get("pnl").asDouble();
        double l2 = -worst.get(1).get("pnl").asDouble();
        JsonNode sm = raw("/api/v1/risk/var/scope?scope=BANK&confidence=0.95&rankRule=smoothed&tailDecay=0.35" + d, 200);
        assertThat(sm.get("var").asDouble()).isCloseTo((l2 + 0.35 * l1) / 1.35, within(0.5));
        assertThat(sm.get("var").asDouble()).isGreaterThanOrEqualTo(plain.get("var").asDouble() - 0.5);
        assertThat(sm.get("es").asDouble()).isEqualTo(plain.get("es").asDouble());
        assertThat(sm.at("/lens/rankRule").asText()).isEqualTo("smoothed");
        assertThat(sm.at("/lens/tailDecay").asDouble()).isEqualTo(0.35);
        assertThat(sm.at("/lens/describe").asText()).startsWith("smoothed tail rule (decay 0.35)");
        // the same rule on the path, the tree and the contributions
        JsonNode smPath = raw("/api/v1/risk/var/scope/path?scope=BANK&confidence=0.95&rankRule=smoothed&tailDecay=0.35" + d, 200);
        assertThat(smPath.get("var").asDouble()).isCloseTo(sm.get("var").asDouble(), within(0.5));
        JsonNode stTree = raw("/api/v1/risk/var/tree?confidence=0.95" + d, 200);
        JsonNode smTree = raw("/api/v1/risk/var/tree?confidence=0.95&rankRule=smoothed&tailDecay=0.35" + d, 200);
        assertThat(smTree.get("nodes").size()).isEqualTo(stTree.get("nodes").size());
        for (int i = 0; i < smTree.get("nodes").size(); i++) {
            JsonNode a = smTree.get("nodes").get(i);
            assertThat(a.get("var").asDouble()).as(a.get("id").asText()).isGreaterThanOrEqualTo(stTree.get("nodes").get(i).get("var").asDouble() - 0.5);
            assertThat(a.get("var").asDouble()).as(a.get("id").asText()).isCloseTo(
                    raw("/api/v1/risk/var/scope?scope=" + a.get("scope").asText() + "&confidence=0.95&rankRule=smoothed&tailDecay=0.35" + d, 200)
                            .get("var").asDouble(), within(0.5));
        }
        JsonNode by = raw("/api/v1/risk/var/scope/contributions?scope=BANK&by=child&confidence=0.95&rankRule=smoothed&tailDecay=0.35" + d, 200);
        assertThat(by.get("var").asDouble()).isCloseTo(sm.get("var").asDouble(), within(0.5));
        assertThat(by.get("sumComponent").asDouble()).isCloseTo(by.get("var").asDouble(), within(0.01));
        // the history of a smoothed view replays with its own rule: its rows carry the smoothed VaR, never the official records or the Standard ones
        JsonNode hist = raw("/api/v1/risk/var/scope/history?scope=BANK&confidence=0.95&rankRule=smoothed&tailDecay=0.35" + d, 200);
        assertThat(hist.get("mode").asText()).isEqualTo("replay");
        assertThat(hist.get("note").asText()).contains("smoothed VaR");
        assertThat(hist.get("rows").get(0).get("var").asDouble()).isCloseTo(sm.get("var").asDouble(), within(0.5));
        // a smoothed request is answered in-tree even when the engine path is named
        assertThat(raw("/api/v1/risk/var/scope?scope=BANK&confidence=0.95&rankRule=smoothed&tailDecay=0.35&path=engine" + d, 200).get("var").asDouble())
                .isCloseTo(sm.get("var").asDouble(), within(0.5));
        // refused in words on three routes; the bounds themselves are accepted
        for (String route : new String[] {"/scope?scope=BANK", "/scope/path?scope=BANK", "/tree?"}) {
            for (String bad : new String[] {"rankRule=smoothed&tailDecay=0.19", "rankRule=smoothed&tailDecay=0.81", "rankRule=smoothed&tailDecay=x", "tailDecay=0.5",
                    "rankRule=bogus"}) {
                raw("/api/v1/risk/var" + route + "&" + bad + d, 400);
            }
            raw("/api/v1/risk/var" + route + "&rankRule=smoothed&tailDecay=0.20" + d, 200);
            raw("/api/v1/risk/var" + route + "&rankRule=smoothed&tailDecay=0.80" + d, 200);
        }
    }
}
