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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * The words of the Smoothed tail point (VAR_GUIDE.md section 18.1a): no rule or Standard is the instance's rule (NaN), Smoothed takes the
 * decay asked or the setting's, and anything else is refused in words (400), never clamped.
 */
@Tag("module")
@Tag("module-banking")
class VarTailRuleTest {

    @Test
    void noRuleAndStandardAreTheInstancesRule() {
        assertThat(VarTailRule.parse(null, null, .5)).isNaN();
        assertThat(VarTailRule.parse("standard", null, .5)).isNaN();
        assertThat(VarTailRule.parse(" STANDARD ", "", .5)).isNaN();
    }

    @Test
    void smoothedTakesTheDecayAskedOrTheSettings() {
        assertThat(VarTailRule.parse("smoothed", null, 0.35)).isEqualTo(0.35);
        assertThat(VarTailRule.parse("smoothed", "0.2", 0.35)).isEqualTo(0.2);
        assertThat(VarTailRule.parse("smoothed", "0.8", 0.35)).isEqualTo(0.8);
    }

    @Test
    void aDecayOutsideItsBoundsOrAWrongPairIsRefusedInWords() {
        for (String decay : new String[] {"0.19", "0.81", "abc", "NaN"}) {
            assertThatThrownBy(() -> VarTailRule.parse("smoothed", decay, .5)).as(decay).isInstanceOfSatisfying(DrishtiException.class,
                    e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.BAD_REQUEST));
        }
        assertThatThrownBy(() -> VarTailRule.parse("smoothed", "0.81", .5)).hasMessageContaining("0.2").hasMessageContaining("0.8");
        assertThatThrownBy(() -> VarTailRule.parse("standard", "0.5", .5)).isInstanceOf(DrishtiException.class);
        assertThatThrownBy(() -> VarTailRule.parse("kth", null, .5)).isInstanceOf(DrishtiException.class);
    }
}
