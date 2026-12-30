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

import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.api.kernel.services.Engines;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

/**
 * Every test of {@link VarDesktopSourceRoutesTest} again on the shipped route, Drishti Risk's market-risk engine: the rows are the same as on
 * the server's own route (the source reads the host book on both routes until the engine offers position vectors in bulk, VAR_GUIDE.md
 * section 9, "Desktop analysis"), and each person's vectors add up to the engine's figure of their scope.
 */
@TestPropertySource(properties = {EngineRouteTwin.ROUTE, EngineRouteTwin.CONSUMERS, EngineRouteTwin.POLL})
class VarDesktopSourceEngineRouteTest extends VarDesktopSourceRoutesTest {

    @DynamicPropertySource
    static void engine(DynamicPropertyRegistry r) throws Exception {
        EngineRouteTwin.jars(r);
    }

    @Autowired Engines twinEngines;
    @Autowired ObjectProvider<VarEnginePath> enginePath;

    @BeforeEach
    void theEngineRuns() throws Exception {
        EngineRouteTwin.running(twinEngines);
    }

    /** The engine's 1-day vector of the person's scope: what the page's server figures are computed from on this route. */
    @Override
    double[] scopeVector(Principal p) {
        EngineVectors engine = new EngineVectors(enginePath.getObject());
        return VarReaderWords.as(p, () -> engine.oneDay(p, svc.scoped(p, "BANK", DAY, VarDate.USD, null)));
    }
}
