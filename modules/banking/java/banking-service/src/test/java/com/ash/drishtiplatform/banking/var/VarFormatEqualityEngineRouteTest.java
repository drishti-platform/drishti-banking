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

/** Every test of {@link VarFormatEqualityTest} again on the shipped route, Drishti Risk's market-risk engine ({@code drishti.module.banking.var.route=engine}). */
@TestPropertySource(properties = {EngineRouteTwin.ROUTE, EngineRouteTwin.CONSUMERS, EngineRouteTwin.POLL,
        "drishti.var.hierarchies.MGMT.levels=DIVISION > DESK > TT_BOOK", "drishti.var.hierarchies.MGMT.level-names=division > desk > book",
        "drishti.var.hierarchies.LEGAL.levels=LEGAL_ENTITY > DESK > TT_BOOK", "drishti.var.hierarchies.LEGAL.level-names=legal-entity > desk > book",
        "drishti.var.hierarchies.LEGAL.ids=path", "drishti.var.root-names.MGMT=Drishti Bank", "drishti.var.root-names.LEGAL=Drishti Bank",
        "drishti.var.positions.rules[0].name=securities", "drishti.var.positions.rules[0].groups[0]=Fixed income",      // as the engine's options derive them
        "drishti.var.positions.rules[0].key[0]=SECURITY_ID"})
class VarFormatEqualityEngineRouteTest extends VarFormatEqualityTest {

    @DynamicPropertySource
    static void engine(DynamicPropertyRegistry r) throws Exception {
        EngineRouteTwin.jars(r);
    }

    static {                                                            // the parent's lakes, every row of their morning runs usable
        VarIntradayLake.whole = true;
        lakes();
    }

    @org.junit.jupiter.api.AfterAll
    static void theFixtureAsItWas() {
        VarIntradayLake.whole = false;
        lakes();
    }

    @Autowired Engines twinEngines;

    @BeforeEach
    void theEngineRuns() throws Exception {
        EngineRouteTwin.running(twinEngines);
    }

    /** The intraday figures on the route the engine route answers an intraday date by: the server's own (RSK-3170). */
    @Override
    String intradayRoute() {
        return "in-tree";
    }
}
