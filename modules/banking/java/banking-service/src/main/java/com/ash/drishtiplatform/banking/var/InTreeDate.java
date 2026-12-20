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
import java.time.LocalDate;

/**
 * A business date the market-risk engine does not answer ({@link VarRouteDates}): its rows hold what the engine refuses (intraday updates, two
 * runs, a record that contradicts itself ...). The engine path throws it; {@link VarEnginePath#routed} answers the same request for the same
 * date by the server's own route. Work that catches refusals to say "not available" lets this one pass.
 */
final class InTreeDate extends DrishtiException {

    private final LocalDate date;
    private final String reason;

    InTreeDate(LocalDate date, String reason) {
        super(ErrorCode.VAR_INCONSISTENT_DATE, reason);
        this.date = date;
        this.reason = reason;
    }

    /** The engine's words, without the code the server puts before its own. */
    String reason() {
        return reason;
    }

    LocalDate date() {
        return date;
    }
}
