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

import java.time.LocalDate;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * The engine route's refusal when the market-risk engine lacks a row the host's book holds for the person (VAR_GUIDE.md section 9: no
 * refusal names an id): it names the engine and the date, never the trade (the operator's log names it).
 */
@Tag("module")
@Tag("module-banking")
class EngineVectorsRefusalTest {

    @Test
    void theRefusalNamesNoTrade() {
        String why = EngineVectors.refusal(LocalDate.of(2026, 9, 29));
        assertThat(why).contains(VarEnginePath.ENGINE).contains("2026-09-29");
        assertThat(why).doesNotContainPattern("\\bT\\d").doesNotContain("trade ").doesNotContain("POS-");
    }
}
