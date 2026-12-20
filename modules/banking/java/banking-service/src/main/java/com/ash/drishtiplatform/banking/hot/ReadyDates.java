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

import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * The dates a book can be built for ahead of any request: in the morning a date's tables land one after the other, and a book made of the first
 * would be refused, or built again for each of the others.
 */
public final class ReadyDates {

    private ReadyDates() {
    }

    /**
     * The dates of the tables of figures ({@code figures}), without those that still wait for a table: one of {@code daily} that was loaded for the date
     * before and is not loaded for this one. A table that was not loaded for the date before either is not waited for (this site does not load it, or not
     * every day). Empty when none of the tables of figures tells its dates.
     */
    public static Optional<Collection<LocalDate>> of(SourceRouter router, List<String> figures, List<String> daily) {
        Map<String, Set<LocalDate>> held = new LinkedHashMap<>();
        daily.forEach(k -> held.put(k, router.heldDates(k).map(d -> (Set<LocalDate>) d).orElse(Set.of())));
        if (figures.stream().allMatch(k -> router.heldDates(k).isEmpty())) {
            return Optional.empty();
        }
        TreeSet<LocalDate> dates = new TreeSet<>();
        figures.forEach(k -> dates.addAll(held.computeIfAbsent(k, x -> router.heldDates(x).map(d -> (Set<LocalDate>) d).orElse(Set.of()))));
        List<LocalDate> out = new ArrayList<>();
        for (LocalDate d : dates) {
            LocalDate before = dates.lower(d);
            if (before == null || held.values().stream().noneMatch(h -> h.contains(before) && !h.contains(d))) {
                out.add(d);
            }
        }
        return Optional.of(out);
    }
}
