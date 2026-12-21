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

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * What is to be said of the figures of one answer, heard while it was made: a newer load they are not of (an engine's note, {@link EngineNotes#before}, or
 * the server's own book, {@link EngineNotes#watched}) and the records left out of them. Every answer and file made from them says so. Heard per request, and per {@link #listening} piece of work outside one.
 */
public final class EngineNews {

    private static final ScopedValue<Set<EngineNotes.Before>> HEARD = ScopedValue.newInstance();
    private static final String ATTRIBUTE = EngineNews.class.getName();

    private EngineNews() {}

    /** An engine answered: its note, if any, is kept for the answer being made. */
    public static EngineAnswer heard(EngineAnswer a) {
        heard(EngineNotes.before(a));
        return a;
    }

    /** The server's own figures are of a load before, or leave records out: kept for the answer being made, as an engine's note is. Null: nothing to say. */
    public static void heard(EngineNotes.Before b) {
        if (b == null) {
            return;
        }
        if (HEARD.isBound()) {
            HEARD.get().add(b);
        }
        RequestAttributes r = RequestContextHolder.getRequestAttributes();
        if (r != null) {
            ofRequest(r, true).add(b);
        }
    }

    @SuppressWarnings("unchecked")
    private static Set<EngineNotes.Before> ofRequest(RequestAttributes r, boolean make) {
        Object o = r.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        if (o == null && make) {
            o = Collections.synchronizedSet(new LinkedHashSet<>());
            r.setAttribute(ATTRIBUTE, o, RequestAttributes.SCOPE_REQUEST);
        }
        return o == null ? Set.of() : (Set<EngineNotes.Before>) o;
    }

    private static List<EngineNotes.Before> all() {
        RequestAttributes r = RequestContextHolder.getRequestAttributes();
        Set<EngineNotes.Before> s = HEARD.isBound() ? HEARD.get() : r == null ? Set.of() : ofRequest(r, false);
        synchronized (s) {
            return List.copyOf(s);
        }
    }

    /** What was heard so far, in words for the answer's warnings; empty when every figure is of the newest load. */
    public static List<String> now() {
        return all().stream().map(EngineNotes.Before::words).toList();
    }

    /** An answer with what was heard added to its {@code warnings}; as it is when nothing was, or when it is no map. */
    @SuppressWarnings("unchecked")
    public static <T> T added(T answer) {
        if (!(answer instanceof java.util.Map<?, ?> m) || now().isEmpty()) {
            return answer;
        }
        java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
        m.forEach((k, v) -> out.put(String.valueOf(k), v));
        LinkedHashSet<Object> warnings = new LinkedHashSet<>(out.get("warnings") instanceof java.util.Collection<?> c ? c : List.of());
        warnings.addAll(beside(warnings));
        out.put("warnings", List.copyOf(warnings));
        return (T) out;
    }

    /** {@link #now} without what {@code said} says already: the same words, or the same with a cause after them. */
    public static List<String> beside(java.util.Collection<?> said) {
        return now().stream().filter(n -> said.stream().noneMatch(s -> String.valueOf(s).startsWith(n))).toList();
    }

    /** What was heard of a load before the newest (not the records left out), in words; empty when every figure is of the newest load. */
    public static List<String> olderLoad() {
        return all().stream().filter(b -> !b.leftOut()).map(EngineNotes.Before::words).toList();
    }

    /** The records left out of the figures heard so far, in words, or null: none. */
    public static String leftOut() {
        return all().stream().filter(EngineNotes.Before::leftOut).map(EngineNotes.Before::words).findFirst().orElse(null);
    }

    /** The first newer load that could not be opened, in words, or null: no record, report, export or capture is made of the load before it. */
    public static String failed() {
        return all().stream().filter(EngineNotes.Before::failed).map(EngineNotes.Before::words).findFirst().orElse(null);
    }

    /**
     * Refuses when a newer load of the date could not be opened: for what is kept or shown without its warnings (a file, a stream of rows, a tile of a
     * Home), the figures of the load before are not given.
     */
    public static void nothingToKeep(ErrorCode code, Object date) {
        String failed = failed();
        if (failed != null) {
            throw new DrishtiException(code, "no figures%s: %s".formatted(date == null ? "" : " of " + date, failed));
        }
    }

    /** Runs {@code work} with its own ear: {@link #now} says what this work heard. The work around it hears it too. */
    public static <T> T listening(Supplier<T> work) {
        Set<EngineNotes.Before> mine = Collections.synchronizedSet(new LinkedHashSet<>());
        try {
            return ScopedValue.where(HEARD, mine).call(work::get);
        } finally {
            if (HEARD.isBound()) {
                HEARD.get().addAll(new ArrayList<>(mine));
            }
        }
    }
}
