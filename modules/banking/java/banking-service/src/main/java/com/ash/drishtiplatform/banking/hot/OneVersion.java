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
package com.ash.drishtiplatform.banking.hot;

import com.ash.drishtiplatform.api.AsOf;
import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * Reads of several tables that must be of one state of the lake: the tables' versions are read before and after, and a result whose tables
 * moved in between is thrown away and made again once; when they moved again the request is refused and may be asked again
 * ({@link ErrorCode#ENGINE_PREPARING}, as the engine route refuses it). A source that names no version is not covered.
 */
public final class OneVersion {

    /** The inputs moved under a read: the result is of no one state. Never leaves this package's callers: {@link #read} turns it into a refusal. */
    public static final class Moved extends RuntimeException {
        public Moved(String what) {
            super(what, null, false, false);
        }
    }

    private OneVersion() {}

    /** True when a kind's data version says no connector holds it: none at all, or each source's part {@code <source>=none}. */
    public static boolean holdsNothing(String version) {
        if (version == null || version.isEmpty()) {
            return true;
        }
        for (String part : version.split("\\|")) {
            if (!part.equals("none") && !part.endsWith("=none")) {
                return false;
            }
        }
        return true;
    }

    /** A kind's data version on the date, empty when its source cannot say. */
    public static String version(SourceRouter router, String kind, LocalDate date) {
        try {
            return router.dataVersion(kind, AsOf.of(date)).orElse("");
        } catch (RuntimeException e) {
            return "";
        }
    }

    /**
     * What tells two states of the kinds apart for a read of the date: each one's version on the date, and for a kind that holds nothing on the
     * date its newest version (its read then takes rows written for an earlier date).
     */
    public static Map<String, String> stamps(SourceRouter router, Collection<String> kinds, LocalDate date) {
        Map<String, String> out = new TreeMap<>();
        for (String kind : kinds) {
            String v = version(router, kind, date);
            if (holdsNothing(v)) {
                try {
                    v = "earlier:" + router.dataVersion(kind, AsOf.LATEST).orElse("");
                } catch (RuntimeException e) {
                    v = "";                                                  // no connector serves the kind
                }
            }
            out.put(kind, v);
        }
        return out;
    }

    /** Throws {@link Moved} when {@code now} is not {@code then}. */
    public static void check(Map<String, String> then, Map<String, String> now) {
        if (!then.equals(now)) {
            throw new Moved(String.join(", ", changed(then, now)));
        }
    }

    /** The kinds whose version differs. */
    public static List<String> changed(Map<String, String> then, Map<String, String> now) {
        List<String> out = new ArrayList<>();
        then.forEach((k, v) -> {
            if (!v.equals(now.get(k))) {
                out.add(k);
            }
        });
        now.keySet().stream().filter(k -> !then.containsKey(k)).forEach(out::add);
        return out;
    }

    /**
     * {@code attempt}'s result, made while {@code stamps} did not move: made again once when they did (or when the attempt itself found out), then
     * refused. An attempt that fails while they move is made again too: it may have read two states. {@code discard} takes a result that is not used.
     */
    public static <T> T read(String what, Supplier<Map<String, String>> stamps, Supplier<T> attempt, java.util.function.Consumer<T> discard) {
        for (int n = 1;; n++) {
            Map<String, String> before = stamps.get();
            List<String> moved;
            try {
                T got = attempt.get();
                moved = changed(before, stamps.get());
                if (moved.isEmpty()) {
                    return got;
                }
                discard.accept(got);
            } catch (Moved e) {
                moved = List.of(e.getMessage());
            } catch (RuntimeException e) {
                moved = changed(before, stamps.get());
                if (moved.isEmpty()) {
                    throw e;
                }
            }
            if (n == 2) {
                throw new DrishtiException(ErrorCode.ENGINE_PREPARING, what + ": its data (" + String.join(", ", moved) + ") changed while it was read, twice: "
                        + "a load is running; ask again in a moment");
            }
        }
    }
}
