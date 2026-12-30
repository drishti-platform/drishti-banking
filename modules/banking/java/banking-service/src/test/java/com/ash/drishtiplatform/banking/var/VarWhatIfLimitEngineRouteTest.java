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

    @Override
    String golden() {
        return "{\"scope\":\"DESK:DESK-X\",\"canonical\":\"NODE:MGMT~DESK-X\",\"businessDate\":\"2026-09-30\",\"currency\":\"USD\",\"confidence\":0.99,\"esConfidence\":0.975,\"before\":{\"var\":390,\"es\":390,\"stressedVar\":390},\"after\":{\"var\":360,\"es\":360,\"stressedVar\":360},\"change\":{\"var\":-30,\"es\":-30},\"items\":[{\"label\":\"-1 × T1\",\"factor\":-1.0,\"standaloneVar\":600,\"incrementalVar\":-30,\"incrementalAlone\":-30,\"componentVar\":600}],\"limit\":{\"limit\":1000,\"limitApplied\":\"standing\",\"useBefore\":0.39,\"useAfter\":0.36,\"statusBefore\":\"within\",\"status\":\"within\",\"near\":0.8},\"engine\":\"market-risk\",\"note\":\"each hypothetical trade is a copy of a booked trade's P&L vector over the 20 scenario days, scaled by its factor, added to the scope; incremental VaR in the order listed; the stressed VaR is the largest VaR over any 20 consecutive scenario days\\",\"path\":\"engine\"}";
    }
}
