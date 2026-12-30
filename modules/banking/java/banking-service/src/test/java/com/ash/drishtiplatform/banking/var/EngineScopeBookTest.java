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

import com.ash.drishtiplatform.framework.compute.vector.OrdinalSet;
import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import com.ash.drishtiplatform.api.kernel.services.EngineColumn;
import com.ash.drishtiplatform.api.kernel.services.EngineTable;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The engine scope book over a hand-built answer: every look-up answers what the values written here say (the same before and after the thin rewrite). */
@Tag("module")
@Tag("module-banking")
class EngineScopeBookTest {

    /** A table over column arrays. */
    private static final class Tab implements EngineTable {
        final String name;
        final Map<String, Object[]> cols = new LinkedHashMap<>();
        int rows;

        Tab(String name, int rows) {
            this.name = name;
            this.rows = rows;
        }

        Tab col(String c, Object... v) {
            cols.put(c, v);
            return this;
        }

        @Override public String name() { return name; }
        @Override public List<String> columns() { return new ArrayList<>(cols.keySet()); }
        @Override public int rows() { return rows; }
        @Override public String text(String c, int r) { return column(c).text(r); }
        @Override public double number(String c, int r) { return column(c).number(r); }
        @Override public long integer(String c, int r) { return column(c).integer(r); }
        @Override public boolean flag(String c, int r) { return column(c).flag(r); }
        @Override public double[] list(String c, int r) { return column(c).list(r); }
        @Override public boolean isNull(String c, int r) { return column(c).isNull(r); }
        @Override public Object value(String c, int r) { return column(c).value(r); }

        @Override
        public int find(String k, String key) {
            for (int r = 0; r < rows; r++) {
                if (key.equals(text(k, r))) {
                    return r;
                }
            }
            return -1;
        }

        @Override
        public EngineColumn column(String c) {
            Object[] v = cols.get(c);
            if (v == null) {
                throw new IllegalArgumentException(c);
            }
            return new EngineColumn() {
                @Override public String name() { return c; }
                @Override public String text(int r) { return v[r] == null ? null : v[r].toString(); }
                @Override public double number(int r) { return ((Number) v[r]).doubleValue(); }
                @Override public long integer(int r) { return ((Number) v[r]).longValue(); }
                @Override public boolean flag(int r) { return (Boolean) v[r]; }
                @Override public double[] list(int r) { return (double[]) v[r]; }
                @Override public boolean isNull(int r) { return v[r] == null; }
                @Override public Object value(int r) { return v[r]; }
            };
        }
    }

    private static final class Ans implements EngineAnswer {
        final Map<String, Tab> tabs = new LinkedHashMap<>();
        Map<String, String> stamps = Map.of();

        @Override public String status() { return "OK"; }
        @Override public List<String> missing() { return List.of(); }
        @Override public List<String> notes() { return List.of(); }
        @Override public Map<String, String> inputStamps() { return stamps; }
        @Override public String key() { return "k"; }
        @Override public EngineTable table(String o) { return tabs.get(o); }
        @Override public <T> T shaped(String n, Function<EngineAnswer, T> s) { return s.apply(this); }
    }

    private static final String[] IDS = {"T0", "T1", "T2", "T3", "T4", "Abc", "ABC", "T7", "T8", "T9", "T10", "T11"};
    private static final int[] POS = {0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 4, 4};
    private static final boolean[] SUP = {false, false, false, false, false, false, false, false, true, true, true, true};
    private static final double[][] RUNS = {{0, 2}, {2, 4}, {4, 6}, {6, 8}, {8, 12}};

    /** The answer, its index rows written in the order {@code order} (a permutation of the ordinals). */
    private static Ans answer(int[] order) {
        int n = IDS.length;
        Object[] ord = new Object[n];
        Object[] id = new Object[n];
        Object[] position = new Object[n];
        Object[] sup = new Object[n];
        Object[] can = new Object[n];
        Object[] cp = new Object[n];
        Object[] le = new Object[n];
        for (int r = 0; r < n; r++) {
            int o = order[r];
            ord[r] = (long) o;
            id[r] = IDS[o];
            position[r] = (long) POS[o];
            sup[r] = SUP[o];
            can[r] = o == 3;
            cp[r] = o == 2 ? null : (o % 2 == 0 ? "Acme" : "Beta");
            le[r] = o < 6 ? "LE1" : "LE2";
        }
        Ans a = new Ans();
        a.tabs.put("scope-index", new Tab("scope-index", n).col("ORDINAL", ord).col("TRADE_ID", id).col("POSITION", position)
                .col("SUPPLIED", sup).col("CANCELLED", can).col("COUNTERPARTY", cp).col("LEGAL_ENTITY", le));
        Object[] pp = new Object[5];
        Object[] pid = new Object[5];
        Object[] runs = new Object[5];
        for (int r = 0; r < 5; r++) {
            int p = order[0] == 0 ? r : 4 - r;
            pp[r] = (long) p;
            pid[r] = "pos" + p;
            runs[r] = RUNS[p];
        }
        a.tabs.put("scope-positions", new Tab("scope-positions", 5).col("POSITION", pp).col("POSITION_ID", pid).col("RUNS", runs));
        a.tabs.put("scope-position-values", new Tab("scope-position-values", 9)
                .col("POSITION", 0L, 0L, 1L, 2L, 2L, 3L, 4L, 4L, 4L)
                .col("COLUMN", "DESK", "NOTIONAL", "DESK", "DESK", "TAGS", "DESK", "DESK", "NOTIONAL", "TAGS")
                .col("TEXT", "FX", null, "FX", "RATES", "a|b", "FX", "RATES", null, "")
                .col("NUMBER", null, 5.0, null, null, null, null, null, 7.5, null));
        a.tabs.put("scope-nodes", new Tab("scope-nodes", 6)
                .col("NODE_ID", "h1:root", "h1:fx", "h1:rates", "h2:root", "h2:a", "h2:b")
                .col("HIERARCHY", "h1", "h1", "h1", "h2", "h2", "h2")
                .col("PARENT", null, "h1:root", "h1:root", null, "h2:root", "h2:root")
                .col("NAME", "Desks", "FX", null, "Books", "A", "B")
                .col("LEVEL", null, "desk", "desk", null, "book", "book")
                .col("LIMIT", null, 10.0, null, null, null, null)
                .col("RUNS", new double[] {0, 12}, new double[] {0, 4, 6, 8}, new double[] {4, 6, 8, 12},
                        new double[] {0, 12}, new double[] {0, 6}, new double[] {6, 12}));
        a.tabs.put("scope-words", new Tab("scope-words", 2).col("WORD", "fx", "books").col("HIERARCHY", "h1", "h2"));
        a.tabs.put("scope-limits", new Tab("scope-limits", 2).col("BASKET_ID", "b1", "b2").col("LIMIT", 5.0, null));
        return a;
    }

    private static int[] identity() {
        int[] o = new int[IDS.length];
        for (int i = 0; i < o.length; i++) {
            o[i] = i;
        }
        return o;
    }

    private static int[] reversed() {
        int[] o = identity();
        for (int i = 0; i < o.length; i++) {
            o[i] = o.length - 1 - i;
        }
        return o;
    }

    private static List<int[]> runsOf(EngineScopeBook b, int p) {
        List<int[]> out = new ArrayList<>();
        b.forEachPositionRun(p, (f, t) -> out.add(new int[] {f, t}));
        return out;
    }

    private static void assertValues(EngineScopeBook b) {
        assertThat(b.rows()).isEqualTo(12);
        assertThat(b.positionCount()).isEqualTo(5);
        for (int o = 0; o < 12; o++) {
            assertThat(b.tradeId(o)).isEqualTo(IDS[o]);
            assertThat(b.positionOfTrade(o)).isEqualTo(POS[o]);
            assertThat(b.supplied(o)).isEqualTo(SUP[o]);
        }
        assertThat(b.supplied(-1)).isFalse();
        for (int p = 0; p < 5; p++) {
            assertThat(b.positionId(p)).isEqualTo("pos" + p);
            List<int[]> r = runsOf(b, p);
            assertThat(r).hasSize(1);
            assertThat(r.get(0)).containsExactly((int) RUNS[p][0], (int) RUNS[p][1]);
            assertThat(b.positionIndexAnyCase("pos" + p)).isEqualTo(p);
            assertThat(b.positionIndexAnyCase("POS" + p)).isEqualTo(p);
        }
        assertThat(b.positionIndexAnyCase("nope")).isEqualTo(-1);
        assertThat(b.tradeOrdinalAnyCase("T9")).isEqualTo(9);
        assertThat(b.tradeOrdinalAnyCase("t9")).isEqualTo(9);
        assertThat(b.tradeOrdinalAnyCase("Abc")).isEqualTo(5);
        assertThat(b.tradeOrdinalAnyCase("ABC")).isEqualTo(6);
        assertThat(b.tradeOrdinalAnyCase("abc")).isEqualTo(5);          // neither exact: the first of the upper-cased twins
        assertThat(b.tradeOrdinalAnyCase("zzz")).isEqualTo(-1);
        assertThat(b.grainWord()).isEqualTo("items");
        OrdinalSet acme = b.tradesWhere("COUNTERPARTY", List.of("acme"));
        assertThat(acme.size()).isEqualTo(5);                           // ordinals 0,4,6,8,10 (2 is null); 3 is odd
        assertThat(acme.contains(0) && acme.contains(4) && acme.contains(6) && acme.contains(8) && acme.contains(10)).isTrue();
        assertThat(b.tradesWhere("COUNTERPARTY", List.of("BETA", "acme")).size()).isEqualTo(10);   // 12 less the null (2) and the cancelled (3)
        assertThat(b.tradesWhere("LEGAL_ENTITY", List.of("le2")).size()).isEqualTo(6);
        assertThat(b.tradesWhere("DESK", List.of("FX")).isEmpty()).isTrue();
        assertThat(b.positionValue("DESK", 0)).isEqualTo("FX");
        assertThat(b.positionValue("NOTIONAL", 0)).isEqualTo(5.0);
        assertThat(b.positionValue("NOTIONAL", 4)).isEqualTo(7.5);
        assertThat(b.positionValue("TAGS", 2)).isEqualTo(List.of("a", "b"));
        assertThat(b.positionValue("TAGS", 4)).isEqualTo(List.of());
        assertThat(b.positionValue("DESK", 1)).isEqualTo("FX");
        assertThat(b.positionValue("NOTIONAL", 1)).isNull();
        assertThat(b.positionValue("DESK", 9)).isNull();
        assertThat(b.hierarchies()).containsExactly("h1", "h2");
        assertThat(b.rootId("h1")).isEqualTo("h1:root");
        assertThat(b.rootId("h2")).isEqualTo("h2:root");
        assertThat(b.members("h1:fx").size()).isEqualTo(6);
        assertThat(b.members("h2:b").contains(6)).isTrue();
        assertThat(b.members("nope")).isNull();
        assertThat(b.nodeLimit("h1:fx")).isEqualTo(10.0);
        assertThat(b.nodeLimit("h1:rates")).isNaN();
        assertThat(b.words).containsEntry("fx", "h1").containsEntry("books", "h2").hasSize(2);
        assertThat(b.basketLimits).containsEntry("b1", 5.0).hasSize(2);
        assertThat(b.basketLimits.get("b2")).isNaN();
        assertThat(b.names).containsEntry("h1:rates", "h1:rates").containsEntry("h1:fx", "FX").containsEntry("h2:a", "A");
        assertThat(b.levels).containsEntry("h1:fx", "desk").doesNotContainKey("h1:root");
        assertThat(b.children.get("h1:root")).containsExactly("h1:fx", "h1:rates");
        assertThat(b.children.get("h2:root")).containsExactly("h2:a", "h2:b");
        assertThat(b.bytes()).isPositive();
    }

    @Test
    void everyMethodAnswersTheValuesWrittenByHand() {
        assertValues(new EngineScopeBook(answer(identity())));
    }

    @Test
    void theRowsSeenOneByOneAreTheMembersOfTheNodesAtPositionsLevel() {
        EngineScopeBook b = new EngineScopeBook(answer(identity()));
        assertThat(b.positionsLevel(Map.of()).isEmpty()).as("no entry: nothing seen one by one").isTrue();
        assertThat(b.positionsLevel(Map.of("h1:fx", "aggregate")).isEmpty()).as("an aggregate entry adds nothing").isTrue();
        assertThat(b.positionsLevel(Map.of("h1:fx", "positions")).equals(b.members("h1:fx"))).isTrue();
        assertThat(b.positionsLevel(Map.of("h1:fx", "positions", "h2:b", "positions")).equals(b.members("h1:fx").or(b.members("h2:b")))).isTrue();
        assertThat(b.positionsLevel(Map.of("h1:fx", "positions", "h1:rates", "aggregate")).equals(b.members("h1:fx"))).isTrue();
        assertThat(b.positionsLevel(Map.of("nope", "positions")).isEmpty()).as("a node the book lacks adds nothing (never more)").isTrue();
        assertThat(b.nodeIds()).containsExactly("h1:root", "h1:fx", "h1:rates", "h2:root", "h2:a", "h2:b");
    }

    @Test
    void ordinalsNotInRowOrder() {
        assertValues(new EngineScopeBook(answer(reversed())));
    }

    @Test
    void anotherLoadIsToldByTheVersions() {
        List<String> kinds = List.of("pnl-vector", "scenario-pv");
        Ans a = answer(identity());
        a.stamps = Map.of("vectors", "pnl-vector=v2;scenario-pv=v7");
        EngineScopeBook b = new EngineScopeBook(a);
        assertThat(b.ofAnotherLoad(held(Map.of("pnl-vector", "v2", "scenario-pv", "v7", "var-limits", "v1")), kinds)).isFalse();
        assertThat(b.ofAnotherLoad(held(Map.of("pnl-vector", "v3", "scenario-pv", "v7")), kinds)).isTrue();
        assertThat(b.ofAnotherLoad(held(Map.of()), kinds)).as("the server's book names none").isFalse();
        a.stamps = Map.of();
        assertThat(new EngineScopeBook(a).ofAnotherLoad(held(Map.of("pnl-vector", "v3")), kinds)).as("the engine names none").isFalse();
    }

    private static VarDate held(Map<String, String> versions) {
        return new VarDate(java.time.LocalDate.of(2026, 9, 30), null, null, "v", null, 0, 0, null, versions, null, null, null);
    }

    @Test
    void theBookIsThin() throws Exception {
        int n = 100_000;
        int np = 40_000;
        Object[] ord = new Object[n];
        Object[] id = new Object[n];
        Object[] pos = new Object[n];
        Object[] flag = new Object[n];
        Object[] txt = new Object[n];
        for (int r = 0; r < n; r++) {
            ord[r] = (long) r;
            id[r] = "TRADE-" + r;
            pos[r] = (long) (r % np);
            flag[r] = false;
            txt[r] = "C" + (r % 50);
        }
        Object[] pp = new Object[np];
        Object[] pid = new Object[np];
        Object[] runs = new Object[np];
        for (int p = 0; p < np; p++) {
            pp[p] = (long) p;
            pid[p] = "POS-" + p;
            runs[p] = new double[] {p, p + 1};
        }
        Ans a = new Ans();
        a.tabs.put("scope-index", new Tab("scope-index", n).col("ORDINAL", ord).col("TRADE_ID", id).col("POSITION", pos)
                .col("SUPPLIED", flag).col("CANCELLED", flag).col("COUNTERPARTY", txt).col("LEGAL_ENTITY", txt));
        a.tabs.put("scope-positions", new Tab("scope-positions", np).col("POSITION", pp).col("POSITION_ID", pid).col("RUNS", runs));
        EngineScopeBook b = new EngineScopeBook(a);
        assertThat(b.bytes()).isLessThanOrEqualTo(40L * n + 1024);
        assertThat(b.tradeOrdinalAnyCase("TRADE-77777")).isEqualTo(77_777);
        assertThat(b.tradeOrdinalAnyCase("trade-77777")).isEqualTo(77_777);
        assertThat(b.positionIndexAnyCase("pos-39999")).isEqualTo(39_999);
        for (Field f : EngineScopeBook.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) {
                continue;
            }
            f.setAccessible(true);
            assertThat(f.getType()).as(f.getName()).isNotEqualTo(String[].class);
            Object v = f.get(b);
            if (v instanceof Map<?, ?> m) {
                assertThat(m.size()).as(f.getName()).isLessThan(1000);
            }
        }
    }

    /** A book of {@code rows} rows whose nodes are the runs given, nothing else in it. */
    private static EngineScopeBook ofNodes(Map<String, double[]> runs) {
        int n = runs.size();
        Object[] id = runs.keySet().toArray();
        Object[] h = new Object[n];
        Object[] none = new Object[n];
        java.util.Arrays.fill(h, "h");
        Ans a = new Ans();
        a.tabs.put("scope-nodes", new Tab("scope-nodes", n).col("NODE_ID", id).col("HIERARCHY", h).col("PARENT", none).col("NAME", none)
                .col("LEVEL", none).col("LIMIT", none).col("RUNS", runs.values().toArray()));
        return new EngineScopeBook(a);
    }

    /** Every {@code step}-th stretch of {@code len} rows of a date, as the engine sends a scattered node. */
    private static double[] scattered(int from, int rows, int step, int len) {
        return java.util.stream.IntStream.iterate(from, f -> f + len <= rows, f -> f + step).mapToObj(f -> new double[] {f, f + len})
                .flatMapToDouble(java.util.Arrays::stream).toArray();
    }

    @Test
    void aNodeIsKeptAsItsRunsWithTheMembersOfItsBitmap() {
        int date = 1_000_000;
        Map<String, double[]> runs = new LinkedHashMap<>();
        runs.put("whole", new double[] {0, date});
        runs.put("contiguous", new double[] {400_000, 400_500});
        runs.put("last", new double[] {date - 1, date});
        runs.put("scattered", scattered(3, date, 1_000, 7));
        runs.put("touching", new double[] {10, 20, 20, 30, 40, 41});
        runs.put("unordered", new double[] {70, 90, 5, 9, 80, 100});
        runs.put("empty", new double[0]);
        EngineScopeBook b = ofNodes(runs);
        runs.forEach((id, r) -> {
            OrdinalSet.Builder bits = new OrdinalSet.Builder();
            for (int i = 0; i < r.length; i += 2) {
                bits.addRange((int) r[i], (int) r[i + 1]);
            }
            OrdinalSet expected = bits.build();
            OrdinalSet node = b.members(id);
            assertThat(expected.isRuns()).as("the comparison's own form").isFalse();
            assertThat(node.isRuns()).as(id + " is held as runs").isTrue();
            assertThat(node.size()).as(id).isEqualTo(expected.size());
            assertThat(node.digest()).as(id).isEqualTo(expected.digest());
            assertThat(node.words()).as(id).isEqualTo(expected.words());
            assertThat(node).as(id).isEqualTo(expected);
        });
        assertThat(b.members("whole").size()).isEqualTo(date);
        assertThat(b.members("empty").isEmpty()).isTrue();
    }

    @Test
    void theBookWeighsWhatItsNodesHold() {
        int date = 1_000_000;
        Map<String, double[]> runs = new LinkedHashMap<>();
        for (int i = 0; i < 3_000; i++) {
            runs.put("n" + i, scattered(i, date, 5_000, 1 + i % 3));      // 200 runs a node, over the whole date
        }
        EngineScopeBook b = ofNodes(runs);
        long held = runs.keySet().stream().mapToLong(id -> b.members(id).heapBytes()).sum();
        assertThat(held).as("runs, not 3,000 bitmaps of 125 KB").isLessThan(3_000L * 2_000);
        assertThat(b.bytes()).as("the stated weight covers the node sets").isGreaterThanOrEqualTo(held).isLessThan(2 * held);
    }

    /**
     * A caller limited by node grants gets an index of their rows only, at the whole book's ordinals, and the positions they see at the whole
     * book's position indices: ordinals and positions of rows they do not see are holes, never read, never found.
     */
    @Test
    void anIndexOfTheCallersRowsOnlyKeepsTheWholeBooksOrdinals() {
        Ans a = new Ans();
        a.tabs.put("scope-index", new Tab("scope-index", 3).col("ORDINAL", 2L, 5L, 9L).col("TRADE_ID", "T2", "Abc", "T9")
                .col("POSITION", 1L, 2L, 4L).col("SUPPLIED", false, false, true).col("CANCELLED", false, false, false)
                .col("COUNTERPARTY", "C1", "C1", "C2").col("LEGAL_ENTITY", "LE", "LE", "LE"));
        a.tabs.put("scope-positions", new Tab("scope-positions", 2).col("POSITION", 1L, 4L).col("POSITION_ID", "pos1", "pos4")
                .col("RUNS", new double[] {2, 3}, new double[] {9, 10}));
        a.tabs.put("scope-position-values", new Tab("scope-position-values", 1).col("POSITION", 4L).col("COLUMN", "DESK").col("TEXT", "FX")
                .col("NUMBER", (Object) null));
        EngineScopeBook b = new EngineScopeBook(a);
        assertThat(b.rows()).as("the rows they see").isEqualTo(3);
        assertThat(b.tradeOrdinalAnyCase("T9")).isEqualTo(9);
        assertThat(b.tradeOrdinalAnyCase("abc")).isEqualTo(5);
        assertThat(b.tradeOrdinalAnyCase("T3")).as("a row they do not see").isEqualTo(-1);
        assertThat(b.tradeId(2)).isEqualTo("T2");
        assertThat(b.supplied(9)).isTrue();
        assertThat(b.supplied(3)).as("a hole").isFalse();
        assertThat(b.supplied(40)).as("past the last ordinal").isFalse();
        OrdinalSet c1 = b.tradesWhere("COUNTERPARTY", List.of("c1"));
        assertThat(c1.contains(2) && c1.contains(5) && !c1.contains(9)).isTrue();
        assertThat(b.positionIndexAnyCase("POS4")).isEqualTo(4);
        assertThat(b.positionIndexAnyCase("pos0")).isEqualTo(-1);
        assertThat(b.positionId(4)).isEqualTo("pos4");
        assertThat(b.positionId(0)).as("a position they do not see").isEmpty();
        assertThat(runsOf(b, 0)).isEmpty();
        assertThat(runsOf(b, 4)).hasSize(1);
        assertThat(b.positionValue("DESK", 4)).isEqualTo("FX");
        assertThat(b.positionValue("DESK", 3)).isNull();
        Ans none = new Ans();                                           // a node seen at aggregate level only: no single position is listed
        none.tabs.put("scope-index", a.tabs.get("scope-index"));
        EngineScopeBook agg = new EngineScopeBook(none);
        assertThat(agg.positionId(agg.positionOfTrade(9))).isEmpty();
    }
}
