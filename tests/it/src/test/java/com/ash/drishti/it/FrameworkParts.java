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
package com.ash.drishti.it;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.Set;

/**
 * The few members the moved classes read from framework test classes that stayed in the framework's testing/drishti-modules-it
 * (HomesSideBySideTest, F2ReadersOnEngineTest), copied here unchanged so this project needs no class of the framework's test tree.
 */
final class FrameworkParts {

    private FrameworkParts() {
    }

    /** HomesSideBySideTest.HOMES: the VaR Homes compared on both paths. */
    static final List<String> HOMES = List.of("risk-manager", "risk-officer", "quant", "trader");
    /** HomesSideBySideTest.TABLES: their tables. */
    static final List<String> TABLES = List.of("home_kpis", "home_desk_limits", "home_backtest");

    /** HomesSideBySideTest.PLATFORM: the commands that open the platform's own state (connectors, alerts, loads). */
    static final Set<String> PLATFORM = Set.of("HEALTH", "ALERTS", "LOADS");

    /** HomesSideBySideTest.isHealthRow: a row about the lane server's own state, not about what a route answered. */
    static boolean isHealthRow(JsonNode row) {
        return PLATFORM.contains(row.path("OPEN").asText()) || PLATFORM.contains(row.path("COMMAND").asText());
    }

    /** F2ReadersOnEngineTest.ROUTE_WORDS: keys that name the route, a time or an id of the run, never a figure. */
    static final Set<String> ROUTE_WORDS = Set.of("engine", "stats", "computeMs", "computedAt", "capturedAt", "captureId", "id", "membership",
            "published", "loadedAt", "cached", "ms", "tookMs", "statements", "version", "dataVersion",
            "providerMs", "provenance", "provenanceShared", "origin");

    /** F2ReadersOnEngineTest.drop: leaves out {@link #ROUTE_WORDS} at every depth. */
    static void drop(JsonNode n) {
        if (n instanceof ObjectNode o) {
            o.remove(ROUTE_WORDS);
            o.elements().forEachRemaining(FrameworkParts::drop);
        } else if (n != null && n.isArray()) {
            n.elements().forEachRemaining(FrameworkParts::drop);
        }
    }
}
