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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;

import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.quant.var.VarCalc;
import org.junit.jupiter.api.Test;

/** The two keys of kept answers that show a limit move with the limits' revision; loaded limits leave oldest first. */
class TemporaryLimitsKeysTest {

    private static TemporaryLimits limits(AtomicReference<String> revision) {
        TemporaryLimits.Records records = mock(TemporaryLimits.Records.class);
        when(records.revision()).thenAnswer(i -> revision.get());
        return new TemporaryLimits(records, "var-limit", (d, n) -> null);
    }

    @Test
    void theExplanationsKeyMovesWithTheLimits() {
        AtomicReference<String> revision = new AtomicReference<>("1");
        VarService svc = mock(VarService.class, RETURNS_DEEP_STUBS);
        TemporaryLimits limits = limits(revision);
        when(svc.loader().temporary()).thenReturn(limits);
        VarExplain explain = new VarExplain(svc, VarExplainProperties.defaults());
        VarService.Scoped from = mock(VarService.Scoped.class, RETURNS_DEEP_STUBS);
        VarService.Scoped to = mock(VarService.Scoped.class, RETURNS_DEEP_STUBS);
        VarCalc calc = mock(VarCalc.class);
        Principal p = mock(Principal.class);
        String before = explain.keyOf(p, from, to, calc, true);
        assertEquals(before, explain.keyOf(p, from, to, calc, true));
        revision.set("2");
        assertNotEquals(before, explain.keyOf(p, from, to, calc, true));
    }

    @Test
    void thePivotsVersionMovesWithTheLimits() {
        AtomicReference<String> revision = new AtomicReference<>("1");
        VarService svc = mock(VarService.class, RETURNS_DEEP_STUBS);
        TemporaryLimits limits = limits(revision);
        when(svc.loader().temporary()).thenReturn(limits);
        VarPivotProvider pivot = new VarPivotProvider(svc);
        var viewer = mock(com.ash.drishtiplatform.api.analytics.preview.Viewer.class, RETURNS_DEEP_STUBS);
        when(viewer.principal()).thenReturn(mock(Principal.class));
        String before = pivot.version(viewer, "var", "2026-10-05");
        revision.set("2");
        assertNotEquals(before, pivot.version(viewer, "var", "2026-10-05"));
    }

    @Test
    void anUnreadLimitIsNeverDescribedAsATemporaryOne() {
        String words = VarViews.whichLimit(TemporaryLimits.Applied.UNREAD, 8_000_000, 8_000_000);
        org.junit.jupiter.api.Assertions.assertTrue(words.startsWith("standing limit ") && words.contains(TemporaryLimits.UNREAD_WORDS), words);
    }

    @Test
    void onlyTheOldestDatesLeaveWhenTheLoadedLimitsAreFull() {
        TreeMap<LocalDate, Map<String, Double>> kept = new TreeMap<>();
        LocalDate first = LocalDate.parse("2026-10-01");
        for (int i = 0; i < 64; i++) {
            kept.put(first.plusDays(i), Map.of());
        }
        VarLoader.roomFor(kept, first.plusDays(5), 64);
        assertEquals(64, kept.size(), "a date already kept needs no room");
        VarLoader.roomFor(kept, first.plusDays(64), 64);
        assertEquals(List.of(first.plusDays(1), 63), List.of(kept.firstKey(), kept.size()));
    }
}
