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
package com.ash.drishtiplatform.banking.var;

import com.ash.drishtiplatform.api.AsOf;
import com.ash.drishtiplatform.framework.engine.source.Overrides;
import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The write-back corrections a VaR figure was computed on (owner decision 2026-12-29: engines compute on approved corrections, and each
 * capture records which): per input kind of the date, the kind's write-back revision and the ids of the changes whose values were laid
 * over its records. A capture keeps it beside its data versions, so a figure can be traced to the corrections it used.
 */
final class VarCorrections {

    /** A data version's write-back part, as the router appends it ({@code |edits=<revision>}). */
    private static final Pattern EDITS = Pattern.compile("edits=([^|,/]+)");

    private VarCorrections() {
    }

    /**
     * The corrections of the date's input kinds (the keys of {@code versions}, the data versions the load recorded): empty when none of them
     * has any. A kind whose corrections moved since the load says so ({@code changedSinceLoad}); the changes listed are those of now.
     */
    static Map<String, Object> of(SourceRouter router, Map<String, String> versions, LocalDate date) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (router == null || versions == null) {
            return out;
        }
        for (Map.Entry<String, String> e : versions.entrySet()) {
            String kind = e.getKey();
            Overrides o = router.overrides(kind, null, AsOf.of(date));
            String loaded = revision(e.getValue());
            if (o.changes().isEmpty() && loaded.isEmpty()) {
                continue;
            }
            Map<String, Object> m = new LinkedHashMap<>(o.provenance());
            m.putIfAbsent("revision", o.revision());
            m.putIfAbsent("changes", java.util.List.of());
            if (!loaded.equals(o.revision())) {
                m.put("loadedRevision", loaded);
                m.put("changedSinceLoad", true);
            }
            out.put(kind, m);
        }
        return out;
    }

    /** The write-back revision inside a data version (empty when it holds none). */
    static String revision(String version) {
        if (version == null) {
            return "";
        }
        Matcher m = EDITS.matcher(version);
        return m.find() ? m.group(1) : "";
    }
}
