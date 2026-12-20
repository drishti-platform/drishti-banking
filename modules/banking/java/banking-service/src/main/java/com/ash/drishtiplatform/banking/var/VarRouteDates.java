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

import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import com.ash.drishtiplatform.banking.hot.OneVersion;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The business dates the server answers by its own route while the VaR route is the engine (VAR_GUIDE.md section 8.4): a date is marked when the
 * engine refuses its rows, or when an intraday update of it arrives, with the versions of the trades' tables the mark was set on. While the
 * tables stand at those versions the engine is not asked. Once they have moved it is asked again, and its answer is taken only when it is of
 * the versions the lake holds now: an engine still serving the load before would answer without the update. Each node has its own marks.
 */
final class VarRouteDates {

    /**
     * The engine's refusals of a date's rows: the server's own route answers the date. The one list of them, each with the cause in words for a
     * page: no trade is named, the viewer may not see it.
     */
    static final Map<String, String> REFUSALS = Map.of(
            "RSK-3170", "it has intraday updates",
            "RSK-3171", "its trades come from more than one run",
            "RSK-3172", "some of its PVs are not valued on the business date",
            "RSK-3173", "a supplied position covers a trade that is also sent on its own",
            "RSK-3174", "its records contradict themselves, or one source system sends two forms",
            "RSK-3175", "a trade is sent twice",
            "RSK-3176", "it has two scenario sets of one kind",
            "RSK-3177", "the days of its scenario set are out of order, or it has none");

    /**
     * Those found in the scenario sets, not in the trades' rows: they hold for the figures asked alone (two stress sets refuse the stressed
     * figures only), so they mark no date. The engine reads no row to find them again.
     */
    static final Set<String> OF_THE_SETS = Set.of("RSK-3176", "RSK-3177");

    /** Why the date is the server's own, and the versions of the trades' tables it was said of (empty: not known). */
    record Mark(String reason, Map<String, String> versions) {}

    /** The most dates remembered: the oldest are forgotten, and found again at their next ask. */
    private static final int MOST = 256;

    private final Map<LocalDate, Mark> marks = new ConcurrentHashMap<>();
    /** The versions at which a date's rows were looked at and held no intraday update. */
    private final Map<LocalDate, Map<String, String>> quiet = new ConcurrentHashMap<>();

    void mark(LocalDate date, String reason, Map<String, String> versions) {
        trim(marks, date);
        marks.put(date, new Mark(reason, Map.copyOf(versions)));
    }

    Mark mark(LocalDate date) {
        return date == null ? null : marks.get(date);
    }

    void drop(LocalDate date) {
        marks.remove(date);
    }

    /**
     * True when the date is marked and the tables stand at the mark's versions. {@code now} gives the versions the lake holds, asked only of a
     * marked date.
     */
    boolean stands(LocalDate date, java.util.function.Supplier<Map<String, String>> now) {
        Mark m = mark(date);
        return m != null && !m.versions().isEmpty() && m.versions().equals(now.get());
    }

    /** The date was looked at on these versions: it holds no intraday update. */
    void quiet(LocalDate date, Map<String, String> versions) {
        trim(quiet, date);
        quiet.put(date, Map.copyOf(versions));
    }

    boolean isQuiet(LocalDate date, Map<String, String> versions) {
        return versions.equals(quiet.get(date));
    }

    private static void trim(Map<LocalDate, ?> map, LocalDate date) {
        while (map.size() >= MOST && !map.containsKey(date)) {
            map.keySet().stream().min(java.util.Comparator.naturalOrder()).ifPresent(map::remove);
        }
    }

    /** The versions of {@code kinds} an answer was computed from, as its stamps name them ({@code <kind>=<version>}, split by {@code ;}). */
    static Map<String, String> versions(EngineAnswer answer, List<String> kinds) {
        return versionsOf(answer == null ? null : answer.inputStamps(), kinds);
    }

    /** {@link #versions(EngineAnswer, List)} of the answer's stamps alone. */
    static Map<String, String> versionsOf(Map<String, String> stamps, List<String> kinds) {
        Map<String, String> out = new TreeMap<>();
        if (stamps != null) {
            for (String s : stamps.values()) {
                for (String part : s.split(";")) {
                    int eq = part.indexOf('=');
                    if (eq > 0 && kinds.contains(part.substring(0, eq)) && !OneVersion.holdsNothing(part.substring(eq + 1))) {
                        out.put(part.substring(0, eq), part.substring(eq + 1));
                    }
                }
            }
        }
        return out;
    }
}
