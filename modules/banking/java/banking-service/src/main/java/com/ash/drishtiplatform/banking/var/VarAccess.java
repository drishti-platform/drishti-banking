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
import com.ash.drishtiplatform.banking.compute.var.VarBook;
import com.ash.drishtiplatform.framework.compute.vector.OrdinalSet;
import com.ash.drishtiplatform.framework.server.security.Entitlements;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Who sees what of the VaR engine (VAR_GUIDE.md section 9). Each role is given, per node of a hierarchy, one of two levels
 * ({@code drishti.var.access.<role>[<node>]}): {@code positions} (the node's numbers, its children, its positions and their trades) or
 * {@code aggregate} (the node's numbers and every node beneath it, never a position or a trade). A role with no entry sees every node
 * at {@code positions} level when it may open the vector kind; a caller who may not open it sees nothing.
 *
 * <p>A scope is computed over the trades the viewer may see; the rest are excluded and counted. A scope naming positions, trades or a
 * rule must name only trades the viewer sees at {@code positions} level (otherwise a rule could probe single trades through aggregates).
 */
final class VarAccess {

    /**
     * What one viewer may see on one date.
     *
     * @param visible the trades whose numbers count for the viewer (either level)
     * @param positions the trades the viewer may see one by one (positions level)
     * @param full every trade at positions level (no restriction)
     * @param signature the cache key part: equal for viewers who see the same
     * @param ruled the kind ({@code trade}, {@code position}) a row rule of the viewer is on, so that they see figures by node alone; null: none
     */
    record View(OrdinalSet visible, OrdinalSet positions, boolean full, String signature, String ruled) {

        View(OrdinalSet visible, OrdinalSet positions, boolean full, String signature) {
            this(visible, positions, full, signature, null);
        }

        /** The end of a refusal of single positions or trades: the row rule it comes from; empty when the node levels say so. */
        String why() {
            return ruled == null ? "" : VarAccess.why(ruled);
        }

        boolean seesPositions(OrdinalSet set) {
            return full || positions.containsAll(set);
        }
    }

    private final VarProperties props;
    private final Entitlements entitlements;
    /**
     * The views built, per date, version, currency and role set: bounded by their bitsets' bytes ({@code drishti.var.view-cache-mb}) and an
     * idle hour, and released with their date ({@link #forget}); a user whose roles change gets a new key, the old one ages out.
     */
    private final com.github.benmanes.caffeine.cache.Cache<String, View> views;

    private final java.util.function.BooleanSupplier engineRoute;

    /** The setting that opens VaR to a role without an entry in {@code drishti.var.access}: {@code none} (the default) or {@code all}. */
    static final String DEFAULT_SETTING = "drishti.module.banking.var.access-default";

    /**
     * Whether a role without an entry in {@code drishti.var.access} sees no node ({@code drishti.module.banking.var.access-default: none}, the default, with security on);
     * false: it sees every node ({@code all}, and always with security off).
     */
    private final boolean closedByDefault;

    /** @param engineRoute whether the site's route is the engine ({@code drishti.module.banking.var.route}) */
    VarAccess(VarProperties props, Entitlements entitlements, java.util.function.BooleanSupplier engineRoute) {
        this(props, entitlements, engineRoute, false);
    }

    /** @param closedByDefault a role without an entry sees no node ({@link #DEFAULT_SETTING} {@code none}, security on) */
    VarAccess(VarProperties props, Entitlements entitlements, java.util.function.BooleanSupplier engineRoute, boolean closedByDefault) {
        this.closedByDefault = closedByDefault;
        this.engineRoute = engineRoute;
        this.props = props;
        this.entitlements = entitlements;
        this.views = com.github.benmanes.caffeine.cache.Caffeine.newBuilder().maximumWeight(Math.max(1L, props.viewCacheMb()) << 20)
                .weigher((String k, View v) -> weight(v)).expireAfterAccess(java.time.Duration.ofHours(1)).recordStats().build();
    }

    private static int weight(View v) {
        long b = 64L + (long) v.visible().words().length * 8 + (v.positions() == v.visible() ? 0 : (long) v.positions().words().length * 8);
        return (int) Math.min(Integer.MAX_VALUE, b);
    }

    /** Releases the views of a date (every version and currency); null releases them all. */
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
     * The viewer's view of the date (cached per date and role set); refused when the caller may not open the vectors at all. The server
     * itself ({@code p} null: the official end-of-day captures) sees every node at positions level.
     */
    View view(Principal p, VarDate date) {
        if (p == null) {
            return views.get(date.date() + "@" + date.version() + "@" + date.currency() + "|server", s -> build(Map.of(), date.book(), s));
        }
        requireVar(p);
        Map<String, String> levels = levels(p);
        String ruled = ruled(p);
        String sig = date.date() + "@" + date.version() + "@" + date.currency() + "|" + new java.util.TreeMap<>(levels) + (ruled == null ? "" : "|figures:" + ruled);
        return views.get(sig, s -> {
            View v = build(levels, date.book(), s);
            return ruled == null ? v : new View(v.visible(), OrdinalSet.empty(), false, s, ruled);
        });
    }

    /**
     * The kind of single trades or positions on which one of the caller's roles has a row rule ({@code drishti.security.roles.<role>.rows}), or null. VaR
     * does not test the rule trade by trade: such a viewer sees the figures of the nodes and nothing that names or shows one position or trade.
     */
    /** {@code 403} in words unless the person may see VaR at all (its kind) and no row rule on another input closes it ({@link #open}). */
    void requireVar(Principal p) {
        if (!mayKind(p, props.kinds().vector())) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, "your role may not see VaR (the kind " + props.kinds().vector() + ")");
        }
        open(p);
    }

    String ruled(Principal p) {
        return java.util.stream.Stream.of("trade", props.kinds().position()).filter(k -> entitlements.rowRule(p, k).isPresent()).findFirst().orElse(null);
    }

    /** The cause of a refusal of single positions or trades: the row rule on {@code kind}. */
    static String why(String kind) {
        return " (your role has a row rule on the kind " + kind + ", so VaR gives you figures by node and no single position or trade)";
    }

    /** The node levels the caller's roles give (a later role widens: positions beats aggregate); empty: no restriction. */
    Map<String, String> levels(Principal p) {
        com.ash.drishtiplatform.api.kernel.services.Engines.Grants g = granted(p);
        if (g != null) {
            return g.all() ? Map.of() : new LinkedHashMap<>(g.levels());
        }
        Map<String, String> out = new LinkedHashMap<>();
        for (String role : p.roles() == null ? java.util.List.<String>of() : p.roles()) {
            Map<String, String> m = props.access().get(role);
            if (m == null) {
                continue;
            }
            m.forEach((node, level) -> {
                String l = level.trim().toLowerCase(Locale.ROOT);
                if (l.equals("positions") || !out.containsKey(node)) {
                    out.put(node, l.equals("positions") ? "positions" : "aggregate");
                }
            });
        }
        return out;
    }

    private static View build(Map<String, String> levels, VarBook book, String sig) {
        if (levels.isEmpty()) {
            OrdinalSet all = book.all();
            return new View(all, all, true, "all|" + sig);
        }
        OrdinalSet visible = OrdinalSet.empty();
        OrdinalSet positions = OrdinalSet.empty();
        for (Map.Entry<String, String> e : levels.entrySet()) {
            VarBook.Node n = book.node(e.getKey());
            if (n == null) {
                continue;
            }
            visible = visible.or(n.members());
            if (e.getValue().equals("positions")) {
                positions = positions.or(n.members());
            }
        }
        return new View(visible, positions, false, sig);
    }

    /** True when the field (any naming convention) is masked for the caller: its value is shown as {@code •••} in every answer. */
    boolean masked(Principal p, String field) {
        return p != null && entitlements.masked(p, field);
    }

    /** True when the masks follow copies of a masked value for the caller ({@code drishti.security.mask-copies}): any text may hold one. */
    boolean masksValues(Principal p) {
        return p != null && entitlements != null && entitlements.masksValues(p);
    }

    /**
     * Whether the caller may open a vector kind ({@code pnl-vector}, {@code scenario-pv}): VaR asks the framework here and nowhere else. A person with a row
     * rule on it keeps VaR where the site's route is the engine, which answers over the rows the rule leaves; the server's own route applies no such rule.
     */
    private boolean mayKind(Principal p, String kind) {
        return engineRoute.getAsBoolean() ? entitlements.mayOpenKind(p, kind) : entitlements.mayOpen(p, kind);
    }

    /** Refuses as the framework does, also while the kind's command is off or its pack suspended: every VaR address that does not go through {@link #view} asks this. */
    void requireKind(Principal p, String kind) {
        if (engineRoute.getAsBoolean()) {
            entitlements.requireOpenKind(p, kind);
        } else {
            entitlements.requireOpen(p, kind);
        }
    }

    /**
     * True when the caller sees every node at positions level and every trade (the official history and the official captures are theirs to
     * read: a record covers all trades, also those a row rule hides).
     */
    boolean seesAll(Principal p) {
        return p == null || levels(p).isEmpty() && !noEntry(p) && ruled(p) == null && everyRow(p) && mayKind(p, props.kinds().vector());
    }

    /** The kinds the market-risk engine reads beside those of {@code drishti.var.kinds} (engines/market-risk.yaml, {@code inputs}). */
    static final java.util.List<String> ENGINE_KINDS = java.util.List.of("var-official", "var-official-synthetic", "desk-pnl", "pnl-history", "risk-factor");

    /** The kinds whose row rules the engine applies. */
    java.util.List<String> engineKinds() {
        VarProperties.Kinds k = props.kinds();
        return java.util.stream.Stream.concat(java.util.stream.Stream.of(k.vector(), k.scenarioPv(), k.scenarioSet(), k.fxScenario(), k.limit()),
                ENGINE_KINDS.stream()).toList();
    }

    /**
     * Why no route gives the caller a VaR figure, or null. A row rule on the P&amp;L vectors or the scenario PVs is a rule on trades: the engine answers
     * over the rows left. A rule on any other kind the engine reads would cut that input and leave the rest whole (a backtest over some desks' P&amp;L
     * against everybody's VaR). A rule on a kind that names the nodes (desk, book) limits its records, not VaR: the node levels say which nodes a
     * person sees, with their names.
     */
    String closed(Principal p) {
        if (p == null || p == EngineVectors.SYSTEM) {
            return null;
        }
        if (noEntry(p)) {
            return NO_NODES;
        }
        java.util.List<String> trades = java.util.List.of(props.kinds().vector(), props.kinds().scenarioPv());
        String part = engineKinds().stream().filter(k -> !trades.contains(k) && entitlements.rowRule(p, k).isPresent()).findFirst().orElse(null);
        return part == null ? null : "VaR gives you no figure: your role has a row rule on the kind " + part + ", and a figure over part of it and the whole of the other inputs "
                + "would be wrong. VaR takes row rules on " + String.join(" and ", trades) + "; drishti.var.access limits a role to nodes";
    }

    /**
     * True when VaR is closed to {@code p} by default: none of their roles has an entry in {@code drishti.var.access} and the site closes such roles
     * ({@link #DEFAULT_SETTING} {@code none}). The server itself never is.
     */
    boolean noEntry(Principal p) {
        if (p == null || p == EngineVectors.SYSTEM) {
            return false;
        }
        com.ash.drishtiplatform.api.kernel.services.Engines.Grants g = granted(p);
        return g != null ? !g.all() && g.levels().isEmpty() : closedByDefault && levels(p).isEmpty();
    }

    /**
     * Where a person's node grants are read: the kernel's one home ({@code Engines.grants}, from the engine file's {@code access.grants}), the same
     * grants the engine is given; null (no engine here, or its file names none) reads {@code drishti.var.access} as before.
     */
    private volatile java.util.function.Function<Principal, com.ash.drishtiplatform.api.kernel.services.Engines.Grants> grants;

    /** Reads the grants from {@code source} (the server's set-up). */
    void grantsFrom(java.util.function.Function<Principal, com.ash.drishtiplatform.api.kernel.services.Engines.Grants> source) {
        this.grants = source;
    }

    private com.ash.drishtiplatform.api.kernel.services.Engines.Grants granted(Principal p) {
        var source = grants;
        return source == null || p == null || p == EngineVectors.SYSTEM ? null : source.apply(p);
    }

    /** What a person whose roles have no entry is told, on every way out ({@link #closed}). */
    static final String NO_NODES = "VaR shows you no node: none of your roles is given nodes in drishti.var.access, and a role without an entry sees nothing ("
            + DEFAULT_SETTING + " is none). An administrator gives your role its nodes there, or sets " + DEFAULT_SETTING + " to all";

    /**
     * The roles that open the VaR kind and have no entry in {@code drishti.var.access}, while the site closes such roles (Admin → Health and the
     * start-up warning); empty otherwise. {@code roles}: the configured roles, each to whether it opens {@code kind}.
     */
    java.util.List<String> unlisted(java.util.function.Predicate<String> opensVar, java.util.Collection<String> roles) {
        if (!closedByDefault) {
            return java.util.List.of();
        }
        return roles.stream().filter(r -> !props.access().containsKey(r) && opensVar.test(r)).sorted().toList();
    }

    /**
     * The warning of {@link #unlisted} over the configured roles, each asked here whether it opens {@code kind} (the one place that asks who may
     * open the vectors); null when there is none.
     */
    String unlistedWarning(com.ash.drishtiplatform.framework.server.security.RoleCatalog roles, String kind) {
        Map<String, Boolean> opens = new java.util.TreeMap<>();
        roles.all().forEach(r -> opens.put(r.name(), r.mayOpen(kind)));
        return unlistedWarning(unlisted(r -> Boolean.TRUE.equals(opens.get(r)), opens.keySet()));
    }

    /**
     * The warning when security is off and {@code drishti.var.access} has entries (one per role): with security off there are no roles, so every
     * person sees every node and the entries limit nobody. Null otherwise.
     */
    static String securityOffWarning(boolean securityOn, int roles) {
        return securityOn || roles == 0 ? null : "Security is off (drishti.security.enabled: false): VaR shows every node to everyone, and the entries of "
                + "drishti.var.access (" + roles + (roles == 1 ? " role" : " roles") + ") limit nobody. Switch security on for the node limits to apply";
    }

    /** The warning that names {@link #unlisted} roles, or null when there are none. */
    static String unlistedWarning(java.util.List<String> roles) {
        return roles.isEmpty() ? null : "VaR shows no node to the role" + (roles.size() == 1 ? " " : "s ") + String.join(", ", roles)
                + ": each opens the VaR kind and has no entry in drishti.var.access (" + DEFAULT_SETTING + " is none). Give each role its nodes, "
                + "or set " + DEFAULT_SETTING + " to all for every node, as before";
    }

    /** Refuses, with the cause, a caller no route gives a VaR figure ({@link #closed}). */
    void open(Principal p) {
        String closed = closed(p);
        if (closed != null) {
            throw new DrishtiException(ErrorCode.FORBIDDEN, closed);
        }
    }

    /** True when none of the caller's roles has a row rule on a kind the engine reads: what it answers them is read over every row. */
    boolean everyRow(Principal p) {
        return engineKinds().stream().allMatch(k -> entitlements.rowRule(p, k).isEmpty());
    }

    /** True when a text may name any trade of a date to {@code p}: no node level and no row rule limits them (null: the server itself). */
    boolean mayName(Principal p) {
        return p == null || p == EngineVectors.SYSTEM || levels(p).isEmpty() && !noEntry(p) && ruled(p) == null && everyRow(p);
    }

    /** Whether the viewer sees a node's numbers (some of its trades are visible). */
    static boolean seesNode(View v, VarBook.Node n) {
        return v.full() || v.visible().intersects(n.members());
    }
}
