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
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import com.ash.drishtiplatform.api.kernel.services.EngineTable;
import com.ash.drishtiplatform.api.kernel.services.Engines;
import com.ash.drishtiplatform.api.kernel.services.Kernel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The SA-CCR part of the exposure what-if's proxy (method {@code addon}) and of the pre-deal check without a template: each candidate's scale
 * {@code SF x d x |delta|} (the supervisory factor of its asset class, its adjusted notional, its delta), asked of the SA-CCR module's engine
 * ({@code sa-ccr}, output {@code saccr-proxy}) through the kernel's engine host by its id. Banking holds no SA-CCR parameter and does not depend
 * on the module at build time: it is a sample, and when it is not installed or is off, the two proxy answers are refused in words, and everything else in
 * exposure works as before. The module is asked as the caller, so its answer keeps to what they may read.
 */
final class SaCcrProxy {

    /** The SA-CCR module's engine and the output that answers the proxy's scales. */
    static final String ENGINE = "sa-ccr";
    static final String OUTPUT = "saccr-proxy";
    /** The one command that adds the sample module which holds the factors. */
    static final String INSTALL = "python tools/drishti.py module add sa_ccr_py";

    /** One candidate as the proxy asks it: its id, its asset class in words, notional, delta and remaining life in years. */
    record Candidate(String id, String assetClass, double notional, double delta, double lifeYears) {}

    private final Supplier<Engines> engines;

    SaCcrProxy(Supplier<Engines> engines) {
        this.engines = engines;
    }

    /** The words of a refusal when the module is not here. */
    static String absent() {
        return "the proxy what-if (method addon) and the pre-deal check without a template take each trade's SA-CCR supervisory factor from the SA-CCR "
                + "module (sa_ccr_py, engine " + ENGINE + "), which is not installed or is off on this server. Add it with " + INSTALL + " (Admin > Modules "
                + "switches on one already installed), or use the exact method (paths, or a pre-deal check LIKE a booked trade), which does not need it";
    }

    /** True when the module's engine runs here. */
    boolean here() {
        Engines e = engines.get();
        return e != null && e.running(ENGINE);
    }

    /**
     * Each candidate's scale {@code SF x d x |delta|}, in the candidates' order.
     *
     * @param p the caller: the module is asked as them, so its answer keeps to what they may read (never null, never the server)
     * @throws DrishtiException {@code ENGINE_BLOCKED} when the module is not installed or is off, or refuses a candidate (its words)
     */
    double[] scales(Principal p, List<Candidate> candidates) {
        Objects.requireNonNull(p, "the SA-CCR module is asked as the caller, never without one");
        Engines e = engines.get();
        if (e == null || !e.running(ENGINE)) {
            throw new DrishtiException(ErrorCode.ENGINE_BLOCKED, absent());
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Candidate c : candidates) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("id", c.id());
            r.put("asset-class", c.assetClass() == null ? "" : c.assetClass());
            r.put("notional", c.notional());
            r.put("delta", c.delta());
            r.put("life-years", c.lifeYears());
            rows.add(r);
        }
        EngineAnswer a;
        try {
            a = e.ask(p, ENGINE, List.of(OUTPUT), Map.of("candidates", rows), Map.of());
        } catch (Kernel.Refused r) {
            throw new DrishtiException(ErrorCode.ENGINE_BLOCKED, "the SA-CCR module (engine " + ENGINE + ") refused the candidates: " + r.getMessage());
        }
        EngineTable t = a == null ? null : a.table(OUTPUT);
        if (t == null || t.rows() != candidates.size()) {
            throw new DrishtiException(ErrorCode.ENGINE_BLOCKED, "the SA-CCR module (engine " + ENGINE + ") answered no scale for "
                    + (t == null ? "the candidates" : (candidates.size() - t.rows()) + " of " + candidates.size() + " candidates"));
        }
        double[] out = new double[candidates.size()];
        for (int r = 0; r < t.rows(); r++) {
            int k = (int) t.integer("ROW_NO", r) - 1;                  // the module answers one row a candidate, numbered in the order given
            if (k < 0 || k >= out.length || t.isNull("SCALE", r)) {
                throw new DrishtiException(ErrorCode.ENGINE_BLOCKED, "the SA-CCR module (engine " + ENGINE + ") answered a row the candidates do not have");
            }
            out[k] = t.number("SCALE", r);
        }
        return out;
    }
}
