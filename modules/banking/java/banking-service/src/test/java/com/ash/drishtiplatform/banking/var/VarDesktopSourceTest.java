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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.kernel.preview.DesktopSource;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.api.kernel.services.Engines;
import com.ash.drishtiplatform.banking.compute.var.ScopeResolver;
import com.ash.drishtiplatform.banking.compute.var.VarBook;
import com.ash.drishtiplatform.framework.compute.vector.OrdinalSet;
import com.ash.drishtiplatform.framework.compute.vector.ParallelSums;
import com.ash.drishtiplatform.framework.server.security.Entitlements;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * {@code var.scenario-pnl} (VAR_GUIDE.md section 9, "Desktop analysis") over the committed demo date, with fake viewers: VaR's own access rules decide the
 * rows (two people, two answers), a masked column is refused by name, an aggregate-only viewer gets no position, and the vectors the
 * source sends add up to the book's own.
 */
@Tag("module")
@Tag("module-banking")
class VarDesktopSourceTest {

    static ParallelSums sums;
    static VarBook book;
    static String desk;
    static VarDesktopSource source;

    static final Principal ALICE = new Principal("alice", List.of("risk-officer"));       // every node at positions level
    static final Principal BOB = new Principal("bob", List.of("risk-manager"));           // one desk at positions level; MARKET_VALUE masked
    static final Principal CAROL = new Principal("carol", List.of("risk-viewer"));        // the bank in aggregate only

    @BeforeAll
    static void load() throws IOException {
        sums = new ParallelSums(4, 4096);
        book = TestDataBook.build(TestDataBook.root(), sums);
        desk = book.node("MGMT~BANK").children().stream().map(book::node)
                .filter(n -> !n.members().isEmpty() && n.members().size() < book.all().size()).findFirst().orElseThrow().id();

        Entitlements ent = mock(Entitlements.class);
        when(ent.mayOpenKind(any(), anyString())).thenReturn(true);
        when(ent.masked(any(), anyString())).thenAnswer(i -> ((Principal) i.getArgument(0)).user().equals("bob")
                && "MARKET_VALUE".equals(i.getArgument(1)));
        VarAccess access = new VarAccess(VarAccessViewsTest.props(null), ent, () -> true);
        access.grantsFrom(p -> switch (p.user()) {
            case "alice" -> new Engines.Grants(true, null);
            case "bob" -> new Engines.Grants(false, new TreeMap<>(Map.of(desk, "positions")));
            default -> new Engines.Grants(false, new TreeMap<>(Map.of("MGMT~BANK", "aggregate")));
        });
        VarDate date = new VarDate(LocalDate.parse(TestDataBook.DATE), book, Map.of(), "v1", Instant.now(), 0, 0, null, null, null, null, null);
        source = new VarDesktopSource(() -> VarAccessViewsTest.props(null), () -> access, new VarDesktopSource.Reader() {
            @Override
            public VarService.Scoped scoped(Principal p, String scope, LocalDate d) {    // VarService.scoped's view, over the whole bank
                VarAccess.View v = access.view(p, date);
                OrdinalSet set = v.full() ? book.all() : book.all().and(v.visible());
                ScopeResolver.Resolution res = new ScopeResolver.Resolution(book.all(), "BANK", "MGMT~BANK", -1, -1, List.of(), List.of(), List.of());
                return new VarService.Scoped(date, v, res, set, 0, null, null, "node", "BANK", 0, false, null);
            }

            @Override
            public int width() {
                return book.width();
            }
        });
    }

    @AfterAll
    static void close() {
        sums.close();
    }

    /** What a sink was handed. */
    record Got(List<DesktopSource.Batch> batches, DesktopSource.Written written) {
        int rows() {
            return batches.stream().mapToInt(DesktopSource.Batch::rows).sum();
        }

        Set<String> ids() {
            Set<String> out = new HashSet<>();
            for (DesktopSource.Batch b : batches) {
                for (String s : ((DesktopSource.Values.Text) b.columns().get(0)).values()) {
                    out.add(s);
                }
            }
            return out;
        }
    }

    static Got write(Principal p, String... columns) throws IOException {
        List<DesktopSource.Batch> got = new ArrayList<>();
        DesktopSource.Written w = source.write(p, new DesktopSource.Ask(VarDesktopSource.ID, Map.of("scope", "BANK"), List.of(columns), null), b -> {
            got.add(b);
            return true;
        });
        return new Got(got, w);
    }

    @Test
    void theColumnsSayWhatIsMaskedForWhom() {
        DesktopSource.Column mvAlice = source.columns(ALICE).stream().filter(c -> c.name().equals("MARKET_VALUE")).findFirst().orElseThrow();
        DesktopSource.Column mvBob = source.columns(BOB).stream().filter(c -> c.name().equals("MARKET_VALUE")).findFirst().orElseThrow();
        assertThat(mvAlice.masked()).isFalse();
        assertThat(mvBob.masked()).isTrue();
        DesktopSource.Column pnl = source.columns(ALICE).stream().filter(c -> c.name().equals("PNL")).findFirst().orElseThrow();
        assertThat(pnl.type()).isEqualTo(DesktopSource.Type.FLOAT64_VECTOR);
        assertThat(pnl.width()).isEqualTo(book.width());
        assertThat(source.columns(ALICE).get(0).rowKey()).isTrue();
        assertThat(source.columns(ALICE)).extracting(DesktopSource.Column::name).containsExactlyElementsOf(VarDesktopSource.columnNames());
    }

    @Test
    void aMaskedColumnIsRefusedByName() throws IOException {
        assertThatThrownBy(() -> write(BOB, "POSITION_ID", "MARKET_VALUE", "PNL")).isInstanceOf(DrishtiException.class)
                .hasMessageContaining("MARKET_VALUE is masked for you");
        assertThat(write(ALICE, "POSITION_ID", "MARKET_VALUE").rows()).isPositive();       // the same ask: open to a person it is not masked for
    }

    @Test
    void twoPeopleTwoAnswers() throws IOException {
        Got alice = write(ALICE, "POSITION_ID", "PNL");
        Got bob = write(BOB, "POSITION_ID", "PNL");
        assertThat(bob.rows()).isPositive().isLessThan(alice.rows());
        assertThat(alice.ids()).containsAll(bob.ids());
        Set<String> deskPositions = new HashSet<>();
        book.node(desk).members().forEach(o -> deskPositions.add(book.positionId(book.positionOf(o))));
        assertThat(deskPositions).containsAll(bob.ids());                                   // bob's rows are his desk's, and nothing else
        assertThat(alice.rows()).isEqualTo(VarPartTotals.positionRuns(book, book.all()).size());
        assertThat(source.estimate(BOB, new DesktopSource.Ask(VarDesktopSource.ID, Map.of(), List.of("POSITION_ID"), null), 1_000_000).rows())
                .isEqualTo(bob.rows());
        assertThat(bob.written().asOf()).isEqualTo(TestDataBook.DATE);
        assertThat(bob.written().dataVersion()).isEqualTo(alice.written().dataVersion());
    }

    @Test
    void anAggregateOnlyViewerGetsNoPosition() {
        assertThatThrownBy(() -> write(CAROL, "POSITION_ID", "PNL")).isInstanceOf(DrishtiException.class).hasMessageContaining("aggregate only");
    }

    @Test
    void theVectorsAddUpToTheBooks() throws IOException {
        Got alice = write(ALICE, "PNL");
        int w = book.width();
        double[] sum = new double[w];
        for (DesktopSource.Batch b : alice.batches()) {
            DesktopSource.Values.Float64Vector v = (DesktopSource.Values.Float64Vector) b.columns().get(0);
            assertThat(v.width()).isEqualTo(w);
            for (int i = 0; i < b.rows(); i++) {
                for (int j = 0; j < w; j++) {
                    sum[j] += v.values()[i * w + j];
                }
            }
        }
        double[] whole = book.vector(book.all(), sums);
        for (int j = 0; j < w; j++) {
            assertThat(sum[j]).as("scenario %d", j).isCloseTo(whole[j], org.assertj.core.data.Offset.offset(1e-6 * Math.max(1, Math.abs(whole[j]))));
        }
    }

    @Test
    void anUnknownScopeKeyOrColumnIsRefusedInWords() {
        assertThatThrownBy(() -> source.write(ALICE, new DesktopSource.Ask(VarDesktopSource.ID, Map.of("where", "x"), List.of("PNL"), null), b -> true))
                .isInstanceOf(DrishtiException.class).hasMessageContaining("one scope key, scope");
        assertThatThrownBy(() -> write(ALICE, "COUNTERPARTY")).isInstanceOf(DrishtiException.class).hasMessageContaining("no column COUNTERPARTY");
    }
}
