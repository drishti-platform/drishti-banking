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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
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

    /** The engine's rows left out: the count and the first named to a viewer who sees every trade, neither to any other; nothing when none. */
    @Test
    void theRowsLeftOutAreSaidAndNamedOnlyToWhoMaySeeThem() {
        EngineAnswer a = mock(EngineAnswer.class);
        when(a.notes()).thenReturn(List.of("FAILED_TRADES 0: none", "ROWS_LEFT_OUT 2: rows of the scenario set HS-4 that cannot be used; they are in no figure: "
                + "V3: the trade T3 is in EUR and the scenario set HS-4 has no rates for it (fx-scenario) | V4: the trade T4 has 3 scenario P&Ls"));
        EngineNotes.Before named = EngineNotes.leftOut(a, true);
        assertThat(named.leftOut()).isTrue();
        assertThat(named.failed()).isFalse();
        assertThat(named.words()).isEqualTo("2 records of the date are left out of the figures: they cannot be used, the first: V3: the trade T3 is in EUR and the "
                + "scenario set HS-4 has no rates for it (fx-scenario) | V4: the trade T4 has 3 scenario P&Ls");
        assertThat(EngineNotes.leftOut(a, false).words()).isEqualTo(EngineNotes.LEFT_OUT);
        when(a.notes()).thenReturn(List.of("ROWS_LEFT_OUT 0: rows of the scenario set HS-4 that cannot be used; they are in no figure"));
        assertThat(EngineNotes.leftOut(a, true)).isNull();
        assertThat(EngineNotes.leftOut(null, true)).isNull();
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

    /** The version watch of the server's own book: loading is not failed; the cause of a failed load, which can name a row, is not in the words for everybody. */
    @Test
    void theVersionWatchIsHeardAsANote() {
        assertThat(EngineNotes.watched(null)).isNull();
        EngineNotes.Before loading = EngineNotes.watched("the lake's data of 2026-10-02 changed at 2026-12-20T06:14:05Z; a new version is loading");
        assertThat(loading.failed()).isFalse();
        assertThat(loading.words()).endsWith("a new version is loading");
        String said = "the lake's data of 2026-10-02 changed, but the new version could not be loaded (BOOK-1 (a book) sits under both): these figures are from the version loaded before";
        EngineNotes.Before failed = EngineNotes.watched(said);
        assertThat(failed.failed()).isTrue();
        assertThat(failed.words()).contains("could not be loaded: these figures").doesNotContain("BOOK-1");
        assertThat(EngineNotes.causeLast(said)).startsWith(failed.words()).contains("BOOK-1 (a book) sits under both");
    }

    private static Object sent(String note, String type, String disposition, org.springframework.http.HttpHeaders headers) {
        EngineAnswer a = mock(EngineAnswer.class);
        when(a.notes()).thenReturn(List.of(note));
        org.springframework.core.MethodParameter of = mock(org.springframework.core.MethodParameter.class);
        doReturn(com.ash.drishtiplatform.banking.exposure.ExposureController.class).when(of).getContainingClass();
        org.springframework.http.server.ServerHttpResponse out = mock(org.springframework.http.server.ServerHttpResponse.class);
        when(out.getHeaders()).thenReturn(headers);
        if (disposition != null) {
            headers.set("Content-Disposition", disposition);
        }
        return EngineNews.listening(() -> {
            EngineNews.heard(a);
            return new EngineNewsAdvice().beforeBodyWrite(java.util.Map.of("epe", 1), of, org.springframework.http.MediaType.parseMediaType(type), null, null, out);
        });
    }

    /** A file keeps no header once it is saved: it is refused when the newest load could not be opened. A page's answer and a load still being prepared are said. */
    @Test
    void aFileOfAReplacedLoadIsRefused() {
        for (String type : List.of("text/csv", "application/x-ndjson", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) {
            assertThatThrownBy(() -> sent(OlderLoadNote.FAILED, type, null, new org.springframework.http.HttpHeaders())).as(type).hasMessageContaining("ENG-9000")
                    .hasMessageContaining("no figures");
            org.springframework.http.HttpHeaders said = new org.springframework.http.HttpHeaders();
            sent(OlderLoadNote.PREPARING, type, null, said);
            assertThat(said.getFirst("X-Drishti-Warning")).as(type).contains("not of the newest load");
        }
        assertThatThrownBy(() -> sent(OlderLoadNote.FAILED, "application/json", "attachment; filename=a.json", new org.springframework.http.HttpHeaders()))
                .hasMessageContaining("ENG-9000");
        assertThat(String.valueOf(sent(OlderLoadNote.FAILED, "application/json", null, new org.springframework.http.HttpHeaders()))).contains("warnings").contains("ENG-9000");
    }
}
