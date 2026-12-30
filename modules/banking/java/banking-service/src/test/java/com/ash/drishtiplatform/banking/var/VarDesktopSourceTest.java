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
import com.ash.drishtiplatform.framework.server.data.DataViewService;
import com.ash.drishtiplatform.framework.server.desktop.DesktopPolicy;
import com.ash.drishtiplatform.framework.server.desktop.DesktopRefusal;
import com.ash.drishtiplatform.framework.server.desktop.DesktopSettings;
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
 * {@code var.scenario-pnl} (VAR_GUIDE.md section 9, "Desktop analysis") over the committed demo date, with fake viewers: VaR's own
 * access rules decide the rows (two people, two answers); a position with a trade the viewer does not see is left out whole; a position
 * the scope cuts is a part without the whole position's market value; a masked column is refused by name, by the screen's attribute key
 * too, and text columns under mask-copies; an aggregate-only viewer gets no position; a short vector refuses the grant; {@code desktop:
 * never} on an attribute kind reaches the source through the kernel's policy; the vectors add up to the book's own.
 */
@Tag("module")
@Tag("module-banking")
class VarDesktopSourceTest {

    static ParallelSums sums;
    static VarBook book;
    static String desk;
    static VarDesktopSource source;
    static VarAccess access;
    static VarDesktopSource.Reader reader;

    static final Principal ALICE = new Principal("alice", List.of("risk-officer"));       // every node at positions level
    static final Principal BOB = new Principal("bob", List.of("risk-manager"));           // one desk at positions level; MARKET_VALUE masked
    static final Principal CAROL = new Principal("carol", List.of("risk-viewer"));        // the bank in aggregate only
    static final Principal ERIN = new Principal("erin", List.of("risk-manager"));         // every trade but one at positions level
    static final Principal FRANK = new Principal("frank", List.of("risk-officer"));       // the screen's key "book" masked
    static final Principal GINA = new Principal("gina", List.of("risk-officer"));         // masks follow copies (mask-copies)

    /** A position of two trades or more, and one of its trades: the one ERIN does not see, and the one the scope CUT leaves out. */
    static int cutPosition;
    static int cutTrade;

    @BeforeAll
    static void load() throws IOException {
        sums = new ParallelSums(4, 4096);
        book = TestDataBook.build(TestDataBook.root(), sums);
        desk = book.node("MGMT~BANK").children().stream().map(book::node)
                .filter(n -> !n.members().isEmpty() && n.members().size() < book.all().size()).findFirst().orElseThrow().id();
        for (int pi = 0; pi < book.positionCount(); pi++) {
            if (book.positionMemberCount(pi) >= 2) {
                cutPosition = pi;
                int[] first = {-1};
                book.forEachPositionMemberIn(pi, book.all(), o -> first[0] = first[0] < 0 ? o : first[0]);
                cutTrade = first[0];
                break;
            }
        }
        assertThat(cutTrade).as("the demo date holds a position of two trades").isNotNegative();

        Entitlements ent = mock(Entitlements.class);
        when(ent.mayOpenKind(any(), anyString())).thenReturn(true);
        when(ent.masked(any(), anyString())).thenAnswer(i -> {
            String user = ((Principal) i.getArgument(0)).user();
            String field = i.getArgument(1);
            return user.equals("bob") && field.equals("MARKET_VALUE") || user.equals("frank") && field.equals("book");
        });
        when(ent.masksValues(any())).thenAnswer(i -> ((Principal) i.getArgument(0)).user().equals("gina"));
        access = new VarAccess(VarAccessViewsTest.props(null), ent, () -> true);
        access.grantsFrom(p -> switch (p.user()) {
            case "alice", "erin", "frank", "gina" -> new Engines.Grants(true, null);
            case "bob" -> new Engines.Grants(false, new TreeMap<>(Map.of(desk, "positions")));
            default -> new Engines.Grants(false, new TreeMap<>(Map.of("MGMT~BANK", "aggregate")));
        });
        VarDate date = new VarDate(LocalDate.parse(TestDataBook.DATE), book, Map.of(), "v1", Instant.now(), 0, 0, null, null, null, null, null);
        reader = new VarDesktopSource.Reader() {
            @Override
            public VarService.Scoped scoped(Principal p, String scope, LocalDate d) {    // VarService.scoped's view, over the whole bank
                VarAccess.View v = access.view(p, date);
                if (p.user().equals("erin")) {
                    v = new VarAccess.View(book.all(), book.all().andNot(OrdinalSet.of(cutTrade)), false, "erin");
                }
                OrdinalSet scoped = scope.equals("CUT") ? book.all().andNot(OrdinalSet.of(cutTrade)) : book.all();
                OrdinalSet set = v.full() ? scoped : scoped.and(v.visible());
                ScopeResolver.Resolution res = new ScopeResolver.Resolution(scoped, scope, scope.equals("CUT") ? null : "MGMT~BANK", -1, -1,
                        List.of(), List.of(), List.of());
                return new VarService.Scoped(date, v, res, set, 0, null, null, "node", "BANK", 0, false, null);
            }

            @Override
            public int width() {
                return book.width();
            }
        };
        source = new VarDesktopSource(() -> VarAccessViewsTest.props(null), () -> access, reader);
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
        return write(p, "BANK", columns);
    }

    static Got write(Principal p, String scope, String... columns) throws IOException {
        List<DesktopSource.Batch> got = new ArrayList<>();
        DesktopSource.Written w = source.write(p, new DesktopSource.Ask(VarDesktopSource.ID, Map.of("scope", scope), List.of(columns), null), b -> {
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

    @Test
    void aPositionWithATradeTheViewerDoesNotSeeIsLeftOutWhole() throws IOException {
        Got alice = write(ALICE, "POSITION_ID");
        Got erin = write(ERIN, "POSITION_ID", "PARTIAL");
        String cut = book.positionId(cutPosition);
        assertThat(alice.ids()).contains(cut);
        assertThat(erin.ids()).doesNotContain(cut).hasSize(alice.ids().size() - 1);
        for (DesktopSource.Batch b : erin.batches()) {
            for (boolean partial : ((DesktopSource.Values.Bool) b.columns().get(1)).values()) {
                assertThat(partial).as("PARTIAL means only: the scope cut it").isFalse();
            }
        }
        assertThat(source.estimate(ERIN, new DesktopSource.Ask(VarDesktopSource.ID, Map.of(), List.of("POSITION_ID"), null), 1_000_000).rows())
                .isEqualTo(erin.rows());
    }

    @Test
    void aPositionTheScopeCutsIsAPartWithoutTheWholePositionsValue() throws IOException {
        Got cut = write(ALICE, "CUT", "POSITION_ID", "PARTIAL", "MARKET_VALUE");
        String id = book.positionId(cutPosition);
        int seen = 0;
        for (DesktopSource.Batch b : cut.batches()) {
            String[] ids = ((DesktopSource.Values.Text) b.columns().get(0)).values();
            boolean[] partial = ((DesktopSource.Values.Bool) b.columns().get(1)).values();
            DesktopSource.Values.Float64 mv = (DesktopSource.Values.Float64) b.columns().get(2);
            for (int i = 0; i < b.rows(); i++) {
                if (ids[i].equals(id)) {
                    seen++;
                    assertThat(partial[i]).isTrue();
                    assertThat(mv.nulls() != null && mv.nulls().get(i)).as("no market value for a part").isTrue();
                } else {
                    assertThat(partial[i]).isFalse();
                }
            }
        }
        assertThat(seen).isEqualTo(1);
    }

    @Test
    void aMaskByTheScreensKeyMasksTheColumn() {
        DesktopSource.Column book = source.columns(FRANK).stream().filter(c -> c.name().equals("TT_BOOK")).findFirst().orElseThrow();
        assertThat(book.masked()).isTrue();
        assertThatThrownBy(() -> write(FRANK, "POSITION_ID", "TT_BOOK")).isInstanceOf(DrishtiException.class)
                .hasMessageContaining("TT_BOOK is masked for you");
    }

    @Test
    void underMaskCopiesTextColumnsButTheKeyAreRefused() throws IOException {
        assertThatThrownBy(() -> write(GINA, "POSITION_ID", "INSTRUMENT")).isInstanceOf(DrishtiException.class)
                .hasMessageContaining("INSTRUMENT is masked for you").hasMessageContaining("mask-copies");
        assertThat(source.columns(GINA).stream().filter(c -> c.name().equals("INSTRUMENT")).findFirst().orElseThrow().masked()).isTrue();
        assertThat(write(GINA, "POSITION_ID", "QUANTITY", "PNL").rows()).isPositive();
    }

    @Test
    void aShortVectorRefusesTheGrant() {
        VarViews.Part shortOne = new VarViews.Part("P1", "POS:P1", "P1", "position", new double[] {1.0, 2.0}, Double.NaN, Map.of());
        assertThatThrownBy(() -> VarDesktopSource.vectors(List.of(shortOne), 3)).isInstanceOf(DrishtiException.class)
                .hasMessageContaining("holds 2 values and the date 3 scenarios");
        assertThat(VarDesktopSource.vectors(List.of(shortOne), 2).values()).containsExactly(1.0, 2.0);
    }

    /** The kernel's policy over this source, with {@code desktop: never} given per kind. */
    static DesktopPolicy policy(Map<String, DataViewService.DesktopRule> rules) {
        DataViewService data = mock(DataViewService.class);
        when(data.datasets()).thenReturn(List.of());
        when(data.desktopRule(anyString())).thenAnswer(i -> rules.getOrDefault((String) i.getArgument(0), DataViewService.DesktopRule.NONE));
        Entitlements ent = mock(Entitlements.class);
        return new DesktopPolicy(DesktopSettings.defaults().with(true, source.kinds()), ent, null, data);
    }

    @Test
    void desktopNeverOnAnAttributeKindReachesTheSource() {
        assertThat(source.attributeKinds()).containsExactly(VarAccessViewsTest.props(null).kinds().position(), VarDesktopSource.TRADE_KIND);
        assertThat(source.kinds()).doesNotContain(VarDesktopSource.TRADE_KIND);
        assertThat(policy(Map.of()).kindRefusal(ALICE, source)).isEmpty();

        java.util.Optional<DesktopRefusal> whole = policy(Map.of(VarAccessViewsTest.props(null).kinds().position(),
                new DataViewService.DesktopRule(true, Set.of()))).kindRefusal(ALICE, source);
        assertThat(whole).isPresent();
        assertThat(whole.get().getMessage()).contains(VarAccessViewsTest.props(null).kinds().position() + " may not be analysed on the desktop");

        List<DesktopRefusal> cols = policy(Map.of(VarDesktopSource.TRADE_KIND, new DataViewService.DesktopRule(false, Set.of("DESK"))))
                .columnRefusals(ALICE, source, List.of("POSITION_ID", "DESK", "PNL"), source.columns(ALICE));
        assertThat(cols).hasSize(1);
        assertThat(cols.get(0).getMessage()).contains("DESK may not leave the server");
    }

    /** The source and the kernel's policy reading the same {@code desktop: never} rules, per kind. */
    static VarDesktopSource withNever(Map<String, DataViewService.DesktopRule> rules) {
        return new VarDesktopSource(() -> VarAccessViewsTest.props(null), () -> access, reader,
                (kind, column) -> rules.getOrDefault(kind, DataViewService.DesktopRule.NONE).never(column));
    }

    static void derivedColumnStaysOnTheServer(String kind, String stored, String derived) throws IOException {
        Map<String, DataViewService.DesktopRule> rules = Map.of(kind, new DataViewService.DesktopRule(false, Set.of(stored)));
        VarDesktopSource s = withNever(rules);
        for (String c : List.of(stored, derived)) {
            assertThat(s.columns(ALICE).stream().filter(x -> x.name().equals(c)).findFirst().orElseThrow().never()).as(c).isTrue();
        }
        List<DesktopRefusal> refused = policy(rules).columnRefusals(ALICE, s, List.of("POSITION_ID", derived, "PNL"), s.columns(ALICE));
        assertThat(refused).hasSize(1);
        assertThat(refused.get(0).getMessage()).contains(derived + " may not leave the server");
        assertThatThrownBy(() -> s.write(ALICE, new DesktopSource.Ask(VarDesktopSource.ID, Map.of(), List.of("POSITION_ID", derived), null), b -> true))
                .isInstanceOf(DrishtiException.class).hasMessageContaining(derived + " may not leave the server");
        List<DesktopSource.Batch> got = new ArrayList<>();
        s.write(ALICE, new DesktopSource.Ask(VarDesktopSource.ID, Map.of(), List.of("POSITION_ID", "PNL"), null), b -> got.add(b));
        assertThat(got).isNotEmpty();                                     // the other columns still go
    }

    @Test
    void desktopNeverOnPositionQuantityKeepsDirection() throws IOException {
        derivedColumnStaysOnTheServer(VarAccessViewsTest.props(null).kinds().position(), "QUANTITY", "DIRECTION");
    }

    @Test
    void desktopNeverOnTradeCurrencyKeepsTradeCurrency() throws IOException {
        derivedColumnStaysOnTheServer(VarDesktopSource.TRADE_KIND, "CURRENCY", "TRADE_CURRENCY");
    }

    @Test
    void aMaskOnTheStoredColumnMasksTheDerivedOne() {
        Entitlements ent = mock(Entitlements.class);
        when(ent.mayOpenKind(any(), anyString())).thenReturn(true);
        when(ent.masked(any(), anyString())).thenAnswer(i -> "QUANTITY".equals(i.getArgument(1)) || "CURRENCY".equals(i.getArgument(1)));
        VarAccess masking = new VarAccess(VarAccessViewsTest.props(null), ent, () -> true);
        masking.grantsFrom(p -> new Engines.Grants(true, null));
        VarDesktopSource s = new VarDesktopSource(() -> VarAccessViewsTest.props(null), () -> masking, reader);
        Map<String, Boolean> masked = new TreeMap<>();
        s.columns(ALICE).forEach(c -> masked.put(c.name(), c.masked()));
        assertThat(masked).containsEntry("DIRECTION", true).containsEntry("TRADE_CURRENCY", true).containsEntry("INSTRUMENT", false);
    }
}
