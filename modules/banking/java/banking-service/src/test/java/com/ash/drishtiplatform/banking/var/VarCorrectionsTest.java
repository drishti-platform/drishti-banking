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

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.api.AsOf;
import com.ash.drishtiplatform.api.EntityDocument;
import com.ash.drishtiplatform.api.EntityRef;
import com.ash.drishtiplatform.api.Subscription;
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

    private static SourceRouter router(String revision) {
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
                return "trade".equals(kind) ? new Overrides(Map.of("T2", Map.of("BOOK", "CREDIT")), new TreeSet<>(Set.of("chg-7")), revision) : Overrides.NONE;
            }

            @Override
            public String revision(String kind) {
                return "trade".equals(kind) ? revision : "";
            }
        });
        return r;
    }

    @Test
    @SuppressWarnings("unchecked")
    void theCaptureListsTheChangesOfEachCorrectedInputKind() {
        Map<String, String> versions = new LinkedHashMap<>();
        versions.put("var-vector", "delta=12");
        versions.put("trade", "delta=40|edits=1-abc");
        Map<String, Object> got = VarCorrections.of(router("1-abc"), versions, DAY);
        assertThat(got).containsOnlyKeys("trade");
        Map<String, Object> trade = (Map<String, Object>) got.get("trade");
        assertThat(trade).containsEntry("revision", "1-abc").containsEntry("changes", List.of("chg-7")).containsEntry("entities", 1)
                .doesNotContainKey("changedSinceLoad");
    }

    @Test
    @SuppressWarnings("unchecked")
    void correctionsThatMovedSinceTheLoadAreSaidSo() {
        Map<String, Object> got = VarCorrections.of(router("2-def"), Map.of("trade", "delta=40|edits=1-abc"), DAY);
        Map<String, Object> trade = (Map<String, Object>) got.get("trade");
        assertThat(trade).containsEntry("revision", "2-def").containsEntry("loadedRevision", "1-abc").containsEntry("changedSinceLoad", true);
    }

    @Test
    void noCorrectionsRecordNothing() {
        assertThat(VarCorrections.of(router("1-abc"), Map.of("var-vector", "delta=12"), DAY)).isEmpty();
        assertThat(VarCorrections.revision("a=1|edits=3-ff")).isEqualTo("3-ff");
        assertThat(VarCorrections.revision("earlier:a=1,edits=3-ff")).isEqualTo("3-ff");
        assertThat(VarCorrections.revision("a=1")).isEmpty();
    }
}
