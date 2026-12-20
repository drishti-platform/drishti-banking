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

import com.ash.drishtiplatform.api.kernel.hot.HotFilter;
import com.ash.drishtiplatform.banking.compute.var.VarBook;
import com.ash.drishtiplatform.framework.server.hot.HotMemoryService;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A currency's book that nobody opens: only the request that asks for it knows its inputs, so the hot memory's checks leave it alone and its
 * health has nothing to say about it, however long it is idle.
 */
@Tag("module")
@Tag("module-banking")
class VarIdleCurrencyTest {

    private static final LocalDate D = LocalDate.of(2026, 12, 16);

    @TempDir
    Path dir;

    private VarBook book(VarTier tier, String variant, String digest) {
        return tier.book(D, variant, digest, () -> VarOpenBooksReaderTest.fill(new VarBook.Builder(D, "HS-16", VarOpenBooksReaderTest.DAYS, Long.MAX_VALUE, tier.target(D, digest))))
                .book();
    }

    @Test
    void anIdleCurrencyBookIsNoProblem() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-17T10:00:00Z"));
        HotMemoryService hot = VarHotNode.service(dir.resolve("hot"), new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        });
        VarTier tier = new VarTier(new VarProperties.Tier("mapped", dir.toString()), hot, dir.resolve("hot"), List.of("var-test")).start();
        tier.defaults(d -> tier.plan("usd-book-of-unchanged-inputs", () -> {
            throw new IllegalStateException("the base book is hot and its inputs are the same");
        }));
        assertThat(book(tier, "", "usd-book-of-unchanged-inputs")).isNotNull();
        assertThat(book(tier, "eur", "eur-book-of-unchanged-inputs")).isNotNull();
        assertThat(hot.status(HotFilter.ALL).entries()).extracting(e -> e.variant()).containsExactlyInAnyOrder("", "eur");
        for (int interval = 0; interval < 4; interval++) {
            hot.checkAll();
            assertThat(hot.problems()).as("after " + interval + " intervals").noneMatch(p -> p.contains(VarTier.TARGET));
            now.updateAndGet(t -> t.plus(Duration.ofMinutes(15)));
        }
        tier.close();
    }
}
