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
import com.ash.drishtiplatform.banking.compute.var.ScopeExpr;
import com.ash.drishtiplatform.banking.compute.var.ScopeResolver;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import com.ash.drishtiplatform.api.kernel.services.EngineTable;
import com.ash.drishtiplatform.api.kernel.services.Engines;
import com.ash.drishtiplatform.api.kernel.services.Kernel;
import com.ash.drishtiplatform.framework.compute.vector.OrdinalSet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;

/** The one place a VaR route asks the market-risk engine: the collaborators, the ask, the rows read from an answer, the request parameters, the scope index and resolver, and the small value helpers. Base of the VarEngine* chain (Ask, Parametric, Headline, History, WhatIf, Path); VarEnginePath is the one bean. */
abstract class VarEngineAsk {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(VarEngineAsk.class);

    /** The engine's id (config/engines/market-risk.yaml). */
    public static final String ENGINE = "market-risk";

    // the collaborators, each resolved once at first use (a bean lookup per ask or per tree row cost more than the ask itself); a
    // collaborator not made (yet) is looked up again on the next use
    final org.springframework.util.function.SingletonSupplier<Engines> engines;
    final Environment env;
    /** The saved and system baskets and captures (Drishti's, kept); the in-tree engine half is not asked for a figure. */
    final org.springframework.util.function.SingletonSupplier<VarService> service;

    /** The limit status words (within, near, breach) of a use: the banking module's configured rule. */
    final org.springframework.util.function.SingletonSupplier<com.ash.drishtiplatform.banking.RiskLimits> limits;

    /** The temporary limit in force for a node or system basket on a date; null when the standing limit binds. */
    final TemporaryLimits.Applied temporary(java.time.LocalDate date, String id) {
        VarService svc = service.get();
        return svc == null ? null : svc.loader().temporary().on(date, id);
    }

    /** The temporary limits in force on a date, by node id. */
    final java.util.Map<String, TemporaryLimits.Applied> temporary(java.time.LocalDate date, java.util.List<String> ids) {
        VarService svc = service.get();
        return svc == null ? java.util.Map.of() : svc.loader().temporary().on(date, ids);
    }

    VarEngineAsk(ObjectProvider<Engines> engines, Environment env, ObjectProvider<VarService> service,
            ObjectProvider<com.ash.drishtiplatform.banking.RiskLimits> limits) {
        this.engines = org.springframework.util.function.SingletonSupplier.of(engines::getIfAvailable);
        this.env = env;
        this.service = org.springframework.util.function.SingletonSupplier.of(service::getIfAvailable);
        this.limits = org.springframework.util.function.SingletonSupplier.of(limits::getIfAvailable);
    }

    private ObjectProvider<VarConfiguration.EngineAgrees> agrees;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void agrees(ObjectProvider<VarConfiguration.EngineAgrees> a) {
        this.agrees = a;
    }

    /** Why the engine's figures would not be the ones this site's settings name; null when they are. */
    private String differs() {
        VarConfiguration.EngineAgrees a = agrees == null ? null : agrees.getIfAvailable();
        return a == null ? null : a.differs();
    }

    /** What readiness waits for of the engine (i9a heap A1): its preparation at start or of a new date, in words; null when nothing. */
    public String preparing() {
        Engines e = engines.get();
        return e == null ? null : e.preparing(ENGINE);
    }

    /** Whether the engine runs here (what a consumer's {@code on()} says on the engine path). */
    public boolean running() {
        Engines e = engines.get();
        return e != null && e.running(ENGINE);
    }

    static double num(Object o) {
        return o instanceof Number n ? n.doubleValue() : Double.NaN;
    }

    static Long whole(double x) {
        return Double.isFinite(x) ? Math.round(x) : null;
    }

    static Map<String, Object> scenarioRow(List<String> dates, int j, int rank, double pnl) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("rank", rank);
        m.put("index", j);
        m.put("date", dates.get(j));
        m.put("pnl", VarViews.round(pnl));
        return m;
    }

    static List<Integer> ordinals(com.ash.drishtiplatform.framework.compute.vector.OrdinalSet set) {
        List<Integer> rows = new ArrayList<>(set.size());
        set.forEach(rows::add);
        return rows;
    }

    static double[] doubles(Object list) {
        if (list instanceof double[] d) {
            return d;
        }
        java.util.Collection<?> c = list instanceof java.util.Collection<?> l ? l : List.of();
        double[] out = new double[c.size()];
        int i = 0;
        for (Object o : c) {
            out[i++] = ((Number) o).doubleValue();
        }
        return out;
    }

    static int[] ints(Object list) {
        double[] d = doubles(list);
        int[] out = new int[d.length];
        for (int i = 0; i < d.length; i++) {
            out[i] = (int) d[i];
        }
        return out;
    }


    /** The window a headline's figures are on: the asked one cut to the date's, or the date's (0: the whole set). */
    int window(String window) {
        int dateWindow = dateWindow();
        int asked = window == null || window.isBlank() || window.equalsIgnoreCase("all") ? 0 : Integer.parseInt(window.trim());
        return dateWindow == 0 ? asked : asked == 0 || asked > dateWindow ? dateWindow : asked;
    }


    static Map<String, Object> params(int window, String currency) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("window", window);
        params.put("currency", currency);
        return params;
    }

    /** The date's configured window ({@code drishti.module.banking.var.window}: a number, or {@code all}, 0). */
    int dateWindow() {
        String v = env.getProperty("drishti.module.banking.var.window", "250").trim();
        return v.equalsIgnoreCase("all") ? 0 : Integer.parseInt(v);
    }


    // ------------------------------------------------------------------------------------------------------------- scopes (EN-68)

    /**
     * The engine's index of a date as the host's resolver reads it: one ask of the index outputs (the host's answer cache answers it
     * after the first), shaped once per answer into an {@link EngineScopeBook} kept with the answer in the host's cache (its key carries
     * the inputs' data versions and the caller's visibility: a new load or another viewer's rows is another book, never this one).
     */
    EngineScopeBook index(Principal p, LocalDate date, String currency) {
        VarService svc = service.get();
        if (p != null && p != EngineVectors.SYSTEM && svc != null && svc.access() != null) {
            svc.access().requireVar(p);          // before the engine is asked: a role without VaR is refused in words, never told which dates the lake holds
        }
        // once per request: a route (and the screen's blocks it adds: the parametric figures, the node's name) reads one index of the
        // date, kept on the request (never beyond it, never another person's)
        org.springframework.web.context.request.RequestAttributes request = org.springframework.web.context.request.RequestContextHolder
                .getRequestAttributes();
        String held = "drishti.var.engine-index|" + (p == null ? "" : p.user() + "|" + p.roles()) + "|" + date + "|" + currency;
        if (request != null && request.getAttribute(held, org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST)
                instanceof EngineScopeBook b) {
            return b;
        }
        EngineScopeBook b = indexAsked(p, date, currency);
        if (request != null) {
            request.setAttribute(held, b, org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
        }
        return b;
    }

    /**
     * The date made ready on the engine by the server (the hot window's {@code engine} entry, VAR_GUIDE.md section 26.10): the engine builds the date's
     * book and keeps the headline's index, as the first person would have it built; the server waits for it to the end. A date the server answers
     * itself (intraday updates, a pinned system, a refused load) is left to its own route; the route's marks are a person's ask's to keep or drop.
     */
    void prepareAhead(LocalDate date) {
        Engines e = engines.get();
        if (e == null || !e.running(ENGINE)) {
            throw new IllegalStateException("the engine " + ENGINE + " does not run here: the date is built when a person asks");
        }
        if (differs() != null || ownRoute(date) != null) {
            return;
        }
        built(e, EngineVectors.SYSTEM, List.of("scope-index", "scope-positions", "scope-position-values", "scope-nodes", "scope-words", "scope-limits"),
                params(dateWindow(), env == null ? "USD" : env.getProperty("drishti.module.banking.var.reporting-currency", "USD")),
                Map.of("date", date.toString()), date);
    }

    EngineScopeBook indexAsked(Principal p, LocalDate date, String currency) {
        EngineAnswer a = ask(p, List.of("scope-index", "scope-positions", "scope-position-values", "scope-nodes", "scope-words",
                "scope-limits"), params(dateWindow(), currency), Map.of("date", date.toString()));
        EngineTable idx = a.table("scope-index");
        if ((idx == null || idx.rows() == 0) && !a.missing().isEmpty()) {
            throw new DrishtiException(ErrorCode.ENTITY_NOT_FOUND, "the engine " + ENGINE + " has no rows on " + date + missing(a)
                    + heldWords());
        }
        return a.shaped("var.scope-book", EngineScopeBook::new);
    }

    /**
     * The scope as the in-tree route resolves it: the grammar, the system and saved baskets and captures are Drishti's. Here, before the engine is
     * asked, a scope that names single trades or positions is refused ({@code 403 DRS-5002}, the server's own words, {@link VarService#NAMES_AGGREGATE})
     * to a viewer with a row rule on them, or who sees some of the named rows only in aggregate; a row outside the viewer's entries is not in the
     * index and resolves to nothing, as an id the date lacks. {@link #closedToSingles} is the other half (the outputs): change them together.
     */
    ScopeResolver.Resolution resolve(Principal p, EngineScopeBook book, String scope, LocalDate date) {
        VarService svc = service.get();
        ScopeExpr parsed;
        ScopeResolver.Resolution res;
        try {
            parsed = ScopeExpr.parse(scope, book.words.keySet());
            res = new ScopeResolver(book, definitions(svc, p, date, book), book.words).resolve(scope);
        } catch (IllegalArgumentException e) {
            throw new DrishtiException(ErrorCode.BAD_REQUEST, e.getMessage());
        }
        if (parsed instanceof ScopeExpr.Ref one && one.word().equals("PORT") && res.unknown().contains(one.toString())) {
            throw new DrishtiException(ErrorCode.VAR_SYSTEM_BASKET_UNKNOWN, "no system basket " + one.arg() + " on " + date
                    + ": PORT <GO> lists the system baskets (VAR_GUIDE.md section 5.7)");
        }
        if (svc != null && parsed.refs().stream().anyMatch(r -> r.word().equals("CPTY")) && svc.access().masked(p, "COUNTERPARTY")) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, "the counterparty is masked for your role: a scope may not select trades by it");
        }
        if (p != null && p != EngineVectors.SYSTEM && svc != null && svc.access() != null) {     // the host decides access, never the engine
            boolean names = parsed.refs().stream().anyMatch(r -> VarService.NAMING.contains(r.word())
                    || r.word().equals("PORT") && basketPortfolio(svc, date, book, r.arg()));
            if (names) {
                String ruled;
                Map<String, String> levels;
                try {                                                   // rules that cannot be read refuse (fails closed), never a 500
                    ruled = svc.access().ruled(p);
                    levels = svc.access().levels(p);
                } catch (RuntimeException e) {
                    throw new DrishtiException(ErrorCode.FORBIDDEN, NO_RULES, e);
                }
                OrdinalSet singles = levels.isEmpty() ? null : book.positionsLevel(levels);
                boolean aggregate = singles != null && !singles.containsAll(res.set());   // the index holds the caller's rows only
                boolean holes = singles != null && !aggregate && levels.containsValue("aggregate")
                        && parsed.refs().stream().anyMatch(r -> r.word().equals("POS") || r.word().equals("WHERE"))
                        && namesAggregateOnHost(svc, p, scope, date);
                if (ruled != null || aggregate || holes) {
                    throw new DrishtiException(ErrorCode.FORBIDDEN, VarService.NAMES_AGGREGATE + (ruled == null ? "" : VarAccess.why(ruled)));
                }
            }
        }
        return res;
    }

    /**
     * A system basket whose scope names positions or trades: of type BASKET (the server's own test, {@link VarService#basket}) or a rule over
     * named trades or positions.
     */
    private static boolean basketPortfolio(VarService svc, LocalDate date, EngineScopeBook book, String id) {
        VarDate.Portfolio pf = svc.saved().system().portfolios(date, book.basketLimits).get(id);
        return pf != null && ("BASKET".equals(pf.type()) || namesSingles(pf.scope()));
    }

    /**
     * The server's own answer for a position or a rule the engine's index does not list for a viewer with an aggregate entry (its positions
     * there are holes in the index): true when the server's book refuses the scope. A date the server cannot read: false, and the engine's
     * answer (nothing found) stands, which tells less, never more.
     */
    private static boolean namesAggregateOnHost(VarService svc, Principal p, String scope, LocalDate date) {
        try {
            return svc.namesAggregate(p, scope, date);
        } catch (DrishtiException e) {
            LOG.debug("the server's own book of {} could not be read for an access test: {}", date, e.getMessage());
            return false;
        }
    }

    /** The kind of single trades or positions a row rule of {@code p} is on ({@link VarAccess#ruled}); null: none, or the server itself asks. */
    private static String ruled(VarService svc, Principal p) {
        return p == null || p == EngineVectors.SYSTEM || svc == null || svc.access() == null ? null : svc.access().ruled(p);
    }

    /** A system basket's scope that names positions or trades. */
    private static boolean namesSingles(String scope) {
        return VarService.NAMING.stream().anyMatch(w -> scope.toUpperCase(java.util.Locale.ROOT).contains(w + ":"));
    }

    /** The outputs that measure the parts of a scope: single positions or trades unless the parts are nodes ({@code part-nodes}). */
    private static final List<String> PARTS = List.of("scope-contributions", "scope-pcomponents", "scope-pmatrix");

    /**
     * Refuses an ask at the grain of single trades or positions for a viewer whose row rule on them the engine does not know: the parts of a scope
     * that are not nodes, and the values of its rows. A scope that names some is refused where it is resolved, for an ask carries row
     * numbers and not the words ({@link #resolve}, the other half: change them together).
     */
    private void closedToSingles(Principal p, List<String> outputs, Map<String, Object> params, LocalDate date) {
        boolean singles = outputs.contains("scope-row-values")
                || outputs.stream().anyMatch(PARTS::contains) && String.valueOf(params.getOrDefault("part-nodes", "")).isEmpty();
        if (!singles) {
            return;
        }
        VarService svc = service.get();
        String ruled = ruled(svc, p);
        if (ruled != null || aggregateRows(svc, p, params, date)) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, "your role sees this scope in aggregate only: no positions or trades"
                    + (ruled == null ? "" : VarAccess.why(ruled)));
        }
    }

    /**
     * True when the caller has node entries and the ask's {@code rows} are not all rows they see one by one ({@link EngineScopeBook#positionsLevel}
     * of the request's own index): an ask at single-row grain over rows seen in aggregate. Fails closed (a row that is not a number is not seen).
     */
    private boolean aggregateRows(VarService svc, Principal p, Map<String, Object> params, LocalDate date) {
        if (p == null || p == EngineVectors.SYSTEM || svc == null || svc.access() == null || date == null
                || !(params.get("rows") instanceof java.util.Collection<?> rows)) {
            return false;
        }
        Map<String, String> levels;
        try {
            levels = svc.access().levels(p);
        } catch (RuntimeException e) {                                  // rules that cannot be read refuse (fails closed)
            throw new DrishtiException(ErrorCode.FORBIDDEN, NO_RULES, e);
        }
        if (levels.isEmpty()) {
            return false;
        }
        OrdinalSet seen = index(p, date, (String) params.get("currency")).positionsLevel(levels);
        return rows.stream().anyMatch(r -> !(r instanceof Number n) || !seen.contains(n.intValue()));
    }

    static ScopeResolver.Definitions definitions(VarService svc, Principal p, LocalDate date, EngineScopeBook book) {
        return new ScopeResolver.Definitions() {
            @Override
            public Optional<String> portfolio(String id) {
                if (svc == null) {
                    return Optional.empty();
                }
                VarDate.Portfolio pf = svc.saved().system().portfolios(date, book.basketLimits).get(id);
                return pf == null ? Optional.empty() : Optional.of(pf.scope());
            }

            @Override
            public Optional<String> basket(String name) {
                return p == null || svc == null ? Optional.empty() : svc.saved().basket(p, name).map(b -> String.valueOf(b.get("scope")));
            }

            @Override
            public Optional<String> capture(String id) {
                return p == null || svc == null ? Optional.empty() : svc.capture(p, id).map(svc::captured);
            }
        };
    }

    EngineAnswer ask(Principal p, List<String> outputs, Map<String, Object> params, Map<String, String> snapshot) {
        String differs = differs();                                    // first: of a word it does not take the engine does not start either
        if (differs != null) {
            throw new DrishtiException(ErrorCode.ENGINE_BLOCKED, differs);
        }
        Engines e = engines.get();
        if (e == null || !e.running(ENGINE)) {
            throw new DrishtiException(ErrorCode.ENGINE_BLOCKED, "the engine " + ENGINE + " is not running here (drishti-risk-market in "
                    + "lib/engines and config/engines/market-risk.yaml); the VaR routes answer nothing on the engine path without it");
        }
        LocalDate date = snapshot.get("date") == null ? null : LocalDate.parse(snapshot.get("date"));
        String own = ownRoute(date, p);
        if (own != null) {
            throw new InTreeDate(date, own);
        }
        closedToSingles(p, outputs, params, date);
        try {
            EngineAnswer a = com.ash.drishtiplatform.banking.official.EngineVersions.saw(com.ash.drishtiplatform.banking.EngineNews.heard(
                    current(p, date, built(e, p, outputs, params, snapshot, date))));
            com.ash.drishtiplatform.banking.EngineNews.heard(com.ash.drishtiplatform.banking.EngineNotes.leftOut(a, mayName(p)));   // said wherever the figures go
            return a;
        } catch (Kernel.Refused r) {
            String cause = date == null ? null : VarRouteDates.REFUSALS.get(r.code());
            if (cause != null) {
                VarRouteDates.Mark held = routeDates.mark(date);
                if (held == null || !held.reason().equals(cause)) {     // once, not per ask
                    LOG.info("VaR of {} is answered by the server's own route: {} {}", date, r.code(), r.getMessage());
                }
                if (!VarRouteDates.OF_THE_SETS.contains(r.code())) {
                    routeDates.mark(date, cause, refusedOn(e, p, snapshot));
                }
                mayAnswer(date, p, cause);
                throw new InTreeDate(date, cause);
            }
            if ("ENG-3006".equals(r.code())) {                          // no row the engine can use, or vectors of another scenario set
                DrishtiException why = new DrishtiException(ErrorCode.VAR_INCONSISTENT_DATE, r.getMessage());
                throw mayName(p) ? why : VarReaderWords.refusal(why, date);
            }
            throw new DrishtiException(r.status() == 403 ? ErrorCode.FORBIDDEN : ErrorCode.ENGINE_BLOCKED, r.getMessage());
        }
    }

    /**
     * The engine's answer, its date's build owned by the server as on the server's own route (VAR_GUIDE.md section 26.10). The engine builds a date's
     * book (its kept image) inside the first ask that needs it; here that ask runs on the server's own threads, so it goes on to its end whoever waits.
     * A person's request waits at most {@code build-wait-seconds} for it, then is told "being built" ({@code 503 DRS-1024}, the page asks again);
     * the same question asked meanwhile, by the same viewer or by the server, joins the ask that runs; the next one after it ends is answered from the
     * engine's kept answers at once. The server's own work, and a person when the wait is 0, wait to the end.
     */
    EngineAnswer built(Engines e, Principal p, List<String> outputs, Map<String, Object> params, Map<String, String> snapshot, LocalDate date) {
        int wait = env == null ? VarDatesAhead.DEFAULT_WAIT_SECONDS
                : Math.max(0, env.getProperty(VarDatesAhead.BUILD_WAIT, Integer.class, VarDatesAhead.DEFAULT_WAIT_SECONDS));
        boolean person = VarDatesAhead.interactive() && p != null && p != EngineVectors.SYSTEM;
        if (!person || wait <= 0 || date == null) {
            return untilBuilt(e, p, outputs, params, snapshot, date);
        }
        String key = date + "|" + p.user() + "|" + new java.util.TreeSet<>(p.roles()) + "|" + outputs + "|" + new java.util.TreeMap<>(params) + "|"
                + new java.util.TreeMap<>(snapshot);
        Building[] made = {null};
        Building f = building.computeIfAbsent(key, k -> made[0] = new Building(java.time.Instant.now(), new java.util.concurrent.CompletableFuture<>()));
        if (made[0] == f) {
            builds().execute(() -> {
                try {
                    f.answer().complete(untilBuilt(e, p, outputs, params, snapshot, date));
                } catch (Throwable t) {
                    f.answer().completeExceptionally(t);
                } finally {
                    building.remove(key, f);
                }
            });
        }
        try {
            return f.answer().get(wait, java.util.concurrent.TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException t) {
            throw VarDatesAhead.beingBuilt(date, f.since(), 0, mayName(p), java.time.Instant.now());
        } catch (InterruptedException i) {
            Thread.currentThread().interrupt();                         // the asker left: the build does not
            throw VarDatesAhead.beingBuilt(date, f.since(), 0, mayName(p), java.time.Instant.now());
        } catch (java.util.concurrent.ExecutionException x) {
            Throwable c = x.getCause();
            if (c instanceof RuntimeException r) {
                throw r;
            }
            if (c instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException(c);
        }
    }

    /** An ask of the engine the server runs to its end: when it began, and its answer. */
    private record Building(java.time.Instant since, java.util.concurrent.CompletableFuture<EngineAnswer> answer) {}

    /** The asks running on the server's threads, by question and viewer: a second asker joins. */
    private final Map<String, Building> building = new java.util.concurrent.ConcurrentHashMap<>();

    /** The module's executors (its context's bean): the engine's asks that build a date run on them, never on a thread of the module's own (rule C15). */
    private ObjectProvider<com.ash.drishtiplatform.api.kernel.services.ModuleExecutors> executors;

    /** The server's threads for the engine's asks that build a date: one virtual thread an ask, made once. */
    private volatile java.util.concurrent.ExecutorService builds;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void executors(ObjectProvider<com.ash.drishtiplatform.api.kernel.services.ModuleExecutors> m) {
        this.executors = m;
    }

    private java.util.concurrent.ExecutorService builds() {
        java.util.concurrent.ExecutorService b = builds;
        if (b == null) {
            synchronized (this) {
                if (builds == null) {
                    com.ash.drishtiplatform.api.kernel.services.ModuleExecutors m = executors == null ? null : executors.getIfAvailable();
                    if (m == null) {
                        throw new IllegalStateException("the banking module's executors are not in its context: a date's build has no thread to run on");
                    }
                    builds = m.perTask("var-engine-build");
                }
                b = builds;
            }
        }
        return b;
    }

    /** True while an ask of {@code date} runs on the server's threads (tests, the admin's window). */
    boolean beingBuilt(LocalDate date) {
        String head = date + "|";
        return building.keySet().stream().anyMatch(k -> k.startsWith(head));
    }

    /**
     * One ask of the engine: as the person ({@code p}: the engine is given their node grants and row rules by the server and answers over their rows
     * only), or, for the server itself ({@link EngineVectors#SYSTEM}: the official captures and the date's preparation, nothing else), as the
     * server, every row and every node. A null caller is asked as before (the host's own rule for an ask without a person).
     */
    private static EngineAnswer asked(Engines e, Principal p, List<String> outputs, Map<String, Object> params, Map<String, String> snapshot) {
        return p == EngineVectors.SYSTEM ? e.askAsServer("banking", ENGINE, outputs, params, snapshot) : e.ask(p, ENGINE, outputs, params, snapshot);
    }

    /** The engine's answer, asked again while the engine says it opens the date ({@code ENG-5025}), at most {@link #BUILD_LIMIT_SECONDS}. */
    private static EngineAnswer untilBuilt(Engines e, Principal p, List<String> outputs, Map<String, Object> params, Map<String, String> snapshot, LocalDate date) {
        long end = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(BUILD_LIMIT_SECONDS);
        while (true) {
            try {
                return asked(e, p, outputs, params, snapshot);
            } catch (com.ash.drishtiplatform.api.error.EnginePreparing x) {
                if (System.nanoTime() > end || date == null) {
                    throw x;
                }
                try {
                    Thread.sleep(250);                                  // the open goes on in the engine: asked again until it ends
                } catch (InterruptedException i) {
                    Thread.currentThread().interrupt();
                    throw x;
                }
            }
        }
    }

    /** The longest the server waits for a date the engine builds (the engine's own {@code request-seconds}, 600, bounds each ask too). */
    static final long BUILD_LIMIT_SECONDS = 600;

    // ------------------------------------------------------------------------------------ the dates answered by the server's own route

    /** The dates the engine does not answer (VAR_GUIDE.md section 8.4). */
    final VarRouteDates routeDates = new VarRouteDates();

    /** Bound while a request is answered by the server's own route: every question which route answers says in-tree. */
    private static final ScopedValue<InTreeDate> OWN_ROUTE = ScopedValue.newInstance();

    /** The lake's versions of a date's trades' tables, read at most once a second per date; a signal of the date reads them again. */
    private record Seen(Map<String, String> versions, long at) {}

    private final Map<LocalDate, Seen> seen = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long SEEN_NANOS = 1_000_000_000L;

    /** Runs {@code work}; when the engine does not answer its date, runs it again with every figure from the server's own route. */
    public static <T> T routed(java.util.function.Supplier<T> work) {
        if (OWN_ROUTE.isBound()) {
            return work.get();
        }
        try {
            return work.get();
        } catch (InTreeDate d) {
            return onOwnRoute(d, work::get);
        }
    }

    static <T, X extends Throwable> T onOwnRoute(InTreeDate why, ScopedValue.CallableOp<T, X> work) throws X {
        return ScopedValue.where(OWN_ROUTE, why).call(work);
    }

    /** Why the server answers the date itself, or null: the date is the engine's. No date: the pins alone decide. */
    String ownRoute(LocalDate date) {
        if (OWN_ROUTE.isBound()) {
            return OWN_ROUTE.get().reason();
        }
        VarService svc = service.get();
        if (svc != null && svc.props() != null && svc.props().inputsPinned()) {
            return PINNED;
        }
        return date != null && routeDates.stands(date, () -> lake(date)) ? routeDates.mark(date).reason() : null;
    }

    /**
     * {@link #ownRoute(LocalDate)} for a viewer: where the server's own answer of a date begins, so where one is refused ({@link #mayAnswer}).
     * A viewer limited to certain nodes ({@code drishti.var.access}) is answered by the engine like everyone: the server gives the engine their node
     * grants, and the engine answers over their rows only. A viewer limited to figures by node (a row rule on single trades or positions, kinds the
     * engine does not read, {@link VarAccess#ruled}) is answered by the server's own route on every date. With a row rule on a kind the engine reads
     * as well, the engine stays: it alone applies that rule.
     */
    String ownRoute(LocalDate date, Principal p) {
        String limited = limitedByNode(p);                              // first: rules that cannot be read refuse, whoever answers the date
        String own = ownRoute(date);
        if (own == null) {
            own = limited;
        }
        if (own != null) {
            mayAnswer(date, p, own);
        }
        return own;
    }

    /** The reason of every date for a viewer whose role has a row rule on {@code kind}, single trades or positions. */
    static String figuresOnly(String kind) {
        return "your role has a row rule on the kind " + kind + ", so VaR gives you figures by node";
    }

    /**
     * Why {@code p}'s roles limit them to figures by node (the server's own route); null when they do not (node levels alone are the engine's). The server itself (null, or the official capture's principal) is limited by none. When
     * the rules cannot be read nobody is taken for a viewer without any: refused.
     */
    private String limitedByNode(Principal p) {
        if (p == null || p == EngineVectors.SYSTEM) {
            return null;
        }
        VarService svc = service.get();
        VarAccess access = svc == null ? null : svc.access();
        if (access == null) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, NO_RULES);
        }
        String closed;
        String limited;
        try {
            closed = access.closed(p);
            String ruled = access.ruled(p);
            limited = ruled == null || !access.everyRow(p) ? null : figuresOnly(ruled);
        } catch (RuntimeException e) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, NO_RULES, e);
        }
        if (closed != null) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, closed);
        }
        return limited;
    }

    /**
     * Before an answer the server computes itself whoever asks and whatever the date (the playground, a basket's sheet, the scenario matrix, a request
     * that names the in-tree route): while the site's route is the engine, a viewer with a row rule and a date with rejected records are refused, as on a
     * date of the server's own ({@link #mayAnswer}). What is answered says what was left out of it ({@link #leftOut}). {@code date} null: the newest.
     */
    void alwaysOwn(Principal p, LocalDate date) {
        ownFor(p, date, "the server's own route answers it");
        leftOut(date, p);
    }

    /** {@link #alwaysOwn} for what is no figure of one date, with the reason {@code why}. */
    void ownFor(Principal p, LocalDate date, String why) {
        VarService svc = service.get();
        if (svc != null && svc.access() != null) {
            svc.access().open(p);
        }
        if (VarService.engineRoute(env)) {
            mayAnswer(date, p, why);
        }
    }

    /** The words for a viewer who does not see every trade: neither how many nor which. */
    static final String LEFT_OUT = com.ash.drishtiplatform.banking.EngineNotes.LEFT_OUT;

    /**
     * The server's own figures of a date leave out the records of its morning run it cannot use, as the engine's do: the answer, the file and the
     * capture say so. The figures stay as they are.
     */
    void leftOut(LocalDate date, Principal p) {
        VarService svc = service.get();
        if (p == null || svc == null) {
            return;
        }
        VarDate held;
        try {
            held = svc.date(date);
        } catch (DrishtiException refused) {
            return;                                                     // the answer itself says why
        }
        VarIntake.Summary in = held == null ? null : held.intake();
        if (in == null || in.rejectedOfRun() == 0) {
            return;
        }
        int left = in.rejectedOfRun();
        com.ash.drishtiplatform.banking.EngineNews.heard(new com.ash.drishtiplatform.banking.EngineNotes.Before(!mayName(p) ? LEFT_OUT : left + " of "
                + (held.book().tradeCount() + in.excluded() + left) + " records of the morning run of " + held.date()
                + " are left out of the figures: they cannot be used, the first: " + in.firstOfRun(), false, true));
    }

    /** Refuses what is worked out with the server's own book when the engine's rows for {@code p} lack one of its trades: a row rule hides it. */
    void hidden(Principal p, LocalDate date) {
        VarService svc = service.get();
        if (p != null && p != EngineVectors.SYSTEM && svc != null && svc.access() != null && !svc.access().everyRow(p)) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, "no VaR of " + date + " for your view: this answer is worked out over every trade of the scope, and "
                    + "your role limits you to certain trades (a row rule)");
        }
    }

    private boolean mayName(Principal p) {
        VarService svc = service.get();
        return svc == null || svc.access() == null || svc.access().mayName(p);
    }

    private static final String NO_RULES = "no VaR: which nodes your role may see (drishti.var.access) cannot be read";

    /**
     * Refuses what the server's own answer must not give while the route is the engine. A viewer with a row rule on the trades' kinds ({@code
     * drishti.security.roles.<role>.rows}) gets no figure: the engine applies the rule, the in-tree figures know the node levels of {@code
     * drishti.var.access} alone, and nobody sees more because an update arrived. Rows of the morning run that cannot be used are left out and
     * said, as the engine leaves them out ({@link #leftOut}). The server itself ({@code p} null, or the official capture's principal) is answered.
     */
    private void mayAnswer(LocalDate date, Principal p, String why) {
        VarService svc = service.get();
        if (p == null || p == EngineVectors.SYSTEM || svc == null || svc.access() == null) {
            return;
        }
        svc.access().open(p);
        if (!svc.access().everyRow(p)) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, "no VaR of this date for your view: " + why + ", and your role limits you to certain trades (a row "
                    + "rule). VaR for such a view is not available for this date");
        }
    }

    /** The reason of every date while a source system is pinned: the engine does not know the pins. */
    static final String PINNED = "a source system is pinned to a form or a grain (drishti.var.inputs)";

    private List<String> tradeKinds() {
        VarProperties.Kinds k = service.get().props().kinds();
        return List.of(k.vector(), k.scenarioPv());
    }

    private Map<String, String> lake(LocalDate date) {
        Seen s = seen.get(date);
        if (s != null && System.nanoTime() - s.at() < SEEN_NANOS) {
            return s.versions();
        }
        long at = System.nanoTime();
        Map<String, String> now = new java.util.TreeMap<>();
        for (String kind : tradeKinds()) {
            String v = com.ash.drishtiplatform.banking.hot.OneVersion.version(service.get().loader().router(), kind, date);
            if (!com.ash.drishtiplatform.banking.hot.OneVersion.holdsNothing(v)) {
                now.put(kind, v);
            }
        }
        if (seen.size() > 256) {
            seen.clear();
        }
        seen.put(date, new Seen(now, at));
        return now;
    }

    /**
     * True when one of the tables {@code now} names holds an intraday update of the date. Every row is looked at, whoever asks; the run column
     * alone is read, never a vector. A table that does not keep the column holds none that anyone could tell, and neither does one that
     * cannot be read: the engine then looks at the rows itself and refuses a date with updates.
     */
    boolean hasUpdates(LocalDate date, java.util.Collection<String> now) {
        com.ash.drishtiplatform.framework.engine.source.SourceRouter router = service.get().loader().router();
        for (String kind : now) {
            if (!router.columnar(kind).contains("RUN_KIND")) {
                continue;
            }
            java.util.Optional<com.ash.drishtiplatform.api.ColumnSet> c;
            try {
                c = router.columns(kind, List.of("RUN_KIND"), com.ash.drishtiplatform.api.AsOf.of(date), java.time.Duration.ofMinutes(5));
            } catch (RuntimeException unread) {                         // none seen: the engine refuses a date with updates itself (RSK-3170)
                LOG.warn("the {} rows of {} could not be read for intraday updates: {}", kind, date, unread.toString());
                continue;
            }
            String[] runs = c.isEmpty() ? null : c.get().texts().get("RUN_KIND");
            for (int i = 0; runs != null && i < c.get().size(); i++) {
                if (VarIntake.INTRADAY.equalsIgnoreCase(runs[i])) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The data-load signal of a date's trades, before anything is answered again: a date with intraday updates is the server's own from now on,
     * so no figure of the engine's morning run is given after an update has arrived.
     */
    void arrived(LocalDate date) {
        if (service.get() == null || !running()) {
            return;
        }
        seen.remove(date);
        Map<String, String> now = lake(date);
        if (hasUpdates(date, now.keySet())) {
            routeDates.mark(date, UPDATES, now);
        }
    }

    private static final String UPDATES = VarRouteDates.REFUSALS.get("RSK-3170");

    /**
     * The engine's answer, when it may be given. Each version of the lake is looked at once for intraday updates, over every row: a viewer whose row
     * rules hide the update is not refused by the engine, and the date is the server's own for them too. An answer of a load before, which the
     * engine gives while it prepares the next one, is not given for a marked date. A mark is dropped by an answer over all rows of the versions
     * the lake holds.
     */
    private EngineAnswer current(Principal p, LocalDate date, EngineAnswer answer) {
        VarService svc = service.get();
        if (date == null || svc == null || svc.loader() == null) {
            return answer;
        }
        Map<String, String> now = lake(date);
        if (!now.isEmpty() && !routeDates.isQuiet(date, now)) {
            if (hasUpdates(date, now.keySet())) {
                routeDates.mark(date, UPDATES, now);
                mayAnswer(date, p, UPDATES);
                throw new InTreeDate(date, UPDATES);
            }
            routeDates.quiet(date, now);
        }
        VarRouteDates.Mark mark = routeDates.mark(date);
        if (mark == null) {
            return answer;
        }
        if (!VarRouteDates.versions(answer, tradeKinds()).equals(now)) {
            mayAnswer(date, p, mark.reason());
            throw new InTreeDate(date, mark.reason());
        }
        if (svc.access().everyRow(p) && com.ash.drishtiplatform.banking.EngineNotes.before(answer) == null) {
            routeDates.drop(date);
        }
        return answer;
    }

    /** The versions of the load the engine refused, from an output that opens no book; empty when it does not say (the engine is asked again). */
    private Map<String, String> refusedOn(Engines e, Principal p, Map<String, String> snapshot) {
        VarService svc = service.get();
        if (svc == null || svc.loader() == null) {
            return Map.of();
        }
        try {
            return VarRouteDates.versions(asked(e, p, List.of("scope-words"), params(dateWindow(), null), snapshot), tradeKinds());
        } catch (RuntimeException unknown) {
            return Map.of();
        }
    }

    /**
     * A table's rows by column name, for a route that shapes a few rows of a small table (a scope's own figures, a what-if, a backtest);
     * a node or a position of a large table is read in place ({@link EngineTable#find}, the shaped values of the answer).
     */
    static List<Map<String, Object>> rows(EngineAnswer answer, String table) {
        EngineTable t = answer.table(table);
        if (t == null) {
            return new ArrayList<>();
        }
        List<String> names = t.columns();
        List<Map<String, Object>> out = new ArrayList<>(t.rows());
        for (int r = 0; r < t.rows(); r++) {
            Map<String, Object> rm = new LinkedHashMap<>();
            for (String c : names) {
                rm.put(c, t.value(c, r));
            }
            out.add(rm);
        }
        return out;
    }

    /** One row by its key, read in place (the answer's index by that column, kept with it), as a map; null when there is none. */
    static Map<String, Object> row(EngineAnswer answer, String table, String keyColumn, String key) {
        EngineTable t = answer.table(table);
        int r = t == null ? -1 : t.find(keyColumn, key);
        if (r < 0) {
            return null;
        }
        Map<String, Object> rm = new LinkedHashMap<>();
        for (String c : t.columns()) {
            rm.put(c, t.value(c, r));
        }
        return rm;
    }

    /** In words, the dates the lake does hold P&amp;L for (an empty string when it cannot say): a date with no data names the ones that have. */
    String heldWords() {
        VarService svc = service.get();
        java.time.LocalDate newest = svc == null ? null : svc.loader().latest();
        if (newest == null) {
            return ". The lake holds no VaR data yet";
        }
        java.util.NavigableSet<java.time.LocalDate> held = svc.loader().router().heldDates(svc.loader().props().kinds().vector()).orElse(null);
        return held == null || held.isEmpty() ? ". The newest date the lake holds is " + newest
                : ". The lake holds VaR data for " + held.size() + " date(s), from " + held.first() + " to " + held.last() + "; ask one of them, or leave the date out for " + newest;
    }

    static String missing(EngineAnswer a) {
        return a.missing().isEmpty() ? "" : " (not found: " + a.missing() + ")";
    }

    /** The engine's lens words for a request: the stress set, the horizon, the 10-day method and the offered confidences (i9a V1). */
    void lensParams(Map<String, Object> params, com.ash.drishtiplatform.quant.var.VarLens lens) {
        params.put("stressed", lens.stressed());
        params.put("horizon", lens.tenDay() ? "10d" : "1d");
        params.put("ten-day-method", lens.method() == com.ash.drishtiplatform.quant.var.VarLens.Method.SUM ? "sum" : "sqrt10");
        lensConfidences(params, lens);
    }

    /** A lens's confidences when they are not the configured ones (an offered confidence, lane G part 6): the engine's lens-* params. */
    void lensConfidences(Map<String, Object> params, com.ash.drishtiplatform.quant.var.VarLens lens) {
        VarService svc = service.get();
        com.ash.drishtiplatform.quant.var.VarLens d = svc == null ? null : svc.props().defaultLens();
        if (d == null || lens.confidence() != d.confidence()) {
            params.put("lens-confidence", lens.confidence());
        }
        if (d == null || lens.esConfidence() != d.esConfidence()) {
            params.put("lens-es-confidence", lens.esConfidence());
        }
    }
}
