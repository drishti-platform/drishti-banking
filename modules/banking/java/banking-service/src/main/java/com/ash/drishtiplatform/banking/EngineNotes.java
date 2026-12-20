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
    private static final String PREVIOUS = "PREVIOUS_VERSION ";
    private static final String NEWER_FAILED = "NEWER_VERSION_FAILED ";
    private static final String OF_THE_VERSION_BEFORE = "this answer is of the version before";

    private EngineNotes() {}

    /** An answer of the load before the newest, in words; {@code failed}: the newest could not be opened, else it is being prepared. */
    public record Before(String words, boolean failed) {}

    /** What the answer says of a newer load it is not of, or null: it is of the newest. */
    public static Before before(EngineAnswer a) {
        Before preparing = null;
        for (String n : a == null || a.notes() == null ? java.util.List.<String>of() : a.notes()) {
            if (n.startsWith(NEWER_FAILED)) {
                return new Before("not of the newest load, which the engine could not open, " + n.substring(NEWER_FAILED.length()), true);
            }
            if (n.startsWith(PREVIOUS)) {
                preparing = new Before("not of the newest load, " + n.substring(PREVIOUS.length()), false);
            } else if (n.contains(OF_THE_VERSION_BEFORE)) {
                preparing = new Before("not of the newest load: " + n, false);
            }
        }
        return preparing;
    }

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
