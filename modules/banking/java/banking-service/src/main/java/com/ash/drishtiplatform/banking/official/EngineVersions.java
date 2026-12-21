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
package com.ash.drishtiplatform.banking.official;

import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import com.ash.drishtiplatform.banking.hot.OneVersion;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;

/**
 * The data versions the engine's answers of an official record were computed from, collected while the record is made and compared with the
 * versions the record will name: a record is written only when every figure in it is of those.
 */
public final class EngineVersions {

    private static final ScopedValue<EngineVersions> CURRENT = ScopedValue.newInstance();

    /** Per kind, the versions on the record's date its answers named. */
    private final Map<String, Set<String>> seen = new TreeMap<>();

    private volatile String failed;

    private String leftOut;

    /** The records of the date the engine's answers left out because they cannot be used, in words, or null: none. */
    public String leftOut() {
        return leftOut;
    }

    /** A newer load of the date that the engine could not open, in words, or null: such a record is not made, and trying again at once does not help. */
    public String failed() {
        return failed;
    }

    /** Runs {@code work} with every engine answer it asks for (on this thread) counted here. */
    public <T> T collect(Supplier<T> work) {
        return com.ash.drishtiplatform.banking.EngineNews.listening(() -> {
            T made = ScopedValue.where(CURRENT, this).call(work::get);
            failed = com.ash.drishtiplatform.banking.EngineNews.failed();
            leftOut = com.ash.drishtiplatform.banking.EngineNews.leftOut();
            return made;
        });
    }

    /** An engine answered: its versions are counted when a record is being made. */
    public static EngineAnswer saw(EngineAnswer a) {
        if (a != null && CURRENT.isBound()) {
            CURRENT.get().add(a.inputStamps());
        }
        return a;
    }

    /**
     * An answer's stamps: per input, {@code <kind>=<version>} of each kind it is bound to, split by {@code ;}. An input read over every date names
     * the whole table's version ({@code table:} or {@code <n> dates to}): no date's, not compared.
     */
    private void add(Map<String, String> stamps) {
        if (stamps == null) {
            return;
        }
        stamps.values().forEach(s -> {
            for (String part : s.split(";")) {
                int eq = part.indexOf('=');
                String v = eq < 1 ? "" : part.substring(eq + 1);
                if (eq > 0 && !v.equals("?") && !v.startsWith("table:") && !v.matches("\\d+ dates to .*")) {
                    seen.computeIfAbsent(part.substring(0, eq), k -> new TreeSet<>()).add(v);
                }
            }
        });
    }

    /** The key of a capture's answer that says it may be tried again in a moment: the engine or the book had not caught up with a load. */
    public static final String RETRY = "retry";

    /** The times a capture in the background is tried while it answers {@link #RETRY}, and the wait between two. */
    private static final int TRIES = 12;
    private static final long WAIT_MS = 5_000;

    /** {@code capture}, tried again while the engine and the book are of two loads; its last answer. */
    public static Map<String, Object> settled(Supplier<Map<String, Object>> capture) {
        Map<String, Object> out = capture.get();
        for (int n = 1; n < TRIES && Boolean.TRUE.equals(out.get(RETRY)); n++) {
            try {
                Thread.sleep(WAIT_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return out;
            }
            out = capture.get();
        }
        return out;
    }

    /** Says in {@code out} that the record was not made because {@code kinds} were read at two versions. */
    public static Map<String, Object> refuse(Map<String, Object> out, List<String> kinds) {
        out.put("status", "skipped");
        out.put("reason", "a load is running: the engine's figures and the record's trade list were read at different versions of " + String.join(", ", kinds));
        out.put(RETRY, true);
        return out;
    }

    /**
     * Those of {@code needed} (the tables the figures are made of) that the record's date holds and no answer named a version of: nothing says
     * that the figures are of the record's data. All of them when the date names none.
     */
    public List<String> unnamed(Map<String, String> versions, List<String> needed) {
        List<String> held = needed.stream().filter(k -> !OneVersion.holdsNothing(versions.get(k))).toList();
        return (held.isEmpty() ? needed : held).stream().filter(k -> !seen.containsKey(k)).toList();
    }

    /** Says in {@code out} that the record was not made because the engine's answers named no version of {@code kinds}. */
    public static Map<String, Object> refuseUnnamed(Map<String, Object> out, List<String> kinds) {
        out.put("status", "skipped");
        out.put("reason", "the engine's answers do not name the version of " + String.join(", ", kinds) + " their figures were computed from, so nothing says they are of the record's data");
        out.put(RETRY, true);
        return out;
    }

    /** The kinds the engine read at another version than {@code versions} names, in words; empty when every figure is of those versions. */
    public List<String> differ(Map<String, String> versions) {
        List<String> out = new ArrayList<>();
        seen.forEach((kind, vs) -> {
            String mine = versions.get(kind);
            boolean none = OneVersion.holdsNothing(mine);
            if (versions.containsKey(kind) && vs.stream().anyMatch(v -> none ? !OneVersion.holdsNothing(v) : !v.equals(mine))) {
                out.add(kind);
            }
        });
        return out;
    }
}
