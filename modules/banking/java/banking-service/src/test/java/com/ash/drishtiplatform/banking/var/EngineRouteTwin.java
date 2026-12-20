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

import com.ash.drishtiplatform.api.kernel.services.Engines;
import com.ash.drishtiplatform.banking.official.RiskEngineJars;
import java.io.IOException;
import org.springframework.test.context.DynamicPropertyRegistry;

/** The shipped route for a twin of an in-tree test class: the settings it runs with, Drishti Risk's market-risk engine, and the wait until it runs. */
final class EngineRouteTwin {

    static final String ROUTE = "drishti.module.banking.var.route=engine";
    static final String CONSUMERS = "drishti.module.banking.var.consumers.route=engine";
    static final String POLL = "drishti.engine-lib.poll-seconds=1";

    static void jars(DynamicPropertyRegistry r) throws IOException {
        java.nio.file.Path engines = RiskEngineJars.folder("market");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    static void running(Engines engines) throws InterruptedException {
        long end = System.nanoTime() + 90_000_000_000L;
        while (!engines.running("market-risk")) {
            assertThat(System.nanoTime()).as("the market-risk engine runs").isLessThan(end);
            Thread.sleep(100);
        }
    }

    private EngineRouteTwin() {}
}
