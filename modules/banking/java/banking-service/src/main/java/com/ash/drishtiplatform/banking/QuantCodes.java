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
package com.ash.drishtiplatform.banking;

import com.ash.drishtiplatform.quant.QuantException;
import com.ash.drishtiplatform.quant.simm.Simm;

/**
 * Banking's one table from Drishti Quant's neutral refusals to the platform's DRS- codes. Quant names a cause
 * ({@link QuantException.Reason}) and a detail; the texts the SIMM and FRTB services have always shown, and the guides quote, start with
 * the code. Every site that tells a Quant refusal goes through here, so the text is the one of the releases before Drishti Quant, byte
 * for byte (the same table as Drishti Risk's {@code QuantCodes}, which Banking cannot see).
 */
public final class QuantCodes {

    private QuantCodes() {}

    /** The code of a refusal reason. */
    public static String code(QuantException.Reason r) {
        return switch (r) {
            case FACTOR_DICTIONARY -> "DRS-5322";
            case SIMM_PARAMETERS -> "DRS-5333";
            case SIMM_LEFT_OUT -> "DRS-5331";
            case SIMM_NEEDS_IMPLIED_VOL -> "DRS-5336";
        };
    }

    /** The text of a thrown refusal: its code, a space, its detail. */
    public static String message(QuantException e) {
        return code(e.reason()) + " " + e.getMessage();
    }

    /** The message of any exception: a Quant refusal with its code, anything else as it is. */
    public static String message(RuntimeException e) {
        return e instanceof QuantException q ? message(q) : e.getMessage();
    }

    /** The same refusal as the plain argument error it was before Drishti Quant, with the coded text. */
    public static IllegalArgumentException coded(QuantException e) {
        return new IllegalArgumentException(message(e), e);
    }

    /** The text of an element SIMM left out: its code, a space, the reason. */
    public static String text(Simm.Refusal r) {
        return code(r.kind()) + " " + r.reason();
    }
}
