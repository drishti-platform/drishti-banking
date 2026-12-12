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
import com.ash.drishtiplatform.risk.market.calc.VarMath;
import java.util.Locale;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * The smoothed tail rule as a per-view choice (VAR_GUIDE.md section 18): the request parameters {@code rankRule=smoothed&tailDecay=0.5}. No
 * {@code rankRule} (or {@code standard}) is the instance's rule, the official figure, to the bit; {@code smoothed} reads this view's VaR as the
 * weighted tail ({@link VarMath}), the decay defaulting to the setting {@code drishti.module.banking.var.tail-decay}. A decay outside 0.20 to 0.80
 * is refused in words (400), never clamped. The instance setting {@code var.rank-rule} does not accept {@code smoothed}: the official number stays
 * the k-th worst.
 */
final class VarTailRule {

    static final String RULE = "rankRule";
    static final String DECAY = "tailDecay";
    static final String SETTING = "drishti.module.banking.var.tail-decay";

    private VarTailRule() {}

    /** The decay of the smoothed view the current request asks for, or NaN for the instance's rule. */
    static double requested(double defaultDecay) {
        RequestAttributes a = RequestContextHolder.getRequestAttributes();
        if (!(a instanceof ServletRequestAttributes s)) {
            return Double.NaN;
        }
        return parse(s.getRequest().getParameter(RULE), s.getRequest().getParameter(DECAY), defaultDecay);
    }

    /** {@link #requested} on the two words; a 400 in words when the rule is unknown or the decay is outside its bounds or not a number. */
    static double parse(String rule, String decay, double defaultDecay) {
        String r = rule == null ? "" : rule.strip().toLowerCase(Locale.ROOT);
        if (r.isEmpty() || r.equals("standard")) {
            if (decay != null && !decay.isBlank()) {
                throw new DrishtiException(ErrorCode.BAD_REQUEST, DECAY + " belongs to " + RULE + "=smoothed");
            }
            return Double.NaN;
        }
        if (!r.equals("smoothed")) {
            throw new DrishtiException(ErrorCode.BAD_REQUEST, RULE + " is standard or smoothed, not " + rule);
        }
        double d = defaultDecay;
        if (decay != null && !decay.isBlank()) {
            try {
                d = Double.parseDouble(decay.strip());
            } catch (NumberFormatException e) {
                throw new DrishtiException(ErrorCode.BAD_REQUEST, DECAY + " is a number from " + VarMath.DECAY_MIN + " to " + VarMath.DECAY_MAX + ", not " + decay);
            }
        }
        try {
            return VarMath.checkDecay(d);
        } catch (IllegalArgumentException e) {
            throw new DrishtiException(ErrorCode.BAD_REQUEST, e.getMessage());
        }
    }
}
