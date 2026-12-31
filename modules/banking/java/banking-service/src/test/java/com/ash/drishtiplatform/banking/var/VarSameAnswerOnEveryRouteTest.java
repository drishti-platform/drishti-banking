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

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.framework.server.security.TokenVerifier;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * VAR_GUIDE.md section 9 as one grid: viewers x request kinds x surfaces x routes, each cell one answer class. A scope that names trades,
 * positions, a counterparty, a rule or a basket gets the same answer on every route and every surface: {@code 403 DRS-5002} (one sentence, no
 * figure, no id) for rows the viewer sees in aggregate, the unknown-id answer for rows outside the view, and the figures for rows seen one by
 * one. Each surface is asked on the route the site runs (the path unset) and on the server's own ({@code path=in-tree}); a surface that takes no
 * {@code path} is asked inside the server's own route. Over the tiny lake of {@link VarLakeFixture} (two dates, the scenario FX the engine reads).
 * {@link VarSameAnswerOnEveryRouteEngineRouteTest} runs the grid with the engine as the site's route. A new surface is one row of
 * {@link #surfaces}; {@link #everyRouteThatServesAFigureIsInTheGrid} fails for a mapping that takes a scope or ids and is in no row.
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-same-answer", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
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
        "drishti.var.official.on-start=false", "drishti.var.official.publish=false", "drishti.engines.mr-cube.enabled=true",
        "drishti.sources.routes.position-sensitivity=frtb-files", "drishti.frtb.factor-kind=" + VarNodeRulesEngineRouteTest.FRTB_FACTORS,
        "drishti.sources.routes." + VarNodeRulesEngineRouteTest.FRTB_FACTORS + "=frtb-files",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.security.roles.desk-y.kinds[0]=*", "drishti.security.roles.desk-y.raw=true", "drishti.var.access.desk-y[MGMT~DESK-Y]=positions",
        "drishti.security.roles.division-head.kinds[0]=*", "drishti.security.roles.division-head.raw=true",
        "drishti.var.access.division-head[MGMT~DESK-X]=aggregate",
        "drishti.module.banking.var.threads=2", "drishti.var.tier.close-grace-seconds=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class VarSameAnswerOnEveryRouteTest {

    static {                                                            // the connectors of the tiny lake, and FRTB's sensitivities of the same trades
        Path from = com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-deleted-date");
        Path to = com.ash.drishtiplatform.framework.server.TestRun.dir("connectors/var-same-answer");
        try (var files = Files.list(from)) {
            for (Path f : files.filter(x -> x.getFileName().toString().endsWith(".yaml")).toList()) {
                Files.copy(f, to.resolve(f.getFileName().toString()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            Files.writeString(to.resolve("frtb-files.yaml"), "plugin: file\nkinds:\n  - position-sensitivity\n  - " + VarNodeRulesEngineRouteTest.FRTB_FACTORS
                    + "\nsettings:\n  rescan-seconds: \"3600\"\n  root: \"${test-connectors.frtb-files.root}\"\n");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    static final LocalDate DAY = VarLakeFixture.DAY;
    static final LocalDate BEFORE = DAY.minusDays(1);
    static final String VAR = "/api/v1/risk/var";

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-same-answer-lake-" + System.nanoTime())).toAbsolutePath();
        VarLakeFixture.write(lake, BEFORE, 1.0, false, false);
        VarLakeFixture.write(lake);
        VarPvFixture.writeRates(lake, BEFORE);                             // the scenario FX the engine route reads for the fixture's EUR trades
        VarPvFixture.writeRates(lake, DAY);
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        Path frtb = VarNodeRulesEngineRouteTest.frtbFiles(lake.resolve("frtb-files"));
        r.add("test-connectors.frtb-files.root", frtb::toString);
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired VarService svc;
    @Autowired VarViews views;
    @Autowired VarEnginePath enginePath;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;
    final ObjectMapper json = new ObjectMapper();

    // ---------------------------------------------------------------------------------------------------------------- the grid's axes

    /** A viewer: a user and the one role they hold. */
    record Viewer(String user, String role) {}

    static final Viewer RITA = new Viewer("rita", "risk");               // every node at positions level
    static final Viewer YAN = new Viewer("yan", "desk-y");               // DESK-Y at positions level, nothing else
    static final Viewer DORA = new Viewer("dora", "division-head");      // DESK-X in aggregate, nothing else

    /**
     * A request kind: the scope text, the basket sheet's cells for it (null: the sheet has no cell for it), the playground's trade ids (null:
     * none) and the id the request names (replaced by one token when two answers are compared).
     */
    record Kind(String name, String scope, Map<String, Object> cells, String ids, String asked) {}

    static Kind kind(String name, String scope, Map<String, Object> cells, String ids, String asked) {
        return new Kind(name, scope, cells, ids, asked);
    }

    static Map<String, Object> cells(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    static Kind trade(String id) {
        return kind("TRD:" + id, "TRD:" + id, cells("TRD", List.of(id)), id, id);
    }

    static Kind position(String id) {
        return kind("POS:" + id, "POS:" + id, cells("POS", List.of(id)), null, id);
    }

    static Kind counterparty(String id) {
        return kind("CPTY:" + id, "CPTY:" + id, cells("CPTY", List.of(id)), null, id);
    }

    static Kind desk(String id) {
        return kind("DESK:" + id, "DESK:" + id, cells("DESK", List.of(id)), null, id);
    }

    /** The kinds that name trades or positions, with what a viewer of DESK-X in aggregate asks of them (BASKET and CAPTURE are the viewer's own). */
    List<Kind> naming(Viewer v) {
        return List.of(trade("T1"), position(VarLakeFixture.POS_A), counterparty("CP-1"),
                kind("PORT:PF-MIX", "PORT:PF-MIX", cells("PORT", List.of("PF-MIX")), null, "PF-MIX"),
                kind("BANK - TRD:T1", "BANK - TRD:T1", cells("wholeBank", true, "op", List.of("-"), "TRD", List.of("T1")), null, "T1"),
                kind("WHERE", "WHERE:SECURITY_ID == 'SEC-A'", null, null, "SEC-A"),
                kind("BASKET", "BASKET:" + v.user() + "/holds-t1", null, null, "holds-t1"),
                kind("CAPTURE", "CAPTURE:" + captures.get(v.user()), null, null, captures.get(v.user())));
    }

    /** The controls: scopes of nodes, which name no trade. */
    static final List<Kind> NODES = List.of(desk("DESK-X"), kind("BANK", "BANK", cells("wholeBank", true), null, "BANK"));

    /** The two routes: the site's (the path unset) and the server's own. */
    static final List<String> ROUTES = List.of("site", "in-tree");

    /** One way out of a figure: its name, the mapping(s) it covers, and its request for a kind (null: the surface takes no such request). */
    record Surface(String name, List<String> covers, boolean takesPath, Function<Kind, Ask> ask) {}

    /** A request: over HTTP, or a call the server makes for the person (the Arrow Flight form). */
    interface Ask {}

    record Http(MockHttpServletRequestBuilder request) implements Ask {}

    record Call(java.util.function.Function<Principal, String> call) implements Ask {}

    private static Http http(MockHttpServletRequestBuilder b) {
        return new Http(b);
    }

    private Http body(String url, Object body) {
        try {
            return http(post(url).contentType(MediaType.APPLICATION_JSON).content(body instanceof String s ? s : json.writeValueAsString(body)));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String view(String scope) {
        return "{\"view\": {\"source\": \"var\", \"date\": \"" + DAY + "\", \"rows\": [\"MGMT.DESK\"], \"columns\": [], \"values\": ["
                + "{\"measure\": \"var()\", \"as\": \"VaR\"}, {\"measure\": \"es()\", \"as\": \"ES\"}, {\"measure\": \"trades()\", \"as\": \"Trades\"}], "
                + "\"options\": {\"scope\": " + quoted(scope) + "}}}";
    }

    private static String quoted(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static double[] zeros() {
        return new double[VarLakeFixture.N];
    }

    /** Every surface of the grid: a new way a scope's figures leave the server is one row here. */
    List<Surface> surfaces() {
        String scenario = VarLakeFixture.scenarioDates().get(7);
        List<Surface> out = new ArrayList<>();
        out.add(new Surface("headline", List.of("GET " + VAR + "/scope"), true, k -> http(get(VAR + "/scope").param("scope", k.scope()))));
        out.add(new Surface("headline in words", List.of("GET " + VAR + "/scopes/{scope}"), false, k -> http(get(java.net.URI.create(VAR + "/scopes/"
                + org.springframework.web.util.UriUtils.encode(k.scope(), java.nio.charset.StandardCharsets.UTF_8))))));
        out.add(new Surface("parametric", List.of(), true, k -> http(get(VAR + "/scope").param("scope", k.scope()).param("parametric", "true"))));
        out.add(new Surface("in currencies", List.of("GET " + VAR + "/scope/currencies"), false, k -> http(get(VAR + "/scope/currencies").param("scope", k.scope()))));
        out.add(new Surface("contributions by trade", List.of("GET " + VAR + "/scope/contributions"), true,
                k -> http(get(VAR + "/scope/contributions").param("scope", k.scope()).param("by", "trade"))));
        out.add(new Surface("contributions by position", List.of(), true,
                k -> http(get(VAR + "/scope/contributions").param("scope", k.scope()).param("by", "position"))));
        out.add(new Surface("contributions by part", List.of(), true,
                k -> http(get(VAR + "/scope/contributions").param("scope", k.scope()).param("by", "part"))));
        out.add(new Surface("contributions by group", List.of(), true,
                k -> http(get(VAR + "/scope/contributions").param("scope", k.scope()).param("by", "attribute:CURRENCY"))));
        out.add(new Surface("components", List.of(), true,
                k -> http(get(VAR + "/scope/contributions").param("scope", k.scope()).param("by", "trade").param("matrix", "true"))));
        out.add(new Surface("scenario", List.of(), true,
                k -> http(get(VAR + "/scope/contributions").param("scope", k.scope()).param("scenario", scenario))));
        out.add(new Surface("P&L path", List.of("GET " + VAR + "/scope/path"), true, k -> http(get(VAR + "/scope/path").param("scope", k.scope()))));
        out.add(new Surface("history", List.of("GET " + VAR + "/scope/history"), true, k -> http(get(VAR + "/scope/history").param("scope", k.scope()))));
        out.add(new Surface("backtest", List.of("GET " + VAR + "/backtesting"), false, k -> http(get(VAR + "/backtesting").param("scope", k.scope()))));
        out.add(new Surface("statistics", List.of("GET " + VAR + "/statistics"), true, k -> http(get(VAR + "/statistics").param("scope", k.scope()))));
        out.add(new Surface("what-if of the scope", List.of("POST " + VAR + "/what-if"), true,
                k -> body(VAR + "/what-if", Map.of("scope", k.scope(), "items", List.of(Map.of("label", "flat", "pnl", zeros()))))));
        out.add(new Surface("what-if, a copy of it", List.of(), true,
                k -> body(VAR + "/what-if", Map.of("scope", "BANK", "items", List.of(Map.of("copyOf", k.scope(), "factor", -1))))));
        out.add(new Surface("matured", List.of("GET " + VAR + "/scope/matured"), false, k -> http(get(VAR + "/scope/matured").param("scope", k.scope()))));
        out.add(new Surface("explain over two dates", List.of("GET /api/v1/explain"), false, k -> http(get("/api/v1/explain").param("kind", "var")
                .param("scope", k.scope()).param("from", BEFORE.toString()).param("to", DAY.toString()).param("date", DAY.toString()))));
        out.add(new Surface("explain workbook", List.of("GET " + VAR + "/explain.xlsx"), false, k -> http(get(VAR + "/explain.xlsx")
                .param("scope", k.scope()).param("from", BEFORE.toString()).param("to", DAY.toString()))));
        out.add(new Surface("number explainer", List.of(), false,
                k -> http(get("/api/v1/explain").param("kind", "var").param("scope", k.scope()).param("date", DAY.toString()))));
        out.add(new Surface("SMAT matrix", List.of("GET " + VAR + "/matrix"), false, k -> http(get(VAR + "/matrix").param("id", k.scope()))));
        out.add(new Surface("SMAT file", List.of("GET " + VAR + "/matrix.csv"), false, k -> http(get(VAR + "/matrix.csv").param("id", k.scope()))));
        out.add(new Surface("SMAT lines", List.of("GET " + VAR + "/matrix.jsonl"), false, k -> http(get(VAR + "/matrix.jsonl").param("id", k.scope()))));
        out.add(new Surface("pivot", List.of("POST /api/v1/pivot/query"), false, k -> body("/api/v1/pivot/query", view(k.scope()))));
        out.add(new Surface("cube headline", List.of("POST /api/v1/risk/mr/headline"), false, k -> body("/api/v1/risk/mr/headline", view(k.scope()))));
        out.add(new Surface("cube history", List.of("POST /api/v1/risk/mr/history"), false, k -> body("/api/v1/risk/mr/history", view(k.scope()))));
        out.add(new Surface("cube sensitivities", List.of("GET /api/v1/risk/mr/sensitivities"), false,
                k -> http(get("/api/v1/risk/mr/sensitivities").param("scope", k.scope()))));
        out.add(new Surface("cube cell's trades", List.of("POST /api/v1/risk/mr/detail"), false, k -> body("/api/v1/risk/mr/detail", view(k.scope()))));
        out.add(new Surface("cube what-if", List.of("POST /api/v1/risk/mr/what-if"), false, k -> body("/api/v1/risk/mr/what-if",
                view(k.scope()).substring(0, view(k.scope()).length() - 1) + ", \"items\": [{\"label\": \"flat\", \"pnl\": " + java.util.Arrays.toString(zeros()) + "}]}")));
        out.add(new Surface("playground", List.of("GET " + VAR + "/playground"), false, k -> http(get(VAR + "/playground").param("scope", k.scope()))));
        out.add(new Surface("playground estimate", List.of("GET " + VAR + "/playground/estimate"), false,
                k -> http(get(VAR + "/playground/estimate").param("scope", k.scope()))));
        out.add(new Surface("playground of ids", List.of(), false, k -> k.ids() == null ? null : http(get(VAR + "/playground").param("ids", k.ids()))));
        out.add(new Surface("playground workbook", List.of("GET " + VAR + "/playground.xlsx"), false,
                k -> http(get(VAR + "/playground.xlsx").param("scope", k.scope()))));
        out.add(new Surface("capture", List.of("POST " + VAR + "/captures"), true, k -> body(VAR + "/captures", Map.of("scope", k.scope()))));
        out.add(new Surface("FRTB-SA", List.of("GET /api/v1/risk/frtb/sa"), false, k -> http(get("/api/v1/risk/frtb/sa").param("scope", k.scope()))));
        out.add(new Surface("FRTB-SA explained", List.of("GET /api/v1/risk/frtb/sa/explain"), false,
                k -> http(get("/api/v1/risk/frtb/sa/explain").param("scope", k.scope()))));
        out.add(new Surface("FRTB-SA contributions", List.of("GET /api/v1/risk/frtb/sa/contributions"), false,
                k -> http(get("/api/v1/risk/frtb/sa/contributions").param("scope", k.scope()))));
        out.add(new Surface("FRTB playground", List.of("GET /api/v1/risk/frtb/playground"), false,
                k -> http(get("/api/v1/risk/frtb/playground").param("scope", k.scope()))));
        out.add(new Surface("FRTB playground workbook", List.of("GET /api/v1/risk/frtb/playground.xlsx"), false,
                k -> http(get("/api/v1/risk/frtb/playground.xlsx").param("scope", k.scope()).param("saveRecipe", "false"))));
        out.add(new Surface("sensitivities", List.of("GET /api/v1/risk/sensitivities"), false,
                k -> http(get("/api/v1/risk/sensitivities").param("scope", k.scope()))));
        out.add(new Surface("flight form", List.of(), false, k -> new Call(p -> flight(p, k.scope()))));
        out.add(new Surface("basket sheet", List.of("POST " + VAR + "/basket/sheet"), false, k -> k.cells() == null ? null : body(VAR + "/basket/sheet", k.cells())));
        out.add(new Surface("basket sheet workbook", List.of("POST " + VAR + "/basket/sheet.xlsx"), false,
                k -> k.cells() == null ? null : body(VAR + "/basket/sheet.xlsx", Map.of("sheet", k.cells(), "name", "grid"))));
        out.add(new Surface("basket sheet laid out", List.of("GET " + VAR + "/basket/sheet"), false, k -> http(get(VAR + "/basket/sheet").param("scope", k.scope()))));
        out.add(new Surface("hints", List.of("GET " + VAR + "/hints"), false, k -> http(get(VAR + "/hints").param("q", k.scope()))));
        return out;
    }

    /** The Arrow Flight form's VaR of a scope for the person (its figure and rows), or the refusal as an answer. */
    private String flight(Principal p, String scope) {
        var ask = new com.ash.drishtiplatform.framework.flight.FlightRequest(com.ash.drishtiplatform.framework.flight.FlightRequest.Form.MEASURE,
                json.createObjectNode().put("measure", "var.scenarios").put("scope", scope).put("date", DAY.toString()), 0, false, -1);
        VarFlightForm form = new VarFlightForm(svc, views, new EngineVectors(enginePath));
        try (var source = form.open(p, ask, 0, 1024); var memory = new org.apache.arrow.memory.RootAllocator();
                var root = org.apache.arrow.vector.VectorSchemaRoot.create(source.schema(), memory)) {
            source.next(root);
            return "200 {\"var\":" + quoted(String.valueOf(source.schema().getCustomMetadata().get("drishti.var"))) + ",\"rows\":" + quoted(root.contentToTSVString()) + "}";
        } catch (DrishtiException e) {
            return problem(e.errorCode(), e.errorCode().code() + " " + e.getMessage());
        } catch (Exception e) {                                         // the Flight form's refusal: the code and the words, then the code again
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(DRS-\\d{4}) (.*?)(?: \\(DRS-\\d{4}\\))?$").matcher(String.valueOf(e.getMessage()));
            if (m.find()) {
                for (com.ash.drishtiplatform.api.error.ErrorCode c : com.ash.drishtiplatform.api.error.ErrorCode.values()) {
                    if (c.code().equals(m.group(1))) {
                        return problem(c, m.group(1) + " " + m.group(2));
                    }
                }
            }
            return "500 {\"detail\":" + quoted(String.valueOf(e)) + "}";
        }
    }

    /** A refusal as the HTTP routes write it (RFC 9457), less the address. */
    private static String problem(com.ash.drishtiplatform.api.error.ErrorCode c, String detail) {
        return c.httpStatus() + " {\"type\":\"about:blank\",\"status\":" + c.httpStatus() + ",\"detail\":" + quoted(detail) + ",\"code\":" + quoted(c.code()) + "}";
    }

    // ---------------------------------------------------------------------------------------------------------------- the fixtures' own

    /** Each viewer's capture: rita's of T1; dora's of DESK-X (which holds T1, seen in aggregate); yan's of T5. */
    final Map<String, String> captures = new LinkedHashMap<>();

    @BeforeEach
    void fixtures() throws Exception {
        VarLakeFixture.systemBaskets(svc);
        for (Viewer v : List.of(RITA, YAN, DORA)) {
            svc.saved().saveBasket(v.user(), Map.of("name", "holds-t1", "scope", "TRD:T1"), null);
        }
        svc.saved().saveBasket(YAN.user(), Map.of("name", "holds-t5", "scope", "TRD:T5"), null);
        if (captures.isEmpty()) {
            for (Map.Entry<Viewer, String> e : Map.of(RITA, "TRD:T1", DORA, "DESK:DESK-X", YAN, "TRD:T5").entrySet()) {
                MockHttpServletResponse r = mvc.perform(post(VAR + "/captures").param("asOf", DAY.toString()).header("Authorization", auth(e.getKey()))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("scope", e.getValue())))).andReturn().getResponse();
                assertThat(r.getStatus()).as(e.getKey() + " captures " + e.getValue() + ": " + r.getContentAsString()).isIn(200, 201);
                captures.put(e.getKey().user(), json.readTree(r.getContentAsString()).get("id").asText());
            }
        }
    }

    private String auth(Viewer v) {
        return "Bearer " + tokens.mint(v.user(), List.of(v.role()), 300);
    }

    // ---------------------------------------------------------------------------------------------------------------- asking

    /** One answer: the status and the body as the person reads it. */
    record Answer(int status, String body) {
        @Override
        public String toString() {
            return status + " " + (body.length() > 600 ? body.substring(0, 600) + "…" : body);
        }
    }

    /** The answer of a surface for a viewer, a kind and a route; null when the surface takes no such request. */
    Answer ask(Surface s, Viewer v, Kind k, String route) throws Exception {
        Ask a = s.ask().apply(k);
        if (a == null) {
            return null;
        }
        Principal p = new Principal(v.user(), List.of(v.role()));
        boolean own = route.equals("in-tree");
        if (a instanceof Call c) {
            String out = own ? VarEngineAsk.onOwnRoute(new InTreeDate(DAY, "the grid asks the server's own route"), () -> c.call().apply(p)) : c.call().apply(p);
            int sp = out.indexOf(' ');
            return new Answer(Integer.parseInt(out.substring(0, sp)), out.substring(sp + 1));
        }
        MockHttpServletRequestBuilder b = ((Http) a).request();
        b.header("Authorization", auth(v)).param("asOf", DAY.toString());
        if (own && s.takesPath()) {
            b.param("path", "in-tree");
        }
        MockHttpServletResponse r = own && !s.takesPath()
                ? VarEngineAsk.onOwnRoute(new InTreeDate(DAY, "the grid asks the server's own route"), () -> mvc.perform(b).andReturn().getResponse())
                : mvc.perform(b).andReturn().getResponse();
        String type = r.getContentType() == null ? "" : r.getContentType();
        // a file streams after the answer starts: its type is compared (its bytes are the file tests'), a refusal is JSON
        String text = type.contains("json") || type.contains("text") || type.isEmpty() ? r.getContentAsString() : "<" + type + ">";
        return new Answer(r.getStatus(), text);
    }

    /**
     * The values two asks of one route never share. A body is compared whole: every key stays, and only these values are written as the key's
     * name, each for the reason given.
     */
    static final Map<String, String> RUN_VALUES = Map.ofEntries(
            Map.entry("computeMs", "a timing"),
            Map.entry("providerMs", "a timing"),
            Map.entry("loadedMs", "a timing"),
            Map.entry("ms", "a timing"),
            Map.entry("elapsedMs", "a timing"),
            Map.entry("computedAt", "the clock of this ask"),
            Map.entry("createdAt", "the clock of this ask"),
            Map.entry("capturedAt", "the clock of this ask"),
            Map.entry("loadedAt", "the clock of this ask"),
            Map.entry("at", "the clock of this ask"),
            Map.entry("Exported at", "the clock of this ask"));

    /** {@link #RUN_VALUES}, and what two routes or two surfaces give otherwise for one request. */
    static final Map<String, String> ROUTE_VALUES = and(RUN_VALUES, Map.of(
            "instance", "the address asked, which every surface writes its own way"));

    private static Map<String, String> and(Map<String, String> a, Map<String, String> b) {
        Map<String, String> m = new LinkedHashMap<>(a);
        m.putAll(b);
        return Map.copyOf(m);
    }

    /** The whole answer, with {@code asked} replaced by one token and the values of {@code masked} written as their key's name. */
    String normal(Answer a, String asked, Map<String, String> masked) {
        String body = asked == null ? a.body()
                : a.body().replace(asked, "<ID>").replace(java.net.URLEncoder.encode(asked, java.nio.charset.StandardCharsets.UTF_8), "<ID>")
                        .replace(java.net.URLEncoder.encode(asked, java.nio.charset.StandardCharsets.UTF_8).replace("~", "%7E"), "<ID>");
        try {
            JsonNode n = json.readTree(body);
            mask(n, masked.keySet());
            return a.status() + " " + json.writeValueAsString(n).replaceAll("(\\{\"label\":\"Computed\",\"value\":\")[^\"]*", "$1<when>")       // the clock of this ask
                    .replaceAll("pv:(\\d{4}-\\d{2}-\\d{2}):[0-9a-f]+", "pv:$1:<hash of the request>")       // the view's id: a hash of its own text
                    .replaceAll("CAP-(\\d{8})-\\d+", "CAP-$1-<n>");                                          // a new capture's number
        } catch (Exception notJson) {
            return a.status() + " " + body;
        }
    }

    /** Writes the value of each key of {@code keys} as the key's name; a key that holds an object or a list is walked, not replaced. */
    static void mask(JsonNode n, Set<String> keys) {
        if (n instanceof ObjectNode o) {
            o.properties().stream().map(Map.Entry::getKey).toList().forEach(k -> {
                JsonNode v = o.get(k);
                if (keys.contains(k) && v.isValueNode() && !v.isNull()) {
                    o.put(k, "<" + k + ">");
                } else {
                    mask(v, keys);
                }
            });
        } else if (n != null && n.isArray()) {
            n.forEach(x -> mask(x, keys));
        }
    }

    /** The keys that are figures: none may be in a refusal. */
    static final List<String> FIGURES = List.of("var", "es", "sumOfParts", "pnl", "standalone", "standaloneVar", "rows");

    /** What no refusal to a limited viewer may hold: the fixture's ids. */
    static final List<String> IDS = List.of("T1", "T3", "T5", "CP-1", "CP-2", "POS-", "PF-MIX", "SEC-A");

    /** The grid's findings, one line per cell that is not as the grid says; printed and written beside the test's output. */
    final List<String> findings = new ArrayList<>();
    /** Every cell asked: surface, viewer, kind, route, status. */
    final List<String> cells = new ArrayList<>();
    /** The cells of {@link #ENGINE_TAKES_NO_SUCH_REQUEST} met, written beside the cells. */
    final List<String> notes = new ArrayList<>();

    private void finding(String test, Surface s, Viewer v, Kind k, String route, String what) {
        findings.add(test + "\t" + s.name() + "\t" + v.role() + "\t" + k.name() + "\t" + route + "\t" + what);
    }

    private void done(String test) throws Exception {
        Path out = Path.of(TestRoots.module(), "target", "var-same-answer-" + getClass().getSimpleName() + "-" + test + ".tsv");
        Files.writeString(out, String.join("\n", cells) + "\n\nNOTES\n" + String.join("\n", notes) + "\n\nFINDINGS\n" + String.join("\n", findings) + "\n");
        assertThat(findings).as(findings.size() + " cells are not as the grid says (" + cells.size() + " asked; " + out + ")").isEmpty();
    }

    private Answer asked(String test, Surface s, Viewer v, Kind k, String route) throws Exception {
        Answer a = ask(s, v, k, route);
        if (a != null) {
            cells.add(test + "\t" + s.name() + "\t" + v.role() + "\t" + k.name() + "\t" + route + "\t" + a.status());
        }
        return a;
    }

    /**
     * The cells of a kind a viewer of DESK-X in aggregate is told no scope of, for a reason that holds for everybody (the surface does not take
     * the kind) or that refuses in other words than DRS-5002 (a capture that does not list its members to an aggregate viewer is no scope): the
     * answer must still hold no figure and no id, and be the same on both routes and on every surface that gives it.
     */
    static final String NO_SLASH_IN_PATH = "the path form takes no scope holding '/' (a basket's owner/name): 400 for everybody, ask scope=";

    static final Map<String, String> OTHER_REFUSALS = Map.of(
            "CAPTURE", "a capture that does not list its members to a viewer who sees them in aggregate is no scope (400, its own words)");

    /**
     * Surfaces that refuse every limited viewer by a rule of their own before any scope is read, said here: the answer is 403 with their own
     * words, no figure, no id, the same on both routes (not compared with the other surfaces' words).
     */
    static final Map<String, String> OWN_RULE = Map.of(
            "backtest", "regulatory VaR reads the official records, which cover every node: refused to a role that sees only some nodes",
            "statistics", "regulatory VaR reads the official records, which cover every node: refused to a role that sees only some nodes");

    /**
     * Surfaces that give no figure of what is typed, said here: the basket sheet laid out from a scope's text (the caller's own words) and the
     * type-ahead (a typed scope it may not compute comes back with no VaR and the refusal's words). Asked of a viewer of DESK-X in aggregate,
     * each answer must hold no figure other than zero and be the same on both routes (not compared with the other surfaces' refusals).
     */
    static final Map<String, String> NO_FIGURE = Map.of(
            "basket sheet laid out", "the scope's text laid into the sheet's columns: no figure",
            "hints", "a typed scope the viewer may not compute: VaR 0, no trades, the refusal's words");

    /** Surfaces at the grain of single trades or positions: a viewer of a node in aggregate is refused them (403, aggregate only) on both routes. */
    static final Set<String> SINGLE_GRAIN = Set.of("contributions by trade", "contributions by position", "contributions by group", "components",
            "playground", "playground estimate", "playground workbook", "cube sensitivities", "FRTB-SA", "FRTB-SA explained", "FRTB-SA contributions", "FRTB playground", "FRTB playground workbook",
            "sensitivities");

    /**
     * Cells where the engine takes no such request for anybody (not an access answer): the engine's refusal, said here and checked to be that
     * refusal and no figure. Everything else must be the same on both routes.
     */
    static final Map<String, String> ENGINE_TAKES_NO_SUCH_REQUEST = Map.of(
            "scenario", "the engine's scope-var and scope-path take no scenario-day: one scenario's parts of a scope of single trades are the server's own route's");

    // ---------------------------------------------------------------------------------------------------------------- 1. aggregate only

    @Test
    void anAggregateOnlyRequestIsRefusedTheSameWayOnEveryRoute() throws Exception {
        String test = "aggregate";
        for (Kind k : naming(DORA)) {
            Map<String, String> bySurface = new LinkedHashMap<>();
            for (Surface s : surfaces()) {
                Map<String, String> byRoute = new LinkedHashMap<>();
                for (String route : ROUTES) {
                    Answer a = asked(test, s, DORA, k, route);
                    if (a == null) {
                        continue;
                    }
                    boolean slash = s.name().equals("headline in words") && k.scope().contains("/");
                    String other = OWN_RULE.containsKey(s.name()) ? OWN_RULE.get(s.name()) : slash ? NO_SLASH_IN_PATH : OTHER_REFUSALS.get(k.name());
                    if (slash && (a.status() != 400 || !a.body().contains("percent-encoded"))) {
                        finding(test, s, DORA, k, route, "expected 400 (" + NO_SLASH_IN_PATH + "), got " + a);
                    }
                    if (NO_FIGURE.containsKey(s.name())) {
                        if (a.status() >= 500 || a.status() == 200 && !noFigureButZero(a)) {
                            finding(test, s, DORA, k, route, "expected no figure (" + NO_FIGURE.get(s.name()) + "), got " + a);
                        }
                        byRoute.put(route, normal(a, null, ROUTE_VALUES));
                        continue;
                    }
                    if (OWN_RULE.containsKey(s.name()) && a.status() != 403) {
                        finding(test, s, DORA, k, route, "expected 403 (" + other + "), got " + a);
                    } else if (other == null && a.status() != 403) {
                        finding(test, s, DORA, k, route, "expected 403 DRS-5002, got " + a);
                    } else if (other != null && (a.status() < 400 || a.status() >= 500)) {
                        finding(test, s, DORA, k, route, "expected a refusal (" + other + "), got " + a);
                    }
                    if (a.status() == 403 && other == null && !a.body().contains(VarService.NAMES_AGGREGATE)) {
                        finding(test, s, DORA, k, route, "expected the one sentence, got " + a);
                    }
                    if (a.status() >= 400) {
                        noFigureNoId(test, s, DORA, k, route, a);
                    }
                    byRoute.put(route, normal(a, null, ROUTE_VALUES));
                }
                if (new LinkedHashSet<>(byRoute.values()).size() > 1) {
                    finding(test, s, DORA, k, "both", "the routes differ: " + byRoute);
                }
                if (!OWN_RULE.containsKey(s.name()) && !NO_FIGURE.containsKey(s.name()) && !(s.name().equals("headline in words") && k.scope().contains("/"))) {
                    byRoute.values().stream().findFirst().ifPresent(b -> bySurface.put(s.name(), b));
                }
            }
            Set<String> overHttp = surfaces().stream().filter(s -> s.ask().apply(k) instanceof Http).map(Surface::name).collect(java.util.stream.Collectors.toSet());
            String http = bySurface.entrySet().stream().filter(x -> overHttp.contains(x.getKey())).map(Map.Entry::getValue).findFirst().orElse(null);
            Map<String, List<String>> distinct = new LinkedHashMap<>();
            bySurface.forEach((s, b) -> distinct.computeIfAbsent(overHttp.contains(s) || http == null ? b : asOverHttp(b, http), x -> new ArrayList<>()).add(s));
            if (distinct.size() > 1) {
                findings.add(test + "\t*\t" + DORA.role() + "\t" + k.name() + "\tboth\tthe surfaces differ: " + distinct);
            }
        }
        done(test);
    }

    /**
     * A form asked in the process (Arrow Flight) answers with the problem alone: HTTP adds its {@code title} and the address asked
     * ({@code instance}). Its body is given those two from {@code http} so that everything else is compared whole; a body that already
     * holds one of them keeps its own.
     */
    private String asOverHttp(String inProcess, String http) {
        try {
            int sp = inProcess.indexOf(' ');
            ObjectNode mine = (ObjectNode) json.readTree(inProcess.substring(sp + 1));
            JsonNode theirs = json.readTree(http.substring(http.indexOf(' ') + 1));
            ObjectNode whole = json.createObjectNode();
            theirs.properties().forEach(e -> {
                if (mine.has(e.getKey())) {
                    whole.set(e.getKey(), mine.get(e.getKey()));
                } else if (e.getKey().equals("title") || e.getKey().equals("instance")) {
                    whole.set(e.getKey(), e.getValue());
                }
            });
            mine.properties().forEach(e -> whole.putIfAbsent(e.getKey(), e.getValue()));
            return inProcess.substring(0, sp + 1) + json.writeValueAsString(whole);
        } catch (Exception notAProblem) {
            return inProcess;
        }
    }

    /** True when every figure of the answer is zero (a hint of a scope not computed), or it has none. */
    private boolean noFigureButZero(Answer a) {
        try {
            JsonNode n = json.readTree(a.body());
            for (String f : FIGURES) {
                for (JsonNode x : n.findValues(f)) {
                    if (!x.isNumber() || x.asDouble() != 0) {
                        return false;
                    }
                }
            }
            return true;
        } catch (Exception notJson) {
            return false;
        }
    }

    private void noFigureNoId(String test, Surface s, Viewer v, Kind k, String route, Answer a) {
        try {
            JsonNode n = json.readTree(a.body());
            for (String f : FIGURES) {
                if (!n.findValues(f).isEmpty()) {
                    finding(test, s, v, k, route, "a refusal holds " + f + ": " + a);
                }
            }
        } catch (Exception notJson) {
            // a refusal that is not JSON holds no key; its text is checked below
        }
        String said = normal(a, null, ROUTE_VALUES);                                   // less the address, which is the caller's own request
        for (String id : IDS) {
            if (said.contains(id)) {
                finding(test, s, v, k, route, "a refusal names " + id + ": " + a);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------- 2. out of view

    /** Pairs of an id outside the viewer's entries and one the date does not have. */
    record Pair(Viewer viewer, Kind outside, Kind unknown) {}

    static List<Pair> outOfView() {
        return List.of(new Pair(YAN, trade("T1"), trade("T-NONE")), new Pair(YAN, counterparty("CP-1"), counterparty("CP-NOPE")),
                new Pair(YAN, position(VarLakeFixture.POS_A), position("POS-NOPE")), new Pair(YAN, desk("DESK-X"), desk("NOPE")),
                new Pair(YAN, trade("T6"), trade("T-NONE")), new Pair(DORA, trade("T5"), trade("T-NONE")));
    }

    @Test
    void anOutOfViewRequestAnswersAsUnknownOnEveryRoute() throws Exception {
        String test = "out-of-view";
        for (Pair pair : outOfView()) {
            for (Surface s : surfaces()) {
                for (String route : ROUTES) {
                    ask(s, pair.viewer(), pair.outside(), route);      // once each, unread: the two asks below then find their
                    ask(s, pair.viewer(), pair.unknown(), route);      // answers held alike, so the cache words and work counts are compared too
                    Answer a = asked(test, s, pair.viewer(), pair.outside(), route);
                    Answer b = asked(test, s, pair.viewer(), pair.unknown(), route);
                    if (a == null || b == null) {
                        continue;
                    }
                    String na = normal(a, pair.outside().asked(), RUN_VALUES);    // the whole body: provenance, notices, ids, versions, work counts
                    String nb = normal(b, pair.unknown().asked(), RUN_VALUES);
                    if (!na.equals(nb)) {
                        finding(test, s, pair.viewer(), pair.outside(), route, "answers otherwise than " + pair.unknown().name() + ":\n  " + na + "\n  " + nb);
                    }
                    if (a.status() >= 400) {
                        for (String id : IDS) {
                            if (normal(a, pair.outside().asked(), RUN_VALUES).contains(id)) {
                                finding(test, s, pair.viewer(), pair.outside(), route, "a refusal names " + id + ": " + a);
                            }
                        }
                    }
                }
            }
        }
        done(test);
    }

    // ---------------------------------------------------------------------------------------------------------------- 3. what they may see

    @Test
    void whatAViewerMaySeeIsTheSameOnEveryRoute() throws Exception {
        String test = "allowed";
        Map<Viewer, List<Kind>> allowed = new LinkedHashMap<>();
        List<Kind> all = new ArrayList<>(naming(RITA));
        all.addAll(NODES);
        allowed.put(RITA, all);
        allowed.put(YAN, List.of(trade("T5"), position(VarLakeFixture.POS_D), counterparty("CP-2"), desk("DESK-Y"),
                kind("BASKET", "BASKET:yan/holds-t5", null, null, null), kind("CAPTURE", "CAPTURE:" + captures.get("yan"), null, null, null)));
        allowed.put(DORA, NODES);
        for (Map.Entry<Viewer, List<Kind>> e : allowed.entrySet()) {
            for (Kind k : e.getValue()) {
                for (Surface s : surfaces()) {
                    Map<String, Answer> byRoute = new LinkedHashMap<>();
                    boolean limited = e.getKey() != RITA;
                    boolean aggregateOnly = e.getKey() == DORA && SINGLE_GRAIN.contains(s.name());
                    for (String route : ROUTES) {
                        Answer a = asked(test, s, e.getKey(), k, route);
                        if (a == null) {
                            continue;
                        }
                        byRoute.put(route, a);
                        if (limited && OWN_RULE.containsKey(s.name()) || aggregateOnly) {
                            if (a.status() != 403 || !aggregateOnly && !a.body().contains("official records")
                                    || aggregateOnly && !a.body().contains("aggregate only")) {
                                finding(test, s, e.getKey(), k, route, "expected 403 (" + (aggregateOnly ? "aggregate only" : OWN_RULE.get(s.name())) + "), got " + a);
                            }
                            noFigureNoId(test, s, e.getKey(), k, route, a);
                        } else if (route.equals("site") && a.status() == 503 && ENGINE_TAKES_NO_SUCH_REQUEST.containsKey(s.name())
                                && a.body().contains("do not take the parameter scenario-day")) {
                            notes.add(test + "\t" + s.name() + "\t" + e.getKey().role() + "\t" + k.name() + "\t" + route + "\t" + ENGINE_TAKES_NO_SUCH_REQUEST.get(s.name()));
                            byRoute.remove(route);
                        } else if (a.status() == 403 || a.status() >= 500) {
                            finding(test, s, e.getKey(), k, route, "refused what the viewer may see: " + a);
                        }
                    }
                    if (byRoute.size() == 2) {
                        Answer site = byRoute.get("site");
                        Answer own = byRoute.get("in-tree");
                        if (site.status() == 403 && !normal(site, null, ROUTE_VALUES).equals(normal(own, null, ROUTE_VALUES))) {
                            finding(test, s, e.getKey(), k, "both", "the routes refuse in other words: " + byRoute);
                        } else if (site.status() >= 400 && !code(site).equals(code(own))) {     // a request the scope does not take: status and code
                            finding(test, s, e.getKey(), k, "both", "the routes refuse with other codes: " + byRoute);
                        } else if (site.status() != own.status()) {
                            finding(test, s, e.getKey(), k, "both", "the routes differ: " + byRoute);
                        } else if (site.status() == 200 && !sameFigures(site, own)) {
                            finding(test, s, e.getKey(), k, "both", "the figures differ: " + byRoute);
                        }
                    }
                }
            }
        }
        // the control: the figure a refusal above withholds is real
        Surface headline = surfaces().get(0);
        Answer t1 = ask(headline, RITA, trade("T1"), "site");
        assertThat(t1.status()).as(t1.toString()).isEqualTo(200);
        assertThat(json.readTree(t1.body()).get("var").asDouble()).as("T1's standalone VaR for a viewer who sees it").isEqualTo(1000);
        done(test);
    }

    /** The code of a refusal, or empty. */
    private String code(Answer a) {
        try {
            return json.readTree(a.body()).path("code").asText();
        } catch (Exception notJson) {
            return "";
        }
    }

    /** The top-level {@code var} and {@code es} of two answers, where both have them. */
    private boolean sameFigures(Answer a, Answer b) {
        try {
            JsonNode x = json.readTree(a.body());
            JsonNode y = json.readTree(b.body());
            for (String f : List.of("var", "es")) {
                if (x.has(f) && y.has(f) && Math.abs(x.get(f).asDouble() - y.get(f).asDouble()) > 1e-6) {
                    return false;
                }
            }
            return true;
        } catch (Exception notJson) {
            return true;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------- 4. no route missing

    /** The request parameters that carry a scope, trade or position ids, or capture ids. */
    static final Set<String> SCOPE_PARAMS = Set.of("scope", "id", "ids", "within", "a", "b", "q");

    /**
     * The mappings that take a scope or ids and are not a surface of the grid, each with the reason (none returns a figure of a scope a person
     * names, or each answers by another rule: records, administration, the cluster's own calls).
     */
    static final Map<String, String> NOT_SURFACES = new java.util.TreeMap<>(Map.ofEntries(
            Map.entry("POST " + VAR + "/baskets", "stores a basket's text: no figure (a basket is resolved where it is used)"),
            Map.entry("DELETE " + VAR + "/baskets/{name}", "deletes the caller's basket: no figure"),
            Map.entry("DELETE " + VAR + "/baskets/{owner}/{name}", "deletes a basket (its owner or an administrator): no figure"),
            Map.entry("GET " + VAR + "/captures", "the captures the caller may read (the scope narrows the list by its text): each read by its owner rule"),
            Map.entry("GET " + VAR + "/stress-window", "the stressed window of the bank: no scope's figure"),
            Map.entry("GET " + VAR + "/stress-window/proposals/{id}", "a proposal of the stressed window (its id): no scope's figure"),
            Map.entry("POST " + VAR + "/shards/drain", "the cluster's own call: administrators"),
            Map.entry("GET /api/v1/risk/frtb/playground/recipes/{id}", "an FRTB recipe's text: no figure"),
            Map.entry("POST /api/v1/risk/var/system-baskets", "administrators define system baskets: no figure"),
            Map.entry("POST /api/v1/risk/var/system-baskets/import", "administrators define system baskets: no figure"),
            Map.entry("POST /api/v1/risk/var/system-baskets/{id}/retire", "administrators define system baskets: no figure"),
            Map.entry("GET /api/v1/risk/var/system-baskets/{id}", "a system basket's definition: no figure"),
            Map.entry("GET " + VAR + "/compare", "two captures (ids of captures, not of trades): each read by its own owner rule"),
            Map.entry("GET " + VAR + "/captures/{id}", "a capture, read by its owner rule"),
            Map.entry("GET " + VAR + "/captures/{id}/csv", "a capture, read by its owner rule"),
            Map.entry("GET " + VAR + "/captures/{id}/jsonl", "a capture, read by its owner rule"),
            Map.entry("GET /api/v1/risk/risk-factors", "the date's risk factors by a typed text: names of factors, no scope and no figure"),
            Map.entry("GET " + VAR + "/tree", "nodes only: a tree never names trades (within narrows to a node the viewer sees)"),
            Map.entry("POST " + VAR + "/partial", "the cluster's own call between members"),
            Map.entry("POST " + VAR + "/partials", "the cluster's own call between members"),
            Map.entry("POST " + VAR + "/reports/{report}/runs/{period}/narrative", "regulatory reports: read only by a role that sees every node"),
            Map.entry("POST " + VAR + "/stress-window/proposals", "a proposal of the stressed window: no scope's figure"),
            Map.entry("POST /api/v1/risk/frtb/playground/recipes", "an FRTB recipe's text: no figure")));

    @Test
    void everyRouteThatServesAFigureIsInTheGrid() {
        Set<String> covered = new TreeSet<>();
        for (Surface s : surfaces()) {
            covered.addAll(s.covers());
        }
        Set<String> missing = new TreeSet<>();
        Set<String> seen = new TreeSet<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> e : mappings.getHandlerMethods().entrySet()) {
            HandlerMethod h = e.getValue();
            if (!h.getBeanType().getPackageName().startsWith("com.ash.drishtiplatform.banking")) {
                continue;
            }
            boolean takes = false;
            for (org.springframework.core.MethodParameter mp : h.getMethodParameters()) {
                mp.initParameterNameDiscovery(new org.springframework.core.DefaultParameterNameDiscoverer());
                RequestParam rp = mp.getParameterAnnotation(RequestParam.class);
                org.springframework.web.bind.annotation.PathVariable pv = mp.getParameterAnnotation(org.springframework.web.bind.annotation.PathVariable.class);
                String name = rp != null && !rp.name().isEmpty() ? rp.name() : rp != null && !rp.value().isEmpty() ? rp.value()
                        : pv != null && !pv.name().isEmpty() ? pv.name() : pv != null && !pv.value().isEmpty() ? pv.value() : mp.getParameterName();
                takes |= (rp != null || pv != null) && SCOPE_PARAMS.contains(name) || pv != null && "scope".equals(name) || mp.hasParameterAnnotation(RequestBody.class);
            }
            if (!takes) {
                continue;
            }
            for (String pattern : e.getKey().getPatternValues()) {
                if (!pattern.startsWith(VAR) && !pattern.startsWith("/api/v1/risk/mr") && !pattern.startsWith("/api/v1/risk/frtb")
                        && !pattern.startsWith("/api/v1/risk/sensitivities") && !pattern.startsWith("/api/v1/risk/risk-factors")) {
                    continue;
                }
                for (var m : e.getKey().getMethodsCondition().getMethods().isEmpty() ? Set.of(org.springframework.web.bind.annotation.RequestMethod.GET)
                        : e.getKey().getMethodsCondition().getMethods()) {
                    String key = m.name() + " " + pattern;
                    seen.add(key);
                    if (!covered.contains(key) && !NOT_SURFACES.containsKey(key)) {
                        missing.add(key);
                    }
                }
            }
        }
        assertThat(seen).as("the mappings are read").isNotEmpty().contains("GET " + VAR + "/scope");
        assertThat(missing).as("mappings that take a scope or ids and are no surface of the grid (add a row to surfaces(), or a reason to NOT_SURFACES)")
                .isEmpty();
        Set<String> stale = new TreeSet<>(NOT_SURFACES.keySet());
        stale.removeAll(seen);
        assertThat(stale).as("NOT_SURFACES names mappings that do not exist").isEmpty();
    }
}
