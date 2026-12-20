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
package com.ash.drishtiplatform.banking;

import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;

/** What an engine's answer says beside its tables. */
public final class EngineNotes {

    private static final String FAILED = "FAILED_TRADES ";

    private EngineNotes() {}

    /**
     * How many trades of the date the engine left out because their pricer says they failed ({@code FAILED_TRADES n: ...}); null when the
     * answer does not say (an engine that does not count them): not read, never 0. An answer over two scenario sets says it for each: the larger.
     */
    public static Integer failedTrades(EngineAnswer a) {
        Integer most = null;
        for (String n : a == null || a.notes() == null ? java.util.List.<String>of() : a.notes()) {
            int end = n.indexOf(':');
            if (n.startsWith(FAILED) && end > FAILED.length()) {
                try {
                    int v = Integer.parseInt(n.substring(FAILED.length(), end).strip());
                    most = most == null ? v : Integer.valueOf(Math.max(most, v));
                } catch (NumberFormatException e) {
                    continue;                                           // not a count: as if not said
                }
            }
        }
        return most;
    }
}
