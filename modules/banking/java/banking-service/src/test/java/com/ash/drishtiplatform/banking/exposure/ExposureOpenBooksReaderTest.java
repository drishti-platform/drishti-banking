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
package com.ash.drishtiplatform.banking.exposure;

import com.ash.drishtiplatform.banking.compute.ccr.ExposureBook;
import com.ash.drishtiplatform.banking.hot.OpenBooks;
import com.ash.drishtiplatform.banking.hot.OpenBooksReaderTest;
import com.ash.drishtiplatform.quant.exposure.CsaTerms;
import com.ash.drishtiplatform.quant.exposure.ExposureGrid;
import com.ash.drishtiplatform.quant.exposure.ExposureMath;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;

/** The exposure books' readers (i12 H8-4) over real {@code DRSHXPO1} files: 12 trades in 3 netting sets, 4 grid dates, 32 paths. */
@Tag("module")
@Tag("module-banking")
class ExposureOpenBooksReaderTest extends OpenBooksReaderTest<ExposureBook> {

    static final int TRADES = 12;
    static final int PATHS = 32;
    static final ExposureGrid GRID = ExposureGrid.of(D, List.of(D.plusDays(7), D.plusDays(14), D.plusMonths(1), D.plusMonths(3)),
            List.of("PRIMARY", "PRIMARY", "PRIMARY", "PRIMARY"), List.of(-1, -1, -1, -1), java.util.Arrays.asList("1W", "2W", "1M", "3M"));

    private ExposureTier tier;
    private static double[] heap;

    static final ExposureBook.Reference REF = new ExposureBook.Reference() {
        @Override
        public CsaTerms terms(String set) {
            return CsaTerms.NONE;
        }

        @Override
        public double mtm0(String trade) {
            return 0;
        }
    };

    /** The same rows into a book (whole numbers: exact in the hot copy), written to {@code hot} or held on the heap. */
    static ExposureBook build(Path hot, String digest) {
        ExposureBook.Builder b = new ExposureBook.Builder(GRID, PATHS, "XR-1", "XB-1", Map.of(), ExposureMath.Model.LAGGED, 0);
        double[] v = new double[PATHS];
        for (int t = 0; t < TRADES; t++) {
            for (int k = 0; k < GRID.size(); k++) {
                for (int j = 0; j < PATHS; j++) {
                    v[j] = ((t * 31 + k * 7 + j * 3) % 401) - 200;
                }
                b.row("T-" + t, "NS-" + (t % 3), new String[] {"CP-" + (t % 3), "LE-0", "DESK-0", "BOOK-0", "IR", "SWAP", "SYS"}, "2030-01-01",
                        1_000_000, k, v, PATHS);
            }
        }
        try {
            return b.build(REF, hot, digest, Map.of());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @BeforeEach
    void open() {
        tier = new ExposureTier(ExposureTierHotTest.props(dir), service(), dir.resolve("hot"), List.of("exposure-paths")).start();
        if (heap == null) {
            heap = values(build(null, "heap"));
        }
    }

    private static double[] values(ExposureBook b) {
        int n = b.sets().size();
        int w = GRID.size() * PATHS;
        double[] out = new double[n * w];
        for (int s = 0; s < n; s++) {
            double[] v = b.value(s);
            System.arraycopy(v, 0, out, s * w, Math.min(w, v.length));
        }
        return out;
    }

    @Override
    protected ExposureBook acquire(String digest) {
        return tier.book(D, digest, () -> build(tier.target(D, digest), digest)).book();
    }

    @Override
    protected OpenBooks<ExposureBook> books() {
        return tier.openBooks();
    }

    @Override
    protected boolean enter(ExposureBook book) {
        return tier.enter(book, "ExposureService.date");
    }

    @Override
    protected void retire(ExposureBook book, boolean delete) {
        tier.retire(book, delete);
    }

    @Override
    protected double[] read(ExposureBook book) {
        return values(book);
    }

    @Override
    protected double[] expected() {
        return heap;
    }

    @Override
    protected String target() {
        return ExposureTier.TARGET;
    }

    @Override
    protected Path file(ExposureBook book) {
        return book.hot().file().toAbsolutePath().normalize();
    }

    @Override
    protected String tierSource() {
        return "exposure/ExposureTier.java";
    }

    @Override
    protected void closeTier() {
        tier.close();
    }
}
