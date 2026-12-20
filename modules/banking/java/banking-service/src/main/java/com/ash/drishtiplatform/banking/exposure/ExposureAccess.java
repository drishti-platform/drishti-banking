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
package com.ash.drishtiplatform.banking.exposure;

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import com.ash.drishtiplatform.banking.compute.ccr.ExposureBook;
import com.ash.drishtiplatform.framework.compute.vector.OrdinalSet;
import com.ash.drishtiplatform.framework.server.security.Entitlements;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Who sees what of the exposure engine (EXPOSURE_GUIDE.md section 9). Each role is given, per counterparty, connected group
 * or bank legal entity, one of three levels ({@code drishti.ccr.exposure.access.<role>[CP-ALDERSHOT]}): {@code trades} (the figures,
 * the netting sets and the trades), {@code aggregate} (the figures only: no netting-set row below it, no trade, no trade
 * contribution) or {@code none}. A netting set takes the widest level of its counterparty, its counterparty's group and its legal
 * entity. A role with no entry sees everything at {@code trades} when it may open the exposure paths; a role with entries sees nothing
 * else. A scope is computed over the netting sets the viewer sees; the others are left out and counted. The counterparty kind's
 * {@code NAME} mask shows a counterparty's id in place of its name.
 *
 * <p>On the engine path (i9a, decision D2) the levels are the person's row rules on the paths kind: the engine counts only the rows the viewer
 * may see ({@link #engineRows}, handed to the kernel with each ask). A viewer with a level {@code aggregate} is answered by the server's own
 * route, which knows what to leave out ({@link #figuresOnly}, {@link ExposureEnginePath#engine(String, Principal)}).
 *
 * <p>What an answer says beside its figures (names, groups, limits, the rows the load left out) is read from the date as the viewer sees
 * it ({@link #seen}): what they may not see is as if the date did not hold it; {@code hiddenSets} and {@code hiddenTrades} count it.
 */
final class ExposureAccess {

    static final int NONE = 0;
    static final int AGGREGATE = 1;
    static final int TRADES = 2;

    /**
     * What one viewer sees on one date.
     *
     * @param level per netting set ordinal: {@link #NONE}, {@link #AGGREGATE} or {@link #TRADES}
     * @param visible the trades of the sets the viewer sees at any level
     * @param detailed the trades of the sets the viewer sees at trades level
     */
    record View(int[] level, OrdinalSet visible, OrdinalSet detailed, boolean full, String signature) {
        boolean seesTrades(OrdinalSet set) {
            return full || detailed.containsAll(set);
        }

        boolean seesSet(int s) {
            return full || level[s] >= AGGREGATE;
        }

        boolean detailsSet(int s) {
            return full || level[s] == TRADES;
        }
    }

    private final ExposureProperties props;
    private final Entitlements entitlements;
    /**
     * The views built, per date, version and role set: bounded by their bytes ({@code drishti.ccr.exposure.view-cache-mb}) and an idle hour,
     * and released with their date ({@link #forget}).
     */
    private final com.github.benmanes.caffeine.cache.Cache<String, View> views;

    ExposureAccess(ExposureProperties props, Entitlements entitlements) {
        this.props = props;
        this.entitlements = entitlements;
        this.views = com.github.benmanes.caffeine.cache.Caffeine.newBuilder().maximumWeight(Math.max(1L, props.viewCacheMb()) << 20)
                .weigher((String k, View v) -> weight(v)).expireAfterAccess(java.time.Duration.ofHours(1)).recordStats().build();
    }

    private static int weight(View v) {
        long b = 64L + (long) v.level().length * 4 + (long) v.visible().words().length * 8 + (long) v.detailed().words().length * 8;
        return (int) Math.min(Integer.MAX_VALUE, b);
    }

    /** Releases the views of a date (every version); null releases them all. */
    void forget(java.time.LocalDate date) {
        if (date == null) {
            views.invalidateAll();
        } else {
            views.asMap().keySet().removeIf(k -> k.startsWith(date + "@"));
        }
    }

    /** The views cache, for Admin, Caches. */
    com.github.benmanes.caffeine.cache.Cache<String, View> cache() {
        return views;
    }

    /**
     * Who may ask for exposure at all, on either route: a caller who may open the paths and has no row rule on a kind the
     * figures are computed from. A rule on the counterparties or their groups limits those records: which counterparties exposure names is for the levels to
     * say ({@link #seen}), and it reads no field of them but the name and a group's members. The server's own route reads every row, and the engine applies such a rule to one kind
     * beside the whole of the others: the figures would be nobody's, under names the rule hides. Every answer to a person asks here ({@link #view}, {@link ExposureEnginePath#call}).
     */
    void requireOpen(Principal p) {
        if (p == null) {
            return;                                                     // the server itself
        }
        requireNoRowRule(p);                                            // first: its words say what to do instead
        if (!entitlements.mayOpen(p, props.kinds().paths())) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, "your role may not see exposure (the kind " + props.kinds().paths() + ")");
        }
    }

    /** As {@link #requireOpen}, for what is kept beside the dates (captures, the retention): a kind switched off or a pack removed is said in the server's words. */
    void requireKept(Principal p) {
        requireNoRowRule(p);
        entitlements.requireOpen(p, props.kinds().paths());
    }

    private void requireNoRowRule(Principal p) {
        for (String kind : props.kinds().inputs()) {
            if (ruled(p, kind)) {
                throw new DrishtiException(ErrorCode.FORBIDDEN, "your role sees only some records of the kind " + kind + " (a row rule): exposure is computed "
                        + "from all of them, so it is not shown to you. An administrator limits exposure with drishti.ccr.exposure.access instead");
            }
        }
    }

    /** True when a row rule limits the person on the kind; a rule that cannot be read limits them too. */
    private boolean ruled(Principal p, String kind) {
        try {
            return entitlements.rowRule(p, kind).isPresent();
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    /** The kinds of single trades: a row rule on one of them says which trades a person sees, and no exposure answer asks it trade by trade. */
    private static final List<String> TRADE_RECORDS = List.of("trade", "position");
    /** The key of {@link #levels} that stands for every netting set; no id of the data. */
    private static final String EVERY_SET = "<every netting set>";

    /** The viewer's view of the date (refused when the caller may not open the paths); the server itself ({@code p} null) sees all. */
    View view(Principal p, ExposureDate d) {
        if (p == null) {
            return views.get(d.date() + "@" + d.version() + "|server", s -> build(Map.of(), d, s));
        }
        requireOpen(p);
        Map<String, String> levels = levels(p);
        String sig = d.date() + "@" + d.version() + "|" + new java.util.TreeMap<>(levels);
        return views.get(sig, s -> build(levels, d, s));
    }

    /**
     * The levels the caller's roles give (a later role widens); empty: no restriction. A person with a row rule on single trades sees figures only:
     * what their roles show at {@code trades}, or everything when the roles give no level, is at {@code aggregate}.
     */
    Map<String, String> levels(Principal p) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String role : p.roles() == null ? List.<String>of() : p.roles()) {
            Map<String, String> m = props.access().get(role);
            if (m == null) {
                continue;
            }
            m.forEach((key, level) -> {
                String l = level.trim().toLowerCase(Locale.ROOT);
                String now = out.get(key);
                if (now == null || rank(l) > rank(now)) {
                    out.put(key, l);
                }
            });
        }
        if (TRADE_RECORDS.stream().anyMatch(kind -> ruled(p, kind))) {
            if (out.isEmpty()) {
                out.put(EVERY_SET, "aggregate");
            }
            out.replaceAll((key, l) -> rank(l) == TRADES ? "aggregate" : l);
        }
        return out;
    }

    /** True when the viewer sees some netting sets only as figures (a level {@code aggregate}). */
    boolean figuresOnly(Principal p) {
        return p != null && levels(p).values().stream().anyMatch(l -> rank(l) == AGGREGATE);
    }

    /** True when the viewer's levels show some netting sets and not others. */
    boolean limited(Principal p) {
        return p != null && !levels(p).isEmpty();
    }

    /** True when everything {@code before} let someone see the viewer still sees, at that level or a wider one. */
    boolean stillSees(Principal p, Map<?, ?> before) {
        Map<String, String> now = levels(p);
        return before.entrySet().stream().allMatch(e -> rank(String.valueOf(e.getValue())) == NONE
                || Math.max(rank(now.getOrDefault(String.valueOf(e.getKey()), "none")), rank(now.getOrDefault(EVERY_SET, "none"))) >= rank(String.valueOf(e.getValue())));
    }

    /** The line that stands for the lines a limited viewer is not shown; the same whether there are any. */
    static final String MORE = "further lines are not shown: your role does not see every line";

    /**
     * The date as the viewer sees it: the netting sets, counterparties' names and limits and the groups' members they may see at any level,
     * and the lines of the load's intake that name a netting set or a trade they see trade by trade; the date itself for who sees every one.
     */
    ExposureDate seen(Principal p, ExposureDate d) {
        if (!limited(p)) {
            return d;
        }
        Map<String, Integer> lv = setLevels(p, d);
        Map<String, ExposureDate.Known> known = new LinkedHashMap<>();
        java.util.Set<String> cps = new java.util.HashSet<>();
        d.known().forEach((id, k) -> {
            if (lv.getOrDefault(id, NONE) >= AGGREGATE) {
                known.put(id, k);
                cps.add(k.counterparty());
            }
        });
        if (d.book() != null) {                                         // a set of the run the reference does not hold
            View v = view(p, d);
            for (int s = 0; s < d.book().sets().size(); s++) {
                if (v.seesSet(s)) {
                    cps.add(d.book().set(s).counterparty());
                }
            }
        }
        Map<String, List<String>> groups = new LinkedHashMap<>();
        d.groups().forEach((g, ms) -> {
            List<String> mine = ms.stream().filter(cps::contains).toList();
            if (!mine.isEmpty()) {
                groups.put(g, mine);
            }
        });
        Map<String, String> names = new LinkedHashMap<>();
        d.names().forEach((c, n) -> {
            if (cps.contains(c)) {
                names.put(c, n);
            }
        });
        Map<String, ExposureDate.Limit> limits = new LinkedHashMap<>();
        d.limits().forEach((c, l) -> {
            if (cps.contains(c)) {
                limits.put(c, l);
            }
        });
        List<String> warnings = d.warnings().stream().map(ExposureAccess::warning).toList();
        return new ExposureDate(d.date(), d.book(), known, names, groups, limits, d.version(), d.loadedAt(), d.loadMs(), intake(p, d, lv),
                d.versions(), warnings);
    }

    /** A date's warning for a limited viewer: why a newer run was refused, or a new version could not be loaded, may name a row, so the reason is left out. */
    static String warning(String w) {
        int cause = w.indexOf(LOADED_BEFORE + " (");                    // EngineNotes.causeLast: the cause stands last
        if (cause >= 0) {
            return w.substring(0, cause + LOADED_BEFORE.length());
        }
        return w.endsWith(" instead") && w.contains("; answered from ")
                ? "the newest run is not consistent" + w.substring(w.lastIndexOf("; answered from ")) : w;
    }

    /** How the version watch ends its words of a version that could not be loaded. */
    private static final String LOADED_BEFORE = "from the version loaded before";

    private Map<String, Object> intake(Principal p, ExposureDate d, Map<String, Integer> lv) {
        if (d.intake() == null || d.intake().isEmpty() || d.book() == null) {
            return d.intake();
        }
        View v = view(p, d);
        return ExposureIntake.lines(d.intake(), trade -> {
            int t = d.book().tradeOrdinal(trade);
            return t >= 0 && v.detailed().contains(t);
        }, set -> lv.getOrDefault(set, NONE) == TRADES);
    }

    /** True when the viewer sees every netting set of the counterparty the date holds trade by trade (at least one). */
    boolean seesWhole(Principal p, ExposureDate d, String counterparty) {
        if (!limited(p)) {
            return true;
        }
        Map<String, Integer> lv = setLevels(p, d);
        List<String> sets = d.known().values().stream().filter(k -> counterparty.equalsIgnoreCase(k.counterparty())).map(ExposureDate.Known::id).toList();
        return !sets.isEmpty() && sets.stream().allMatch(s -> lv.getOrDefault(s, NONE) == TRADES);
    }

    /** The refusals whose words name nothing of the date's rows: what it does not hold, what the viewer may not do, what they asked wrongly. */
    private static final java.util.Set<ErrorCode> NAMELESS = java.util.Set.of(ErrorCode.ENTITY_NOT_FOUND, ErrorCode.FORBIDDEN, ErrorCode.BAD_REQUEST,
            ErrorCode.EXPOSURE_BAD_PARAMETER);

    /**
     * A refusal of a date as the viewer is told it: its reason may name a row, a trade or a file, which only who sees everything is told.
     * A viewer with levels gets the code and that the date cannot be used; the refusals known to name nothing stay as they are.
     */
    DrishtiException told(Principal p, LocalDate date, DrishtiException e) {
        if (p == null || NAMELESS.contains(e.errorCode()) || !limited(p) || e instanceof com.ash.drishtiplatform.framework.server.admission.BusyRefusal
                || e instanceof com.ash.drishtiplatform.api.error.EnginePreparing || e instanceof com.ash.drishtiplatform.framework.server.engines.EngineOffException) {
            return e;
        }
        if (e.errorCode() == ErrorCode.EXPOSURE_INCONSISTENT_RUN) {
            return ExposureLoader.inconsistent(date, "a row of the date cannot be used; who sees everything is told which");
        }
        String words = "the exposure data of " + date + " cannot be used now; who sees everything is told why";
        return e instanceof com.ash.drishtiplatform.framework.server.caches.RefusedForNow r
                ? new com.ash.drishtiplatform.framework.server.caches.RefusedForNow(e.errorCode(), words, r.retryAfterSeconds()) : new DrishtiException(e.errorCode(), words);
    }

    private static int rank(String level) {
        return switch (level) {
            case "trades", "positions" -> TRADES;
            case "aggregate" -> AGGREGATE;
            default -> NONE;
        };
    }

    private static int levelOf(Map<String, String> levels, Map<String, String> groupOf, String set, String counterparty, String legalEntity) {
        int l = NONE;
        for (String key : new String[] {set, counterparty, groupOf.get(counterparty), legalEntity, EVERY_SET}) {
            if (key != null && levels.containsKey(key)) {
                l = Math.max(l, rank(levels.get(key)));
            }
        }
        return l;
    }

    /**
     * The level of each netting set of the date the viewer's roles give, by set id, from the date's reference alone (no book, no paths: the engine
     * path never opens the date in-tree). Empty when the viewer has no levels (every set at {@code trades}).
     */
    Map<String, Integer> setLevels(Principal p, ExposureDate d) {
        Map<String, String> levels = p == null ? Map.of() : levels(p);
        Map<String, Integer> out = new LinkedHashMap<>();
        if (levels.isEmpty()) {
            return out;
        }
        Map<String, String> groupOf = new java.util.HashMap<>();
        d.groups().forEach((g, ms) -> ms.forEach(c -> groupOf.putIfAbsent(c, g)));
        d.known().forEach((id, k) -> out.put(id, levelOf(levels, groupOf, id, k.counterparty(), k.legalEntity())));
        return out;
    }

    /** The rules of {@link #engineRows}, per date, version and levels: bounded, idle an hour. */
    private final com.github.benmanes.caffeine.cache.Cache<String, String> rules = com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
            .maximumSize(512).expireAfterAccess(java.time.Duration.ofHours(1)).build();

    /**
     * Decision D2 (i9a): a role's exposure access levels are the person's row rule on the paths kind, supplied by this module to the kernel
     * with each engine ask ({@code Engines.ask(..., rowRules)}): the kernel combines it with the role's own {@code rows:} (both must pass), the
     * engine counts only the rows the viewer may see, and another set of visible rows is another session's answers, as for VaR. The rule
     * passes the rows of every netting set the levels show (aggregate or trades) and no other; the sets are the date's reference's
     * ({@link #setLevels}), so nothing of the paths is read to build it. Empty when the viewer has no levels (they see every set).
     */
    Map<String, String> engineRows(Principal p, ExposureDate d) {
        Map<String, Integer> lv = setLevels(p, d);
        if (lv.isEmpty()) {
            return Map.of();
        }
        String key = d.date() + "@" + d.version() + "|" + new java.util.TreeMap<>(levels(p));
        return Map.of(props.kinds().paths(), rules.get(key, k -> rule(lv)));
    }

    /** The row rule that passes the rows of the netting sets at {@code aggregate} or {@code trades} and no other. */
    static String rule(Map<String, Integer> lv) {
        java.util.StringJoiner in = new java.util.StringJoiner(", ", "NETTING_SET in (", ")");
        boolean any = false;
        for (Map.Entry<String, Integer> e : lv.entrySet()) {
            if (e.getValue() >= AGGREGATE) {
                String id = e.getKey();
                if (id.indexOf('\'') >= 0 || id.indexOf('"') >= 0 || id.indexOf('\\') >= 0) {
                    throw new DrishtiException(ErrorCode.EXPOSURE_BAD_PARAMETER, "the netting set id " + id
                            + " holds a quote or a backslash: the access levels cannot be handed to the engine as a row rule");
                }
                in.add("'" + id + "'");
                any = true;
            }
        }
        return any ? in.toString() : "NETTING_SET in ('<no netting set>')";      // no set shown: a rule no row passes
    }

    private static View build(Map<String, String> levels, ExposureDate d, String sig) {
        ExposureBook b = d.book();
        int n = b.trades().size();
        if (levels.isEmpty()) {
            OrdinalSet all = OrdinalSet.range(0, n);
            int[] lv = new int[b.sets().size()];
            java.util.Arrays.fill(lv, TRADES);
            return new View(lv, all, all, true, "all|" + sig);
        }
        Map<String, String> groupOf = new java.util.HashMap<>();
        d.groups().forEach((g, ms) -> ms.forEach(c -> groupOf.putIfAbsent(c, g)));
        int[] lv = new int[b.sets().size()];
        OrdinalSet.Builder vis = new OrdinalSet.Builder();
        OrdinalSet.Builder det = new OrdinalSet.Builder();
        for (int s = 0; s < lv.length; s++) {
            ExposureBook.SetInfo set = b.set(s);
            int l = levelOf(levels, groupOf, set.id(), set.counterparty(), set.legalEntity());
            lv[s] = l;
            if (l >= AGGREGATE) {
                vis.addRange(set.from(), set.to());
            }
            if (l == TRADES) {
                det.addRange(set.from(), set.to());
            }
        }
        return new View(lv, vis.build(), det.build(), false, sig);
    }

    boolean masked(Principal p, String field) {
        return p != null && entitlements.masked(p, field);
    }

    /** True when the caller sees everything at trades level (the official records are theirs to read). */
    boolean seesAll(Principal p) {
        return p == null || levels(p).isEmpty() && entitlements.mayOpen(p, props.kinds().paths()) && props.kinds().inputs().stream().noneMatch(k -> ruled(p, k));
    }
}
