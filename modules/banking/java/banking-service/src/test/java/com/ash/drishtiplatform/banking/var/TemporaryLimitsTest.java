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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import com.ash.drishtiplatform.api.AsOf;
import com.ash.drishtiplatform.api.DataNode;
import com.ash.drishtiplatform.api.EntityDocument;
import com.ash.drishtiplatform.api.EntityRef;
import org.junit.jupiter.api.Test;

/** An approved temporary limit binds only inside its window; every other case leaves the standing limit (VAR_GUIDE.md section 15.15). */
class TemporaryLimitsTest {

    private static Map<String, Object> row(String status) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("LIMIT_VAR", 8_000_000);
        m.put("TEMP_LIMIT_AMOUNT", 10_000_000);
        m.put("TEMP_LIMIT_FROM", "2026-10-01");
        m.put("TEMP_LIMIT_TO", "2026-10-09");
        m.put("TEMP_LIMIT_STATUS", status);
        return m;
    }

    private static TemporaryLimits.Applied read(Map<String, Object> row, String date) {
        return TemporaryLimits.read(DataNode.of(row), LocalDate.parse(date));
    }

    @Test
    void approvedBindsFromTheFirstToTheLastDateOnly() {
        assertNull(read(row("approved"), "2026-09-30"));
        assertNotNull(read(row("approved"), "2026-10-01"));
        assertNotNull(read(row("APPROVED"), "2026-10-09"));
        assertNull(read(row("approved"), "2026-10-10"));
    }

    @Test
    void anythingElseLeavesTheStandingLimit() {
        assertNull(read(row("pending"), "2026-10-05"));
        assertNull(read(row(null), "2026-10-05"));
        for (String field : new String[] {"TEMP_LIMIT_AMOUNT", "TEMP_LIMIT_FROM", "TEMP_LIMIT_TO", "LIMIT_VAR"}) {
            Map<String, Object> m = row("approved");
            m.remove(field);
            assertNull(read(m, "2026-10-05"), field);
        }
        Map<String, Object> bad = row("approved");
        bad.put("TEMP_LIMIT_TO", "next week");
        assertNull(read(bad, "2026-10-05"));
    }

    @Test
    void theTemporaryLimitHoldsInTheAnswersCurrencyAndTheAnswerSaysWhichApplied() {
        TemporaryLimits.Applied a = read(row("approved"), "2026-10-05");
        double inEur = 7_200_000;                                       // the standing limit converted
        assertEquals(9_000_000, TemporaryLimits.effective(inEur, a), 1e-6);
        assertEquals(inEur, TemporaryLimits.effective(inEur, null));
        Map<String, Object> out = new LinkedHashMap<>();
        TemporaryLimits.say(out, 9_000_000, a);
        assertEquals("temporary", out.get("limitApplied"));
        assertEquals(Map.of("from", "2026-10-01", "to", "2026-10-09"), withoutNulls(out.get("temporaryLimit")));
        out.clear();
        TemporaryLimits.say(out, inEur, null);
        assertEquals("standing", out.get("limitApplied"));
    }

    /** A stand-in for the router: counts the reads, answers one approved record a node, or fails. */
    private static final class Fake implements TemporaryLimits.Records {

        int reads;
        boolean fails;
        String revision = "1";

        @Override
        public Map<EntityRef, EntityDocument> fetch(List<EntityRef> refs, AsOf asOf, Set<EntityRef> missing) {
            reads++;
            if (fails) {
                throw new IllegalStateException("down");
            }
            Map<EntityRef, EntityDocument> out = new LinkedHashMap<>();
            refs.forEach(r -> out.put(r, new EntityDocument(r, DataNode.of(row("approved")), null)));
            return out;
        }

        @Override
        public String revision() {
            return revision;
        }
    }

    private static final LocalDate IN = LocalDate.parse("2026-10-05");

    @Test
    void oneReadServesEveryNodeAndTheRevisionIsTheRecords() {
        Fake records = new Fake();
        TemporaryLimits limits = new TemporaryLimits(records, "var-limit", (d, n) -> null);
        assertEquals(3, limits.on(IN, List.of("A", "B", "C")).size());
        assertEquals(1, records.reads);
        records.revision = "2";
        assertEquals("2.0", limits.revision());
    }

    @Test
    void theTemporaryLimitIsScaledOnTheStandingLimitThatWasLoaded() {
        TemporaryLimits limits = new TemporaryLimits(new Fake(), "var-limit", (d, n) -> 5_000_000.0);
        assertEquals(10_000_000, TemporaryLimits.effective(5_000_000, limits.on(IN, "A")), 1e-6);
    }

    @Test
    void aFailedReadShowsTheStandingLimitAndSaysSo() {
        Fake records = new Fake();
        records.fails = true;
        TemporaryLimits.Applied a = new TemporaryLimits(records, "var-limit", (d, n) -> null).on(IN, "A");
        assertEquals(8_000_000, TemporaryLimits.effective(8_000_000, a));
        Map<String, Object> out = new LinkedHashMap<>();
        TemporaryLimits.say(out, 8_000_000, a);
        assertEquals("standing", out.get("limitApplied"));
        assertNotNull(out.get("limitWarning"));
    }

    @Test
    void anAmountThatIsNotFinitePutsNoLimitInForce() {
        Map<String, Object> m = row("approved");
        m.put("TEMP_LIMIT_AMOUNT", "Infinity");
        assertNull(read(m, "2026-10-05"));
    }

    private static Map<Object, Object> withoutNulls(Object m) {
        Map<Object, Object> c = new LinkedHashMap<>((Map<?, ?>) m);
        c.values().removeIf(java.util.Objects::isNull);
        return c;
    }
}
