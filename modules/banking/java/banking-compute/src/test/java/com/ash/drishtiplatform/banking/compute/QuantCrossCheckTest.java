/*
 * Drishti Risk · market and counterparty risk as engines.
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
package com.ash.drishtiplatform.banking.compute;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.api.engine.text.StrictYaml;
import com.ash.drishtiplatform.banking.compute.quantcheck.BankingCasesCcrTest;
import com.ash.drishtiplatform.banking.compute.quantcheck.BankingCasesMarketTest;
import com.ash.drishtiplatform.banking.compute.quantcheck.GoldenSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * TEMPORARY (quant plan B0, deleted in B1): Banking's own copies of the quant classes replay the golden vectors recorded on Drishti Risk's
 * unmoved code, bit for bit, and Banking's shipped parameter files parse the same under the platform's strict YAML reader and Banking's
 * Jackson copy. The report goes to quant.report.
 */
class QuantCrossCheckTest {

    private static Map<String, String> byId(List<String> lines) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String l : lines) {
            m.put(l.substring(0, l.indexOf('\t')), l);
        }
        return m;
    }

    @Test
    void bankingsCopiesReplayRisksGoldenVectors() throws Exception {
        List<String> report = new ArrayList<>();
        int compared = 0;
        List<String> differing = new ArrayList<>();
        for (String[] f : new String[][] {{"quant-market.txt.gz", "market"}, {"quant-ccr.txt.gz", "ccr"}}) {
            Map<String, String> want = byId(GoldenSupport.read(f[0]));
            List<GoldenSupport.Case> cs = f[1].equals("market") ? BankingCasesMarketTest.cases() : BankingCasesCcrTest.cases();
            int skippedRiskOnly = 0;
            int notInBanking = 0;
            int mine = 0;
            for (GoldenSupport.Case c : cs) {
                if (c.id().startsWith("risk-only-")) {
                    skippedRiskOnly++;
                    continue;
                }
                String w = want.get(c.id());
                assertThat(w).as("golden line of " + c.id()).isNotNull();
                String got = GoldenSupport.line(c);
                if (c.id().startsWith("param-")) {
                    // Risk's ParametricVar.Settings gained one boolean (strict) after Banking copied it: it prints as ",b:0" in every Settings
                    got = got.replace(",b:0", "");
                    w = w.replace(",b:0", "");
                }
                mine++;
                compared++;
                if (!got.equals(w)) {
                    differing.add(f[0] + " " + c.id());
                    int k = 0;
                    while (k < got.length() && k < w.length() && got.charAt(k) == w.charAt(k)) {
                        k++;
                    }
                    if (differing.size() <= 8 || c.id().equals("simm-params")) {
                        report.add("DIFF " + c.id() + " at " + k + "\n  banking: " + got.substring(Math.max(0, k - 60), Math.min(got.length(), k + 160))
                                + "\n  golden:  " + w.substring(Math.max(0, k - 60), Math.min(w.length(), k + 160)));
                    }
                }
            }
            for (String id : want.keySet()) {
                if (cs.stream().noneMatch(c -> c.id().equals(id))) {
                    notInBanking++;
                }
            }
            report.add(f[0] + ": golden lines " + want.size() + ", replayed by Banking's copies " + mine + ", risk-only skipped " + skippedRiskOnly
                    + ", golden lines of classes Banking has no copy of (VarMath, VarCalc, VarLens, StressWindows, VarWhatIfMath, Backtest, LimitMeasure, TenorBucket, risk-only ids) " + notInBanking);
        }
        report.add("compared " + compared + ", differing " + differing.size() + (differing.isEmpty() ? "" : ": " + differing));
        Files.writeString(Path.of(System.getProperty("quant.report")), String.join("\n", report) + "\n");
        assertThat(differing).as(String.join("\n", report)).isEmpty();
    }

    private static Object plain(JsonNode n) {
        if (n.isObject()) {
            Map<String, Object> m = new java.util.TreeMap<>();
            n.fields().forEachRemaining(e -> m.put(e.getKey(), plain(e.getValue())));
            return m;
        }
        if (n.isArray()) {
            List<Object> l = new ArrayList<>();
            n.forEach(x -> l.add(plain(x)));
            return l;
        }
        if (n.isNumber()) {
            return n.asDouble();
        }
        return n.isNull() ? null : n.asText();
    }

    private static Object plain(Object o) {
        if (o instanceof Map<?, ?> m) {
            Map<String, Object> out = new java.util.TreeMap<>();
            m.forEach((k, v) -> out.put(String.valueOf(k), plain(v)));
            return out;
        }
        if (o instanceof List<?> l) {
            List<Object> out = new ArrayList<>();
            l.forEach(x -> out.add(plain(x)));
            return out;
        }
        if (o instanceof Number n) {
            return n.doubleValue();
        }
        return o == null ? null : o.toString();
    }

    @Test
    void theShippedParameterFilesParseTheSameUnderStrictYamlAndJackson() throws IOException {
        Path root = Path.of(System.getProperty("quant.banking.root"));
        List<Path> files = List.of(root.resolve("modules/banking/packs/market-risk/capital/frtb-sa-sbm.yaml"),
                root.resolve("modules/banking/packs/market-risk/capital/frtb-sa-drc-rrao.yaml"), root.resolve("docs/architecture/capital-parameters/simm.yaml"),
                Path.of("src/test/resources/simm/simm-toy.yaml"));
        ObjectMapper jackson = new ObjectMapper(new YAMLFactory());
        List<String> report = new ArrayList<>();
        for (Path f : files) {
            String text = Files.readString(f);
            Object a = plain(jackson.readTree(text));
            Object b = plain(StrictYaml.read(text));
            report.add(f.getFileName() + ": " + (a.equals(b) ? "equal" : "DIFFERENT"));
            assertThat(b).as(f.toString()).isEqualTo(a);
        }
        Files.writeString(Path.of(System.getProperty("quant.report")), String.join("\n", report) + "\n", java.nio.file.StandardOpenOption.APPEND);
    }
}
