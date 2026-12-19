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
package com.ash.drishtiplatform.banking.hot;

import java.util.OptionalInt;
import org.springframework.core.env.PropertyResolver;

/**
 * A tier's own hot window (G20 ruling, 2026-12-19): the module's hot-dates setting is passed to the hot memory as the target's
 * {@code HotSpec.windowDates} only when the site sets the key. Not set, the window is empty and the server's {@code drishti.hot.window-dates}
 * applies; the module's default never overrides the server.
 */
public final class SiteHotDates {

    private SiteHotDates() {
    }

    /** {@code dates} (the bound value) when {@code key} is set and not blank in {@code env}, else empty. */
    public static OptionalInt of(PropertyResolver env, String key, int dates) {
        String v = env == null ? null : env.getProperty(key);
        return v == null || v.isBlank() ? OptionalInt.empty() : OptionalInt.of(dates);
    }
}
