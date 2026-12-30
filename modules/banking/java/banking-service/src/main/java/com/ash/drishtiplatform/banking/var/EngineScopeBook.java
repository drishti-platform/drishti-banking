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

import com.ash.drishtiplatform.banking.compute.var.ScopeResolver;
import com.ash.drishtiplatform.framework.compute.vector.OrdinalSet;
import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import com.ash.drishtiplatform.api.kernel.services.EngineColumn;
import com.ash.drishtiplatform.api.kernel.services.EngineTable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * R2 (ENGINE_INTEGRATION_DESIGN 18.1, EN-68): the market-risk engine's index of one date (its outputs {@code scope-index},
 * {@code scope-positions}, {@code scope-position-values}, {@code scope-nodes}, {@code scope-words}, {@code scope-limits}) as a book the
 * host's resolver reads. The scope grammar, the saved and system baskets and the resolution are Drishti's; the rows, their order and the
 * positions the rules derive are the engine's. The ordinals the resolver gives are the row set the engine path asks with.
 */
final class EngineScopeBook implements ScopeResolver.Book, EngineAnswer.Sized {

    /** The index's columns, read in place: the book keeps no copy of a cell, only integers that say where things are. */
    private final int rows;
    /**
     * One past the largest ordinal: {@code rows} for a caller who sees every row; for a caller limited by node grants the index holds their
     * rows only, at the whole book's ordinals, so ordinals of rows they do not see are holes ({@link #row} answers -1 for them).
     */
    private final int span;
    private final EngineColumn tradeColumn;
    private final EngineColumn positionColumn;
    private final EngineColumn suppliedColumn;
    private final EngineColumn cancelledColumn;
    private final Map<String, EngineColumn> tradeTexts = new HashMap<>();
    /** Ordinal to row of the index; null when every row is its own ordinal (the engine writes them so). */
    private final int[] rowOf;
    private final int suppliedCount;
    private final IdSlots tradeExact;
    private volatile IdSlots tradeUpper;
    private final int positions;
    private final EngineColumn positionIdColumn;
    private final int[] positionRowOf;
    private final IdSlots positionExact;
    private volatile IdSlots positionUpper;
    /** Each position's runs, flat: positions p's pairs are {@code runs[runStart[p] .. runStart[p+1])} (from, to, from, to...). */
    private final int[] runStart;
    private final int[] runs;
    /** The positions' values read in place from {@code scope-position-values} (one copy: the answer's): each position's rows. */
    private final EngineColumn valueColumn;
    private final EngineColumn valueText;
    private final EngineColumn valueNumber;
    private final int[] valueStart;
    private final int[] valueRows;
    private final Map<String, OrdinalSet> nodes = new LinkedHashMap<>();
    private final Map<String, Double> nodeLimits = new HashMap<>();
    private final Map<String, String> roots = new LinkedHashMap<>();
    final Map<String, String> words = new LinkedHashMap<>();
    final Map<String, Double> basketLimits = new LinkedHashMap<>();
    /** Each node's name and its child nodes, in the engine's node order (the P&amp;L path's parts). */
    final Map<String, String> names = new HashMap<>();
    final Map<String, String> levels = new HashMap<>();
    final Map<String, List<String>> children = new HashMap<>();

    /** About the bytes the book holds (the host's answer cache counts it with the index answer it is shaped from): its int arrays, the exact look-up tables. */
    private final long bytes;

    /** What the engine read the index from, per input: the versions of its load. */
    private final Map<String, String> stamps;

    /** True when the engine's index and the server's own book {@code d} name two versions of one of {@code kinds}: one of the two has the newer load already. */
    boolean ofAnotherLoad(VarDate d, List<String> kinds) {
        Map<String, String> mine = VarRouteDates.versionsOf(stamps, kinds);
        return mine.entrySet().stream().anyMatch(e -> d.versions().get(e.getKey()) != null && !e.getValue().equals(d.versions().get(e.getKey())));
    }

    /** The book of an index answer, its tables read in place (no row boxed, no column copied). */
    EngineScopeBook(EngineAnswer answer) {
        stamps = answer.inputStamps();
        EngineTable idx = answer.table("scope-index");
        int n = idx == null ? 0 : idx.rows();
        rows = n;
        long b = 256;
        int[] byOrdinal = null;
        int sup = 0;
        if (n > 0) {                                                    // each column resolved once, its cells read by row
            EngineColumn ord = idx.column("ORDINAL");
            tradeColumn = idx.column("TRADE_ID");
            positionColumn = idx.column("POSITION");
            suppliedColumn = idx.column("SUPPLIED");
            cancelledColumn = idx.column("CANCELLED");
            tradeTexts.put("COUNTERPARTY", idx.column("COUNTERPARTY"));
            tradeTexts.put("LEGAL_ENTITY", idx.column("LEGAL_ENTITY"));
            int top = n;
            for (int r = 0; r < n; r++) {
                top = Math.max(top, (int) ord.integer(r) + 1);
            }
            for (int r = 0; r < n; r++) {
                int o = (int) ord.integer(r);
                if (o != r && byOrdinal == null) {
                    byOrdinal = new int[top];
                    java.util.Arrays.fill(byOrdinal, -1);                // a hole: an ordinal of a row the caller does not see
                    for (int i = 0; i < r; i++) {
                        byOrdinal[i] = i;
                    }
                }
                if (byOrdinal != null) {
                    byOrdinal[o] = r;
                }
                if (!suppliedColumn.isNull(r) && suppliedColumn.flag(r)) {
                    sup++;
                }
            }
        } else {
            tradeColumn = null;
            positionColumn = null;
            suppliedColumn = null;
            cancelledColumn = null;
        }
        rowOf = byOrdinal;
        span = byOrdinal == null ? n : byOrdinal.length;
        suppliedCount = sup;
        tradeExact = new IdSlots(n);
        for (int o = 0; o < span; o++) {
            if (row(o) < 0) {
                continue;
            }
            int at = o;
            tradeExact.put(hash(tradeId(o)), o, j -> tradeId(j).equals(tradeId(at)));
        }
        b += tradeExact.bytes() + (rowOf == null ? 0 : 4L * span);
        EngineTable pos = answer.table("scope-positions");
        int rowsOfPositions = pos == null ? 0 : pos.rows();
        int np = rowsOfPositions;                                       // one past the largest position index (holes: positions the caller does not see)
        for (int r = 0; r < rowsOfPositions; r++) {
            np = Math.max(np, (int) pos.column("POSITION").integer(r) + 1);
        }
        positions = np;
        int[][] tmp = new int[np][];
        int[] posRows = null;
        EngineColumn posId = null;
        int total = 0;
        if (rowsOfPositions > 0) {
            EngineColumn position = pos.column("POSITION");
            posId = pos.column("POSITION_ID");
            EngineColumn rn = pos.column("RUNS");
            for (int r = 0; r < rowsOfPositions; r++) {
                int p = (int) position.integer(r);
                if (p != r && posRows == null) {
                    posRows = new int[np];
                    java.util.Arrays.fill(posRows, -1);
                    for (int i = 0; i < r; i++) {
                        posRows[i] = i;
                    }
                }
                if (posRows != null) {
                    posRows[p] = r;
                }
                tmp[p] = ints(rn.list(r));
                total += tmp[p].length;
            }
        }
        positionIdColumn = posId;
        positionRowOf = posRows;
        runStart = new int[np + 1];
        runs = new int[total];
        for (int p = 0, at = 0; p < np; p++) {
            runStart[p] = at;
            int[] mine = tmp[p] == null ? new int[0] : tmp[p];          // a hole has no runs
            System.arraycopy(mine, 0, runs, at, mine.length);
            at += mine.length;
            runStart[p + 1] = at;
        }
        positionExact = new IdSlots(np);
        for (int p = 0; p < np; p++) {
            if (positionRow(p) < 0) {
                continue;
            }
            int at = p;
            positionExact.put(hash(positionId(p)), p, j -> positionId(j).equals(positionId(at)));
        }
        b += positionExact.bytes() + 4L * (total + np + 1) + (positionRowOf == null ? 0 : 4L * np);

        EngineTable pv = answer.table("scope-position-values");
        int nv = pv == null ? 0 : pv.rows();
        valueStart = new int[np + 1];
        valueRows = new int[nv];
        if (nv > 0) {                                                   // each position's rows, in row order (a counting sort: ints only)
            EngineColumn position = pv.column("POSITION");
            int[] of = new int[nv];
            for (int r = 0; r < nv; r++) {
                of[r] = (int) position.integer(r);
                valueStart[of[r] + 1]++;
            }
            for (int p = 0; p < np; p++) {
                valueStart[p + 1] += valueStart[p];
            }
            int[] next = java.util.Arrays.copyOf(valueStart, np);
            for (int r = 0; r < nv; r++) {
                valueRows[next[of[r]]++] = r;
            }
            valueColumn = pv.column("COLUMN");
            valueText = pv.column("TEXT");
            valueNumber = pv.column("NUMBER");
        } else {
            valueColumn = null;
            valueText = null;
            valueNumber = null;
        }
        b += 4L * (np + 1) + 4L * nv;
        EngineTable nodeTable = answer.table("scope-nodes");
        for (int r = 0; nodeTable != null && r < nodeTable.rows(); r++) {
            String id = String.valueOf(nodeTable.value("NODE_ID", r));
            OrdinalSet members = OrdinalSet.ofRuns(ints(nodeTable.list("RUNS", r)));    // kept as the engine's runs, never a bitmap of the date
            nodes.put(id, members);
            if (!nodeTable.isNull("LIMIT", r)) {
                nodeLimits.put(id, nodeTable.number("LIMIT", r));
            }
            names.put(id, nodeTable.isNull("NAME", r) ? id : String.valueOf(nodeTable.value("NAME", r)));
            if (!nodeTable.isNull("LEVEL", r)) {
                levels.put(id, String.valueOf(nodeTable.value("LEVEL", r)));
            }
            if (!nodeTable.isNull("PARENT", r)) {
                children.computeIfAbsent(String.valueOf(nodeTable.value("PARENT", r)), k -> new ArrayList<>()).add(id);
            } else {
                roots.putIfAbsent(String.valueOf(nodeTable.value("HIERARCHY", r)), id);
            }
            b += 400 + members.heapBytes();                              // the node's entries in the maps, and what its set holds
        }
        EngineTable w = answer.table("scope-words");
        for (int r = 0; w != null && r < w.rows(); r++) {
            words.put(String.valueOf(w.value("WORD", r)), String.valueOf(w.value("HIERARCHY", r)));
        }
        EngineTable lim = answer.table("scope-limits");
        for (int r = 0; lim != null && r < lim.rows(); r++) {
            basketLimits.put(String.valueOf(lim.value("BASKET_ID", r)), lim.isNull("LIMIT", r) ? Double.NaN : lim.number("LIMIT", r));
        }
        this.bytes = b;
    }

    @Override
    public long bytes() {
        return bytes;
    }

    private static int[] ints(double[] d) {
        if (d == null) {
            return new int[0];
        }
        int[] out = new int[d.length];
        for (int i = 0; i < d.length; i++) {
            out[i] = (int) d[i];
        }
        return out;
    }

    /** The hash of an id: {@code String.hashCode} with its high bits folded in. */
    private static int hash(String id) {
        int h = id.hashCode();
        return h ^ (h >>> 16);
    }

    private int row(int ordinal) {
        return rowOf == null ? ordinal : rowOf[ordinal];
    }

    private int positionRow(int position) {
        return positionRowOf == null ? position : positionRowOf[position];
    }

    int rows() {
        return rows;
    }

    /** The trade id of a row of the index. */
    String tradeId(int ordinal) {
        return String.valueOf(tradeColumn.value(row(ordinal)));
    }

    /** The position (index) a trade's row belongs to. */
    int positionOfTrade(int ordinal) {
        return (int) positionColumn.integer(row(ordinal));
    }

    /** The id of a position by its index. */
    String positionId(int position) {
        int r = positionIdColumn == null || position < 0 || position >= positions ? -1 : positionRow(position);
        return r < 0 ? "" : String.valueOf(positionIdColumn.value(r));   // a hole or none: a position the caller does not see
    }

    /** A node's limit (USD), NaN when it has none. */
    double nodeLimit(String node) {
        return nodeLimits.getOrDefault(node, Double.NaN);
    }

    @Override
    public OrdinalSet members(String node) {
        return nodes.get(node);
    }

    /**
     * The rows a caller sees one by one: the members of every node of {@code levels} (the caller's node entries, {@link VarAccess#levels})
     * whose level is {@code positions}; a node this book does not hold adds nothing (as {@link VarAccess} builds a view). The keys are the
     * book's node ids ({@code MGMT~DESK-X}), the ones the entries name.
     */
    OrdinalSet positionsLevel(Map<String, String> levels) {
        OrdinalSet out = OrdinalSet.empty();
        for (Map.Entry<String, String> e : levels.entrySet()) {
            OrdinalSet m = "positions".equals(e.getValue()) ? nodes.get(e.getKey()) : null;
            if (m != null) {
                out = out.or(m);
            }
        }
        return out;
    }

    /** The ids of the nodes this book holds. */
    java.util.Set<String> nodeIds() {
        return java.util.Collections.unmodifiableSet(nodes.keySet());
    }

    @Override
    public List<String> hierarchies() {
        return List.copyOf(roots.keySet());
    }

    @Override
    public String rootId(String hierarchy) {
        return roots.get(hierarchy);
    }

    @Override
    public int positionIndexAnyCase(String id) {
        int p = positionExact.find(hash(id), j -> positionId(j).equals(id));
        if (p < 0) {
            IdSlots u = positionUpper;
            if (u == null) {
                u = upperTable(positions, positions, this::positionRow, this::positionId);
                positionUpper = u;
            }
            String up = id.toUpperCase(Locale.ROOT);
            p = u.find(hash(up), j -> positionId(j).toUpperCase(Locale.ROOT).equals(up));
        }
        return p;
    }

    @Override
    public void forEachPositionRun(int index, OrdinalSet.RunConsumer f) {
        for (int i = runStart[index]; i + 1 < runStart[index + 1]; i += 2) {
            f.run(runs[i], runs[i + 1]);
        }
    }

    @Override
    public int tradeOrdinalAnyCase(String id) {
        int o = tradeExact.find(hash(id), j -> tradeId(j).equals(id));
        if (o < 0) {
            IdSlots u = tradeUpper;
            if (u == null) {
                u = upperTable(rows, span, this::row, this::tradeId);
                tradeUpper = u;
            }
            String up = id.toUpperCase(Locale.ROOT);
            o = u.find(hash(up), j -> tradeId(j).toUpperCase(Locale.ROOT).equals(up));
        }
        return o;
    }

    /** The table of upper-cased ids, the first index of each upper-cased id winning (built at the first look-up the exact table misses). */
    private static IdSlots upperTable(int n, int span, java.util.function.IntUnaryOperator rowOf, java.util.function.IntFunction<String> idOf) {
        IdSlots t = new IdSlots(n);
        for (int i = 0; i < span; i++) {
            if (rowOf.applyAsInt(i) < 0) {
                continue;
            }
            String up = idOf.apply(i).toUpperCase(Locale.ROOT);
            t.put(hash(up), i, j -> idOf.apply(j).toUpperCase(Locale.ROOT).equals(up));
        }
        return t;
    }

    /** The grain of the date's records as the matured switch names it: positions, trades, or items when both came. */
    String grainWord() {
        return VarMaturedSwitch.grainWord(suppliedCount, rows - suppliedCount);
    }

    @Override
    public boolean supplied(int ordinal) {
        if (ordinal < 0) {
            return false;
        }
        int r = ordinal >= span ? -1 : row(ordinal);
        return r >= 0 && !suppliedColumn.isNull(r) && suppliedColumn.flag(r);
    }

    @Override
    public OrdinalSet tradesWhere(String column, Collection<String> values) {
        EngineColumn t = tradeTexts.get(column);
        OrdinalSet.Builder b = new OrdinalSet.Builder();
        if (t == null) {
            return b.build();
        }
        Map<String, Boolean> seen = new IdentityHashMap<>();         // a dictionary column answers one String object a value: each decided once
        for (int o = 0; o < span; o++) {
            int r = row(o);
            if (r < 0) {
                continue;                                               // an ordinal of a row the caller does not see
            }
            String text = t.text(r);
            if (text != null && (cancelledColumn.isNull(r) || !cancelledColumn.flag(r))) {
                Boolean hit = seen.get(text);
                if (hit == null) {
                    hit = Boolean.FALSE;
                    for (String v : values) {
                        if (text.equalsIgnoreCase(v)) {
                            hit = Boolean.TRUE;
                            break;
                        }
                    }
                    seen.put(text, hit);
                }
                if (hit) {
                    b.add(o);
                }
            }
        }
        return b.build();
    }

    @Override
    public int positionCount() {
        return positions;
    }

    @Override
    public Object positionValue(String column, int position) {
        if (valueColumn == null || position < 0 || position >= valueStart.length - 1) {
            return null;
        }
        for (int i = valueStart[position]; i < valueStart[position + 1]; i++) {
            int r = valueRows[i];
            if (column.equals(valueColumn.text(r))) {
                Object v = !valueText.isNull(r) ? valueText.text(r) : valueNumber.isNull(r) ? null : (Object) valueNumber.number(r);
                if (v instanceof String t && column.equals("TAGS")) {    // a list column, written a|b|c (Columns.value)
                    return t.isEmpty() ? List.of() : List.of(t.split("\\|"));
                }
                return v;
            }
        }
        return null;
    }
}
