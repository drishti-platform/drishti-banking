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

import com.ash.drishtiplatform.api.AsOf;
import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import com.ash.drishtiplatform.framework.engine.source.Overrides;
import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The write-back corrections a VaR figure was computed on (owner decision 2026-12-29: engines compute on approved corrections, and each
 * capture records which): per input kind of the date, the kind's write-back revision and the ids of the changes whose values were laid
 * over its records, as they were when the date was loaded. The load remembers them ({@link #remember}); a capture reads what the load
 * remembered, never the corrections of the moment of the capture. A kind whose corrections moved after the load is said so on an ad hoc
 * capture; an official capture is refused ({@link #of} with {@code official}): the date is loaded again first.
 */
final class VarCorrections {

    /** A data version's write-back part, as the router appends it ({@code |edits=<revision>}). */
    private static final Pattern EDITS = Pattern.compile("edits=([^|,/]+)");
    /** Loads remembered (kind, revision, date): a few dates of a few kinds at a time. */
    private static final int REMEMBERED = 512;
    // (kind | revision | date) -> the provenance the load computed on; a revision names the kind's rows exactly, so it is never stale
    @com.ash.drishtiplatform.api.kernel.module.EngineWide("the corrections each load of this server computed on: a load is shared by every reader, "
            + "and the key (kind, revision, date) names no person")
    private static final Map<String, Map<String, Object>> LOADED = java.util.Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Map<String, Object>> e) {
            return size() > REMEMBERED;
        }
    });

    private VarCorrections() {
    }

    /**
     * Remembers, as a date is loaded, the corrections of each input kind whose data version names a write-back revision: the provenance the
     * load computes on. Refused like any read when the corrections cannot be read.
     */
    static void remember(SourceRouter router, Map<String, String> versions, LocalDate date) {
        if (router == null || versions == null) {
            return;
        }
        for (Map.Entry<String, String> e : versions.entrySet()) {
            String loaded = revision(e.getValue());
            if (loaded.isEmpty()) {
                continue;
            }
            Overrides o = router.overrides(e.getKey(), null, AsOf.of(date));
            if (o.revision().equals(loaded)) {                 // the corrections of the versions the load recorded
                LOADED.put(key(e.getKey(), loaded, date), provenance(o));
            }
        }
    }

    /**
     * The corrections of the date's input kinds (the keys of {@code versions}, the data versions the load recorded), as the load computed
     * on them: empty when none of them has any. A kind whose corrections moved since the load: an ad hoc capture says so
     * ({@code changedSinceLoad}, {@code loadedRevision}) and lists the load's changes when the load remembered them (none otherwise:
     * the changes of now are never listed as the ones used); an official capture is refused.
     */
    static Map<String, Object> of(SourceRouter router, Map<String, String> versions, LocalDate date, boolean official) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (router == null || versions == null) {
            return out;
        }
        for (Map.Entry<String, String> e : versions.entrySet()) {
            String kind = e.getKey();
            String loaded = revision(e.getValue());
            // one read of the kind's corrections: its revision is the one compared with the load, and its changes the ones listed when it
            // has not moved (a second read could see a correction applied between the two); unreadable: refused (CorrectionsUnreadable)
            Overrides o = router.overrides(kind, null, AsOf.of(date));
            String now = o.revision();
            if (now.isEmpty() && loaded.isEmpty()) {
                continue;
            }
            boolean moved = !loaded.equals(now);
            if (moved && official) {
                throw new DrishtiException(ErrorCode.STALE_REVISION, "the write-back corrections of " + kind + " on " + date + " moved after the date "
                        + "was loaded (revision " + (loaded.isEmpty() ? "none" : loaded) + ", now " + (now.isEmpty() ? "none" : now) + "): an official "
                        + "capture is computed on the corrections it records; load the date again, then capture");
            }
            Map<String, Object> m = new LinkedHashMap<>();
            Map<String, Object> atLoad;
            if (loaded.isEmpty()) {
                atLoad = provenance(Overrides.NONE);           // nothing was laid over the kind when it was loaded
            } else if (!moved) {
                atLoad = provenance(o);                        // same revision, same rows: what the load computed on
            } else {
                atLoad = LOADED.get(key(kind, loaded, date));
            }
            if (atLoad != null) {
                m.putAll(atLoad);
            } else {
                m.put("revision", loaded);
                m.put("changesKept", false);                    // the load's changes were not kept on this node (another node, a restart)
            }
            if (moved) {
                m.put("loadedRevision", loaded);
                m.put("revisionNow", now);
                m.put("changedSinceLoad", true);
            }
            out.put(kind, m);
        }
        return out;
    }

    private static Map<String, Object> provenance(Overrides o) {
        Map<String, Object> m = new LinkedHashMap<>(o.provenance());
        m.putIfAbsent("revision", o.revision());
        m.putIfAbsent("changes", List.of());
        m.putIfAbsent("entities", 0);
        return m;
    }

    private static String key(String kind, String revision, LocalDate date) {
        return kind + "|" + revision + "|" + date;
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
