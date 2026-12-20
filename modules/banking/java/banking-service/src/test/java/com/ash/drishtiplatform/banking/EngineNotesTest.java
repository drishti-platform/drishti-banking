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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The engines' count of the failed trades in an answer's notes: said (0 too) or not said, which is never 0. */
@Tag("module")
@Tag("module-banking")
class EngineNotesTest {

    private static Integer read(String... notes) {
        EngineAnswer a = mock(EngineAnswer.class);
        when(a.notes()).thenReturn(List.of(notes));
        return EngineNotes.failedTrades(a);
    }

    @Test
    void theCountIsReadAndAnAnswerThatDoesNotSayItIsNotZero() {
        assertThat(read("answered without credit-limit", "FAILED_TRADES 3: trades of the run XR-2")).isEqualTo(3);
        assertThat(read("FAILED_TRADES 0: trades of the scenario set HS-4")).isZero();
        assertThat(read("FAILED_TRADES 1: of the set A", "FAILED_TRADES 4: of the set B")).isEqualTo(4);
        assertThat(read("answered without credit-limit")).isNull();
        assertThat(read("FAILED_TRADES some: words")).isNull();
        assertThat(read()).isNull();
        assertThat(EngineNotes.failedTrades(null)).isNull();
    }

    private static EngineNotes.Before before(String... notes) {
        EngineAnswer a = mock(EngineAnswer.class);
        when(a.notes()).thenReturn(List.of(notes));
        return EngineNotes.before(a);
    }

    /** The host's two notes of a newer load, wherever they stand among the others; the failure is the one said when both are there. */
    @Test
    void aNoteOfANewerLoadIsReadWithItsTime() {
        assertThat(before("FAILED_TRADES 0: none")).isNull();
        assertThat(EngineNotes.before(null)).isNull();
        EngineNotes.Before preparing = before("FAILED_TRADES 0: none", OlderLoadNote.PREPARING);
        assertThat(preparing.failed()).isFalse();
        assertThat(preparing.words()).startsWith("not of the newest load, since 2026-12-20T06:14:05Z: ");
        EngineNotes.Before failed = before(OlderLoadNote.PREPARING, OlderLoadNote.FAILED);
        assertThat(failed.failed()).isTrue();
        assertThat(failed.words()).contains("could not open, since 2026-12-20T06:14:05Z: ENG-9000 ");
    }
}
