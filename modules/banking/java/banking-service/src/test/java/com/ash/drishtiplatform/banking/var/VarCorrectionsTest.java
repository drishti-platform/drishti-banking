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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.AsOf;
import com.ash.drishtiplatform.api.EntityDocument;
import com.ash.drishtiplatform.api.EntityRef;
import com.ash.drishtiplatform.api.Subscription;
import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.framework.common.JsonCodec;
import com.ash.drishtiplatform.framework.engine.source.DocumentLayer;
import com.ash.drishtiplatform.framework.engine.source.Overrides;
import com.ash.drishtiplatform.framework.engine.source.SourceRegistry;
import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import com.ash.drishtiplatform.framework.engine.source.SourcesProperties;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * A VaR capture records the write-back corrections it was computed on (owner decision 2026-12-29): per input kind, the revision and the
 * change ids; a kind whose corrections moved since the date was loaded says so; a capture computed on none records nothing.
 */
@Tag("module")
@Tag("module-banking")
class VarCorrectionsTest {

    static final LocalDate DAY = LocalDate.of(2026, 12, 1);

    /** A router whose trade corrections can be swapped (a correction applied after the load), at revision {@code revision[0]}. */
    private static SourceRouter router(String[] revision, String[] change) {
        var props = new SourcesProperties(Map.of(), null, Map.of(), Duration.ofSeconds(2), null, Map.of());
        SourceRouter r = new SourceRouter(new SourceRegistry(List.of(), props, new JsonCodec()), props, Executors.newVirtualThreadPerTaskExecutor());
        r.layer(new DocumentLayer() {
            @Override
            public EntityDocument apply(EntityDocument doc, AsOf asOf) {
                return doc;
            }

            @Override
            public Subscription watch(EntityRef ref, Runnable changed) {
                return Subscription.NONE;
            }

            @Override
            public boolean active() {
                return true;
            }

            @Override
            public Overrides overrides(String kind, java.util.Collection<String> paths, AsOf asOf) {
                return "trade".equals(kind) ? new Overrides(Map.of("T2", Map.of("BOOK", "CREDIT")), new TreeSet<>(Set.of(change[0])), revision[0]) : Overrides.NONE;
            }

            @Override
            public String revision(String kind) {
                return "trade".equals(kind) ? revision[0] : "";
            }
        });
        return r;
    }

    private static SourceRouter router(String revision) {
        return router(new String[] {revision}, new String[] {"chg-7"});
    }

    @Test
    @SuppressWarnings("unchecked")
    void theCaptureListsTheChangesOfEachCorrectedInputKind() {
        Map<String, String> versions = new LinkedHashMap<>();
        versions.put("var-vector", "delta=12");
        versions.put("trade", "delta=40|edits=1-abc");
        Map<String, Object> got = VarCorrections.of(router("1-abc"), versions, DAY, false);
        assertThat(got).containsOnlyKeys("trade");
        Map<String, Object> trade = (Map<String, Object>) got.get("trade");
        assertThat(trade).containsEntry("revision", "1-abc").containsEntry("changes", List.of("chg-7")).containsEntry("entities", 1)
                .doesNotContainKey("changedSinceLoad");
        assertThat(VarCorrections.of(router("1-abc"), versions, DAY, true)).isEqualTo(got);      // official: the same, nothing moved
    }

    /**
     * Review 4.4: a capture lists the corrections the load computed on, never those of the moment of the capture. A correction applied after
     * the load: the ad hoc capture says so and lists the load's changes; the official capture is refused (load the date again).
     */
    @Test
    @SuppressWarnings("unchecked")
    void aCaptureCarriesTheLoadsCorrectionsAndAnOfficialOneRefusesWhenTheyMoved() {
        String[] revision = {"1-load"};
        String[] change = {"chg-load"};
        SourceRouter r = router(revision, change);
        Map<String, String> versions = Map.of("trade", "delta=40|edits=1-load");
        VarCorrections.remember(r, versions, DAY);                     // the load
        revision[0] = "2-later";                                       // a correction applied after it
        change[0] = "chg-later";

        Map<String, Object> trade = (Map<String, Object>) VarCorrections.of(r, versions, DAY, false).get("trade");
        assertThat(trade).containsEntry("revision", "1-load").containsEntry("changes", List.of("chg-load")).containsEntry("loadedRevision", "1-load")
                .containsEntry("revisionNow", "2-later").containsEntry("changedSinceLoad", true);
        assertThat(trade.get("changes").toString()).doesNotContain("chg-later");

        assertThatThrownBy(() -> VarCorrections.of(r, versions, DAY, true)).isInstanceOf(DrishtiException.class)
                .hasMessageContaining("DRS-5007").hasMessageContaining("moved after the date was loaded").hasMessageContaining("load the date again");
    }

    @Test
    @SuppressWarnings("unchecked")
    void aLoadNotRememberedHereNamesNoChangesOfNow() {
        Map<String, Object> got = VarCorrections.of(router("2-def"), Map.of("trade", "delta=40|edits=1-unseen"), DAY, false);
        Map<String, Object> trade = (Map<String, Object>) got.get("trade");
        assertThat(trade).containsEntry("revision", "1-unseen").containsEntry("loadedRevision", "1-unseen").containsEntry("changedSinceLoad", true)
                .containsEntry("changesKept", false).doesNotContainKey("changes");
        // corrections that appeared after a load that had none: the load computed on none
        Map<String, Object> none = (Map<String, Object>) VarCorrections.of(router("1-abc"), Map.of("trade", "delta=40"), DAY, false).get("trade");
        assertThat(none).containsEntry("changes", List.of()).containsEntry("changedSinceLoad", true);
    }

    @Test
    void noCorrectionsRecordNothing() {
        assertThat(VarCorrections.of(router("1-abc"), Map.of("var-vector", "delta=12"), DAY, false)).isEmpty();
        assertThat(VarCorrections.revision("a=1|edits=3-ff")).isEqualTo("3-ff");
        assertThat(VarCorrections.revision("earlier:a=1,edits=3-ff")).isEqualTo("3-ff");
        assertThat(VarCorrections.revision("a=1")).isEmpty();
    }

    /**
     * R2: the revision compared with the load is the one of the same read whose changes are listed: a correction applied between a revision
     * read and an overrides read cannot slip through as "not moved"; one read per kind per capture.
     */
    @Test
    @SuppressWarnings("unchecked")
    void oneReadPerKindAndItsOwnRevisionIsTheOneCompared() {
        int[] reads = {0};
        var props = new SourcesProperties(Map.of(), null, Map.of(), Duration.ofSeconds(2), null, Map.of());
        SourceRouter r = new SourceRouter(new SourceRegistry(List.of(), props, new JsonCodec()), props, Executors.newVirtualThreadPerTaskExecutor());
        r.layer(new DocumentLayer() {
            @Override
            public EntityDocument apply(EntityDocument doc, AsOf asOf) {
                return doc;
            }

            @Override
            public Subscription watch(EntityRef ref, Runnable changed) {
                return Subscription.NONE;
            }

            @Override
            public boolean active() {
                return true;
            }

            @Override
            public Overrides overrides(String kind, java.util.Collection<String> paths, AsOf asOf) {
                reads[0]++;                                          // the rows as they are now: a later correction is in them
                return new Overrides(Map.of("T2", Map.of("BOOK", "CREDIT")), new TreeSet<>(Set.of("chg-new")), "2-new");
            }

            @Override
            public String revision(String kind) {
                return "1-load";                                     // an earlier read that still says what the load saw
            }
        });
        Map<String, String> versions = Map.of("trade", "delta=40|edits=1-load");
        Map<String, Object> trade = (Map<String, Object>) VarCorrections.of(r, versions, DAY, false).get("trade");
        assertThat(trade).containsEntry("changedSinceLoad", true).containsEntry("revisionNow", "2-new");
        assertThat(String.valueOf(trade.get("changes"))).doesNotContain("chg-new");
        assertThat(reads[0]).isEqualTo(1);
        assertThatThrownBy(() -> VarCorrections.of(r, versions, DAY, true)).hasMessageContaining("DRS-5007");
    }
}
