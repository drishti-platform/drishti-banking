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
import com.ash.drishtiplatform.quant.var.Backtest;
import com.ash.drishtiplatform.banking.official.EngineVersions;
import com.ash.drishtiplatform.banking.compute.var.VarBook;
import com.ash.drishtiplatform.quant.var.VarCalc;
import com.ash.drishtiplatform.framework.identity.content.ContentDocs;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.locks.ReentrantLock;

/**
 * The official end-of-day captures (VAR_GUIDE.md section 19): when a date's inputs are complete, every node of every hierarchy (MGMT and
 * LEGAL) is captured by the server as the official record: the node's VaR, ES, components, worst scenarios and vector, its hypothetical
 * P&amp;L and backtest over the official history, the inputs' versions and batch ids, and the membership the position rules derived
 * (recorded once per date). The node history of the explorer reads these records; the same figures are published to
 * {@code risk-results/var-official} for other systems ({@link VarPublisher}).
 *
 * <p>In every reporting currency of {@code drishti.var.official.currencies} (2.9.4): USD always, first, and the only one published; each
 * other currency is captured the same way from the date's book in that currency, kept in the content store under its own records.
 *
 * <p>When the date has a stress scenario set (VAR_GUIDE.md section 18.8), the USD record carries each node's <b>stressed VaR and ES</b>
 * beside its VaR and ES ({@code svar}, {@code ses}; published as {@code SVAR}, {@code SES} and {@code STRESS_SET_ID}), at the same
 * configured horizon and confidences; a date without one records none and says why ({@code stressNote}), never a zero.
 *
 * <p>Idempotent: a date already captured from the same inputs is not captured again; a restated date (an input's version or batch
 * changed) is captured anew with the next result version, the earlier captures kept. One capture runs at a time (a lock, never
 * {@code synchronized}: it reads the lake and writes the content store and the published table).
 */
final class VarOfficial implements AutoCloseable {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(VarOfficial.class);
    /** The components an official capture keeps (the largest by component VaR); every member is in the date's membership record. */
    private static final int COMPONENTS = 50;
    private final VarService svc;
    private final VarViews views;
    private final VarPublisher publisher;
    /** One capture at a time, off the request and the load threads. */
    private final ExecutorService runner;
    private final ReentrantLock lock = new ReentrantLock();
    /** The backtest's confidences (drishti.regulatory.backtesting.confidences): each other than the official one kept as {@code varAt}. */
    private volatile List<Double> backtestConfidences = List.of(0.975);

    /** The confidences each node's record also keeps a VaR at, for the regulatory backtest (VAR_GUIDE.md section 18.11). */
    VarOfficial backtestConfidences(List<Double> confidences) {
        this.backtestConfidences = confidences == null ? List.of() : List.copyOf(confidences);
        return this;
    }

    /** Run after each commit to the published tables: the results connectors that read them are tried at once (a fresh lake has no tables
     * until the first capture, and a connector that found none waits for its back-off). */
    private volatile java.util.function.Consumer<String> published = kind -> { };

    /** See {@link #published}: told the kind (the table's name) a commit went to, {@code var-official} or {@code var-official-synthetic}. */
    void onPublished(java.util.function.Consumer<String> r) {
        this.published = r == null ? kind -> { } : r;
    }

    /** The kernel's data quality (kernel API 1.2): a data hold on an input of the date stops the publish; none: always publishable. */
    private volatile java.util.function.Supplier<com.ash.drishtiplatform.api.kernel.quality.Quality> quality =
            () -> com.ash.drishtiplatform.api.kernel.quality.Quality.NONE;

    void quality(java.util.function.Supplier<com.ash.drishtiplatform.api.kernel.quality.Quality> q) {
        this.quality = q;
    }

    /**
     * True when no input of the date is under a data hold (or still being checked): the record is captured either way; only the publish to
     * the official table waits. A refusal is said in the index ({@code published}) and the audit log; the publish is made by the next
     * capture of the date once the hold is released.
     */
    private boolean publishable(LocalDate date, Map<String, Object> index) {
        java.util.List<String> inputs = new java.util.ArrayList<>(svc.props().kinds().inputs());
        inputs.add("trade");
        try {
            quality.get().requirePublishable(inputs, date);
            return true;
        } catch (com.ash.drishtiplatform.api.kernel.services.Kernel.Refused r) {
            index.put("published", "not published: " + r.say());
            svc.audit(VarOfficialStore.OWNER, "var-official-publish-refused", date.toString(), r.say());
            LOG.warn("the official VaR results of {} are not published: {}", date, r.say());
            return false;
        }
    }

    /**
     * The morning run's intake as a data quality finding of the vector kind (DATA_QUALITY.md, "What an engine reports"): the rows left out
     * as unusable against the rows read; a warn, never a hold (a site holds on it in its override). Counts only: no trade id.
     */
    private void intakeFinding(LocalDate date, VarIntake.Summary intake, long trades) {
        int left = intake.rejectedOfRun();
        try {
            quality.get().report(new com.ash.drishtiplatform.api.kernel.quality.Finding(svc.props().kinds().vector(), date, "var-intake", "warn",
                    trades + left, left, left == 0 ? "every row of the morning run is usable" : left + " of " + (trades + left)
                    + " rows of the morning run cannot be used (wrong length, NaN, another currency or a failed price) and are left out of the figures",
                    List.of()));
        } catch (RuntimeException e) {
            LOG.warn("the VaR intake of {} could not be reported to data quality: {}", date, e.getMessage());
        }
    }

    VarOfficial(VarService svc, VarViews views, VarPublisher publisher, com.ash.drishtiplatform.api.kernel.services.ModuleExecutors executors) {
        this.runner = executors.pool("var-official", 1);
        this.svc = svc;
        this.views = views;
        this.publisher = publisher;
    }

    /**
     * i9a step 10 (V13, F2): the market-risk engine's path. On {@code drishti.module.banking.var.route} engine every figure of a node's
     * official record is the engine's, asked as the server ({@link EngineVectors#SYSTEM}, every row): VaR and ES, limit use, the sum of
     * the parts and the diversification (its headline), the 1-day vector with its rank and ES count (the same rank rule), the hypothetical
     * P&amp;L, the VaR at the backtest's other confidences, the components and the worst scenarios (its contributions and path); the words
     * (confidences, horizon, limit, provenance) are the host's, read as in-tree. The stressed figures stay in-tree until the engine takes
     * lens parameters (E1). So the published record is the engine's and the engine's history reads back what it answered.
     */
    private VarEnginePath engine;
    private EngineVectors vectors;

    VarOfficial engine(VarEnginePath e) {
        this.engine = e;
        this.vectors = new EngineVectors(e);
        return this;
    }

    private boolean onEngine(LocalDate date) {
        return vectors != null && vectors.on(null, date);
    }

    /** A node's figures from the engine for its official record (see {@link #engine}). */
    private record EngineCapture(Map<String, Object> head, Map<String, Object> path, Map<String, Object> contributions, double[] vector,
            double var, VarCalc.Measures measures) {}

    private EngineCapture engineCapture(VarService.Scoped s, String scope, LocalDate date, String ccy) {
        EngineVectors.Figures f = vectors.figures(EngineVectors.SYSTEM, s);
        Map<String, Object> head = engine.headline(EngineVectors.SYSTEM, scope, date, ccy, (String) null);
        Map<String, Object> path = engine.path(EngineVectors.SYSTEM, scope, date, 0, 25, ccy);
        Map<String, Object> contrib = engine.contributions(EngineVectors.SYSTEM, scope, date, ccy);
        return new EngineCapture(head, path, contrib, f.pnl(), f.var(), svc.calc().measures(f.pnl()));
    }

    /** How long the capture at start waits for the lake's connectors to come up (they start a moment after the server). */
    static final java.time.Duration START_WAIT = java.time.Duration.ofMinutes(10);
    private static final long START_RETRY_MS = 5_000;

    /**
     * Captures a date in the background (the newest one at start). While no date is readable yet (the connectors are still coming up)
     * or the capture fails, it tries again every few seconds, for {@link #START_WAIT}; then the failure is logged and the next data-load
     * signal captures the date instead.
     */
    /** Runs {@code work} on the capture's own thread once what is queued there (the capture at start) is done. */
    void then(Runnable work) {
        runner.execute(() -> {
            try (com.ash.drishtiplatform.api.hot.HotScope s = com.ash.drishtiplatform.api.hot.HotScope.open("var-official")) {          // one unit of work, one reader scope (i12 H8-4)
                work.run();
            }
        });
    }

    void later(java.util.function.Supplier<java.time.LocalDate> date) {
        runner.execute(() -> {
            long until = System.nanoTime() + START_WAIT.toNanos();
            String last = "no business date with P&L vectors yet";
            while (System.nanoTime() < until && !Thread.currentThread().isInterrupted()) {
                try (com.ash.drishtiplatform.api.hot.HotScope s = com.ash.drishtiplatform.api.hot.HotScope.open("var-official at start")) {     // one attempt, one reader scope (i12 H8-4)
                    LocalDate d = date.get();
                    if (d != null) {
                        if (!svc.loader().tier().startWorkHere(d, java.time.Duration.ofNanos(Math.max(0, until - System.nanoTime())))) {
                            LOG.info("official VaR capture of {} at start: left to the Drishti*net member that builds the date ahead", d);
                            return;
                        }
                        if (svc.props().official().currencies().stream().anyMatch(c -> svc.official().index(d, c).isEmpty())) {
                            LOG.info("official VaR capture of {}: {}", d, settle(d));
                        }
                        return;
                    }
                } catch (RuntimeException e) {
                    last = e.getMessage();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                try {
                    Thread.sleep(START_RETRY_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            LOG.warn("the official VaR capture at start did not run: {}", last);
        });
    }

    @Override
    public void close() {
        runner.shutdownNow();
    }

    /**
     * The data-load signal of a kind on a date (VAR_GUIDE.md section 23.1 Q5, decided): an input of the engine (vectors, scenario set,
     * hierarchy, portfolios, or the trades positions come from) reloads that date, then the date is captured officially in the
     * background. Other kinds do nothing.
     */
    void onLoad(String kind, LocalDate date) {
        VarProperties p = svc.props();
        if (!p.enabled() || date == null || !(p.kinds().inputs().contains(kind) || "trade".equals(kind))) {
            return;
        }
        if (kind.equals(p.kinds().vector()) || kind.equals(p.kinds().scenarioPv())) {
            // a trades' input on a loaded date: its new intraday batches applied in place, no reload, no official capture (the
            // official records are the morning run's, VAR_GUIDE.md section 8.4); a full run reloads and captures as before. Which route
            // answers the date is settled first: no figure of the engine's morning run is given once an update has arrived
            if (engine != null) {
                engine.arrived(date);
            }
            VarService.IntradayResult r = svc.intraday(date);
            if (!r.status().equals("reload") && !r.status().equals("not loaded")) {
                LOG.info("VaR: the data-load signal of {} on {}: intraday {} ({} updates, batches {})", kind, date, r.status(), r.updates(), r.batches());
                return;
            }
            if (r.status().equals("reload")) {
                svc.audit(VarOfficialStore.OWNER, "var-reload", date.toString(), "the data-load signal of " + kind + ": a full run");
                runCapture(date, p);
                return;
            }
        }
        svc.reload(date);
        svc.audit(VarOfficialStore.OWNER, "var-reload", date.toString(), "the data-load signal of " + kind);
        runCapture(date, p);
    }

    /**
     * A date of an input kind deleted from the lake ({@code lake delete}, VAR_GUIDE.md section 15.8): the date is dropped from the engine
     * (its book, hot file, reporting currencies and cached answers), never captured; the next request reads the lake as it is now. Its
     * official records stay as history.
     */
    void onDeleted(String kind, LocalDate date) {
        VarProperties p = svc.props();
        if (!p.enabled() || date == null || !(p.kinds().inputs().contains(kind) || "trade".equals(kind))) {
            return;
        }
        svc.reload(date);
        svc.audit(VarOfficialStore.OWNER, "var-reload", date.toString(), kind + " of the date was deleted from the lake");
    }

    /** Per date, why its record was not made in the background: shown in Admin, Health until a capture of the date is made. */
    private final Map<LocalDate, String> notMade = new java.util.concurrent.ConcurrentSkipListMap<>();

    Map<String, String> notMade() {
        Map<String, String> out = new LinkedHashMap<>();
        notMade.forEach((d, why) -> out.put(d.toString(), why));
        return out;
    }

    /** A capture in the background: tried again while a load runs; one given up is in Admin, Health, the audit log and the server log. */
    private Map<String, Object> settle(LocalDate date) {
        Map<String, Object> out = EngineVersions.settled(() -> capture(date));
        if (Boolean.TRUE.equals(out.get(EngineVersions.RETRY))) {
            String why = out.get("reason") + "; capture it again once the load has ended";
            notMade.put(date, why);
            svc.audit(VarOfficialStore.OWNER, "var-official-not-made", date.toString(), why);
            LOG.warn("the official VaR capture of {} was not made: {}", date, why);
        }
        return out;
    }

    private void runCapture(LocalDate date, VarProperties p) {
        if (p.official().enabled()) {
            runner.execute(() -> {                                     // after the reload: the date is read again from the lake
                try (com.ash.drishtiplatform.api.hot.HotScope s = com.ash.drishtiplatform.api.hot.HotScope.open("var-official " + date)) {
                    settle(date);
                } catch (RuntimeException e) {
                    LOG.warn("the official VaR capture of {} failed: {}", date, e.getMessage());
                }
            });
        }
    }

    /** Captures the date officially when its inputs are complete and not yet captured from these inputs; says what it did. */
    Map<String, Object> capture(LocalDate date) {
        lock.lock();
        try {
            return made(date, svc.morningOnly(() -> captureNow(date)));   // the morning run alone: never the intraday layer
        } finally {
            lock.unlock();
            try {
                svc.pins().afterOfficial();                            // the pinned dates made ready after the record (section 26.8)
            } catch (RuntimeException e) {
                LOG.info("VaR: the pinned dates were not checked: {}", e.getMessage());
            }
        }
    }

    private Map<String, Object> made(LocalDate date, Map<String, Object> out) {
        if (!Boolean.TRUE.equals(out.get(EngineVersions.RETRY))) {
            notMade.remove(date);
        }
        return out;
    }

    private Map<String, Object> captureNow(LocalDate date) {
        Map<String, Object> out = captureIn(date, VarDate.USD);
        List<String> others = svc.props().official().currencies().stream().filter(c -> !c.equals(VarDate.USD)).toList();
        if (!others.isEmpty() && !"skipped".equals(out.get("status"))) {
            Map<String, Object> more = new LinkedHashMap<>();
            for (String c : others) {
                try {
                    more.put(c, captureIn(date, c));
                } catch (RuntimeException e) {
                    more.put(c, Map.of("status", "skipped", "reason", String.valueOf(e.getMessage())));
                    LOG.warn("the official VaR capture of {} in {} failed: {}", date, c, e.getMessage());
                }
            }
            out.put("currencies", more);
        }
        return out;
    }

    /** One currency's official capture of the date (USD: the record of section 19, published; another: kept beside it). */
    private Map<String, Object> captureIn(LocalDate date, String ccy) {
        Map<String, Object> out = VarEnginePath.routed(() -> captureOnce(date, ccy));
        if (Boolean.TRUE.equals(out.get(EngineVersions.RETRY))) {
            svc.reload(date);                                          // the book behind the trade list is read again from the lake as it is now
            out = VarEnginePath.routed(() -> captureOnce(date, ccy));
        }
        return out;
    }

    /**
     * One try: every figure is computed first, then the versions the engine's answers were computed from are compared with the versions of the
     * book the trade list comes from, and only a record of one state of the lake is written; else nothing is ({@link EngineVersions#refuse}).
     */
    private Map<String, Object> captureOnce(LocalDate date, String ccy) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("businessDate", date.toString());
        out.put("currency", ccy);
        VarDate d;
        try {
            d = svc.date(date, ccy);
        } catch (DrishtiException e) {
            out.put("status", "skipped");
            out.put("reason", e.getMessage());
            return out;
        }
        if (!d.date().equals(date) || !d.warnings().isEmpty()) {
            out.put("status", "skipped");
            out.put("reason", d.warnings().isEmpty() ? "no P&L vectors of " + date : String.join("; ", d.warnings()));
            return out;
        }
        VarBook b = d.book();
        if (b.tradeCount() == 0 || b.nodes().isEmpty()) {
            out.put("status", "skipped");
            out.put("reason", "incomplete: " + b.tradeCount() + " trades valued, " + b.nodes().size() + " hierarchy nodes");
            return out;
        }
        VarOfficialStore store = svc.official();
        Map<String, Object> inputs = d.inputs();
        Map<String, Object> prev = store.index(date, ccy).orElse(null);
        if (prev != null && (same(inputs, prev.get("inputs"), List.of()) || svc.hasIntraday(date) && sameRun(inputs, prev.get("inputs")))) {
            out.put("status", "unchanged");
            out.put("resultVersion", prev.get("resultVersion"));
            return out;
        }
        long version = prev == null ? 1 : ((Number) prev.get("resultVersion")).longValue() + 1;
        String computedAt = Instant.now().toString();
        // stressed VaR beside VaR (VAR_GUIDE.md section 18.8): the USD record, when the date has a stress set
        com.ash.drishtiplatform.quant.var.VarLens stressLens = null;
        String stressSet = null;
        String stressNote = null;
        VarDate stressed = null;
        if (VarDate.USD.equals(ccy) && svc.props().stress().enabled()) {
            try {
                stressed = svc.stressed(date);
                stressSet = stressed.book().scenarioSet();
                stressLens = svc.props().defaultLens().withStressed(true);
            } catch (DrishtiException e) {
                stressNote = e.getMessage();
            }
        }
        // the write-back corrections the figures are computed on: read once for the capture (every node records the same), and refused
        // (DRS-5007) before any figure is computed when they moved after the date was loaded
        Map<String, Object> corrections = VarCorrections.of(svc.loader().router(), d.versions(), date, true);
        String membership = VarOfficialStore.membershipKey(date, version, ccy);
        Map<String, Object> nodes = new LinkedHashMap<>();
        List<Map<String, Object>> rows = new ArrayList<>();
        EngineVersions engineRead = new EngineVersions();
        com.ash.drishtiplatform.quant.var.VarLens lens = stressLens;
        Map<VarBook.Node, Captured> made = engineRead.collect(() -> {
            Map<VarBook.Node, Captured> m = new LinkedHashMap<>();
            for (VarBook.Node n : ordered(b)) {
                m.put(n, node(d, n, version, membership, computedAt, inputs, lens, corrections));
            }
            return m;
        });
        if (engineRead.failed() != null) {
            out.put("status", "skipped");
            out.put("reason", engineRead.failed());
            return out;
        }
        if (onEngine(date)) {
            List<String> unnamed = engineRead.unnamed(d.versions(), List.of(svc.props().kinds().vector(), svc.props().kinds().scenarioPv()));
            if (!unnamed.isEmpty()) {
                return EngineVersions.refuseUnnamed(out, unnamed);
            }
        }
        List<String> differ = new ArrayList<>(engineRead.differ(d.versions()));
        differ.remove(VarMatured.TRADE_KIND);                          // its flags are the host's own, read at the version the record names
        if (stressed != null && !svc.loader().bookStamp(stressed.versions()).equals(svc.loader().bookStamp(d.versions()))) {
            differ.add("the stress set's book");
        }
        if (!differ.isEmpty()) {
            return EngineVersions.refuse(out, differ);
        }
        store.putMembership(date, version, membership(d, version), ccy);
        made.forEach((n, c) -> {
            if (!store.putCapture(String.valueOf(c.capture().get("id")), c.capture())) {
                throw new IllegalStateException("an official capture " + c.capture().get("id") + " exists already");
            }
            nodes.put(n.id(), c.figures());
            rows.add(row(d, n, c.figures(), version, computedAt, inputs));
        });
        Map<String, Object> index = new LinkedHashMap<>();
        index.put("businessDate", date.toString());
        index.put("currency", ccy);
        index.put("fx", VarViews.fxNote(d));
        index.put("resultVersion", version);
        index.put("computedAt", computedAt);
        index.put("contractVersion", VarPublisher.CONTRACT_VERSION);
        index.put("horizon", "1D");                                    // 2.9.7: the official record's horizon and method, named
        index.put("method", null);
        index.put("confidence", svc.props().confidence());
        index.put("esConfidence", svc.props().esConfidence());
        index.put("inputs", inputs);
        if (VarDate.USD.equals(ccy)) {
            index.put("stressSet", stressSet);                         // the stress set the svar figures are of, or null and why
            if (stressNote != null) {
                index.put("stressNote", stressNote);
            }
        }
        Object left = made.values().stream().findFirst().map(c -> c.capture().get("provenance")).orElse(null);
        index.put("failed", left instanceof Map<?, ?> pv ? pv.get("failed") : null);   // the date's trades without a vector, in no figure; null: not read
        // the rows of the date left out because they cannot be used, said as every answer of the figures says it; null: none
        index.put("rowsLeftOut", onEngine(date) ? engineRead.leftOut() : d.intake().rejectedOfRun() == 0 ? null : d.intake().rejectedOfRun()
                + " records of the morning run of " + date + " are left out of the figures: they cannot be used, the first: " + d.intake().firstOfRun());
        if (!onEngine(date)) {
            intakeFinding(date, d.intake(), b.tradeCount());
        }
        index.put("positionRules", d.intake().rules());
        index.put("membership", membership);
        index.put("nodes", nodes);
        if (!VarDate.USD.equals(ccy)) {
            index.put("published", "not published: the published table holds the USD record (the content store keeps " + ccy + ")");
        } else if (svc.props().official().publish() && publisher.where() != null && publishable(date, index)) {
            try {
                long v = publisher.publish(date, rows);
                index.put("published", com.ash.drishtiplatform.banking.official.OfficialSink.FOLDER + "/" + VarPublisher.TABLE + " (" + publisher.describe(v) + ")");   // never the server's own folder
                published.accept(VarPublisher.TABLE);
            } catch (java.io.IOException | RuntimeException e) {
                String fmt = publisher.sink().format();
                index.put("publishError", fmt + " table " + publisher.where() + ": " + e.getMessage());
                LOG.warn("the official VaR results of {} could not be published to the {} table {}: {}", date, fmt, publisher.where(), e.getMessage());
            }
        }
        store.putIndex(date, index, ccy);
        svc.audit(VarOfficialStore.OWNER, "var-official", date.toString(), "currency=" + ccy + " resultVersion=" + version + " nodes=" + nodes.size()
                + " trades=" + b.tradeCount() + " inputs=" + inputs);
        out.put("status", version == 1 ? "captured" : "restated");
        out.put("resultVersion", version);
        out.put("nodes", nodes.size());
        out.put("published", VarDate.USD.equals(ccy) && index.containsKey("published"));
        if (index.containsKey("publishError")) {
            out.put("publishError", index.get("publishError"));
        }
        return out;
    }

    /**
     * The same morning run: the inputs alike but for the trades' tables' data versions, which an intraday batch appended to (the batch
     * ids, the scenario set, the hierarchy and the rules the same). An intraday batch never restates an official record.
     */
    private boolean sameRun(Map<String, Object> now, Object before) {
        return same(now, before, List.of(svc.props().kinds().vector(), svc.props().kinds().scenarioPv()));
    }

    /**
     * The same inputs but for {@code without} and the kinds that change no figure (the nodes' names, the trades' maturity flags); a record that
     * does not name the FX history is not compared by it.
     */
    private boolean same(Map<String, Object> now, Object before, List<String> without) {
        if (!(before instanceof Map<?, ?> b)) {
            return false;
        }
        Map<Object, Object> x = new LinkedHashMap<>(now);
        Map<Object, Object> y = new LinkedHashMap<>(b);
        java.util.Set<String> left = new java.util.HashSet<>(svc.loader().wordKinds());
        left.addAll(without);
        if (!y.containsKey(svc.props().kinds().fxSpot())) {
            left.add(svc.props().kinds().fxSpot());
        }
        x.keySet().removeAll(left);
        y.keySet().removeAll(left);
        return x.equals(y);
    }

    /**
     * Publishes the synthetic demo records of a seed (i9a D1, {@link VarSyntheticHistory}) to their own table, {@code var-official-synthetic},
     * never to {@code var-official}, in ONE load: one row per node of each date, as {@link #row} writes an official one, from the record's
     * node figures; then the readers of the kind are told ONCE (the results connector and the market-risk engine's {@code var-history},
     * bound to it on a demo server only): a seed of 259 dates re-prepares its readers once, never 259 times. Returns, per date, where it
     * went, or why it was not published (the records are kept in the store either way).
     */
    Map<LocalDate, String> publishSynthetic(Map<LocalDate, Map<String, Object>> indexes) {
        Map<LocalDate, String> out = new java.util.TreeMap<>();
        if (indexes.isEmpty()) {
            return out;
        }
        if (!svc.props().official().publish() || publisher.where() == null) {
            indexes.keySet().forEach(d -> out.put(d, "not published: drishti.var.official.publish is off or has no root"));
            return out;
        }
        Map<LocalDate, List<Map<String, Object>>> rows = new java.util.TreeMap<>();
        indexes.forEach((d, index) -> rows.put(d, syntheticRows(index)));
        try {
            java.util.SortedMap<LocalDate, Long> versions = publisher.publishSynthetic(rows);
            published.accept(VarPublisher.SYNTHETIC_TABLE);
            versions.forEach((d, v) -> out.put(d, publisher.describeSynthetic(v)));
        } catch (java.io.IOException | RuntimeException x) {
            LOG.warn("the synthetic demo records of {} date(s) could not be published to {}: {}", indexes.size(), VarPublisher.SYNTHETIC_TABLE,
                    x.getMessage());
            indexes.keySet().forEach(d -> out.put(d, "not published: " + x.getMessage()));
        }
        return out;
    }

    /** The server's verdict on a published limit use, so that no reader of the record judges it again. */
    private String limitStatus(Object use) {
        return use instanceof Number n ? views.limits().status(n.doubleValue()) : null;
    }

    /** One synthetic record's rows: a node each. */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> syntheticRows(Map<String, Object> index) {
        Map<String, Map<String, Object>> nodes = (Map<String, Map<String, Object>>) index.get("nodes");
        Map<String, Object> inputs = index.get("inputs") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        long version = ((Number) index.getOrDefault("resultVersion", 1)).longValue();
        String computedAt = String.valueOf(index.get("computedAt"));
        String set = index.get("scenarioSet") == null ? null : String.valueOf(index.get("scenarioSet"));
        long window = index.get("scenarioWindow") instanceof Number w ? w.longValue() : VarSyntheticHistory.WINDOW;
        List<Map<String, Object>> rows = new ArrayList<>(nodes.size());
        for (Map.Entry<String, Map<String, Object>> e : nodes.entrySet()) {
            Map<String, Object> f = e.getValue();
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("HIERARCHY", f.get("hierarchy"));
            r.put("NODE_ID", e.getKey());
            r.put("NODE_NAME", f.get("name"));
            r.put("PARENT_ID", f.get("parent"));
            r.put("LEVEL", f.get("level"));
            r.put("CAPTURE_ID", null);                                  // a synthetic record has no capture
            r.put("RESULT_VERSION", version);
            try {
                r.put("INPUT_VERSIONS", ContentDocs.JSON.writeValueAsString(inputs));
            } catch (com.fasterxml.jackson.core.JsonProcessingException x) {
                r.put("INPUT_VERSIONS", String.valueOf(inputs));
            }
            r.put("COMPUTED_AT", computedAt);
            r.put("VAR", f.get("var"));
            r.put("ES", f.get("es"));
            r.put("CONFIDENCE", index.get("confidence"));
            r.put("ES_CONFIDENCE", index.get("esConfidence"));
            r.put("HORIZON", "1D");
            r.put("METHOD", null);
            r.put("SVAR", f.get("svar"));
            r.put("SES", f.get("ses"));
            r.put("STRESS_SET_ID", f.get("svar") == null ? null : index.get("stressSet"));
            Map.Entry<?, ?> other = f.get("varAt") instanceof Map<?, ?> va && !va.isEmpty() ? va.entrySet().iterator().next() : null;
            r.put("BACKTEST_CONFIDENCE", other == null ? null : Double.valueOf(String.valueOf(other.getKey())));
            r.put("BACKTEST_VAR", other == null ? null : other.getValue());
            r.put("SCENARIO_SET_ID", set);
            r.put("SCENARIO_WINDOW", window);
            r.put("STANDALONE_SUM", null);
            r.put("DIVERSIFICATION", null);
            r.put("HYPO_PNL", f.get("hypoPnl"));
            r.put("LIMIT", f.get("limit"));
            r.put("LIMIT_USE", f.get("limitUse"));
            r.put("LIMIT_APPLIED", f.get("limitApplied"));
            r.put("LIMIT_STATUS", limitStatus(f.get("limitUse")));
            r.put("TRADE_COUNT", f.get("trades"));
            r.put("POSITION_COUNT", f.get("positions"));
            r.put("EXCEPTIONS_250", null);
            r.put("TRAFFIC_LIGHT", null);
            rows.add(r);
        }
        return rows;
    }

    /** Every node, hierarchy by hierarchy, parents before children. */
    private static List<VarBook.Node> ordered(VarBook b) {
        List<VarBook.Node> out = new ArrayList<>();
        b.nodes().values().stream().filter(n -> n.parent() == null).sorted(Comparator.comparing(VarBook.Node::hierarchy))
                .forEach(root -> walk(b, root, out));
        return out;
    }

    private static void walk(VarBook b, VarBook.Node n, List<VarBook.Node> out) {
        out.add(n);
        for (String c : n.children()) {
            VarBook.Node cn = b.node(c);
            if (cn != null) {
                walk(b, cn, out);
            }
        }
    }

    /** A node's official capture, not yet written, and its figures for the date's record. */
    private record Captured(Map<String, Object> capture, Map<String, Object> figures) {}

    private Captured node(VarDate d, VarBook.Node n, long version, String membership, String computedAt, Map<String, Object> inputs,
            com.ash.drishtiplatform.quant.var.VarLens stressLens, Map<String, Object> corrections) {
        LocalDate date = d.date();
        String ccy = d.currency();
        String scope = "NODE:" + n.id();
        VarService.Scoped s = svc.scoped(null, scope, date, ccy);
        Map<String, Object> head = views.headline(null, scope, date, ccy);      // the words (and, in-tree, the figures)
        EngineCapture ec = onEngine(date) ? engineCapture(s, scope, date, ccy) : null;
        Map<String, Object> figures = head;
        if (ec != null) {                                              // the record's figures the engine's (i9a step 10)
            figures = new LinkedHashMap<>(head);
            for (String k : List.of("var", "es", "limitUse", "sumStandalone", "diversification")) {
                figures.put(k, ec.head().get(k));
            }
            figures.put("k", ec.measures().k());
            figures.put("esCount", ec.measures().esCount());
        }
        Map<String, Object> contrib = ec != null ? ec.contributions() : views.contributions(null, scope, date, "child", null, ccy);
        Map<String, Object> path = ec != null ? ec.path() : views.path(null, scope, date, 0, 25, ccy);
        double[] oneDay = ec != null ? ec.vector() : s.vector();
        double hypo = oneDay.length == 0 ? 0 : oneDay[oneDay.length - 1];
        // the backtest over the official history up to the day before, and today
        VarOfficialStore.NodeHistory h = svc.official().history(n.id(), date.minusDays(1), svc.props().historyDays() - 1, ccy);
        int k = h.dates().length;
        double[] var = java.util.Arrays.copyOf(h.var(), k + 1);
        double[] pnl = java.util.Arrays.copyOf(h.hypo(), k + 1);
        var[k] = ec != null ? ec.var() : s.measures().var();
        pnl[k] = hypo;
        Backtest bt = Backtest.of(pnl, var, svc.props().confidence());
        String id = "CAP-" + date.toString().replace("-", "") + "-" + ContentDocs.next(svc.official().docs().store(), "var/captures-seq");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) contrib.getOrDefault("rows", List.of());
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("id", id);
        c.put("official", true);
        c.put("resultVersion", version);
        c.put("scope", scope);
        c.put("canonical", s.res().canonical());
        c.put("node", n.id());
        c.put("label", n.name());
        c.put("kind", "node");
        c.put("businessDate", date.toString());
        c.put("currency", ccy);
        c.put("capturedAt", computedAt);
        c.put("owner", VarOfficialStore.OWNER);
        c.put("sharedWith", List.of());
        c.put("note", "official end of day");
        for (String f : List.of("var", "es", "k", "esCount", "confidence", "esConfidence", "horizon", "method", "limit", "limitApplied", "sumStandalone",
                "diversification")) {
            c.put(f, figures.get(f));
        }
        c.put("hypoPnl", Math.round(hypo));
        VarService.Scoped st = stressLens == null ? null : svc.scoped(null, scope, date, ccy, stressLens);
        if (st != null) {                                              // stressed VaR and ES of the node, on the date's stress set
            c.put("svar", st.measures().var());
            c.put("ses", st.measures().es());
            c.put("stressSet", st.date().book().scenarioSet());
        }
        c.put("components", rows.subList(0, Math.min(rows.size(), COMPONENTS)));
        c.put("componentsBy", contrib.get("by"));
        c.put("componentCount", rows.size());
        c.put("worst", path.get("worst"));
        long[] vector = new long[oneDay.length];
        for (int j = 0; j < vector.length; j++) {
            vector[j] = Math.round(oneDay[j]);
        }
        c.put("vector", vector);
        c.put("scenarioSet", d.book().scenarioSet());
        c.put("membership", membership);
        c.put("memberCount", s.set().size());
        c.put("membershipHash", MemberDigest.of(s.set(), s.date().book()::tradeId));
        c.put("dataVersion", d.version());
        c.put("inputs", inputs);
        if (!corrections.isEmpty()) {                                  // the write-back corrections the official figures were computed on
            c.put("corrections", corrections);
        }
        c.put("provenance", head.get("provenance"));
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("captureId", id);
        f.put("currency", ccy);
        f.put("hierarchy", n.hierarchy());
        f.put("level", n.level());
        f.put("name", n.name());
        f.put("parent", n.parent());
        f.put("var", figures.get("var"));
        f.put("es", figures.get("es"));
        f.put("hypoPnl", Math.round(hypo));
        f.put("limit", head.get("limit"));
        f.put("limitApplied", head.get("limitApplied"));                // standing or temporary: which limit the figure was held to
        f.put("limitUse", figures.get("limitUse"));
        f.put("sumStandalone", figures.get("sumStandalone"));
        f.put("diversification", figures.get("diversification"));
        f.put("trades", s.set().size());
        f.put("positions", ((Map<?, ?>) head.get("provenance")).get("positions"));
        f.put("exceptions250", bt.exceptions());
        f.put("light", bt.light());
        Map<String, Object> varAt = new LinkedHashMap<>();                // the backtest's other confidences, from the same vector
        for (double q : backtestConfidences) {
            if (Math.abs(q - svc.props().confidence()) > 1e-9) {
                com.ash.drishtiplatform.quant.var.VarLens at = com.ash.drishtiplatform.quant.var.VarLens.oneDay(q, svc.props().esConfidence());
                varAt.put(String.valueOf(q), ec != null ? at.measures(svc.calc(), oneDay, at.apply(oneDay)).var()   // the engine's vector
                        : svc.scoped(null, scope, date, ccy, at).measures().var());
            }
        }
        if (!varAt.isEmpty()) {
            f.put("varAt", varAt);
        }
        if (st != null) {
            f.put("svar", st.measures().var());
            f.put("ses", st.measures().es());
            f.put("stressSet", st.date().book().scenarioSet());
        }
        return new Captured(c, f);
    }

    /** The published row of a node (VAR_GUIDE.md section 19). */
    private Map<String, Object> row(VarDate d, VarBook.Node n, Map<String, Object> f, long version, String computedAt, Map<String, Object> inputs) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("HIERARCHY", n.hierarchy());
        r.put("NODE_ID", n.id());
        r.put("NODE_NAME", n.name());
        r.put("PARENT_ID", n.parent());
        r.put("LEVEL", n.level());
        r.put("CAPTURE_ID", f.get("captureId"));
        r.put("RESULT_VERSION", version);
        try {
            r.put("INPUT_VERSIONS", ContentDocs.JSON.writeValueAsString(inputs));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            r.put("INPUT_VERSIONS", String.valueOf(inputs));
        }
        r.put("COMPUTED_AT", computedAt);
        r.put("CONTRACT_VERSION", VarPublisher.CONTRACT_VERSION);
        r.put("VAR", f.get("var"));
        r.put("ES", f.get("es"));
        r.put("CONFIDENCE", svc.props().confidence());
        r.put("ES_CONFIDENCE", svc.props().esConfidence());
        r.put("HORIZON", "1D");                                         // 2.9.7: official records are 1-day; a 10-day one would say 10D
        r.put("METHOD", null);                                          // and its method (SQRT10, SUM; FULL for a full revaluation)
        r.put("SVAR", f.get("svar"));                                   // stressed VaR and ES on the date's stress set (null: none)
        r.put("SES", f.get("ses"));
        r.put("STRESS_SET_ID", f.get("stressSet"));
        Map.Entry<?, ?> other = f.get("varAt") instanceof Map<?, ?> m && !m.isEmpty() ? m.entrySet().iterator().next() : null;
        r.put("BACKTEST_CONFIDENCE", other == null ? null : Double.valueOf(String.valueOf(other.getKey())));   // contract 1.6: the backtest's
        r.put("BACKTEST_VAR", other == null ? null : other.getValue());                                   // other confidence and its VaR
        r.put("SCENARIO_SET_ID", d.book().scenarioSet());
        r.put("SCENARIO_WINDOW", (long) d.book().width());             // the newest N scenarios used (drishti.module.banking.var.window)
        r.put("STANDALONE_SUM", f.get("sumStandalone"));
        r.put("DIVERSIFICATION", f.get("diversification"));
        r.put("HYPO_PNL", f.get("hypoPnl"));
        r.put("LIMIT", f.get("limit"));
        r.put("LIMIT_USE", f.get("limitUse"));
        r.put("LIMIT_APPLIED", f.get("limitApplied"));
        r.put("LIMIT_STATUS", limitStatus(f.get("limitUse")));
        r.put("TRADE_COUNT", f.get("trades"));
        r.put("POSITION_COUNT", f.get("positions"));
        r.put("EXCEPTIONS_250", f.get("exceptions250"));
        r.put("TRAFFIC_LIGHT", f.get("light"));
        return r;
    }

    /** The date's positions and their trades by book, and each node's books: what the rules derived, kept so it can be derived again. */
    private static Map<String, Object> membership(VarDate d, long version) {
        VarBook b = d.book();
        Map<String, Map<String, List<String>>> books = new LinkedHashMap<>();
        for (int p = 0; p < b.positionCount(); p++) {
            String book = String.valueOf(b.positions().text("TT_BOOK", p));
            List<String> trades = new ArrayList<>();
            for (int o = b.positionFrom(p); o < b.positionTo(p); o++) {
                trades.add(b.tradeId(o));
            }
            books.computeIfAbsent(book, x -> new LinkedHashMap<>()).put(b.positionId(p), trades);
        }
        Map<String, List<String>> nodes = new LinkedHashMap<>();
        b.nodes().forEach((id, n) -> nodes.put(id, n.books()));
        // the cells a column hierarchy's nodes list (2.9.5): each its book, its values and its positions (a position is in one cell)
        Map<String, Map<String, Object>> cells = new LinkedHashMap<>();
        if (!b.cellColumns().isEmpty()) {
            List<String> cols = b.trades().textColumns();
            for (int p = 0; p < b.positionCount(); p++) {
                if (b.positionTo(p) <= b.positionFrom(p)) {
                    continue;
                }
                String[] t = b.trades().textsOf(b.positionFrom(p));
                String cell = b.cellOf(t);
                Map<String, Object> c = cells.computeIfAbsent(cell, x -> {
                    Map<String, Object> e = new LinkedHashMap<>();
                    e.put("book", t[cols.indexOf("TT_BOOK")]);
                    Map<String, String> values = new LinkedHashMap<>();
                    b.cellColumns().forEach(col -> values.put(col, t[cols.indexOf(col)]));
                    e.put("values", values);
                    e.put("positions", new ArrayList<String>());
                    return e;
                });
                @SuppressWarnings("unchecked")
                List<String> ps = (List<String>) c.get("positions");
                ps.add(b.positionId(p));
            }
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("businessDate", d.date().toString());
        m.put("resultVersion", version);
        m.put("positionRules", d.intake().rules());
        m.put("positionRulesDigest", d.intake().rulesDigest());
        m.put("trades", b.tradeCount());
        m.put("positions", b.positionCount());
        m.put("books", books);
        m.put("nodes", nodes);
        if (!cells.isEmpty()) {
            m.put("cells", cells);
        }
        return m;
    }
}
