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
package com.ash.drishtiplatform.banking;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.framework.engine.design.AutoDesigner;
import com.ash.drishtiplatform.framework.engine.design.Design;
import com.ash.drishtiplatform.framework.engine.shape.BuilderProperties;
import com.ash.drishtiplatform.framework.engine.shape.Sample;
import com.ash.drishtiplatform.framework.engine.shape.Shape;
import com.ash.drishtiplatform.framework.engine.shape.ShapeService;
import com.ash.drishtiplatform.framework.graph.GraphProperties;
import com.ash.drishtiplatform.framework.graph.ReferenceCatalog;
import com.ash.drishtiplatform.framework.inference.Semantics;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The Rachana examples of the banking module (modules/banking/examples/rachana): each infers the roles its panels need and designs the kinds its data calls for. */
@Tag("module")
@Tag("module-banking")
class BankingRachanaExamplesTest {

    private static final Path DIR = Path.of(TestRoots.repo()).toAbsolutePath().normalize().resolve("modules/banking/examples/rachana");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Semantics SEMANTICS = Semantics.defaults();

    private static List<Sample> example(String name) throws IOException {
        return List.of(new Sample(name + ".json", JSON.readTree(Files.readString(DIR.resolve(name + ".json")))));
    }

    private static Shape shape(String name) throws IOException {
        GraphProperties graph = new GraphProperties(
                List.of(new GraphProperties.IdPattern("^CP-", "counterparty"), new GraphProperties.IdPattern("^NS-", "netting-set")),
                Map.of("nettingSet", new GraphProperties.FieldRef("netting-set", "Netting set", null)), null, null, null);
        return new ShapeService(BuilderProperties.defaults(), SEMANTICS, new ReferenceCatalog(graph)).infer(example(name));
    }

    private static void roles(String name, Map<String, String> expected) throws IOException {
        Shape s = shape(name);
        expected.forEach((path, role) -> {
            var r = s.roles().get(path);
            assertThat(r == null ? null : r.role()).as(name + " " + path + " in " + s.roles()).isEqualTo(role);
        });
    }

    private static Map<String, String> kindById(String name) throws IOException {
        Design d = new AutoDesigner(BuilderProperties.defaults(), SEMANTICS).design(shape(name), example(name), "trade", null);
        Map<String, String> out = new LinkedHashMap<>();
        Matcher m = Pattern.compile("(?m)^  - id: (\\S+)\\n    kind: (\\S+)").matcher(d.yaml());
        while (m.find()) {
            out.put(m.group(1), m.group(2));
        }
        return out;
    }

    @Test
    void exposureProfileIsASeriesOnATenorAxis() throws IOException {
        roles("exposure-profile", Map.of("$.PROFILE", "series", "$.LIMIT", "measure"));
    }

    @Test
    void linkedSourcesLinksItsCounterparty() throws IOException {
        roles("linked-sources", Map.of("$.COUNTERPARTY", "link"));
        assertThat(kindById("linked-sources")).isNotEmpty();
    }

    @Test
    void pnlExplainHasStepsASensitivityLadderAndMeasures() throws IOException {
        roles("pnl-explain", Map.of("$.PNL_EXPLAIN", "steps", "$.SENSITIVITIES", "series", "$.MTM", "measure", "$.RISK.DV01", "measure"));
    }

    @Test
    void riskDistributionHasADistributionOfScenarioPnl() throws IOException {
        roles("risk-distribution", Map.of("$.SCENARIO_PNL", "distribution", "$.VAR99", "measure", "$.BOOKS", "table"));
    }

    @Test
    void theDesignsUseTheirExpectedKinds() throws IOException {
        assertThat(kindById("pnl-explain").values()).contains("waterfall");
        assertThat(kindById("exposure-profile").get("profile")).isEqualTo("area");
        assertThat(kindById("risk-distribution").values()).contains("histogram");
    }
}
