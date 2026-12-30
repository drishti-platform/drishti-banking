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

import java.time.Duration;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;

import com.ash.drishtiplatform.api.AsOf;
import com.ash.drishtiplatform.api.DataNode;
import com.ash.drishtiplatform.api.EntityDocument;
import com.ash.drishtiplatform.api.EntityRef;
import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import com.ash.drishtiplatform.rachana.bind.SourceFailures;

/**
 * The approved temporary VaR limits (var-limit's {@code TEMP_LIMIT_*}, VAR_GUIDE.md section 15.15), the one place that decides which
 * limit binds a node on a date: the temporary one only when its status is {@code approved} and {@code TEMP_LIMIT_FROM} to
 * {@code TEMP_LIMIT_TO} holds the business date, else the standing {@code LIMIT_VAR}. Applied where a limit is answered, never kept in a
 * loaded date: the record is read through the router each time, with write-back's overlays, so an approval shows at once and an expiry
 * needs no reload. A record that cannot be read (its source fails or times out) leaves the standing limit, the answer says so
 * ({@code limitWarning}), and the revision moves so no kept answer built on it is served again. One call of
 * {@link #on(LocalDate, Collection)} reads all the nodes an answer shows.
 */
final class TemporaryLimits {

    static final String TEMPORARY = "temporary";
    static final String STANDING = "standing";

    static final String UNREAD_WORDS = "the temporary limits could not be read: the standing limit is shown";

    private static final Duration BUDGET = Duration.ofSeconds(30);

    /** An approved temporary limit in force: its amount and the standing limit it stands in for (both USD), its window, who approved. */
    record Applied(double amount, double standing, LocalDate from, LocalDate to, String approvedBy) {

        /** The read failed: no temporary limit is known, so the standing one is applied and the answer says why. */
        static final Applied UNREAD = new Applied(Double.NaN, Double.NaN, null, null, null);

        boolean temporary() {
            return !Double.isNaN(amount);
        }

        /** The temporary limit as a multiple of the standing one, so it holds in any reporting currency. */
        double factor() {
            return amount / standing;
        }
    }

    /** Where the var-limit records and their write-back revision are read ({@link SourceRouter}; a test gives its own). */
    interface Records {

        /** The records held; a ref no source holds is added to {@code missing}, and one that is in neither could not be read. */
        Map<EntityRef, EntityDocument> fetch(List<EntityRef> refs, AsOf asOf, Set<EntityRef> missing);

        String revision();
    }

    private final Records records;
    private final String kind;
    private final BiFunction<LocalDate, String, Double> loadedStanding;
    /** Reads that left a limit unknown: part of the revision, so an answer built on one is never served again. */
    private final AtomicLong unread = new AtomicLong();

    TemporaryLimits(SourceRouter router, String kind, BiFunction<LocalDate, String, Double> loadedStanding) {
        this(new Records() {
            @Override
            public Map<EntityRef, EntityDocument> fetch(List<EntityRef> refs, AsOf asOf, Set<EntityRef> missing) {
                if (unserved(router, refs.get(0), asOf)) {
                    missing.addAll(refs);                 // a site without var-limit: nothing to read, and nothing failed
                    return Map.of();
                }
                return router.fetchAll(refs, BUDGET, asOf, new SourceFailures(), missing);
            }

            @Override
            public String revision() {
                return router.editRevision(kind);
            }
        }, kind, loadedStanding);
    }

    /**
     * No source is set up for the kind at all. A connector that is off, failed or restarting is not that: its read is a failed one.
     */
    private static boolean unserved(SourceRouter router, EntityRef ref, AsOf asOf) {
        if (!router.readers(ref.kind()).isEmpty()) {
            return false;
        }
        try {
            router.fetch(ref, BUDGET, asOf).join();
            return false;
        } catch (CompletionException | DrishtiException e) {
            Throwable t = e instanceof CompletionException && e.getCause() != null ? e.getCause() : e;
            return t instanceof DrishtiException d && (d.errorCode() == ErrorCode.CONNECTOR_NOT_CONFIGURED
                    || d.errorCode() == ErrorCode.NO_SOURCE_FOR_KIND && String.valueOf(d.getMessage()).contains("no source serves kind"));
        }
    }

    TemporaryLimits(Records records, String kind, BiFunction<LocalDate, String, Double> loadedStanding) {
        this.records = records;
        this.kind = kind;
        this.loadedStanding = loadedStanding;
    }

    /** The write-back revision of the limits and the count of failed reads: part of the key of every kept answer that shows a limit. */
    String revision() {
        return records.revision() + "." + unread.get();
    }

    /** The temporary limit a var-limit record puts in force on a date; null when it puts none. */
    static Applied read(DataNode row, LocalDate date) {
        if (row == null || date == null || !"approved".equalsIgnoreCase(text(row, "TEMP_LIMIT_STATUS"))) {
            return null;
        }
        double amount = number(text(row, "TEMP_LIMIT_AMOUNT"));
        double standing = number(text(row, "LIMIT_VAR"));
        LocalDate from = date(text(row, "TEMP_LIMIT_FROM"));
        LocalDate to = date(text(row, "TEMP_LIMIT_TO"));
        if (!(amount > 0) || !Double.isFinite(amount) || !(standing > 0) || !Double.isFinite(standing) || from == null || to == null || date.isBefore(from) || date.isAfter(to)) {
            return null;
        }
        return new Applied(amount, standing, from, to, text(row, "TEMP_LIMIT_APPROVED_BY"));
    }

    /** The temporary limit in force for a node (or portfolio) on a date; null when the standing limit binds. */
    Applied on(LocalDate date, String node) {
        return node == null ? null : on(date, List.of(node)).get(node);
    }

    /** The temporary limits in force on a date, by node id; a node without one is not in the map. */
    Map<String, Applied> on(LocalDate date, Collection<String> nodes) {
        Map<String, Applied> out = new LinkedHashMap<>();
        if (date == null || nodes.isEmpty()) {
            return out;
        }
        List<EntityRef> refs = nodes.stream().filter(n -> n != null).map(n -> new EntityRef(kind, "VL-" + n)).toList();
        Set<EntityRef> missing = new java.util.HashSet<>();
        Map<EntityRef, EntityDocument> found = Map.of();
        String why = "a source failed or timed out";
        try {
            found = records.fetch(refs, AsOf.of(date), missing);
        } catch (RuntimeException e) {
            why = e.getMessage();
        }
        found.forEach((ref, doc) -> {
            Applied a = doc == null || doc.deleted() ? null : read(doc.data(), date);
            if (a != null) {
                String node = ref.id().substring("VL-".length());
                Double loaded = loadedStanding.apply(date, node);       // the standing limit the figures were loaded with
                out.put(node, loaded == null || !(loaded > 0) ? a : new Applied(a.amount(), loaded, a.from(), a.to(), a.approvedBy()));
            }
        });
        int failed = 0;
        for (EntityRef r : refs) {
            if (!found.containsKey(r) && !missing.contains(r)) {
                out.put(r.id().substring("VL-".length()), Applied.UNREAD);
                failed++;
            }
        }
        if (failed > 0) {
            unread.incrementAndGet();
            org.slf4j.LoggerFactory.getLogger(TemporaryLimits.class).warn("VaR: {} temporary limit(s) of {} could not be read; the standing limits apply: {}",
                    failed, date, why);
        }
        return out;
    }

    /** The limit that binds: {@code standing} (in any currency) scaled to the temporary one when it is in force. */
    static double effective(double standing, Applied a) {
        return a == null || !a.temporary() ? standing : standing * a.factor();
    }

    /** Says in an answer which limit applied: {@code limitApplied}, and the temporary limit's window when it is that one. */
    static void say(Map<String, Object> out, double limit, Applied a) {
        boolean temporary = a != null && a.temporary();
        out.put("limitApplied", Double.isNaN(limit) ? null : temporary ? TEMPORARY : STANDING);
        if (a != null && !temporary && !Double.isNaN(limit)) {
            out.put("limitWarning", UNREAD_WORDS);
        }
        if (temporary && !Double.isNaN(limit)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("from", a.from().toString());
            m.put("to", a.to().toString());
            m.put("approvedBy", a.approvedBy());
            out.put("temporaryLimit", m);
        }
    }

    private static String text(DataNode n, String field) {
        DataNode v = n.get(field);
        return v == null || v.isMissing() || v.isNull() ? null : v.asText();
    }

    private static double number(String s) {
        try {
            return s == null ? Double.NaN : Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private static LocalDate date(String s) {
        try {
            return s == null ? null : LocalDate.parse(s.trim());
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
    }
}
