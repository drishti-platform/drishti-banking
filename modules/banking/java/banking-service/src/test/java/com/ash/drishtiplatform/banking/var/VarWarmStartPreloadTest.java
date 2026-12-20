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
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * {@link VarWarmStartTest} as the server is shipped: it opens the date before the newest at its start ({@code drishti.var.preload-previous-date}) while the
 * warm-up builds the books. The two end in one build per date, and what the preload opened is the warm-up's file.
 */
@Tag("module")
@Tag("module-banking")
@TestPropertySource(properties = "drishti.var.preload-previous-date=true")
class VarWarmStartPreloadTest extends VarWarmStartTest {

    @Test
    @Override
    void theFirstAnswerOfAWindowDateComesFromAFileNoRequestBuilt() throws Exception {
        Map<LocalDate, Object> before = built();
        LocalDate previous = DAYS.get(DAYS.size() - 2);
        long end = System.nanoTime() + 60_000_000_000L;
        while (service.loaded().stream().noneMatch(m -> previous.toString().equals(m.get("businessDate")))) {
            assertThat(System.nanoTime()).as("the server opens " + previous + " itself").isLessThan(end);
            Thread.sleep(20);
        }
        for (LocalDate d : DAYS) {
            assertThat(views.headline(null, "BANK", d, null).get("var")).as("VaR of " + d).isNotNull();
        }
        assertThat(books()).as("the same files").isEqualTo(before);
    }
}
