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
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.ash.drishtiplatform.banking.EngineSettings;
import com.ash.drishtiplatform.banking.official.RiskEngineJars;
import com.ash.drishtiplatform.quant.var.VarMath;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;

/**
 * Every test of {@link VarConfidenceEngineRouteTest} again at a site that interpolates its quantile, averages a component over one scenario and does not
 * scale it; and what is said where the engine would compute with another value than the site's labels name.
 */
@Tag("module")
@Tag("module-banking")
@TestPropertySource(properties = {"drishti.module.banking.var.rank-rule=interpolated", "drishti.var.component-window=1", "drishti.var.component-scale-to-var=false"})
class VarRankRuleEngineRouteTest extends VarConfidenceEngineRouteTest {

    private static final String RULE = "drishti.module.banking.var.rank-rule";
    private static final String CONFIDENCE = "drishti.module.banking.var.confidence";
    private static final String ES = "drishti.module.banking.var.es-confidence";
    private static final String WINDOW = "drishti.var.component-window";
    private static final String SCALE = "drishti.var.component-scale-to-var";

    @Autowired Environment env;
    @Autowired ApplicationContext context;
    @Autowired VarEnginePath enginePath;

    private static java.time.LocalDate day() {
        return VarRuleBooks.all().stream().filter(r -> r.no() == 42).findFirst().orElseThrow().day();
    }

    @Test
    void theSettingsChangeTheFigures() {
        double[] bank = svc.scoped(null, "BANK", day(), null).vector();
        assertThat(svc.scoped(null, "BANK", day(), null).measures().var()).isNotCloseTo(VarMath.var(bank, 0.80, VarMath.RankRule.KTH_WORST),
                org.assertj.core.api.Assertions.within(1.0));
    }

    private StandardEnvironment over(Map<String, Object> settings) {
        StandardEnvironment other = new StandardEnvironment();
        ((ConfigurableEnvironment) env).getPropertySources().stream().filter(x -> !x.getName().equals("configurationProperties") && !other.getPropertySources().contains(x.getName()))
                .forEach(other.getPropertySources()::addLast);
        other.getPropertySources().addFirst(new MapPropertySource("other", settings));
        org.springframework.boot.context.properties.source.ConfigurationPropertySources.attach(other);
        return other;
    }

    private static String differs(Environment module, Environment server) {
        return VarConfiguration.differs(module, server, new VarConfiguration().varProperties(module));
    }

    private String differs(String... settings) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < settings.length; i += 2) {
            m.put(settings[i], settings[i + 1]);
        }
        Environment other = over(m);
        return differs(other, other);
    }

    /** The engine takes the text as the site wrote it: the message names the file, the key, the value and the value to write. */
    @Test
    void aValueTheEngineDoesNotTakeIsSaid() {
        for (String[] w : new String[][] {{RULE, "Interp", "Write interpolated there"}, {RULE, "INTERPOLATED", "Write interpolated there"}, {RULE, "KTH-WORST", "Write kth-worst there"},
                {RULE, "median", "Write kth-worst there"}, {WINDOW, "0", "Write 5 there"}, {WINDOW, "51", "Write 50 or less there"}}) {
            assertThat(differs(w[0], w[1])).as(w[0] + ": " + w[1]).contains(w[0] + " is ").contains(w[1]).contains("config/engines/var.yaml").contains(w[2]);
        }
        for (String rule : List.of("kth-worst", "interpolated")) {
            for (String window : List.of("1", "5", "50")) {
                for (String scale : List.of("true", "false")) {
                    assertThat(differs(RULE, rule, WINDOW, window, SCALE, scale, CONFIDENCE, "0.990", ES, ".975")).as(rule + " " + window + " " + scale).isNull();
                }
            }
        }
        assertThat(differs(over(Map.of(RULE, "kth-worst")), env)).as("a value only the module holds").contains(RULE + " is 'kth-worst' in a place the engine market-risk cannot read")
                .contains("Write " + RULE + ": kth-worst in config/engines/var.yaml");
    }

    private Environment siteWith(String name, String file, String... settings) throws Exception {
        Path dir = com.ash.drishtiplatform.framework.server.TestRun.dir("site-engines/" + name);
        Files.writeString(dir.resolve("market-risk.yaml"), file);
        Map<String, Object> m = new HashMap<>(Map.of("DRISHTI_ENGINES_DIR", dir.toString()));
        for (int i = 0; i < settings.length; i += 2) {
            m.put(settings[i], settings[i + 1]);
        }
        return over(m);
    }

    private static String old() throws Exception {
        try (var in = VarRankRuleEngineRouteTest.class.getResourceAsStream("/site-engines/market-risk-1.4.0.yaml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** An upgraded site keeps its copy of the {@code market-risk.yaml} of Banking 1.4.0, which names none of the options nor who reads the engine's own routes. */
    @Test
    void anOlderEngineFileOfTheSiteLeavesThemHandedOn() throws Exception {
        assertThat(old()).doesNotContain("rank-rule").doesNotContain("direct:");
        Environment site = siteWith("var-upgraded", old());
        assertThat(EngineSettings.options(site, "market-risk")).containsEntry("rank-rule", "interpolated").containsEntry("component-window", "1").containsEntry("scale-to-var", "false")
                .containsEntry("confidence", "0.80").containsEntry("es-confidence", "0.75");
        assertThat(differs(site, site)).isNull();
        assertThatCode(() -> EngineSettings.directAdminOnly(site, "market-risk", true, "drishti.var.access", VarEnginePath.SETTING)).doesNotThrowAnyException();
        Environment own = siteWith("var-own-options", "drishti:\n  engines:\n    market-risk:\n      options:\n        rank-rule: kth-worst\n");
        assertThat(differs(own, own)).contains("config/engines/market-risk.yaml sets drishti.engines.market-risk.options.rank-rule: 'kth-worst'").contains(RULE + " is interpolated");
    }

    /** The backtest's settings and the stress set's prefix: the engine's file does not hand them on, so both files hold one value. */
    @Test
    void aSettingOfTheBacktestOrTheStressSetTheEngineDoesNotHaveIsSaid() throws Exception {
        String b = "drishti.regulatory.backtesting.";
        for (String[] w : new String[][] {{b + "window", "500", "backtest-window", "250"}, {b + "count", "higher", "backtest-count", "actual"},
                {b + "multipliers", "3, 4", "backtest-multipliers", "[3.0, 3.0, 3.0, 3.0, 3.0, 3.4, 3.5, 3.65, 3.75, 3.85, 4.0]"}, {b + "green", "5", null, "4"},
                {b + "amber", "10", null, "9"}, {"drishti.var.stress.id-prefix", "STRESS-", "stressed-prefix", "HS-STRESS-"}}) {
            assertThat(differs(w[0], w[1])).as(w[0]).contains(w[0] + " is ").contains("config/engines/var.yaml").contains("computes with " + w[3])
                    .contains("Write " + w[0] + ": " + w[3] + " in config/engines/var.yaml");
            if (w[2] != null) {
                Environment both = siteWith("var-own-" + w[2], "drishti:\n  engines:\n    market-risk:\n      options:\n        " + w[2] + ": " + (w[1].contains(",") ? "[" + w[1] + "]" : w[1])
                        + "\n", w[0], w[1]);
                assertThat(differs(both, both)).as(w[0] + ": the same in both files").isNull();
            }
        }
        assertThat(differs(b + "window", "250", b + "count", "actual", b + "multipliers", "3.00, 3.00, 3.00, 3.00, 3.00, 3.40, 3.50, 3.65, 3.75, 3.85, 4.00", b + "green", "4", b + "amber",
                "9", "drishti.var.stress.id-prefix", "HS-STRESS-")).as("the shipped settings").isNull();
    }

    /** The rows are of one kind on both routes: Banking's setting names the kind the engine's file reads. */
    @Test
    void aKindTheEngineDoesNotReadIsSaid() throws Exception {
        for (String[] w : new String[][] {{"drishti.var.kinds.vector", "pnl-vector"}, {"drishti.var.kinds.scenario-set", "scenario-set"},
                {"drishti.var.kinds.scenario-pv", "scenario-pv"}, {"drishti.var.kinds.fx-scenario", "fx-scenario"}, {"drishti.var.kinds.limit", "var-limit"},
                {"drishti.regulatory.pnl-kind", "desk-pnl"}}) {
            assertThat(differs(w[0], "site-kind")).as(w[0]).contains(w[0] + " is 'site-kind' in config/engines/var.yaml").contains("reads '" + w[1] + "'")
                    .contains("drishti.engines.market-risk.inputs." + w[1] + ".kinds in config/engines/market-risk.yaml")
                    .contains("Write " + w[0] + ": " + w[1] + " in config/engines/var.yaml");
            assertThat(differs(w[0], w[1])).as(w[0] + ": the engine's").isNull();
            String file = "drishti:\n  engines:\n    market-risk:\n      inputs:\n        " + w[1] + ": { kinds: [ site-kind ] }\n";
            Environment both = siteWith("var-kind-" + w[1], file, w[0], "site-kind");
            assertThat(differs(both, both)).as(w[0] + ": named in both files").isNull();
            Environment engines = siteWith("var-kind-" + w[1], file);
            assertThat(differs(engines, engines)).as(w[0] + ": the engine's file alone").contains("reads 'site-kind'").contains("Write " + w[0] + ": site-kind");
        }
    }

    /** A site that limits a role, by node or by row, and opens the engine's own routes does not start. */
    @Test
    void limitsNeedTheEnginesOwnRoutesClosed() throws Exception {
        String open = "drishti:\n  engines:\n    market-risk:\n      access:\n        direct: all\n";
        Environment site = siteWith("var-direct", open);
        VarConfiguration beans = new VarConfiguration();
        assertThatThrownBy(() -> beans.varEngineAgrees(site, beans.varProperties(site))).as("a node level").hasMessageContaining("config/engines/market-risk.yaml")
                .hasMessageContaining("drishti.var.access").hasMessageContaining("direct: admin");
        VarProperties noLevels = new VarConfiguration().varProperties(new org.springframework.mock.env.MockEnvironment());
        assertThatCode(() -> beans.varEngineAgrees(site, noLevels)).as("nobody is limited").doesNotThrowAnyException();
        Environment rows = siteWith("var-direct", open, "drishti.security.roles.ruled.rows.pnl-vector", "$.DESK == 'DESK-Y'");
        assertThatThrownBy(() -> beans.varEngineAgrees(rows, noLevels)).as("a row rule").hasMessageContaining("drishti.security.roles.<role>.rows");
    }

    /** The values Banking holds for an option the file does not name are the engine's own defaults, and the engine refuses a word that is not one of its two. */
    @Test
    void theEnginesOwnDefaultsAreTheOnesTheCheckHolds() throws Exception {
        Map<String, Map<String, Object>> options = new HashMap<>();
        try (var jars = Files.list(RiskEngineJars.folder("market"))) {
            for (Path jar : jars.filter(x -> x.toString().endsWith(".jar")).toList()) {
                try (var zip = new java.util.zip.ZipFile(jar.toFile())) {
                    var e = zip.getEntry("META-INF/drishti-engine/market-risk.engine.yaml");
                    if (e != null) {
                        String text = new String(zip.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8);
                        for (String line : text.lines().filter(l -> l.matches("  (confidence|es-confidence|rank-rule|component-window|scale-to-var): \\{ type: .*default.*")).toList()) {
                            options.putAll(new org.yaml.snakeyaml.Yaml().<Map<String, Map<String, Object>>>load(line));
                        }
                    }
                }
            }
        }
        assertThat(options).as("the engine's declaration in its JAR").hasSize(5);
        assertThat(options.get("rank-rule")).containsEntry("type", "enum").containsEntry("options", List.of("kth-worst", "interpolated"));
        assertThat(options.get("component-window")).containsEntry("max", 50);
        Environment shipped = over(Map.of(CONFIDENCE, "0.99", ES, "0.975", RULE, "kth-worst", WINDOW, "5", SCALE, "true"));
        VarProperties p = new VarConfiguration().varProperties(shipped);
        assertThat(options.get("confidence").get("default")).isEqualTo(p.confidence());
        assertThat(options.get("es-confidence").get("default")).isEqualTo(p.esConfidence());
        assertThat(options.get("rank-rule").get("default")).isEqualTo(p.rankRule());
        assertThat(options.get("component-window").get("default")).isEqualTo(p.componentWindow());
        assertThat(options.get("scale-to-var").get("default")).isEqualTo(p.componentScaleToVar());
    }

    @Test
    void theEngineRouteGivesTheReasonAndNoFigure() throws Exception {
        String why = differs(RULE, "Interp");
        var agrees = new org.springframework.beans.factory.support.StaticListableBeanFactory(Map.of("agrees", new VarConfiguration.EngineAgrees(why)));
        try {
            enginePath.agrees(agrees.getBeanProvider(VarConfiguration.EngineAgrees.class));
            for (String at : List.of("/scope", "/scope/path", "/scope/contributions", "/tree")) {
                MockHttpServletResponse a = send(get("/api/v1/risk/var" + at).param("scope", "BANK").param("asOf", day().toString()));
                assertThat(a.getStatus()).as(at + a.getContentAsString()).isEqualTo(503);
                assertThat(json.readTree(a.getContentAsString()).get("detail").asText()).as(at).contains(RULE).contains("Write interpolated there");
            }
            assertThat(ask(day(), Map.of(), "in-tree").path("path").asText("")).isNotEqualTo("engine");
        } finally {
            enginePath.agrees(context.getBeanProvider(VarConfiguration.EngineAgrees.class));
        }
        assertThat(ask(day(), Map.of(), null).get("path").asText()).isEqualTo("engine");
    }
}
