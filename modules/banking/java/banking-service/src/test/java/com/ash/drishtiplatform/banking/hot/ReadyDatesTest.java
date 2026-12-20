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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** A book is built ahead for a date once every table this site loads each day is loaded for it, whichever lands first. */
@Tag("module")
@Tag("module-banking")
class ReadyDatesTest {

    private static final LocalDate D1 = LocalDate.of(2026, 12, 15);
    private static final LocalDate D2 = LocalDate.of(2026, 12, 16);
    private static final LocalDate D3 = LocalDate.of(2026, 12, 17);

    private final Map<String, TreeSet<LocalDate>> held = new HashMap<>();
    private final SourceRouter router = mock(SourceRouter.class);

    private List<LocalDate> ready() {
        when(router.heldDates(any())).thenAnswer(i -> Optional.ofNullable(held.get(i.<String>getArgument(0))));
        return ReadyDates.of(router, List.of("pnl", "pv"), List.of("pnl", "pv", "set")).map(List::copyOf).orElse(null);
    }

    private void load(String kind, LocalDate... dates) {
        held.computeIfAbsent(kind, k -> new TreeSet<>()).addAll(List.of(dates));
    }

    @Test
    void aDateWaitsForTheLastOfItsTables() {
        for (String k : List.of("pnl", "pv", "set")) {
            load(k, D1, D2);
        }
        assertThat(ready()).containsExactly(D1, D2);
        load("pv", D3);
        assertThat(ready()).as("the first table of the morning").containsExactly(D1, D2);
        load("set", D3);
        assertThat(ready()).containsExactly(D1, D2);
        load("pnl", D3);
        assertThat(ready()).as("the last").containsExactly(D1, D2, D3);
    }

    @Test
    void aTableThisSiteDoesNotLoadIsNotWaitedFor() {
        load("pnl", D1, D2, D3);
        load("set", D1);                                               // written once, not every day
        assertThat(ready()).as("D2 waits for a set that was there the day before; from then on it is not expected").containsExactly(D1, D3);
        held.remove("set");
        assertThat(ready()).containsExactly(D1, D2, D3);
        held.clear();
        assertThat(ready()).as("nobody tells: the window stays as it is").isNull();
    }
}
