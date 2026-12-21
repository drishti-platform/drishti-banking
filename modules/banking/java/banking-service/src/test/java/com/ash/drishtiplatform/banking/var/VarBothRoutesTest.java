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

import com.ash.drishtiplatform.api.kernel.services.Engines;
import com.ash.drishtiplatform.api.kernel.services.Kernel;
import com.ash.drishtiplatform.banking.official.RiskEngineJars;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.framework.server.security.TokenVerifier;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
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
 * Every rule of the in-tree intake ({@link VarRuleBooks}) on both routes, with Drishti Risk's own market-risk engine in the server. The engine
 * route gives the in-tree route's figures, its own or the server's, or it refuses in words: never another figure. Where the engine refuses,
 * its code is asserted, so that a date is not answered by the server's own route for another reason. A rule added to the intake without a
 * book here fails {@link #everyPlaceThatRefusesARowOrADateIsCounted}.
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-intraday-api", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.pnl-vector=risk-lake", "drishti.sources.routes.position=var-positions",
        "drishti.sources.routes.scenario-set=risk-lake", "drishti.sources.routes.var-limit=risk-lake",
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
        "drishti.var.official.on-start=false", "drishti.var.official.publish=false", "drishti.var.official.enabled=false",
        "drishti.module.banking.var.route=engine", "drishti.module.banking.var.window=" + VarRuleBooks.WINDOW,
        "drishti.engine-lib.poll-seconds=1", "drishti.var.version-check=1s", "drishti.module.banking.var.hot-dates=4",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.module.banking.var.threads=2", "drishti.var.currencies[0]=USD", "drishti.var.tier.close-grace-seconds=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class VarBothRoutesTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-intraday-api");
    }

    private static final String VAR = "/api/v1/risk/var";

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-both-routes-" + System.nanoTime())).toAbsolutePath();
        VarRuleBooks.write(lake);
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        r.add("drishti.var.tier.dir", () -> lake.resolve("hot").toString());
        Path engines = RiskEngineJars.folder("market");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired Engines engines;
    @Autowired VarService svc;
    final ObjectMapper json = new ObjectMapper();

    private record Answer(int status, String text, JsonNode body) {}

    private Answer ask(VarRuleBooks.Rule rule, String what, Map<String, String> more, String route) throws Exception {
        long end = System.nanoTime() + 90_000_000_000L;
        while (true) {
            MockHttpServletRequestBuilder req = get(VAR + what).param("asOf", rule.day().toString())
                    .header("Authorization", "Bearer " + tokens.mint("rita", List.of("risk"), 300));
            more.forEach(req::param);
            if (route != null) {
                req.param("path", route);
            }
            MockHttpServletResponse a = mvc.perform(req).andReturn().getResponse();
            String text = a.getContentAsString();
            if (!text.contains("not running here")) {
                return new Answer(a.getStatus(), text, json.readTree(text));
            }
            assertThat(System.nanoTime()).as("the engine runs").isLessThan(end);
            Thread.sleep(250);
        }
    }

    /** What a screen of the date asks for; {@code name -> path and parameters}. */
    private static Map<String, Map.Entry<String, Map<String, String>>> screens(VarRuleBooks.Rule rule) {
        Map<String, Map.Entry<String, Map<String, String>>> out = new LinkedHashMap<>();
        out.put("headline", Map.entry("/scope", Map.of("scope", "BANK")));
        out.put("path", Map.entry("/scope/path", Map.of("scope", "BANK")));
        if (rule.asked().isEmpty()) {
            out.put("trades", Map.entry("/scope/contributions", Map.of("scope", "BANK", "by", "trade")));
            out.put("positions", Map.entry("/scope/contributions", Map.of("scope", "BANK", "by", "position")));
            out.put("tree", Map.entry("/tree", Map.of()));
        }
        return out;
    }

    /** Every figure and word of an answer but what tells the routes apart: its path, its provenance and the warning that gives the reason. */
    private static Map<String, String> figures(JsonNode n) {
        Map<String, String> out = new TreeMap<>();
        walk("", n, out);
        out.keySet().removeIf(k -> k.equals("/asOf") || k.equals("/window") || k.startsWith("/hierarch")     // what the engine's answer repeats of the request
                || k.equals("/maturedSwitch/kept"));                    // the engine path opens no date to count what its switch could add
        return out;
    }

    private static void walk(String at, JsonNode n, Map<String, String> out) {
        if (n.isObject()) {
            n.fields().forEachRemaining(f -> {
                if (!java.util.Set.of("path", "provenance", "warnings", "computedAt", "tier", "engine", "ms", "computeMs", "elapsedMs", "dataVersion").contains(f.getKey())) {
                    walk(at + "/" + f.getKey(), f.getValue(), out);
                }
            });
        } else if (n.isArray()) {
            for (int i = 0; i < n.size(); i++) {
                walk(at + "/" + i, n.get(i), out);
            }
        } else if (n.isNumber()) {
            out.put(at, java.math.BigDecimal.valueOf(n.asDouble()).setScale(2, java.math.RoundingMode.HALF_EVEN).toPlainString());   // to the cent
        } else {
            out.put(at, n.asText());
        }
    }

    /** The code the engine itself refuses the rule's question with, or null: it answers. */
    private String engineCode(VarRuleBooks.Rule rule) {
        Map<String, Object> params = VarEngineAsk.params(VarRuleBooks.WINDOW, VarDate.USD);
        if (rule.asked().containsKey("set")) {
            params.put("stressed", true);
        }
        String output = rule.asked().containsKey("set") ? "node-var-horizon" : "node-var";
        try {
            var a = engines.ask(new com.ash.drishtiplatform.api.kernel.security.Principal("rita", List.of("risk")), "market-risk", List.of(output), params, Map.of("date", rule.day().toString()));
            return !VarEngineAsk.rows(a, output).isEmpty() ? null : a.missing().toString().matches(".*not found: risk/(scenario-set|fx-scenario)@.*") ? "" : "no rows: " + a.missing();
        } catch (Kernel.Refused r) {
            return r.code();
        }
    }

    static List<VarRuleBooks.Rule> rules() {
        return VarRuleBooks.all();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rules")
    void theEngineRouteGivesTheInTreeFigureOrRefusesInWords(VarRuleBooks.Rule rule) throws Exception {
        org.assertj.core.api.SoftAssertions all = new org.assertj.core.api.SoftAssertions();
        for (var screen : screens(rule).entrySet()) {
            Map<String, String> params = new LinkedHashMap<>(screen.getValue().getValue());
            params.putAll(rule.asked());
            Answer inTree = ask(rule, screen.getValue().getKey(), params, "in-tree");
            Answer route = ask(rule, screen.getValue().getKey(), params, null);
            if (rule.route() == VarRuleBooks.Route.REFUSED) {
                if (rule.code().isEmpty() || rule.code().equals("ENG-9000")) {
                    all.assertThat(route.status()).as(screen.getKey() + ": no figure, " + route.text()).isGreaterThanOrEqualTo(400);
                    all.assertThat(route.text()).as(screen.getKey() + ": in words").containsPattern("not found: risk/(scenario-set|fx-scenario)@1|sits under both");
                } else {
                    all.assertThat(route.status()).as(screen.getKey() + ": no figure, " + route.text()).isGreaterThanOrEqualTo(400);
                    all.assertThat(route.text()).as(screen.getKey()).contains("DRS-5203");
                }
            }
            if (rule.route() == VarRuleBooks.Route.TAKEN) {
                all.assertThat(route.status()).as(screen.getKey() + ": " + route.text()).isEqualTo(200);
                if (screen.getKey().equals("headline") && rule.no() == 7) {
                    all.assertThat(route.body().path("businessDate").asText()).as("the engine answers the date").isEqualTo(rule.day().toString());
                    all.assertThat(inTree.body().path("businessDate").asText()).as("in-tree: the date before").isLessThan(rule.day().toString());
                } else if (screen.getKey().equals("headline")) {
                    all.assertThat(inTree.status()).as("in-tree: answered without the row, " + inTree.text()).isEqualTo(200);
                    all.assertThat(inTree.text()).as("in-tree: the count").contains("1 of ").contains("are left out of the figures");
                    VarDate own = svc.date(rule.day());
                    all.assertThat(own.intake().rejectedOfRun()).as("the server's own date: rejected and listed").isEqualTo(1);
                    all.assertThat(route.body().at("/trades").asInt()).as("the engine takes it").isEqualTo(own.book().tradeCount() + 1);
                }
            } else if (rule.route() == VarRuleBooks.Route.LEFT) {
                if (screen.getKey().equals("headline")) {
                    all.assertThat(route.status()).as("the engine answers without the row: " + route.text()).isEqualTo(200);
                    all.assertThat(route.text()).as("and says so").contains("1 records of the date are left out of the figures");
                    all.assertThat(route.body().at("/trades").asInt()).as("one trade fewer than in-tree").isEqualTo(inTree.body().at("/trades").asInt() - 1);
                }
            } else if (route.status() < 300) {
                all.assertThat(inTree.status()).as(screen.getKey() + ": a figure the in-tree route refuses to give: " + inTree.text()).isLessThan(300);
                all.assertThat(figures(route.body())).as(screen.getKey()).isEqualTo(figures(inTree.body()));
            } else if (rule.route() != VarRuleBooks.Route.REFUSED) {
                all.assertThat(route.status()).as(screen.getKey() + ": " + route.text()).isEqualTo(inTree.status());
                all.assertThat(route.text()).as(screen.getKey()).isEqualTo(inTree.text());
            }
            if (screen.getKey().equals("headline")) {
                if (rule.inTree() != null) {
                    all.assertThat(inTree.text()).as("the in-tree route meets the rule").contains(rule.inTree());
                }
                if (rule.inTree() != null && rule.route() == VarRuleBooks.Route.OWN) {
                    all.assertThat(route.text()).as("its words reach the reader").contains(rule.inTree());
                }
                if (route.status() < 300) {
                    all.assertThat(route.body().path("path").asText()).as("who answers").isEqualTo(rule.route() == VarRuleBooks.Route.OWN ? "in-tree" : "engine");
                }
            }
        }
        all.assertThat(engineCode(rule)).as("the engine's reason").isEqualTo(rule.code());
        all.assertAll();
    }

    /**
     * The places of the in-tree intake that refuse a date or reject a row. A new one needs a book in {@link VarRuleBooks}, asked on both routes,
     * before its count is raised here.
     */
    @Test
    void everyPlaceThatRefusesARowOrADateIsCounted() throws Exception {
        Map<String, Integer> places = new TreeMap<>();
        for (String name : List.of("VarIntake", "VarInputs", "VarIntradayRows", "VarLoader")) {
            String source = Files.readString(Path.of(TestRoots.module(), "src/main/java/com/ash/drishtiplatform/banking/var", name + ".java"));
            var m = java.util.regex.Pattern.compile("\\breject\\(|throw (new|inconsistent)\\b|return new String\\[\\]|return \"[^\"]*(vector|STATUS)").matcher(source);
            int n = 0;
            while (m.find()) {
                n++;
            }
            places.put(name, n);
        }
        assertThat(places).as("a new refusal in the intake: give it a book in VarRuleBooks first, then count it here")
                .isEqualTo(Map.of("VarIntake", 18, "VarInputs", 7, "VarIntradayRows", 0, "VarLoader", 21));
    }
}
