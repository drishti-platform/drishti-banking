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

import com.ash.drishtiplatform.banking.compute.var.VarBook;
import com.ash.drishtiplatform.banking.hot.OpenBooks;
import com.ash.drishtiplatform.banking.hot.OpenBooksReaderTest;
import com.ash.drishtiplatform.framework.compute.vector.OrdinalSet;
import com.ash.drishtiplatform.framework.compute.vector.ParallelSums;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;

/** The VaR books' readers (i12 H8-4) over real {@code DRSHVAR1} files: 40 trades, 16 scenarios, whole-unit values (exact in float32). */
@Tag("module")
@Tag("module-banking")
class VarOpenBooksReaderTest extends OpenBooksReaderTest<VarBook> {

    static final ParallelSums SUMS = new ParallelSums(2, 4096);
    static final int TRADES = 40;
    static final List<LocalDate> DAYS = days();

    private VarTier tier;
    private static double[] heap;

    @AfterAll
    static void closeSums() {
        SUMS.close();
    }

    private static List<LocalDate> days() {
        List<LocalDate> out = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            out.add(LocalDate.of(2025, 1, 1).plusDays(i));
        }
        return out;
    }

    /** The same rows into any builder: whole numbers, so the float32 hot copy is exact. */
    static VarBook fill(VarBook.Builder b) {
        double[] v = new double[DAYS.size()];
        String[] texts = new String[VarBook.TRADE_TEXTS.size()];
        double[] nums = new double[VarBook.TRADE_NUMBERS.size()];
        for (int t = 0; t < TRADES; t++) {
            for (int j = 0; j < v.length; j++) {
                v[j] = ((t * 37 + j * 11) % 201) - 100;
            }
            java.util.Arrays.fill(texts, null);
            texts[0] = "POS-" + t;
            texts[1] = "LE-0";
            texts[3] = "DESK-0";
            texts[4] = "BOOK-" + (t % 2);
            texts[5] = texts[4];
            nums[0] = 1;
            nums[1] = Double.NaN;
            b.trade("T-" + t, v, v.length, texts, nums);
        }
        b.node("MGMT~BANK", "MGMT", "bank", "Bank", null, List.of("BOOK-0", "BOOK-1"), Double.NaN);
        return b.build(SUMS);
    }

    @BeforeEach
    void open() {
        tier = new VarTier(new VarProperties.Tier("mapped", dir.toString()), service(), dir.resolve("hot"), List.of("var-test")).start();
        if (heap == null) {
            heap = values(fill(new VarBook.Builder(D, "HS-16", DAYS, 65_536, Long.MAX_VALUE)));
        }
    }

    private static double[] values(VarBook b) {
        double[] out = new double[(TRADES + 1) * DAYS.size()];
        System.arraycopy(b.vector(b.all(), SUMS), 0, out, 0, DAYS.size());
        for (int o = 0; o < b.tradeCount(); o++) {
            System.arraycopy(b.vector(OrdinalSet.range(o, o + 1), SUMS), 0, out, (o + 1) * DAYS.size(), DAYS.size());
        }
        return out;
    }

    @Override
    protected VarBook acquire(String digest) {
        return tier.book(D, "", digest, () -> fill(new VarBook.Builder(D, "HS-16", DAYS, Long.MAX_VALUE, tier.target(D, digest)))).book();
    }

    @Override
    protected OpenBooks<VarBook> books() {
        return tier.openBooks();
    }

    @Override
    protected boolean enter(VarBook book) {
        return tier.enter(book, "VarService.date");
    }

    @Override
    protected void retire(VarBook book, boolean delete) {
        tier.retire(book, delete);
    }

    @Override
    protected double[] read(VarBook book) {
        return values(book);
    }

    @Override
    protected double[] expected() {
        return heap;
    }

    @Override
    protected String target() {
        return VarTier.TARGET;
    }

    @Override
    protected Path file(VarBook book) {
        return book.hot().file().toAbsolutePath().normalize();
    }

    @Override
    protected String tierSource() {
        return "var/VarTier.java";
    }

    @Override
    protected void closeTier() {
        tier.close();
    }
}
