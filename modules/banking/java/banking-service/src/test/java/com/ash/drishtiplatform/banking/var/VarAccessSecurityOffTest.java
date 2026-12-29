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

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** With security off the node limits limit nobody: the server says so at start and on Admin → Health (VAR_GUIDE.md section 9). */
@Tag("module")
@Tag("module-banking")
class VarAccessSecurityOffTest {

    @Test
    void securityOffWithEntriesIsSaidLoudly() {
        assertThat(VarAccess.securityOffWarning(false, 2)).contains("Security is off", "every node to everyone", "drishti.var.access (2 roles)", "limit nobody");
        assertThat(VarAccess.securityOffWarning(false, 1)).contains("(1 role)");
    }

    @Test
    void nothingToSayWithSecurityOnOrWithoutEntries() {
        assertThat(VarAccess.securityOffWarning(true, 3)).isNull();
        assertThat(VarAccess.securityOffWarning(false, 0)).isNull();
    }
}
