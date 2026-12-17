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

import com.ash.drishtiplatform.api.hot.HotBuilder;
import com.ash.drishtiplatform.api.hot.HotInputs;
import com.ash.drishtiplatform.api.hot.HotLease;
import com.ash.drishtiplatform.api.hot.HotMapper;
import com.ash.drishtiplatform.api.hot.HotSpec;
import com.ash.drishtiplatform.api.hot.HotStamping;
import com.ash.drishtiplatform.api.hot.HotView;
import com.ash.drishtiplatform.api.kernel.hot.HotFilter;
import com.ash.drishtiplatform.framework.server.hot.HotMemoryService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The retention of the currencies built ahead (VAR_GUIDE.md section 15.11, {@code drishti.var.currency-retention-dates}): the listed
 * currencies' variants of dates outside the newest N are deleted through the hot memory ({@code HotMemory.delete} with the variant); the USD
 * books, the kept dates and the currencies not listed (built on first ask) stay; a variant a request still leases goes when it is released;
 * the settings default to USD, EUR, CAD, JPY, GBP and 5 dates, USD always first.
 */
@Tag("module")
@Tag("module-banking")
class VarCurrencyRetentionTest {

    @TempDir
    Path dir;

    /** Writes a few bytes: the retention does not read what a book holds. */
    static final class TextBuilder implements HotBuilder, HotStamping {
        @Override
        public String formatId() {
            return VarTier.Hot.FORMAT;
        }

        @Override
        public String inputsDigest(HotInputs in) {
            return "d" + in.variant();
        }

        @Override
        public Map<String, String> dayStamps(LocalDate date) {
            return Map.of("t", "1");
        }

        @Override
        public void build(HotInputs in, Path out) throws IOException {
            Files.writeString(out, "x");
        }

        @Override
        public HotView open(Path file, HotMapper mapper) {
            return () -> { };
        }
    }

    private Path file(HotMemoryService hot, String date, String variant) throws Exception {
        hot.warm(VarTier.TARGET, LocalDate.parse(date), variant).join();
        return hot.status(HotFilter.ALL).entries().stream().filter(e -> e.date().toString().equals(date) && e.variant().equals(variant))
                .map(e -> dir.resolve("hot").resolve(e.file())).findFirst().orElseThrow();
    }

    @Test
    void theListedCurrenciesOfOlderDatesAreDeleted() throws Exception {
        HotMemoryService hot = VarHotNode.service(dir.resolve("hot"));
        hot.register(new HotSpec(VarTier.TARGET, VarTier.MODULE, List.of("t"), new TextBuilder(), OptionalInt.empty(), OptionalInt.empty(), false));
        VarTier tier = new VarTier(new VarProperties.Tier("mapped", dir.toString(), 60, true, 0, null),
                new com.ash.drishtiplatform.framework.server.modules.host.ModuleExecutorsImpl("banking"), hot, dir.resolve("hot"), List.of("t"));
        Path oldEur = file(hot, "2026-09-28", "eur");
        Path oldCad = file(hot, "2026-09-28", "cad");
        Path oldUsd = file(hot, "2026-09-28", "");
        Path oldChf = file(hot, "2026-09-28", "chf");
        Path keepEur = file(hot, "2026-09-30", "eur");
        Path keep29 = file(hot, "2026-09-29", "cad");
        int gone = tier.pruneCurrencies(Set.of(LocalDate.of(2026, 9, 30), LocalDate.of(2026, 9, 29)), List.of("USD", "EUR", "CAD"));
        assertThat(gone).isEqualTo(2);
        assertThat(oldEur).doesNotExist();
        assertThat(oldCad).doesNotExist();
        assertThat(oldEur.getParent()).as("the empty variant folder goes too").doesNotExist();
        assertThat(oldUsd).exists();                                       // the USD book follows the hot memory's window, not this
        assertThat(oldChf).exists();                                       // not listed: built on first ask, kept by the hot memory
        assertThat(keepEur).exists();
        assertThat(keep29).exists();
        assertThat(tier.currencyFiles().get("files")).isEqualTo(3);
    }

    @Test
    void aLeasedVariantGoesWhenItIsReleased() throws Exception {
        HotMemoryService hot = VarHotNode.service(dir.resolve("hot"));
        hot.register(new HotSpec(VarTier.TARGET, VarTier.MODULE, List.of("t"), new TextBuilder(), OptionalInt.empty(), OptionalInt.empty(), false));
        VarTier tier = new VarTier(new VarProperties.Tier("mapped", dir.toString(), 60, true, 0, null),
                new com.ash.drishtiplatform.framework.server.modules.host.ModuleExecutorsImpl("banking"), hot, dir.resolve("hot"), List.of("t"));
        Path eur = file(hot, "2026-09-28", "eur");
        HotLease lease = hot.lease(VarTier.TARGET, LocalDate.of(2026, 9, 28), "eur");
        assertThat(tier.pruneCurrencies(Set.of(LocalDate.of(2026, 9, 30)), List.of("USD", "EUR"))).isEqualTo(1);
        assertThat(eur).as("leased: it stays while a request reads it").exists();
        lease.close();
        assertThat(eur).as("released: it goes").doesNotExist();
    }

    @Test
    void theSettingsDefaultToFiveCurrenciesAndFiveDates() {
        assertThat(VarProperties.currencyList(List.of("eur", "USD", " gbp", "EUR", "", "EURO"))).containsExactly("USD", "EUR", "GBP");
        VarProperties p = new VarProperties(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        assertThat(p.currencies()).containsExactly("USD", "EUR", "CAD", "JPY", "GBP");
        assertThat(p.currencyRetentionDates()).isEqualTo(5);
    }
}
