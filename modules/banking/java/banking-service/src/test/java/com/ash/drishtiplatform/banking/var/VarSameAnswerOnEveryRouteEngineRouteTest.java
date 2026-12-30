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

import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.api.kernel.services.Engines;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

/**
 * The grid of {@link VarSameAnswerOnEveryRouteTest} again with the shipped route, Drishti Risk's market-risk engine
 * ({@code drishti.module.banking.var.route=engine}): every cell on the engine and on the server's own route.
 */
@TestPropertySource(properties = {EngineRouteTwin.ROUTE, EngineRouteTwin.CONSUMERS, EngineRouteTwin.POLL})
class VarSameAnswerOnEveryRouteEngineRouteTest extends VarSameAnswerOnEveryRouteTest {

    @DynamicPropertySource
    static void engine(DynamicPropertyRegistry r) throws Exception {
        EngineRouteTwin.jars(r);
    }

    @Autowired Engines twinEngines;

    @BeforeEach
    void theEngineRuns() throws Exception {
        EngineRouteTwin.running(twinEngines);
    }

    /**
     * The engine route reads a viewer's node entries against the engine's book of the date: each entry's key is a node of that book, with the
     * members of the server's own node of that id (the same ids as the server's book), so the rows seen one by one are the same on both routes.
     */
    @Test
    void theNodeEntriesNameTheEngineBooksNodes() {
        for (Viewer v : List.of(RITA, YAN, DORA)) {
            Principal p = new Principal(v.user(), List.of(v.role()));
            Map<String, String> levels = svc.access().levels(p);
            EngineScopeBook book = enginePath.index(p, DAY, "USD");
            VarDate d = svc.date(DAY);
            System.out.println("node entries of " + v.role() + ": " + levels + "; the engine book's nodes: " + book.nodeIds());
            assertThat(book.nodeIds()).as(v.role() + ": every entry names a node of the engine's book").containsAll(levels.keySet());
            for (String node : levels.keySet()) {
                assertThat(d.book().node(node)).as(v.role() + ": " + node + " is a node of the server's book").isNotNull();
                assertThat(book.members(node).size()).as(v.role() + ": " + node + " holds the same rows on both books")
                        .isEqualTo(d.book().node(node).members().size());
            }
        }
    }
}
