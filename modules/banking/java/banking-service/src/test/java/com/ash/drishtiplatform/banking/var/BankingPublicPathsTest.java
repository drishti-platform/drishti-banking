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

import org.junit.jupiter.api.Test;

/** The module's public links go through the module proxy (/m/banking), never a retired console /api/var route. */
class BankingPublicPathsTest {
    @Test
    void maturedLinksStartWithTheModuleProxy() {
        assertThat(BankingPublicPaths.maturedScope("scope=BANK")).startsWith("/m/banking/api/");
        assertThat(BankingPublicPaths.VAR_API).startsWith("/m/banking/api/");
    }
}
