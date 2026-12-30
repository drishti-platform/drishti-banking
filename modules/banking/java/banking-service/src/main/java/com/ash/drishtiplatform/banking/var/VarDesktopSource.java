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
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The desktop source {@code var.scenario-pnl} (VAR_GUIDE.md section 9 and the framework's DATA_GUIDE.md, "Desktop analysis"): the
 * positions of a VaR scope as the person sees them, each with its attributes and its 1-day scenario P&amp;L vector, for browser analysis.
 * An additional read: the
 * server's VaR is computed and answered exactly as before; this source hands rows to the kernel's grant, which applies the site's locks,
 * the masks, the caps and the audit line and sends them as one Arrow stream.
 *
 * <p>The read is VaR's own person-aware one ({@link VarService#scoped}): the node levels of {@code drishti.var.access}, the refusals of a
 * scope that names what the person does not see position by position, the counterparty mask on {@code CPTY}. A position is written only
 * when the person sees every trade of it in the scope at {@code positions} level; the others are left out whole, and their count is not
 * said. A person who sees the scope in aggregate only, or whose role has a row rule on a kind VaR reads, is refused in words (VaR gives
 * them figures by node, never a position). Two people asking the same scope get each their own rows.
 *
 * <p>The positions and their vectors are read by {@link VarViews} (the one position read of the parts by position): the host book's 1-day
 * vectors in USD, no horizon or scaling, also on {@code route=engine} (the engine has no output of position vectors yet). A position the
 * scope cuts sends the trades of it the scope holds ({@code PARTIAL}, MARKET_VALUE empty: it is the whole position's). Asked columns
 * masked for the person, by the column's name or the screen's attribute key, are refused by name (the kernel refuses them first; this
 * source refuses them again); under mask-copies every text column but the key is refused.
 */
final class VarDesktopSource implements DesktopSource {

    /** The source's id. */
    static final String ID = "var.scenario-pnl";
    /** The scope a page that names none reads. */
    static final String DEFAULT_SCOPE = "BANK";
    /** About the heap one batch's values take: the parts' vectors and their flat copy are held at once, so about twice this. */
    static final long BATCH_BYTES = 16L << 20;

    /** VaR's person-aware read: a scope resolved and computed as the person sees it, and the width of the newest date's vectors. */
    interface Reader {

        /** The scope as the person sees it on the date ({@code null}: the newest), in USD (VarService.scoped). */
        VarService.Scoped scoped(Principal p, String scope, LocalDate date);

        /** The scenario count of the newest date (the vector width the policy lists). */
        int width();
    }

    /**
     * A column of the source: its wire form, the stored columns it is read or derived from ({@code sources}: a contract's {@code desktop:
     * never} or a mask on any of them withholds this column too), and the keys the explorer shows the same value under ({@code keys}: a mask
     * written with one of them masks it too).
     */
    private record Col(String name, Type type, String unit, boolean rowKey, List<String> sources, List<String> keys) {

        /** Every name a mask on this column may be written with: its own, its sources', the explorer's keys. */
        List<String> fields() {
            List<String> out = new ArrayList<>();
            out.add(name);
            out.addAll(sources);
            out.addAll(keys);
            return out;
        }
    }

    /**
     * The one table of the columns, in the order the policy lists them (PNL last: its width is the date's): each with its stored sources
     * (DIRECTION is the sign of QUANTITY; TRADE_CURRENCY is the scenario PVs' currency, else the trade's) and the explorer's keys.
     */
    private static final List<Col> COLUMNS = List.of(
            new Col("POSITION_ID", Type.TEXT, "", true, List.of("POSITION_ID"), List.of("position")),
            new Col("INSTRUMENT", Type.TEXT, "", false, List.of("INSTRUMENT"), List.of("instrument")),
            new Col("DESK", Type.TEXT, "", false, List.of("DESK"), List.of("desk")),
            new Col("TT_BOOK", Type.TEXT, "", false, List.of("TT_BOOK"), List.of("book")),
            new Col("PRODUCT_TYPE", Type.TEXT, "", false, List.of("PRODUCT_TYPE"), List.of("productType")),
            new Col("SECURITY_ID", Type.TEXT, "", false, List.of("SECURITY_ID"), List.of("securityId")),
            new Col("CURRENCY", Type.TEXT, "currency", false, List.of("CURRENCY"), List.of("currency")),
            new Col("TRADE_CURRENCY", Type.TEXT, "currency", false, List.of("TRADE_CURRENCY", "PV_CURRENCY", "CURRENCY"),
                    List.of("tradeCurrency", "currency")),
            new Col("POSITION_RULE", Type.TEXT, "", false, List.of("POSITION_RULE"), List.of("rule")),
            new Col("DIRECTION", Type.TEXT, "", false, List.of("QUANTITY"), List.of("direction", "quantity")),
            new Col("QUANTITY", Type.FLOAT64, "", false, List.of("QUANTITY"), List.of("quantity")),
            new Col("MARKET_VALUE", Type.FLOAT64, "money", false, List.of("MARKET_VALUE"), List.of("marketValue")),
            new Col("TRADES", Type.INT64, "", false, List.of(), List.of("trades")),
            new Col("PARTIAL", Type.BOOLEAN, "", false, List.of(), List.of("partial")),
            new Col("PNL", Type.FLOAT64_VECTOR, "money", false, List.of("PNL"), List.of("pnl")));

    private final Supplier<VarProperties> props;
    private final Supplier<VarAccess> access;
    private final Reader reader;
    /** Whether a kind's contract keeps a column on the server ({@code desktop: never} on the column or the whole kind). */
    private final java.util.function.BiPredicate<String, String> neverIn;

    VarDesktopSource(Supplier<VarProperties> props, Supplier<VarAccess> access, Reader reader) {
        this(props, access, reader, (kind, column) -> false);
    }

    /** @param neverIn whether a kind's contract says {@code desktop: never} for a column (the kernel's rule: DataViewService.desktopRule) */
    VarDesktopSource(Supplier<VarProperties> props, Supplier<VarAccess> access, Reader reader, java.util.function.BiPredicate<String, String> neverIn) {
        this.props = props;
        this.access = access;
        this.reader = reader;
        this.neverIn = neverIn;
    }

    /** The source over the running VaR service: its read as the person ({@link VarReaderWords}), the engine route's fallback kept. */
    static VarDesktopSource over(VarService svc, java.util.function.BiPredicate<String, String> neverIn) {
        return new VarDesktopSource(svc::props, svc::access, new Reader() {
            @Override
            public VarService.Scoped scoped(Principal p, String scope, LocalDate date) {
                return VarReaderWords.as(p, () -> VarEngineAsk.routed(() -> svc.scoped(p, scope, date, VarDate.USD, null)));
            }

            @Override
            public int width() {
                return VarViews.width(svc.date(null));
            }
        }, neverIn);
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
     * The kinds the attribute columns come from: the positions' and the trades' (instrument, book, desk, quantity ...). Their contracts'
     * {@code desktop: never} and the person's row rules reach this source too; the steward's list stays {@link #kinds()}.
     */
    @Override
    public List<String> attributeKinds() {
        String position = props.get().kinds().position();
        return position.equals(TRADE_KIND) ? List.of(TRADE_KIND) : List.of(position, TRADE_KIND);
    }

    /** The trades' kind ({@link VarAccess#ruled} reads its row rule by this name). */
    static final String TRADE_KIND = "trade";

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
        boolean copies = a.masksValues(viewer);
        List<Column> out = new ArrayList<>(COLUMNS.size());
        for (Col c : COLUMNS) {
            boolean masked = masked(a, viewer, c) || copies && copied(c);
            out.add(new Column(c.name(), c.type(), c.unit(), masked, never(c), c.type() == Type.FLOAT64_VECTOR ? width : 0, c.rowKey()));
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
            int width = VarViews.width(r.scoped().date());
            boolean vectors = cols.stream().anyMatch(c -> c.type() == Type.FLOAT64_VECTOR);
            if (vectors && width != reader.width()) {                     // the kernel holds the newest date's width for the column
                throw new DrishtiException(ErrorCode.BAD_REQUEST, "the date asked (" + r.asOf() + ") has " + width + " scenarios and the newest "
                        + reader.width() + ": PNL is sent for dates of the newest date's scenario count");
            }
            int perBatch = batchRows(cols, width);
            int[] all = r.positions();
            for (int from = 0; from < all.length; from += perBatch) {
                int[] slice = Arrays.copyOfRange(all, from, Math.min(all.length, from + perBatch));
                List<VarViews.Part> parts = VarViews.positionPage(r.scoped(), r.scoped().set(), slice, vectors);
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

    /** The scope as the person sees it, the positions of it they may have (indexes into the date's book), and what they were read at. */
    record Read(VarService.Scoped scoped, int[] positions, String asOf, String version) {}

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
        boolean copies = a.masksValues(p);
        for (String c : ask.columns()) {                                   // the kernel refused these first; refused here again, by name
            Col col = column(c);
            if (never(col)) {
                throw new DrishtiException(ErrorCode.FORBIDDEN, c + " may not leave the server: the contract of a kind it is read from says desktop: never");
            }
            if (masked(a, p, col)) {
                throw new DrishtiException(ErrorCode.FORBIDDEN, c + " is masked for you");
            }
            if (copies && copied(col)) {
                throw new DrishtiException(ErrorCode.FORBIDDEN, c + " is masked for you: your masks follow copies of a masked value "
                        + "(drishti.security.mask-copies) and " + ID + " cannot check a text value by value; POSITION_ID and the numbers are sent");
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
        if (!v.full() && !s.set().isEmpty() && !s.set().intersects(v.positions())) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, "your role sees " + s.res().canonical() + " in aggregate only: no position rows" + v.why());
        }
        int[] positions = VarViews.positionIndex(s, v.full() ? null : v.positions());   // a position with a trade they do not see: left out whole
        VarDate d = s.date();
        return new Read(s, positions, d.date().toString(), (d.version() == null ? "" : d.version()) + "|i" + d.intradayStamp());
    }

    /** The scope key {@code scope}: a VaR scope ({@code BANK}, {@code DESK:RATES}, {@code PORT:<id>} ...); none: {@link #DEFAULT_SCOPE}. */
    static String scope(Map<String, Object> scope) {
        for (String k : scope.keySet()) {
            if (!k.equals("scope")) {
                throw new DrishtiException(ErrorCode.BAD_REQUEST, ID + " takes one scope key, scope (a VaR scope: BANK, DESK:RATES, PORT:<id> ...), "
                        + "and answers in USD only; not '" + k + "'");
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

    /** Masked for the person by any of the column's names (its own, the screen's key, what it is derived from). */
    private static boolean masked(VarAccess a, Principal p, Col c) {
        return c.fields().stream().anyMatch(f -> a.masked(p, f));
    }

    /**
     * Whether the column stays on the server: a contract of a kind the source reads or takes attributes from says {@code desktop: never} for
     * the column or for any stored column it is read or derived from.
     */
    private boolean never(Col c) {
        List<String> names = new ArrayList<>(c.sources());
        names.add(c.name());
        List<String> kinds = new ArrayList<>(kinds());
        kinds.addAll(attributeKinds());
        for (String k : kinds) {
            for (String n : names) {
                if (neverIn.test(k, n)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A text column a copy of a masked value could sit in: every text but the row key. */
    private static boolean copied(Col c) {
        return c.type() == Type.TEXT && !c.rowKey();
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
                boolean value = c.name().equals("MARKET_VALUE");
                for (int i = 0; i < n; i++) {
                    Map<String, Object> a = parts.get(i).attrs();
                    Object o = a.get(value ? "marketValue" : "quantity");
                    if (value && Boolean.TRUE.equals(a.get("partial"))) {
                        nulls.set(i);                                      // the whole position's value: never sent for the part the scope holds
                    } else if (o instanceof Number x && !Double.isNaN(x.doubleValue())) {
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
                return vectors(parts, width);
            }
            default -> throw new IllegalStateException(c.type().toString());
        }
    }

    /** The parts' vectors, row after row, copied (the book's arrays are never handed on); a vector not of the date's width refuses the grant. */
    static Values.Float64Vector vectors(List<VarViews.Part> parts, int width) {
        int n = parts.size();
        double[] out = new double[n * width];
        BitSet nulls = new BitSet();
        for (int i = 0; i < n; i++) {
            double[] v = parts.get(i).vector();
            if (v == null) {
                nulls.set(i);
                continue;
            }
            if (v.length != width) {                                       // never a made-up figure
                throw new DrishtiException(ErrorCode.VAR_INCONSISTENT_DATE, "the vector of position " + parts.get(i).key() + " holds "
                        + v.length + " values and the date " + width + " scenarios: " + ID + " sends nothing; reload the date");
            }
            for (int j = 0; j < width; j++) {
                out[i * width + j] = v[j] + 0.0;                           // no negative zero
            }
        }
        return new Values.Float64Vector(width, out, nulls.isEmpty() ? null : nulls);
    }

    /** A text column of one position. */
    private static String text(String column, VarViews.Part pt, int pi, Read r) {
        Map<String, Object> a = pt.attrs();
        Object v = switch (column) {
            case "POSITION_ID" -> pt.key();
            case "INSTRUMENT" -> a.get("instrument");
            case "DESK" -> VarViews.desk(r.scoped(), r.scoped().set(), pi);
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

    /** The source's column names, in order (the guide's table and the tests). */
    static List<String> columnNames() {
        return COLUMNS.stream().map(Col::name).toList();
    }
}
