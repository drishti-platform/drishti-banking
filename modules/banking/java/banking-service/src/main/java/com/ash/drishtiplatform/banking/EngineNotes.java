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
            }
        }
        return preparing;
    }

    /**
     * What the version watch of the server's own book says ({@code VersionWatch.check}), or null for null: {@code failed} when the newest load could not be
     * loaded, not while it is loading. The watch's cause (in brackets) can name a row, so it is not in these words: {@link #causeLast} has it.
     */
    public static Before watched(String said) {
        int[] c = said == null ? null : cause(said);
        return said == null ? null : c == null ? new Before(said, false) : new Before(said.substring(0, c[0]) + said.substring(c[1]), true);
    }

    /** The watch's words with the cause after the rest, so that they begin with those of {@link #watched}: for the warning of the date itself. */
    public static String causeLast(String said) {
        int[] c = said == null ? null : cause(said);
        return c == null ? said : watched(said).words() + said.substring(c[0], c[1]);
    }

    /** Where the cause of a failed load stands in the watch's words; null: it is loading. */
    private static int[] cause(String said) {
        int from = said.indexOf(" (");
        int to = said.lastIndexOf("): ");
        return from > 0 && to > from ? new int[] {from, to + 1} : null;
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
