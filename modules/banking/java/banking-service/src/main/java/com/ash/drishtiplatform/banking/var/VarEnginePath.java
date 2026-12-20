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
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.api.kernel.services.Engines;
import java.util.Locale;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * R2 (docs/plans/R2_CUT_PLAN.md, "Switching a route"): the VaR routes answered by Drishti Risk's market-risk engine through the kernel's
 * {@link Engines} service, never by a Risk type. One switch per route family, {@code drishti.module.banking.var.route}: {@code engine}
 * (the shipped default, i8: Drishti Risk's JAR is in {@code lib/engines}) or {@code in-tree} (the rollback, {@code DRISHTI_VAR_ROUTE=in-tree}); a request may name its path ({@code path=engine} or
 * {@code path=in-tree}) so both answers can be compared on one server. The engine's figures are unrounded; the route rounds them to whole
 * units as the in-tree route does.
 */
@Component
public class VarEnginePath extends VarEngineWhatIf {

    static final String SETTING = "drishti.module.banking.var.route";   // engines/var.yaml

    VarEnginePath(ObjectProvider<Engines> engines, Environment env, ObjectProvider<VarService> service,
            ObjectProvider<com.ash.drishtiplatform.banking.RiskLimits> limits) {
        super(engines, env, service, limits);
    }

    /** The decay a smoothed view starts with when it names none: {@code drishti.module.banking.var.tail-decay} (0.5). */
    double tailDecayDefault() {
        return env.getProperty(VarTailRule.SETTING, Double.class, com.ash.drishtiplatform.quant.var.VarMath.DECAY_DEFAULT);
    }

    /**
     * True when this request's figures of {@code date} are the engine's: its own {@code path}, else the family's switch, unless the server answers
     * the date itself ({@link #ownRoute}: intraday updates, two runs, a pinned system ...). {@code date} null: a request without one date;
     * {@code p}: the viewer, refused a date of the server's own when a row rule of theirs would not be applied to it (null: the server itself). A
     * smoothed view ({@code rankRule=smoothed}) is answered in-tree: the same risk-market maths, the engine's outputs carry the instance's rule only.
     */
    public boolean engine(String requested, java.time.LocalDate date, Principal p) {
        if (!wanted(requested)) {
            ownFor(p, date, requested == null || requested.isBlank() ? "the server's own route answers it" : "the request names path=" + requested.trim());
            return false;
        }
        return ownRoute(date, p) == null;
    }

    /** {@link #engine} for figures of one date ({@code null}: the newest): the server's own say what was left out of them ({@link #leftOut}). */
    boolean figures(String requested, java.time.LocalDate date, Principal p) {
        boolean engine = engine(requested, date, p);
        if (!engine) {
            leftOut(date, p);
        }
        return engine;
    }

    /** True when the request, or the family's switch, names the engine, whatever the date. */
    boolean wanted(String requested) {
        if (!Double.isNaN(VarTailRule.requested(tailDecayDefault()))) {
            return false;
        }
        return is(requested != null && !requested.isBlank() ? requested : env.getProperty(SETTING, "in-tree"), "path");
    }

    private static boolean is(String route, String name) {
        return switch (route.trim().toLowerCase(Locale.ROOT)) {
            case "engine" -> true;
            case "in-tree" -> false;
            default -> throw new DrishtiException(ErrorCode.BAD_REQUEST, name + " is engine or in-tree, not " + route);
        };
    }

    /**
     * The one router's fallback: the engine's answer, or, for a shape answered in-tree by design ({@link InTreeShape}) and for a date the engine
     * does not answer ({@link InTreeDate}), the in-tree code's. The engine's other refusals and faults pass through untouched.
     */
    public static <T> T orInTree(java.util.function.Supplier<T> engine, java.util.function.Supplier<T> inTree) {
        try {
            return engine.get();
        } catch (InTreeShape shape) {
            return inTree.get();
        } catch (InTreeDate date) {
            return onOwnRoute(date, inTree::get);
        }
    }

    static final String CONSUMERS_SETTING = "drishti.module.banking.var.consumers.route";   // engines/var.yaml

    /** True when what reads VaR figures of {@code date} inside Drishti (the role Homes) asks the engine: the consumers' switch, and the date. */
    public boolean consumers(java.time.LocalDate date, Principal p) {
        if (!is(env.getProperty(CONSUMERS_SETTING, "in-tree"), CONSUMERS_SETTING)) {
            ownFor(p, date, "the server's own route answers it");
            return false;
        }
        return ownRoute(date, p) == null;
    }
}
