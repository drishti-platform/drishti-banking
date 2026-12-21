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
import java.util.Set;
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
 * A site's own confidences ({@code drishti.module.banking.var.confidence}, {@code .es-confidence}) on the shipped route: the market-risk engine's
 * figures are at the confidence their label says, equal to the server's own route, on the screens and in the official record.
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
        "drishti.var.official.on-start=false", "drishti.var.official.publish=false",
        "drishti.module.banking.var.route=engine", "drishti.module.banking.var.confidence=0.80", "drishti.module.banking.var.es-confidence=0.75", "drishti.module.banking.var.window=" + VarRuleBooks.WINDOW,
        "drishti.module.banking.var.consumers.route=engine",
        "drishti.engine-lib.poll-seconds=1", "drishti.var.version-check=1s", "drishti.module.banking.var.hot-dates=4",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.security.roles.counted.kinds[0]=*", "drishti.var.access.counted.level=aggregate",
        "drishti.module.banking.var.threads=2", "drishti.var.currencies[0]=USD", "drishti.var.tier.close-grace-seconds=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import({PinnedBusinessDate.class, com.ash.drishtiplatform.banking.OlderLoadNote.class})
class VarConfidenceEngineRouteTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-intraday-api");
    }

    private static final String VAR = "/api/v1/risk/var";
    /** A date of {@link VarRuleBooks} the engine answers; its one set is the normal one. */
    private static final int PLAIN = 42;
    /** A date with one record the server's own route leaves out (it says no VALUE_TYPE) and the engine takes. */
    private static final int LEFT_OUT = 18;
    /** A date with a stress set beside the normal one; no other test makes a record of it. */
    private static final int STRESSED = 46;

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-confidence-" + System.nanoTime())).toAbsolutePath();
        VarRuleBooks.write(lake);
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        r.add("drishti.var.tier.dir", () -> lake.resolve("hot").toString());
        Path engines = RiskEngineJars.folder("market");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired VarOfficial official;
    @Autowired VarService svc;
    @Autowired VarHomeMeasures homes;
    final ObjectMapper json = new ObjectMapper();

    JsonNode ask(LocalDate day, Map<String, String> params, String route) throws Exception {
        return ask("BANK", day, params, route);
    }

    private JsonNode ask(String scope, LocalDate day, Map<String, String> params, String route) throws Exception {
        long end = System.nanoTime() + 90_000_000_000L;
        while (true) {
            MockHttpServletRequestBuilder req = get(VAR + "/scope").param("scope", scope).param("asOf", day.toString())
                    .header("Authorization", "Bearer " + tokens.mint("rita", List.of("risk"), 300));
            params.forEach(req::param);
            if (route != null) {
                req.param("path", route);
            }
            MockHttpServletResponse a = mvc.perform(req).andReturn().getResponse();
            if (a.getStatus() == 200) {
                return json.readTree(a.getContentAsString());
            }
            assertThat(a.getContentAsString()).as("the engine still starting, or the date still prepared: ask again").containsAnyOf("not running here", "\"busy\":true");
            assertThat(System.nanoTime()).as("the engine runs").isLessThan(end);
            Thread.sleep(250);
        }
    }

    private static LocalDate rule(int no) {
        return VarRuleBooks.all().stream().filter(r -> r.no() == no).findFirst().orElseThrow().day();
    }

    @Test
    void theFigureIsAtTheConfidenceItsLabelSays() throws Exception {
        Map<String, Map<String, String>> asked = new LinkedHashMap<>();
        asked.put("headline", Map.of());
        asked.put("10-day, square root", Map.of("horizon", "10d", "method", "sqrt10"));
        asked.put("10-day, sums", Map.of("horizon", "10d", "method", "sum"));
        asked.put("stressed", Map.of("set", "stressed"));
        for (var e : asked.entrySet()) {
            LocalDate day = rule(e.getKey().equals("stressed") ? STRESSED : PLAIN);
            for (String scope : List.of("BANK", "BANK - TRD:T1")) {   // a node, and a scope that is none
                JsonNode inTree = ask(scope, day, e.getValue(), "in-tree");   // first: the number of days beside the window is the open book's
                JsonNode engine = ask(scope, day, e.getValue(), null);
                assertThat(engine.get("path").asText()).as(scope + " " + e.getKey()).isEqualTo("engine");
                assertThat(engine.get("confidence").asDouble()).as(scope + " " + e.getKey() + ": the label").isEqualTo(0.80);
                assertThat(engine.get("esConfidence").asDouble()).as(scope + " " + e.getKey() + ": the label").isEqualTo(0.75);
                for (String f : List.of("var", "es", "k", "esCount", "limit", "limitUse", "limitComparable", "limitStatus")) {
                    assertThat(engine.get(f)).as(scope + " " + e.getKey() + " " + f).isEqualTo(inTree.get(f));
                }
                assertThat(engine.get("k").asInt()).as(scope + " " + e.getKey() + ": not the 99% rank").isGreaterThan(1);
                for (String f : List.of("scenarios", "windows", "describe", "stressSet")) {
                    assertThat(engine.at("/lens/" + f)).as(scope + " " + e.getKey() + " lens." + f).isEqualTo(inTree.at("/lens/" + f));
                }
                for (String f : List.of("scenarioWindow", "lens", "horizon", "tenDayMethod", "confidence", "method", "es")) {
                    assertThat(engine.at("/provenance/" + f)).as(scope + " " + e.getKey() + " provenance." + f).isEqualTo(inTree.at("/provenance/" + f));
                }
            }
        }
    }

    @Test
    void theOfficialRecordIsAtThatConfidence() throws Exception {
        LocalDate day = rule(PLAIN);
        JsonNode inTree = ask(day, Map.of(), "in-tree");
        ask(day, Map.of(), null);                                       // the engine runs
        assertThat(official.capture(day).get("status")).as("the record is made").isNotEqualTo("skipped");
        Map<?, ?> nodes = (Map<?, ?>) svc.official().index(day, VarDate.USD).orElseThrow().get("nodes");
        Map<?, ?> bank = (Map<?, ?>) nodes.get(inTree.get("node").asText());
        for (String f : List.of("var", "es")) {
            assertThat(((Number) bank.get(f)).doubleValue()).as("the record's " + f).isEqualTo(inTree.get(f).asDouble());
        }
    }

    /** The components are averaged over the site's number of scenarios and scaled as the site says. */
    @Test
    void theComponentsAreTheSitesOwn() throws Exception {
        LocalDate day = rule(PLAIN);
        ask(day, Map.of(), null);
        for (String by : List.of("child", "position")) {
            JsonNode[] rows = new JsonNode[2];
            for (int i = 0; i < 2; i++) {
                MockHttpServletRequestBuilder r = get(VAR + "/scope/contributions").param("scope", "BANK").param("by", by).param("asOf", day.toString());
                MockHttpServletResponse a = send(i == 0 ? r : r.param("path", "in-tree"));
                assertThat(a.getStatus()).as(a.getContentAsString()).isEqualTo(200);
                JsonNode body = json.readTree(a.getContentAsString());
                if (i == 0) {
                    assertThat(body.get("path").asText()).isEqualTo("engine");
                }
                rows[i] = body.get("rows");
            }
            assertThat(rows[0]).as(by).isNotEmpty();
            assertThat(rows[0].size()).as(by).isEqualTo(rows[1].size());
            for (int i = 0; i < rows[0].size(); i++) {
                for (String f : List.of("key", "component", "pct")) {
                    assertThat(rows[0].get(i).get(f)).as(by + " " + i + " " + f).isEqualTo(rows[1].get(i).get(f));
                }
            }
        }
    }

    /**
     * The server's own figures leave the record out and say so: the count, the field and the trade to a viewer of every trade; that records are left out,
     * without count or name, to any other.
     */
    @Test
    void whatTheServersOwnFiguresLeaveOutIsSaid() throws Exception {
        LocalDate day = rule(LEFT_OUT);
        assertThat(ask(day, Map.of(), null).get("path").asText()).as("the engine takes the record").isEqualTo("engine");
        for (String role : List.of("risk", "counted")) {
            for (var way : Map.<String, java.util.function.Supplier<MockHttpServletRequestBuilder>>of(
                    "answer", () -> get(VAR + "/scope").param("scope", "BANK").param("path", "in-tree"),
                    "matrix", () -> get(VAR + "/matrix").param("id", "T1"),
                    "file", () -> get(VAR + "/matrix.csv").param("id", "T1"),
                    "capture", () -> org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(VAR + "/captures").param("path", "in-tree")
                            .contentType("application/json").content("{\"scope\": \"BANK\", \"path\": \"in-tree\"}")).entrySet()) {
                MockHttpServletResponse a = mvc.perform(way.getValue().get().param("asOf", day.toString())
                        .header("Authorization", "Bearer " + tokens.mint(role + "-user", List.of(role), 300))).andReturn().getResponse();
                String as = role + ", " + way.getKey();
                boolean trade = Set.of("matrix", "file").contains(way.getKey());
                if (trade && !role.equals("risk")) {                             // this role sees trades in aggregate only
                    continue;
                }
                String text = a.getContentAsString() + a.getHeaders("X-Drishti-Warning");
                assertThat(a.getStatus()).as(as + ": " + text).isLessThan(300);
                if (trade) {                                                     // the engine's own, which takes the record
                    continue;
                }
                if (role.equals("risk")) {
                    assertThat(text).as(as).contains("1 of 4 records").containsPattern("the first: DRS-5208 \\S+: no VALUE_TYPE");
                } else {
                    assertThat(text).as(as).contains(com.ash.drishtiplatform.banking.EngineNotes.LEFT_OUT).doesNotContain("1 of 4").doesNotContain("VALUE_TYPE");
                }
            }
        }
        assertThat(send(get(VAR + "/scope").param("scope", "BANK").param("path", "in-tree").param("asOf", rule(PLAIN).toString())).getHeader("X-Drishti-Warning")).isNull();
    }

    MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + tokens.mint("rita", List.of("risk"), 300))).andReturn().getResponse();
    }

    /** The engine's figure of the load before the newest says so on the answer; when the newest cannot be opened, nothing is made to keep of it. */
    @Test
    void aFigureOfTheLoadBeforeSaysSo() throws Exception {
        LocalDate day = rule(STRESSED);
        ask(day, Map.of(), null);
        for (String note : List.of(com.ash.drishtiplatform.banking.OlderLoadNote.PREPARING, com.ash.drishtiplatform.banking.OlderLoadNote.FAILED)) {
            MockHttpServletResponse a = com.ash.drishtiplatform.banking.OlderLoadNote.with(note,
                    () -> send(get(VAR + "/scope").param("scope", "BANK").param("asOf", day.toString())));
            JsonNode body = json.readTree(a.getContentAsString());
            assertThat(body.get("path").asText()).isEqualTo("engine");
            assertThat(body.get("warnings").toString()).contains("not of the newest load").contains("since 2026-12-20T06:14:05Z");
            assertThat(a.getHeader("X-Drishti-Warning")).contains("since 2026-12-20T06:14:05Z");
        }
        assertThat(ask(day, Map.of(), null).toString()).as("the newest again: no word is kept").doesNotContain("not of the newest load");
        Map<String, Object> out = com.ash.drishtiplatform.banking.OlderLoadNote.with(com.ash.drishtiplatform.banking.OlderLoadNote.FAILED, () -> official.capture(day));
        assertThat(out.get("status")).isEqualTo("skipped");
        assertThat(String.valueOf(out.get("reason"))).contains("could not open").contains("ENG-9000");
        MockHttpServletResponse capture = com.ash.drishtiplatform.banking.OlderLoadNote.with(com.ash.drishtiplatform.banking.OlderLoadNote.FAILED,
                () -> send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(VAR + "/captures").contentType("application/json")
                        .content("{\"scope\": \"BANK\", \"asOf\": \"" + day + "\"}").param("asOf", day.toString())));
        assertThat(capture.getStatus()).as(capture.getContentAsString()).isEqualTo(422);
        assertThat(capture.getContentAsString()).contains("ENG-9000");
        // the Homes: a figure while the next load is prepared, none when it could not be opened (each ask a Home of its own: no request's answers kept)
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        com.ash.drishtiplatform.api.kernel.security.Principal rita = new com.ash.drishtiplatform.api.kernel.security.Principal("rita", List.of("risk"));
        assertThat(homes.kpi(rita, "VAR", Map.of(), day)).isPresent();
        assertThat(homes.limits(rita, "VAR", "desk", day)).isNotEmpty();
        com.ash.drishtiplatform.banking.OlderLoadNote.with(com.ash.drishtiplatform.banking.OlderLoadNote.PREPARING, () -> {
            assertThat(homes.kpi(rita, "VAR", Map.of(), day)).isPresent();
            return null;
        });
        com.ash.drishtiplatform.banking.OlderLoadNote.with(com.ash.drishtiplatform.banking.OlderLoadNote.FAILED, () -> {
            for (String m : List.of("VAR", "ES", "PNL_DAY")) {
                assertThat(homes.kpi(rita, m, Map.of(), day)).as(m).isEmpty();
            }
            assertThat(homes.limits(rita, "VAR", "desk", day)).isEmpty();
            return null;
        });
        // an answer with the stamps of the load before makes no record; the next try does
        Map<String, Object> old = com.ash.drishtiplatform.banking.OlderLoadNote.before(() -> official.capture(day));
        assertThat(old.get("status")).as(String.valueOf(old)).isEqualTo("skipped");
        assertThat(svc.official().index(day, VarDate.USD)).as("nothing is written").isEmpty();
        assertThat(official.capture(day).get("status")).isEqualTo("captured");
    }
}
