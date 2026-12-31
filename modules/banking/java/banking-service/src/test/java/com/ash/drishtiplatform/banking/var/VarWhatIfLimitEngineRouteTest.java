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

import com.ash.drishtiplatform.api.kernel.services.Engines;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

/** Every test of {@link VarWhatIfLimitTest} again on the shipped route, Drishti Risk's market-risk engine ({@code drishti.module.banking.var.route=engine}). */
@TestPropertySource(properties = {EngineRouteTwin.ROUTE, EngineRouteTwin.CONSUMERS, EngineRouteTwin.POLL})
class VarWhatIfLimitEngineRouteTest extends VarWhatIfLimitTest {

    @DynamicPropertySource
    static void engine(DynamicPropertyRegistry r) throws Exception {
        EngineRouteTwin.jars(r);
    }

    @Autowired Engines twinEngines;

    @BeforeEach
    void theEngineRuns() throws Exception {
        EngineRouteTwin.running(twinEngines);
    }

    /** The engine's words for the fixture's two records it cannot use. */
    static final String ENGINE_LEFT_OUT = "2 records of the date are left out of the figures: they cannot be used, the first: PV-T7: the trade T7 has 19 "
            + "scenario P&Ls and the scenario set HS-20 needs 20 | PV-T8: the trade T8 has NaN under the scenario 2026-09-04 of the set HS-20 and every "
            + "scenario needs a finite number";

    @Override
    String golden() {
        return "{\"scope\":\"DESK:DESK-X\",\"canonical\":\"DESK:DESK-X\",\"businessDate\":\"2026-09-30\",\"currency\":\"USD\",\"confidence\":0.99,\"esConfidence\":0.975,\"before\":{\"var\":390,\"es\":390,\"stressedVar\":390},\"after\":{\"var\":360,\"es\":360,\"stressedVar\":360},\"change\":{\"var\":-30,\"es\":-30},\"items\":[{\"label\":\"-1 × T1\",\"factor\":-1.0,\"standaloneVar\":600,\"incrementalVar\":-30,\"incrementalAlone\":-30,\"componentVar\":600}],\"limit\":{\"limit\":1000,\"limitApplied\":\"standing\",\"useBefore\":0.39,\"useAfter\":0.36,\"statusBefore\":\"within\",\"status\":\"within\",\"near\":0.8},\"engine\":\"market-risk\",\"note\":\"each hypothetical trade is a copy of a booked trade's P&L vector over the 20 scenario days, scaled by its factor, added to the scope; incremental VaR in the order listed; the stressed VaR is the largest VaR over any 20 consecutive scenario days\",\"path\":\"engine\",\"warnings\":[\"" + ENGINE_LEFT_OUT + "\"]}";
    }
}
