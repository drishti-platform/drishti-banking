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

/**
 * The module's public base path: the console serves a module's API only under {@code /m/<module>} (the module proxy); the bare {@code /api/var/...}
 * routes were retired from the console in 2.9.11.i9e and answer 404. Every link or download this module hands to a browser is built here, once.
 */
public final class BankingPublicPaths {
    /** The module proxy's prefix for Banking. */
    public static final String BASE = "/m/banking";
    /** The VaR API under the module proxy. */
    public static final String VAR_API = BASE + "/api/var";

    private BankingPublicPaths() {
    }

    /** The positions with matured trades behind a scope and date. */
    public static String maturedScope(String query) {
        return VAR_API + "/scope/matured?" + query;
    }
}
