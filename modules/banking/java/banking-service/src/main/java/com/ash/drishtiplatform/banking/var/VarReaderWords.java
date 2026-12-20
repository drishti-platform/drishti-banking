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

import com.ash.drishtiplatform.api.compute.Viewer;
import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.framework.server.net.NetCaller;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Texts about a date for a reader who does not see every trade of it (VAR_GUIDE.md section 9): the rows left out, the date's notes and the refusals are
 * written once for the whole date and may name any trade, position or node. Such a reader gets the code and the count.
 */
final class VarReaderWords {

    private static final Pattern CODE = Pattern.compile("^([A-Z]+-\\d+) ");
    private static final Pattern NOT_LOADED = Pattern.compile("^(DRS-\\d+ the .* of \\S+ are not loaded): .*?(; answered from \\S+ instead)?$", Pattern.DOTALL);
    private static final String LEFT_OUT = " of the date left out";
    private static final String NOT_SHOWN = " of the date not shown: they may name what is outside your view";

    /** Why a date is refused, for a reader who may not be told which row. */
    static final String REFUSED = "rows of its load cannot be used. A person who sees every trade is told which";

    private VarReaderWords() {}

    private static final ScopedValue<Principal> READER = ScopedValue.newInstance();

    /**
     * Runs {@code work} for {@code p}: what a person set up and the server runs later (an alert, a scheduled run, a standing query, a subscription)
     * has no request to name them, and its texts are written for them all the same.
     */
    static <T, X extends Throwable> T as(Principal p, ScopedValue.CallableOp<T, X> work) throws X {
        return p == null ? work.call() : ScopedValue.where(READER, p).call(work);
    }

    /** The person the current work is for: the one it names, the request's, or the one a live view acts for; null for the server's own work. */
    static Principal reader() {
        if (READER.isBound()) {
            return READER.get();
        }
        Principal p = NetCaller.current().map(NetCaller.Caller::principal).orElse(null);
        return p != null ? p : Viewer.current().map(v -> new Principal(v.user(), v.roles())).orElse(null);
    }

    /** Rejected rows ({@code <code> <id>: <reason>}) as their count per code. */
    static List<String> rows(List<?> rejections) {
        if (rejections == null || rejections.isEmpty() || String.valueOf(rejections.get(0)).endsWith(LEFT_OUT)) {
            return rejections == null ? List.of() : rejections.stream().map(String::valueOf).toList();
        }
        Map<String, Integer> byCode = new TreeMap<>();
        for (Object r : rejections) {
            Matcher m = CODE.matcher(String.valueOf(r));
            byCode.merge(m.find() ? m.group(1) + " " : "", 1, Integer::sum);
        }
        List<String> out = new ArrayList<>();
        byCode.forEach((code, n) -> out.add(code + n + (n == 1 ? " row" : " rows") + LEFT_OUT));
        return out;
    }

    private static final Pattern FIELDS = Pattern.compile(": no ([A-Z_]+(?:, [A-Z_]+)*):");

    /** A rejected row without its id: which fields it lacks, when that is why; they say nothing of the row. */
    static String row(String rejection) {
        Matcher m = FIELDS.matcher(rejection);
        return m.find() ? "a row of it without " + m.group(1) : "a row of it";
    }

    /** Notes and warnings: the ones that name nothing (a date carried, a date not loaded, an engine's newer load) kept, the others counted. */
    static List<String> notes(List<?> notes) {
        List<String> out = new ArrayList<>();
        int hidden = 0;
        for (Object o : notes == null ? List.of() : notes) {
            String n = String.valueOf(o);
            Matcher m = NOT_LOADED.matcher(n);
            if (n.startsWith(VarService.CARRIED) || n.startsWith("not of the newest load") || n.endsWith("; a new version is loading") || n.equals(VarEngineAsk.LEFT_OUT) || n.endsWith(NOT_SHOWN)) {
                out.add(n);
            } else if (m.matches()) {
                out.add(m.group(1) + (m.group(2) == null ? "" : m.group(2)));
            } else {
                hidden++;
            }
        }
        if (hidden > 0) {
            out.add(hidden + (hidden == 1 ? " note" : " notes") + NOT_SHOWN);
        }
        return out;
    }

    /** A kept provenance (a capture's) as such a reader gets it. */
    static Object provenance(Object provenance) {
        if (!(provenance instanceof Map<?, ?> m)) {
            return provenance;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        m.forEach((k, v) -> out.put(String.valueOf(k), switch (String.valueOf(k)) {
            case "rejections", "intradayRejections" -> v instanceof List<?> l ? rows(l) : v;
            case "warnings", "resolved", "notices" -> v instanceof List<?> l ? notes(l) : v;
            case "unknown" -> List.of();
            case "intraday" -> provenance(v);
            default -> v;
        }));
        return out;
    }

    /** The refusals that name nothing of a date's rows: they answer what was asked, not what was loaded. */
    private static final java.util.Set<ErrorCode> NAME_NOTHING = java.util.Set.of(ErrorCode.ENTITY_NOT_FOUND, ErrorCode.FORBIDDEN, ErrorCode.BAD_REQUEST);
    /** Refused for a row of the load, as {@link #REFUSED} says. */
    private static final java.util.Set<ErrorCode> OF_A_ROW = java.util.Set.of(ErrorCode.VAR_INCONSISTENT_DATE, ErrorCode.VAR_DUPLICATE_TRADE,
            ErrorCode.VAR_HIERARCHY_INVALID);
    private static final String WHY = "a person who sees every trade is told why";

    /** A refusal of a date, which may name the row that caused it: its code and date. One of {@link #NAME_NOTHING} as it is. */
    static DrishtiException refusal(DrishtiException e, Object date) {
        if (NAME_NOTHING.contains(e.errorCode())) {
            return e;
        }
        return new DrishtiException(e.errorCode(), "no VaR%s: %s".formatted(date == null ? "" : " of " + date, OF_A_ROW.contains(e.errorCode()) ? REFUSED : WHY));
    }
}
