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

import com.ash.drishtiplatform.api.AsOf;
import com.ash.drishtiplatform.api.DataNode;
import com.ash.drishtiplatform.banking.RiskLimits;
import com.ash.drishtiplatform.banking.compute.var.ScopeExpr;
import com.ash.drishtiplatform.banking.compute.var.ScopeResolver;
import com.ash.drishtiplatform.quant.var.VarLens;
import com.ash.drishtiplatform.framework.compute.vector.OrdinalSet;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The one shaper of the engine path's answers (I9A_ANALYSIS.md finding 3, lane B): the market-risk engine answers figures; every other key
 * the in-tree answer carries (and that the explorer, the CLI, the role Homes and the entity pages read) is a word the host already knows,
 * from its resolver, its settings, its limits and the lake's versions. This class writes those words once, for the headline, the path,
 * the contributions and the tree, so no reader patches an engine answer on its own. It reads no in-tree book and computes no figure.
 */
final class VarEngineShape {

    private final VarService svc;
    private final RiskLimits limits;

    VarEngineShape(VarService svc, RiskLimits limits) {
        this.svc = svc;
        this.limits = limits;
    }

    /** What the shaper needs of one headline besides the engine's figures. */
    record Facts(Principal who, String scope, ScopeResolver.Resolution res, EngineScopeBook book, LocalDate date, String currency, VarLens lens,
            Integer k, Integer esCount, Integer scenarios, double var, double limit, List<String> scenarioDates, Map<String, Object> backtest,
            long computeMs, int hidden, Integer failed) {}

    /**
     * The stress set of a date as the in-tree lens note names it ({@code stressSet}): its id, first and last scenario day, how many, what it
     * says of itself and whether it is synthetic. The host's own data (the scenario sets of the lake), not the engine's.
     */
    Map<String, Object> stressSetNote(LocalDate date) {
        Map<String, Object> m = new LinkedHashMap<>();
        DataNode set = stressDoc(date);
        DataNode sd = set == null ? null : set.get("SCENARIO_DATES");
        int n = sd == null ? 0 : sd.size();
        m.put("id", set == null ? null : VarLoader.text(set, "SCENARIO_SET_ID"));
        m.put("from", n == 0 ? null : sd.get(0).asText());
        m.put("to", n == 0 ? null : sd.get(n - 1).asText());
        m.put("scenarios", n);
        m.put("description", set == null ? null : VarLoader.text(set, "DESCRIPTION"));
        m.put("synthetic", set != null && "true".equalsIgnoreCase(String.valueOf(VarLoader.text(set, "SYNTHETIC"))));
        return m;
    }

    private DataNode stressDoc(LocalDate date) {
        try {
            return svc.loader().sets(date, AsOf.of(date)).stress(date);
        } catch (RuntimeException e) {
            return null;                                                // the date has no stress set: said where it is asked
        }
    }

    /** The lens note of an answer through a lens: the words of {@link #lensNote} and, on the stress set, the {@code stressSet} note. */
    Map<String, Object> lensThrough(VarLens l, int scenarios, Integer windows, LocalDate date) {
        Map<String, Object> m = lensNote(l, scenarios, windows);
        if (l.stressed()) {
            m.put("stressSet", stressSetNote(date));
        }
        return m;
    }

    /**
     * What an answer says of its lens, as the in-tree answers do: {@code horizon}, {@code method}, {@code label}, the confidences,
     * {@code default}, {@code scenarios}, {@code windows}, {@code describe} and {@code set}.
     */
    Map<String, Object> lensNote(VarLens l, int scenarios, Integer windows) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("horizon", l.horizon());
        m.put("method", l.methodName());
        m.put("label", l.label());
        m.put("confidence", l.confidence());
        m.put("esConfidence", l.esConfidence());
        m.put("default", l.equals(svc.props().defaultLens()));
        m.put("scenarios", scenarios);
        m.put("windows", windows);
        m.put("describe", l.describe(scenarios));
        m.put("set", l.set());
        return m;
    }

    /** The scope's kind as the in-tree answer words it: node, position, trade, or the word of a reference (legal-entity, portfolio, ...). */
    String kind(ScopeResolver.Resolution res, String scope, EngineScopeBook book) {
        if (res.node() != null) {
            return "node";
        }
        if (res.position() >= 0) {
            return "position";
        }
        if (res.trade() >= 0) {
            return "trade";
        }
        ScopeExpr e;
        try {
            e = ScopeExpr.parse(scope, book.words.keySet());
        } catch (IllegalArgumentException ex) {
            return "adhoc";
        }
        if (e instanceof ScopeExpr.Ref r) {
            return switch (r.word()) {
                case "LE" -> "legal-entity";
                case "PORT" -> "portfolio";
                case "BASKET" -> "basket";
                case "CAPTURE" -> "capture";
                case "WHERE" -> "rule";
                case "CPTY" -> "counterparty";
                default -> "adhoc";
            };
        }
        return "adhoc";
    }

    /** The scope's label as the in-tree answer words it (a node's name, a position's id and instrument, a basket's name, else the canonical scope). */
    String label(Facts f, String kind) {
        ScopeResolver.Resolution res = f.res();
        EngineScopeBook book = f.book();
        ScopeExpr.Ref ref = null;
        try {
            ref = ScopeExpr.parse(f.scope(), book.words.keySet()) instanceof ScopeExpr.Ref r ? r : null;
        } catch (IllegalArgumentException ex) {
            // not a reference: the canonical scope is the label
        }
        return switch (kind) {
            case "node" -> VarEngineHeadline.nodeName(book, svc.loader().names(f.date(), svc.hierarchies()), res.node());
            case "position" -> {
                Object ins = book.positionValue("INSTRUMENT", res.position());
                yield res.canonical().substring(res.canonical().indexOf(':') + 1) + (ins == null ? "" : " · " + ins);
            }
            case "trade" -> res.canonical().substring(res.canonical().indexOf(':') + 1) + " · ";
            case "portfolio" -> {
                VarDate.Portfolio pf = ref == null ? null : svc.saved().system().portfolios(f.date(), book.basketLimits).get(ref.arg());
                yield pf == null || pf.name() == null ? ref == null ? res.canonical() : ref.arg() : pf.name();
            }
            case "basket" -> ref == null || f.who() == null ? res.canonical()
                    : svc.saved().basket(f.who(), ref.arg()).map(m -> String.valueOf(m.get("name"))).orElse(ref.arg());
            case "counterparty" -> ref == null ? res.canonical() : svc.access().masked(f.who(), "COUNTERPARTY")
                    ? com.ash.drishtiplatform.api.DataNode.MASK : ref.arg();
            default -> res.canonical();
        };
    }

    /**
     * Writes every key of the in-tree headline the engine does not answer into {@code out} (a key the engine already wrote is kept):
     * {@code canonical}, {@code kind}, {@code label}, {@code businessDate}, {@code asOfNotice}, {@code intraday}, {@code k}, {@code esCount},
     * {@code scenarios}, the lens words, {@code empty}, the limit words, {@code backtest}, {@code ancestors}, the parts' keys (null when the
     * scope has none), {@code basket} and {@code provenance}.
     */
    void headline(Map<String, Object> out, Facts f) {
        VarLens l = f.lens();
        String kind = kind(f.res(), f.scope(), f.book());
        out.putIfAbsent("canonical", f.res().canonical());
        out.putIfAbsent("kind", kind);
        out.putIfAbsent("label", label(f, kind));
        out.putIfAbsent("intraday", null);
        out.putIfAbsent("businessDate", f.date().toString());
        out.putIfAbsent("asOfNotice", null);
        out.putIfAbsent("k", f.k());
        out.putIfAbsent("esCount", f.esCount());
        out.putIfAbsent("scenarios", f.scenarios());
        out.putIfAbsent("confidence", l.confidence());
        out.putIfAbsent("esConfidence", l.esConfidence());
        out.putIfAbsent("horizon", l.horizon());
        out.putIfAbsent("method", l.methodName());
        out.putIfAbsent("set", l.set());
        out.putIfAbsent("lens", lensThrough(l, oneDay(f), l.method() == VarLens.Method.SUM ? f.scenarios() : null, f.date()));
        out.putIfAbsent("empty", f.res().set().isEmpty());
        for (String k : List.of("children", "childKind", "sumStandalone", "diversification")) {
            out.putIfAbsent(k, null);                                   // present, null: a page reads === null, an absent key shows NaN
        }
        if (kind.equals("adhoc") || kind.equals("basket")) {            // the scope's terms, as the in-tree headline lists them
            try {
                out.put("terms", VarSelection.describe(new VarSelection(svc).terms(f.who(), f.res().canonical())));
            } catch (IllegalArgumentException e) {
                out.put("terms", List.of());
            }
        }
        if (kind.equals("basket") && f.who() != null) {
            String id = f.res().canonical().substring("BASKET:".length());
            svc.saved().basket(f.who(), id).ifPresent(bk -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", bk.get("id"));
                m.put("name", bk.get("name"));
                m.put("owner", bk.get("owner"));
                m.put("scope", bk.get("scope"));
                m.put("sharedWith", bk.get("sharedWith"));
                m.put("version", bk.get("version"));
                m.put("fromSheet", bk.get("sheet") != null);
                out.put("basket", m);
            });
        }
        if (f.res().trade() >= 0) {
            java.util.Set<String> off = svc.tradeSourcesOff();
            if (!off.isEmpty()) {
                out.put("excludes", off);
                out.put("banner", "trade details from " + String.join(", ", off) + " unavailable (source switched off)");
            }
        }
        limitWords(out, f);
        out.put("backtest", f.backtest());
        out.put("ancestors", ancestors(f));
        out.put("provenance", provenance(f, kind));
    }

    /** The limit's words beside {@code limit} and {@code limitUse}: its basis, whether the lens compares with it, its status, the near share, a note. */
    private void limitWords(Map<String, Object> out, Facts f) {
        VarLens l = f.lens();
        String id = f.res().node() != null ? f.res().node()
                : f.res().canonical().startsWith("PORT:") ? f.res().canonical().substring("PORT:".length()) : null;
        VarLoader.LimitBasis basis = svc.loader().limitBasis(f.date(), id);
        boolean none = Double.isNaN(f.limit());
        boolean comparable = basis.matches(l);
        out.put("limitBasis", none ? null : basis.describe());
        out.put("limitComparable", none ? null : comparable);
        if (!comparable) {
            out.put("limitUse", null);                                  // the engine compares the figure with the limit whatever the limit's basis
        }
        Double use = out.get("limitUse") instanceof Number n ? n.doubleValue() : null;
        out.put("limitStatus", limits == null ? null : limits.status(use));
        out.put("limitNear", limits == null ? null : limits.limitNear());
        if (!none && !comparable) {
            out.put("limitNote", "limit is for " + basis.label() + (l.stressed() ? " VaR: stressed VaR is not compared with it" : ": not comparable"));
        }
    }

    /**
     * The path from the root to the node (the breadcrumb); a position's or a trade's is its book's path (the trade's position first), as the
     * in-tree headline writes it. A scope that is none of these has none.
     */
    private List<Map<String, Object>> ancestors(Facts f) {
        List<Map<String, Object>> out = new ArrayList<>();
        EngineScopeBook book = f.book();
        Map<String, String> parent = new java.util.HashMap<>();
        book.children.forEach((p, kids) -> kids.forEach(c -> parent.put(c, p)));
        com.ash.drishtiplatform.banking.compute.var.Cells.Names names = svc.loader().names(f.date(), svc.hierarchies());
        String n = f.res().node();
        if (n == null && (f.res().position() >= 0 || f.res().trade() >= 0)) {
            int pi = f.res().trade() >= 0 ? book.positionOfTrade(f.res().trade()) : f.res().position();
            if (f.res().trade() >= 0) {
                Map<String, Object> c = new LinkedHashMap<>();
                c.put("label", book.positionId(pi));
                c.put("scope", "POS:" + book.positionId(pi));
                out.add(c);
            }
            Object tb = book.positionValue("TT_BOOK", pi);
            n = tb != null && book.members("MGMT~" + tb) != null ? "MGMT~" + tb : null;
        }
        while (n != null) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("label", VarEngineHeadline.nodeName(book, names, n));
            c.put("scope", "NODE:" + n);
            out.add(0, c);
            n = parent.get(n);
        }
        return out;
    }

    /**
     * How the number was built: the members, the lens, the data version, the method, the engine, the time. The words are the in-tree
     * provenance's (one builder, {@link VarViews#provenance}) over what the host knows of the date: its intake (batches, rules, rejections),
     * the scenario window, the FX it met, the viewer's view, the matured items; the engine and its tier say who computed. When the date's
     * rows are not open in the host (never started by an engine ask) the same keys are written from the lake's versions and the engine's facts.
     */
    private Map<String, Object> provenance(Facts f, String kind) {
        VarDate d = dateFor(f);
        // the engine's rows are named in the host's book by their place: only while both hold the same rows (the intake may reject one the engine takes)
        Map<String, Object> m = d == null || d.book().all().size() != f.book().rows() ? bare(f) : held(f, kind, d);
        if (f.failed() != null) {                                       // the figures are the engine's: so is the count of what it left out
            m.put("failed", f.failed());
        }
        through(m, f.lens(), oneDay(f), f.date());
        m.put("engine", "market-risk engine (" + com.ash.drishtiplatform.framework.common.Branding.current().feature("Risk") + ")");
        m.put("tier", "market-risk engine's index of the date");
        m.put("computedAt", Instant.now().toString());
        m.put("computeMs", f.computeMs());
        m.put("cache", "engine");
        return m;
    }

    /** The 1-day scenarios the figures were worked out from: the stress set's days, or those of the date's window; 10-day sums are fewer than their days. */
    private int oneDay(Facts f) {
        int days = f.lens().stressed() ? ((Number) stressSetNote(f.date()).get("scenarios")).intValue()
                : f.scenarioDates() == null ? 0 : f.scenarioDates().size();
        return days > 0 ? days : f.scenarios() == null ? 0 : f.scenarios();
    }

    /**
     * The provenance's words of the lens, as in-tree: its confidences, horizon and method over {@code days} 1-day scenarios; on the stress set the
     * scenarios are that set's days, used whole, for the date's window is not applied to them.
     */
    void through(Map<String, Object> m, VarLens l, int days, LocalDate date) {
        if (l.stressed()) {
            m.put("scenarioWindow", stressWindow(date));
        }
        m.put("confidence", l.confidence());
        m.put("esConfidence", l.esConfidence());
        m.put("horizon", l.horizon());
        m.put("tenDayMethod", l.methodName());
        m.put("lens", l.describe(days));
    }

    /** The provenance's words of the figures: their confidences and ranks over {@code entries} scenarios (10-day sums: windows). */
    void ranks(Map<String, Object> m, VarLens l, Integer k, Integer esCount, Integer entries) {
        String unit = l.method() == VarLens.Method.SUM ? " windows" : "";
        m.put("method", "historical, equal weights, " + l.label() + ", " + VarLens.pct(l.confidence())
                + (svc.props().rule() != com.ash.drishtiplatform.quant.var.VarMath.RankRule.KTH_WORST ? ", interpolated between the order statistics"
                : k != null && entries != null ? ", k = " + VarNumberExplainer.ordinal(k) + " worst of " + entries + unit : "")
                + (l.method() == VarLens.Method.SQRT ? ", the 1-day figures × √10" : ""));
        m.put("es", VarLens.pct(l.esConfidence()) + ", mean of worst " + esCount + unit);
    }

    /** {@link VarViews#scenarioWindow} of a stressed answer: every day of the stress set. */
    private Map<String, Object> stressWindow(LocalDate date) {
        Map<String, Object> set = stressSetNote(date);
        Map<String, Object> w = new LinkedHashMap<>();
        w.put("setting", svc.props().scenarioWindow());
        w.put("used", set.get("scenarios"));
        w.put("of", set.get("scenarios"));
        w.put("from", set.get("from"));
        w.put("to", set.get("to"));
        w.put("note", "all " + set.get("scenarios") + " scenarios (" + set.get("from") + " … " + set.get("to") + ")");
        return w;
    }

    /** The date's USD book as the host holds it open, in the answer's reporting currency and (stressed lens) with its stress set's words. */
    private VarDate dateFor(Facts f) {
        VarDate d = svc.heldDate(f.date()).orElse(null);
        if (d == null) {
            return null;
        }
        String ccy = f.currency() == null ? VarDate.USD : f.currency();
        boolean usd = VarDate.USD.equals(ccy);
        if (usd && !f.lens().stressed()) {
            return d;
        }
        Map<String, String> v = new LinkedHashMap<>(d.versions());
        Map<String, Object> fx = new LinkedHashMap<>(d.fx());
        if (!usd) {                                                     // as the currency's date is built from the USD date (VarCurrencies)
            v.put("fx", svc.loader().fxVersions(d.date()));
            Map<String, Object> mine = new LinkedHashMap<>();
            try {
                var rep = svc.loader().fx(d.date(), d.book().morning().scenarioDates()).rates(ccy).orElse(null);
                if (rep != null) {
                    mine.put("source", rep.source());
                    mine.put("base", rep.base());
                }
            } catch (RuntimeException e) {
                // the rates the USD date holds stand
            }
            if (mine.isEmpty() && fx.get(ccy) instanceof Map<?, ?> old) {
                old.forEach((k, x) -> mine.put(String.valueOf(k), x));
            }
            mine.put("reporting", true);
            fx.put(ccy, mine);
        }
        if (f.lens().stressed()) {
            DataNode set = stressDoc(f.date());
            if (set != null) {
                v.put(VarLoader.STRESS_SET, VarLoader.text(set, "SCENARIO_SET_ID"));
                String about = VarLoader.text(set, "DESCRIPTION");
                if (about != null) {
                    v.put(VarLoader.STRESS_ABOUT, about);
                }
                if ("true".equalsIgnoreCase(String.valueOf(VarLoader.text(set, "SYNTHETIC")))) {
                    v.put(VarLoader.STRESS_SYNTHETIC, "true");
                }
            }
        }
        return new VarDate(d.date(), d.book(), d.portfolioLimits(), d.version(), d.loadedAt(), d.loadMs(), d.vectorMs(), d.intake(), v,
                d.warnings(), ccy, fx, d.intraday());
    }

    /** The in-tree provenance of an answer whose members and figures are the engine's: a scope over the held date, no vector read. */
    private Map<String, Object> held(Facts f, String kind, VarDate d) {
        VarAccess.View view = svc.access().view(f.who(), d);
        ScopeResolver.Resolution res = f.res();
        OrdinalSet set = view.full() ? res.set() : res.set().and(view.visible());
        int n = f.scenarios() == null ? 0 : f.scenarios();
        VarLens through = f.lens().equals(svc.props().defaultLens()) ? null : f.lens();
        com.ash.drishtiplatform.quant.var.VarCalc.Measures measures = new com.ash.drishtiplatform.quant.var.VarCalc.Measures(f.var(), Double.NaN,
                null, null, 0, 1, 0, f.k() == null ? 0 : f.k(), f.esCount() == null ? 0 : f.esCount());
        VarService.Scoped s = new VarService.Scoped(d, view, res, set, res.set().size() - set.size(), new double[n], measures, kind, label(f, kind),
                f.computeMs(), false, null, through, new double[n]);
        return new VarViews(svc).provenance(f.who(), s);
    }

    /** What the provenance says of a fact it did not read: never an invented one. */
    private static final String NOT_READ = "not read on the engine path";

    /** The provenance's keys from what the host knows without the date's rows: the lake's versions, the engine's window and counts. */
    private Map<String, Object> bare(Facts f) {
        VarLens l = f.lens();
        ScopeResolver.Resolution res = f.res();
        int[] positions = {0};
        for (int i = 0; i < f.book().positionCount(); i++) {
            boolean[] hit = {false};
            f.book().forEachPositionRun(i, (from, to) -> {
                for (int o = from; o < to && !hit[0]; o++) {
                    hit[0] = res.set().contains(o);
                }
            });
            if (hit[0]) {
                positions[0]++;
            }
        }
        List<String> dates = f.scenarioDates() == null ? List.of() : f.scenarioDates();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("scope", res.canonical());
        m.put("currency", f.currency());
        m.put("intraday", null);
        m.put("intradayRejections", null);                              // not read on the engine path (the date's intake is not open here)
        Map<String, Object> w = new LinkedHashMap<>();
        w.put("setting", svc.props().scenarioWindow());
        w.put("used", dates.size());
        w.put("of", dates.size());
        w.put("from", dates.isEmpty() ? null : dates.get(0));
        w.put("to", dates.isEmpty() ? null : dates.get(dates.size() - 1));
        w.put("note", "all " + dates.size() + " scenarios" + (dates.isEmpty() ? "" : " (" + dates.get(0) + " … " + dates.get(dates.size() - 1) + ")"));
        m.put("scenarioWindow", w);
        m.put("confidence", l.confidence());
        m.put("esConfidence", l.esConfidence());
        m.put("horizon", l.horizon());
        m.put("tenDayMethod", l.methodName());
        m.put("lens", l.describe(f.scenarios() == null ? 0 : f.scenarios()));
        m.put("inputsBySystem", null);                                  // not read on the engine path
        Map<String, Object> fx = new LinkedHashMap<>();
        fx.put("reporting", f.currency());
        fx.put("crosses", "through USD");
        fx.put("rates", null);                                          // not read on the engine path
        fx.put("scenarioFx", NOT_READ);
        m.put("fx", fx);
        boolean names = svc.access() == null || svc.access().mayName(f.who());
        m.put("resolved", names ? res.notes() : VarReaderWords.notes(res.notes()));
        m.put("trades", res.set().size());
        m.put("positions", positions[0]);
        m.put("failed", f.failed());                                    // the engine's count of the date (null: it does not say)
        m.put("hidden", f.hidden());                                    // the engine's count: 0 for a viewer who does not see every row
        m.put("unknown", names ? res.unknown() : res.unknown().stream().filter(res.canonical()::contains).toList());
        m.put("notices", null);                                         // not read on the engine path: what the scope cannot count is in unknown
        String version = svc.loader().version(f.date());
        m.put("vectors", svc.props().kinds().vector() + " · data version " + version);
        Map<String, Object> inputs = new LinkedHashMap<>(svc.loader().versions(f.date()));
        inputs.put("batchIds", List.of());
        inputs.put("positionRules", svc.loader().rules().digest());
        m.put("inputs", inputs);
        m.put("rejected", null);                                        // not read on the engine path
        m.put("rejections", null);
        m.put("scenarioPvTrades", null);
        m.put("excluded", 0);
        m.put("positionRules", svc.loader().rules().toString());
        List<String> warnings = new ArrayList<>(names ? res.warnings() : VarReaderWords.notes(res.warnings()));
        warnings.addAll(com.ash.drishtiplatform.banking.EngineNews.now());
        m.put("warnings", warnings);
        m.put("scenarioSet", dates.isEmpty() ? "" : dates.size() + " scenarios · " + dates.get(0) + " .. " + dates.get(dates.size() - 1));
        ranks(m, l, f.k(), f.esCount(), f.scenarios());
        m.put("components", "Euler on the " + svc.props().componentWindow() + " scenarios around the VaR rank"
                + (svc.props().componentScaleToVar() ? ", scaled to add up to the VaR" : ""));
        m.put("view", VarViews.view(svc.access() == null || svc.access().seesAll(f.who()), false));
        m.put("input", NOT_READ);
        m.put("membershipHash", MemberDigest.of(res.set(), f.book()::tradeId));
        m.put("loadedMs", null);
        return m;
    }

    /** The 12-week average of a node's official stressed records, or the sentence that says why there is none (as in-tree). */
    Map<String, Object> stressAverage(Facts f) {
        int weeks = svc.props().stress().averageWeeks();
        String node = f.res().node();
        if (node == null) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("weeks", weeks);
            m.put("average", null);
            m.put("note", "the " + weeks + "-week average is kept for the hierarchies' nodes (their official records)");
            return m;
        }
        Map<String, Object> m = svc.official().stressAverage(node, f.date(), weeks);
        if (!f.lens().equals(svc.props().defaultLens().withStressed(true))) {
            m.put("lens", "the official records' stressed VaR is " + svc.props().defaultLens().withStressed(true).label() + " at "
                    + VarLens.pct(svc.props().confidence()));
        }
        return m;
    }

    /** The tree's lens block as the in-tree tree writes it. */
    Map<String, Object> treeLens(VarLens l) {
        Map<String, Object> ln = new LinkedHashMap<>();
        ln.put("horizon", l.horizon());
        ln.put("method", l.methodName());
        ln.put("label", l.label());
        ln.put("confidence", l.confidence());
        ln.put("esConfidence", l.esConfidence());
        ln.put("set", l.set());
        return ln;
    }

    /** The tree's {@code limitsNoPositions}: the var-limit rows of the hierarchy's nodes with no positions on the date. */
    List<Map<String, Object>> limitsNoPositions(LocalDate date, String hierarchy) {
        List<Map<String, Object>> idle = new ArrayList<>();
        svc.loader().limitsWithoutNodes(date).noPositions().forEach((id, hh) -> {
            if (hh.equals(hierarchy)) {
                idle.add(Map.of("id", id, "status", "limit, no positions"));
            }
        });
        return idle;
    }
}
