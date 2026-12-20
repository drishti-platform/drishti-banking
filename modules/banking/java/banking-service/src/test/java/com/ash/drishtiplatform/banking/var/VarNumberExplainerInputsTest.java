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

import com.ash.drishtiplatform.api.kernel.explain.ExplainRequest;
import com.ash.drishtiplatform.api.kernel.explain.Explanation;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * The Inputs rows of an explained VaR (VAR_GUIDE.md): with the date's in-tree book open they say what it read; with it closed
 * ({@link VarEngineShape} answers from the engine alone, {@code rejected} is null) they say that it was not read, never "none".
 */
@Tag("module")
@Tag("module-banking")
class VarNumberExplainerInputsTest {

    private static final Map<String, Object> HEAD = Map.of("kind", "NODE", "label", "BANK", "businessDate", "2026-09-30");

    /** The rows as the page shows them: label to text. */
    private static Map<String, String> rows(Map<String, Object> provenance) {
        Explanation x = new Explanation("var", "var", "BANK", "VaR, BANK");
        VarNumberExplainer.inputs(x, HEAD, provenance);
        Map<String, String> out = new LinkedHashMap<>();
        for (Object row : (List<?>) ((Map<?, ?>) x.toMap(new ExplainRequest("var", "var", "inputs", Map.of())).get("inputs")).get("rows")) {
            Map<?, ?> r = (Map<?, ?>) row;
            out.put(String.valueOf(r.get("label")), String.valueOf(r.get("value")));
        }
        return out;
    }

    private static Map<String, Object> provenance(Integer rejected, List<String> warnings) {
        Map<String, Object> m = new HashMap<>(Map.of("currency", "USD", "positions", 3, "trades", 9, "hidden", 0, "excluded", 0, "warnings", warnings, "scope", "BANK"));
        m.put("rejected", rejected);
        m.put("failed", 0);
        m.put("intraday", null);
        m.put("inputsBySystem", null);
        return m;
    }

    @Test
    void aClosedBookSaysWhatWasNotRead() {
        assertThat(rows(provenance(null, List.of()))).containsEntry("By source system", "not read").containsEntry("Intraday", "not read")
                .containsEntry("Warnings", "not read").containsEntry("Rows left out", "not read").containsEntry("Failed in pricing", "none");
        assertThat(rows(provenance(null, List.of("positions split: 2", "a limit that names no node")))).as("a warning that is there is still shown")
                .containsEntry("Warnings", "positions split: 2; a limit that names no node; the date's own warnings: not read");
    }

    @Test
    void anOpenBookSaysWhatItRead() {
        assertThat(rows(provenance(0, List.of()))).containsEntry("By source system", "one form a trade").containsEntry("Intraday", "none: the morning run")
                .containsEntry("Warnings", "none").containsEntry("Rows left out", "0 rejected · 0 not live").containsEntry("Failed in pricing", "none");
        assertThat(rows(provenance(2, List.of("positions split: 2")))).containsEntry("Warnings", "positions split: 2").containsEntry("Rows left out", "2 rejected · 0 not live");
    }
}
