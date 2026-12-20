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

import com.ash.drishtiplatform.quant.var.VarMath;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * Every test of {@link VarConfidenceEngineRouteTest} again at a site that interpolates its quantile, averages a component over one scenario and does not
 * scale it: the engine computes by the same three settings as the server's own route.
 */
@TestPropertySource(properties = {"drishti.module.banking.var.rank-rule=Interpolate", "drishti.var.component-window=1", "drishti.var.component-scale-to-var=false"})
class VarRankRuleEngineRouteTest extends VarConfidenceEngineRouteTest {

    @Test
    void theSettingsChangeTheFigures() {
        assertThat(svc.props().rankRule()).isEqualTo("interpolated");
        double[] bank = svc.scoped(null, "BANK", day(), null).vector();
        assertThat(svc.scoped(null, "BANK", day(), null).measures().var()).isNotCloseTo(VarMath.var(bank, 0.80, VarMath.RankRule.KTH_WORST),
                org.assertj.core.api.Assertions.within(1.0));
    }

    private static java.time.LocalDate day() {
        return VarRuleBooks.all().stream().filter(r -> r.no() == 42).findFirst().orElseThrow().day();
    }
}
