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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The life of a date's mark: set on the versions refused or signalled, it stands while the tables do and is asked again once they move. */
class VarRouteDatesTest {

    private static final LocalDate DAY = LocalDate.of(2026, 9, 30);
    private static final Map<String, String> V1 = Map.of("pnl-vector", "v1");
    private static final Map<String, String> V2 = Map.of("pnl-vector", "v2");
    private final VarRouteDates dates = new VarRouteDates();

    private static Map<String, String> notAsked() {
        throw new AssertionError("the lake is not asked");
    }

    @Test
    void aMarkStandsWhileTheTablesDo() {
        dates.mark(DAY, "has intraday updates", V1);
        assertThat(dates.stands(DAY, () -> V1)).isTrue();
        assertThat(dates.mark(DAY).reason()).isEqualTo("has intraday updates");
        assertThat(dates.stands(DAY, () -> V2)).as("the tables have moved: the engine is asked").isFalse();
        assertThat(dates.mark(DAY)).as("and its answer of the load before is still not taken").isNotNull();
        dates.drop(DAY);
        assertThat(dates.mark(DAY)).isNull();
    }

    @Test
    void theLakeIsAskedOnlyOfAMarkWithVersions() {
        assertThat(dates.stands(DAY, VarRouteDatesTest::notAsked)).as("no mark").isFalse();
        assertThat(dates.stands(null, VarRouteDatesTest::notAsked)).as("no date").isFalse();
        dates.mark(DAY, "refused", Map.of());
        assertThat(dates.stands(DAY, VarRouteDatesTest::notAsked)).as("versions not known: the engine is asked").isFalse();
    }

    @Test
    void theOldestDatesAreForgottenFirst() {
        for (int i = 0; i < 300; i++) {
            dates.mark(DAY.minusDays(299 - i), "r", V1);
        }
        assertThat(dates.mark(DAY)).isNotNull();
        assertThat(dates.mark(DAY.minusDays(299))).isNull();
        assertThat(java.util.stream.IntStream.range(0, 300).filter(i -> dates.mark(DAY.minusDays(i)) != null).count()).isEqualTo(256);
    }

    @Test
    void aQuietDateIsQuietAtItsVersionsOnly() {
        dates.quiet(DAY, V1);
        assertThat(dates.isQuiet(DAY, V1)).isTrue();
        assertThat(dates.isQuiet(DAY, V2)).isFalse();
    }

    @Test
    void theVersionsAnAnswerReadAreThoseOfTheTradesTables() {
        EngineAnswer a = mock(EngineAnswer.class);
        when(a.inputStamps()).thenReturn(Map.of("pnl", "pnl-vector=v7;var-limit=v3", "pv", "scenario-pv=v9"));
        assertThat(VarRouteDates.versions(a, List.of("pnl-vector", "scenario-pv"))).isEqualTo(Map.of("pnl-vector", "v7", "scenario-pv", "v9"));
        assertThat(VarRouteDates.versions(null, List.of("pnl-vector"))).isEmpty();
    }
}
