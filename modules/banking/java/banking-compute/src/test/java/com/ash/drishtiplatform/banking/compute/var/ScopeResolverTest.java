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
package com.ash.drishtiplatform.banking.compute.var;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.framework.compute.vector.OrdinalSet;
import com.ash.drishtiplatform.framework.compute.vector.ParallelSums;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * A person's book ({@link ScopeResolver.Book#of(VarBook, java.util.function.Predicate, OrdinalSet)}): a counterparty and a rule resolve over
 * the person's rows only, so one with none of their rows reads exactly as one the date does not have (the same unknown and the same notes),
 * and a rule counts only the person's positions (VAR_GUIDE.md section 9).
 */
@Tag("module")
@Tag("module-banking")
class ScopeResolverTest {

    static ParallelSums sums;
    static VarBook book;
    /** The rows of DESK-Y: the person's. */
    static OrdinalSet mine;

    @BeforeAll
    static void build() {
        sums = new ParallelSums(2, 64);
        VarBook.Builder b = new VarBook.Builder(LocalDate.of(2026, 9, 30), "HS-509", SyntheticBank.dates(), 65_536, Long.MAX_VALUE);
        trade(b, "T1", "BOOK-1", "DESK-X", "CP-1", "POS-BOOK-1~SEC-A", 1);
        trade(b, "T2", "BOOK-1", "DESK-X", "CP-1", "POS-BOOK-1~SEC-A", -2);
        trade(b, "T5", "BOOK-3", "DESK-Y", "CP-2", "POS-BOOK-3~SEC-D", 3);
        b.node("MGMT~BANK", "MGMT", "bank", "Bank", null, List.of("BOOK-1", "BOOK-3"), Double.NaN);
        b.node("MGMT~DESK-X", "MGMT", "desk", "DESK-X", "MGMT~BANK", List.of("BOOK-1"), Double.NaN);
        b.node("MGMT~DESK-Y", "MGMT", "desk", "DESK-Y", "MGMT~BANK", List.of("BOOK-3"), Double.NaN);
        book = b.build(sums);
        mine = book.node("MGMT~DESK-Y").members();
    }

    @AfterAll
    static void close() {
        sums.close();
    }

    private static void trade(VarBook.Builder b, String id, String tbook, String desk, String cpty, String pos, double scale) {
        String[] x = new String[VarBook.TRADE_TEXTS.size()];
        x[VarBook.TRADE_TEXTS.indexOf("POSITION_ID")] = pos;
        x[VarBook.TRADE_TEXTS.indexOf("LEGAL_ENTITY")] = "LE-A";
        x[VarBook.TRADE_TEXTS.indexOf("DESK")] = desk;
        x[VarBook.TRADE_TEXTS.indexOf("TT_BOOK")] = tbook;
        x[VarBook.TRADE_TEXTS.indexOf("COUNTERPARTY")] = cpty;
        x[VarBook.TRADE_TEXTS.indexOf("CURRENCY")] = "USD";
        x[VarBook.TRADE_TEXTS.indexOf("PRODUCT_TYPE")] = "PT";
        double[] v = new double[SyntheticBank.WIDTH];
        for (int j = 0; j < v.length; j++) {
            v[j] = scale * ((j % 7) - 3);
        }
        b.trade(id, v, v.length, x, new double[] {1, scale});
    }

    private static ScopeResolver resolver(ScopeResolver.Book over) {
        return new ScopeResolver(over, new ScopeResolver.Definitions() {
            @Override
            public Optional<String> portfolio(String id) {
                return Optional.empty();
            }

            @Override
            public Optional<String> basket(String name) {
                return Optional.empty();
            }
        }, Map.of());
    }

    private static ScopeResolver limited() {
        return resolver(ScopeResolver.Book.of(book, rows -> rows.isEmpty() || mine.intersects(rows), mine));
    }

    @Test
    void aCounterpartyWithNoneOfThePersonsRowsReadsAsOneTheDateDoesNotHave() {
        ScopeResolver.Resolution other = limited().resolve("CPTY:CP-1");
        ScopeResolver.Resolution none = limited().resolve("CPTY:CP-NOPE");
        assertThat(other.set().isEmpty()).isTrue();
        assertThat(other.unknown()).containsExactly("CPTY:CP-1");
        assertThat(none.unknown()).containsExactly("CPTY:CP-NOPE");
        assertThat(other.notes()).isEqualTo(none.notes()).isEmpty();
        assertThat(other.warnings()).isEqualTo(none.warnings());
        // their own counterparty resolves over their rows; the whole book's resolver sees every row
        assertThat(limited().resolve("CPTY:CP-2").set()).isEqualTo(mine);
        assertThat(resolver(ScopeResolver.Book.of(book)).resolve("CPTY:CP-1").set().size()).isEqualTo(2);
    }

    @Test
    void aRuleCountsAndTakesInThePersonsPositionsOnly() {
        ScopeResolver.Resolution other = limited().resolve("WHERE:DESK == 'DESK-X'");
        ScopeResolver.Resolution none = limited().resolve("WHERE:DESK == 'NOPE'");
        assertThat(other.set().isEmpty()).isTrue();
        assertThat(other.notes()).isEqualTo(none.notes()).containsExactly("rule matched 0 positions");
        assertThat(other.unknown()).isEqualTo(none.unknown());
        assertThat(limited().resolve("WHERE:DESK == 'DESK-Y'").set()).isEqualTo(mine);
        assertThat(resolver(ScopeResolver.Book.of(book)).resolve("WHERE:DESK == 'DESK-X'").notes()).containsExactly("rule matched 1 positions");
    }

    @Test
    void aTradeOrPositionOutsideThePersonsRowsIsAnIdTheDateLacks() {
        assertThat(limited().resolve("TRD:T1").unknown()).containsExactly("T1");
        assertThat(limited().resolve("TRD:T1").notes()).isEqualTo(limited().resolve("TRD:T-NONE").notes());
        assertThat(limited().resolve("POS:POS-BOOK-1~SEC-A").unknown()).containsExactly("POS-BOOK-1~SEC-A");
        assertThat(limited().resolve("TRD:T5").set()).isEqualTo(mine);
        assertThat(limited().resolve("DESK:DESK-X").unknown()).containsExactly("DESK:DESK-X");
    }
}
