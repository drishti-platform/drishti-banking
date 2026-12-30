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

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import com.ash.drishtiplatform.api.kernel.preview.DesktopSource;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.banking.compute.var.VarBook;
import com.ash.drishtiplatform.framework.compute.vector.OrdinalSet;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Supplier;

/**
 * The desktop source {@code var.scenario-pnl} (VAR_GUIDE.md section 9 and the framework's DATA_GUIDE.md, "Desktop analysis"): the
 * positions of a VaR scope as the person sees them, each with its attributes and its 1-day scenario P&amp;L vector, for browser analysis.
 * An additional read: the
 * server's VaR is computed and answered exactly as before; this source hands rows to the kernel's grant, which applies the site's locks,
 * the masks, the caps and the audit line and sends them as one Arrow stream.
 *
 * <p>The read is VaR's own person-aware one ({@link VarService#scoped}): the node levels of {@code drishti.var.access}, the refusals of a
 * scope that names what the person does not see position by position, the counterparty mask on {@code CPTY}. Only positions the person
 * sees at {@code positions} level are written (the rest of the scope is left out, and its count is not said); a person who sees the scope
 * in aggregate only, or whose role has a row rule on a kind VaR reads, is refused in words (VaR gives them figures by node, never a
 * position). Two people asking the same scope get each their own rows.
 *
 * <p>The vectors are the book's own (USD, 1 day, no horizon or scaling), as the in-tree parts give them; a position partly in the scope sends
 * the trades of it the scope holds ({@code PARTIAL}). Asked columns masked for the person are refused by name (the kernel refuses them
 * first; this source refuses them again).
 */
final class VarDesktopSource implements DesktopSource {

    /** The source's id. */
    static final String ID = "var.scenario-pnl";
    /** The scope a page that names none reads. */
    static final String DEFAULT_SCOPE = "BANK";
    /** About the heap one batch takes (DesktopSource: about 32 MB a batch). */
    static final long BATCH_BYTES = 32L << 20;

    /** VaR's person-aware read: a scope resolved and computed as the person sees it, and the width of the newest date's vectors. */
    interface Reader {

        /** The scope as the person sees it on the date ({@code null}: the newest), in USD (VarService.scoped). */
        VarService.Scoped scoped(Principal p, String scope, LocalDate date);

        /** The scenario count of the newest date (the vector width the policy lists). */
        int width();
    }

    /**
     * A column of the source: its wire form, and the fields whose mask masks it (a column derived from a masked field is masked too).
     */
    private record Col(String name, Type type, String unit, boolean rowKey, List<String> fields) {}

    /** The columns, in the order the policy lists them; PNL last (its width is the date's). */
    private static final List<Col> COLUMNS = List.of(
            new Col("POSITION_ID", Type.TEXT, "", true, List.of("POSITION_ID")),
            new Col("INSTRUMENT", Type.TEXT, "", false, List.of("INSTRUMENT")),
            new Col("DESK", Type.TEXT, "", false, List.of("DESK")),
            new Col("TT_BOOK", Type.TEXT, "", false, List.of("TT_BOOK")),
            new Col("PRODUCT_TYPE", Type.TEXT, "", false, List.of("PRODUCT_TYPE")),
            new Col("SECURITY_ID", Type.TEXT, "", false, List.of("SECURITY_ID")),
            new Col("CURRENCY", Type.TEXT, "currency", false, List.of("CURRENCY")),
            new Col("TRADE_CURRENCY", Type.TEXT, "currency", false, List.of("TRADE_CURRENCY", "CURRENCY")),
            new Col("POSITION_RULE", Type.TEXT, "", false, List.of("POSITION_RULE")),
            new Col("DIRECTION", Type.TEXT, "", false, List.of("DIRECTION", "QUANTITY")),
            new Col("QUANTITY", Type.FLOAT64, "", false, List.of("QUANTITY")),
            new Col("MARKET_VALUE", Type.FLOAT64, "money", false, List.of("MARKET_VALUE")),
            new Col("TRADES", Type.INT64, "", false, List.of("TRADES")),
            new Col("PARTIAL", Type.BOOLEAN, "", false, List.of("PARTIAL")),
            new Col("PNL", Type.FLOAT64_VECTOR, "money", false, List.of("PNL")));

    private final Supplier<VarProperties> props;
    private final Supplier<VarAccess> access;
    private final Reader reader;

    VarDesktopSource(Supplier<VarProperties> props, Supplier<VarAccess> access, Reader reader) {
        this.props = props;
        this.access = access;
        this.reader = reader;
    }

    /** The source over the running VaR service: its read as the person ({@link VarReaderWords}), the engine route's fallback kept. */
    static VarDesktopSource over(VarService svc) {
        return new VarDesktopSource(svc::props, svc::access, new Reader() {
            @Override
            public VarService.Scoped scoped(Principal p, String scope, LocalDate date) {
                return VarReaderWords.as(p, () -> VarEngineAsk.routed(() -> svc.scoped(p, scope, date, VarDate.USD, null)));
            }

            @Override
            public int width() {
                return svc.date(null).book().width();
            }
        });
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "VaR scenario P&L by position";
    }

    /** The vectors' kinds: the P&amp;L vectors and the scenario PVs (a date's book reads both); each must pass the site's locks. */
    @Override
    public List<String> kinds() {
        VarProperties.Kinds k = props.get().kinds();
        return k.vector().equals(k.scenarioPv()) ? List.of(k.vector()) : List.of(k.vector(), k.scenarioPv());
    }

    /**
     * The columns as this person may see them, masked ones marked; none for a person VaR is closed to, or while no date can be read (the
     * policy then lists the source without columns).
     */
    @Override
    public List<Column> columns(Principal viewer) {
        if (viewer == null) {
            return List.of();
        }
        VarAccess a = access.get();
        int width;
        try (com.ash.drishtiplatform.api.hot.HotScope s = com.ash.drishtiplatform.api.hot.HotScope.open("desktop " + ID + " columns")) {
            if (a == null) {
                return List.of();
            }
            a.requireVar(viewer);
            width = reader.width();
        } catch (RuntimeException e) {
            return List.of();                                              // closed to them, or no date yet: nothing to list
        }
        List<Column> out = new ArrayList<>(COLUMNS.size());
        for (Col c : COLUMNS) {
            boolean masked = c.fields().stream().anyMatch(f -> a.masked(viewer, f));
            out.add(new Column(c.name(), c.type(), c.unit(), masked, false, c.type() == Type.FLOAT64_VECTOR ? width : 0, c.rowKey()));
        }
        return out;
    }

    @Override
    public Estimate estimate(Principal viewer, Ask ask, long atMost) {
        try (com.ash.drishtiplatform.api.hot.HotScope s = com.ash.drishtiplatform.api.hot.HotScope.open("desktop " + ID + " estimate")) {
            Read r = read(viewer, ask);
            long rows = Math.min(r.positions().length, Math.max(0, atMost) + 1);
            return new Estimate(rows, r.asOf(), r.version());
        }
    }

    @Override
    public Written write(Principal viewer, Ask ask, Sink sink) throws java.io.IOException {
        try (com.ash.drishtiplatform.api.hot.HotScope s = com.ash.drishtiplatform.api.hot.HotScope.open("desktop " + ID + " write")) {
            Read r = read(viewer, ask);
            List<Col> cols = asked(ask.columns());
            int width = r.book().width();
            boolean vectors = cols.stream().anyMatch(c -> c.type() == Type.FLOAT64_VECTOR);
            int perBatch = batchRows(cols, width);
            int[] all = r.positions();
            for (int from = 0; from < all.length; from += perBatch) {
                int[] slice = Arrays.copyOfRange(all, from, Math.min(all.length, from + perBatch));
                List<VarViews.Part> parts = r.book().readAhead(r.set(), vectors ? slice : new int[0], new int[0], () -> {
                    List<VarViews.Part> ps = new ArrayList<>(slice.length);
                    for (int pi : slice) {
                        ps.add(VarViews.position(r.book(), r.set(), pi, vectors));
                    }
                    return ps;
                });
                List<Values> values = new ArrayList<>(cols.size());
                for (Col c : cols) {
                    values.add(values(c, parts, slice, r, width));
                }
                if (!sink.batch(new Batch(slice.length, values))) {
                    break;                                                 // a cap was passed: the kernel refuses in words
                }
            }
            return new Written(r.asOf(), r.version());
        }
    }

    // ------------------------------------------------------------------------------------------------------------------- the read

    /** The positions a person may have of the ask, by index into the date's book, and what they were read at. */
    record Read(VarBook book, OrdinalSet set, int[] positions, String asOf, String version) {}

    /**
     * Reads the ask as the person: the scope through VaR's own person-aware read, cut to the trades they see position by position; refused
     * in words for a person VaR gives figures by node only. Resolved before any row is written.
     */
    Read read(Principal p, Ask ask) {
        if (p == null) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, "a desktop grant is for a signed-in person");
        }
        VarAccess a = access.get();
        if (a == null) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, "VaR's access rules are not set up on this server: " + ID + " sends nothing");
        }
        String scope = scope(ask.scope());
        LocalDate date = date(ask.asOf());
        for (String c : ask.columns()) {                                   // the kernel refused these first; refused here again, by name
            Col col = column(c);
            if (col.fields().stream().anyMatch(f -> a.masked(p, f))) {
                throw new DrishtiException(ErrorCode.FORBIDDEN, c + " is masked for you");
            }
        }
        a.requireVar(p);
        String ruled = a.ruled(p);
        if (ruled != null || !a.everyRow(p)) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, ID + " sends positions one by one, and your role has a row rule on "
                    + (ruled != null ? "the kind " + ruled : "a kind VaR reads") + ": VaR gives you figures by node, never a position");
        }
        VarService.Scoped s = reader.scoped(p, scope, date);
        VarAccess.View v = s.view();
        OrdinalSet set = v.full() ? s.set() : s.set().and(v.positions());
        if (set.isEmpty() && !s.set().isEmpty()) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, "your role sees " + s.res().canonical() + " in aggregate only: no position rows" + v.why());
        }
        VarBook b = s.date().book();
        List<int[]> runs = VarPartTotals.positionRuns(b, set);
        int[] positions = new int[runs.size()];
        for (int i = 0; i < positions.length; i++) {
            positions[i] = runs.get(i)[0];
        }
        VarDate d = s.date();
        return new Read(b, set, positions, d.date().toString(), (d.version() == null ? "" : d.version()) + "|i" + d.intradayStamp());
    }

    /** The scope key {@code scope}: a VaR scope ({@code BANK}, {@code DESK:RATES}, {@code PORT:<id>} ...); none: {@link #DEFAULT_SCOPE}. */
    static String scope(Map<String, Object> scope) {
        for (String k : scope.keySet()) {
            if (!k.equals("scope")) {
                throw new DrishtiException(ErrorCode.BAD_REQUEST, ID + " takes one scope key, scope (a VaR scope: BANK, DESK:RATES, PORT:<id> ...); not '"
                        + k + "'");
            }
        }
        Object v = scope.get("scope");
        if (v == null) {
            return DEFAULT_SCOPE;
        }
        if (!(v instanceof String text)) {
            throw new DrishtiException(ErrorCode.BAD_REQUEST, "the scope is a text, a VaR scope such as DESK:RATES");
        }
        return text.isBlank() ? DEFAULT_SCOPE : text.strip();
    }

    /** The business date asked ({@code 2026-12-29}); null or {@code latest}: the newest. */
    static LocalDate date(String asOf) {
        if (asOf == null || asOf.isBlank() || asOf.equalsIgnoreCase("latest")) {
            return null;
        }
        try {
            return LocalDate.parse(asOf.strip());
        } catch (DateTimeParseException e) {
            throw new DrishtiException(ErrorCode.BAD_REQUEST, "not a date: '" + asOf + "' (write 2026-12-29)");
        }
    }

    private static Col column(String name) {
        return COLUMNS.stream().filter(c -> c.name().equals(name)).findFirst().orElseThrow(() -> new DrishtiException(ErrorCode.BAD_REQUEST,
                ID + " has no column " + name + "; its columns: " + String.join(", ", COLUMNS.stream().map(Col::name).toList())));
    }

    private static List<Col> asked(List<String> names) {
        if (names.isEmpty()) {
            throw new DrishtiException(ErrorCode.BAD_REQUEST, "ask for at least one column of " + ID);
        }
        return names.stream().map(VarDesktopSource::column).toList();
    }

    /** Rows a batch holds: at most {@link DesktopSource#MAX_BATCH_ROWS} and about {@link #BATCH_BYTES} of heap. */
    static int batchRows(List<Col> cols, int width) {
        long row = 0;
        for (Col c : cols) {
            row += switch (c.type()) {
                case FLOAT64_VECTOR -> 8L * Math.max(1, width);
                case FLOAT64, INT64 -> 8;
                case BOOLEAN -> 1;
                case TEXT -> 16;
            };
        }
        return (int) Math.max(1, Math.min(MAX_BATCH_ROWS, BATCH_BYTES / Math.max(1, row)));
    }

    // ------------------------------------------------------------------------------------------------------------------- values

    private static Values values(Col c, List<VarViews.Part> parts, int[] slice, Read r, int width) {
        int n = parts.size();
        switch (c.type()) {
            case TEXT -> {
                String[] out = new String[n];
                for (int i = 0; i < n; i++) {
                    out[i] = text(c.name(), parts.get(i), slice[i], r);
                }
                return new Values.Text(out);
            }
            case FLOAT64 -> {
                double[] out = new double[n];
                BitSet nulls = new BitSet();
                for (int i = 0; i < n; i++) {
                    Object o = parts.get(i).attrs().get(c.name().equals("QUANTITY") ? "quantity" : "marketValue");
                    if (o instanceof Number x && !Double.isNaN(x.doubleValue())) {
                        out[i] = x.doubleValue() + 0.0;                    // never a negative zero
                    } else {
                        nulls.set(i);
                    }
                }
                return new Values.Float64(out, nulls.isEmpty() ? null : nulls);
            }
            case INT64 -> {
                long[] out = new long[n];
                for (int i = 0; i < n; i++) {
                    out[i] = parts.get(i).attrs().get("trades") instanceof Number x ? x.longValue() : 0L;
                }
                return new Values.Int64(out, null);
            }
            case BOOLEAN -> {
                boolean[] out = new boolean[n];
                for (int i = 0; i < n; i++) {
                    out[i] = Boolean.TRUE.equals(parts.get(i).attrs().get("partial"));
                }
                return new Values.Bool(out, null);
            }
            case FLOAT64_VECTOR -> {
                double[] out = new double[n * width];
                BitSet nulls = new BitSet();
                for (int i = 0; i < n; i++) {
                    double[] v = parts.get(i).vector();
                    if (v == null) {
                        nulls.set(i);
                        continue;
                    }
                    for (int j = 0; j < width; j++) {
                        out[i * width + j] = (j < v.length ? v[j] : 0.0) + 0.0;   // the book's array is copied, never handed on; no negative zero
                    }
                }
                return new Values.Float64Vector(width, out, nulls.isEmpty() ? null : nulls);
            }
            default -> throw new IllegalStateException(c.type().toString());
        }
    }

    /** A text column of one position. */
    private static String text(String column, VarViews.Part pt, int pi, Read r) {
        Map<String, Object> a = pt.attrs();
        Object v = switch (column) {
            case "POSITION_ID" -> pt.key();
            case "INSTRUMENT" -> a.get("instrument");
            case "DESK" -> desk(r.book(), r.set(), pi);
            case "TT_BOOK" -> a.get("book");
            case "PRODUCT_TYPE" -> a.get("productType");
            case "SECURITY_ID" -> a.get("securityId");
            case "CURRENCY" -> a.get("currency");
            case "TRADE_CURRENCY" -> a.get("tradeCurrency");
            case "POSITION_RULE" -> a.get("rule");
            case "DIRECTION" -> a.get("direction");
            default -> null;
        };
        return v == null ? null : v.toString();
    }

    /** A position's desk: its trades' (in the scope) when they agree, else {@code mixed}. */
    private static String desk(VarBook b, OrdinalSet set, int pi) {
        if (!b.trades().has("DESK")) {
            return null;
        }
        TreeSet<String> seen = new TreeSet<>();
        b.forEachPositionMemberIn(pi, set, o -> {
            String d = b.trades().text("DESK", o);
            if (d != null) {
                seen.add(d);
            }
        });
        return seen.isEmpty() ? null : seen.size() > 1 ? "mixed" : seen.first();
    }

    /** The source's column names, in order (the guide's table and the tests). */
    static List<String> columnNames() {
        return COLUMNS.stream().map(Col::name).toList();
    }
}
