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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;

import com.ash.drishtiplatform.api.EntityDocument;
import com.ash.drishtiplatform.api.EntityRef;
import com.ash.drishtiplatform.api.PluginManifest;
import com.ash.drishtiplatform.api.SourceCapabilities;
import com.ash.drishtiplatform.api.SourceContext;
import com.ash.drishtiplatform.api.SourcePlugin;
import com.ash.drishtiplatform.framework.common.JsonCodec;
import com.ash.drishtiplatform.framework.engine.source.OfflineMode;
import com.ash.drishtiplatform.framework.engine.source.SourceRegistry;
import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import com.ash.drishtiplatform.framework.engine.source.SourcesProperties;
import org.junit.jupiter.api.Test;

/** The real router never throws for a source that fails: the temporary limit is then unknown, said, and nothing built on it is kept. */
class TemporaryLimitsRouterTest {

    /** A var-limit source that holds nothing, or fails. */
    public static final class Limits implements SourcePlugin {
        static volatile boolean down;

        public PluginManifest manifest() {
            return new PluginManifest("limits", "t", Set.of("var-limit"), SourceCapabilities.FETCH_ONLY);
        }

        public void start(SourceContext c) {}

        public Optional<EntityDocument> fetch(EntityRef ref) {
            if (down) {
                throw new IllegalStateException("the store is down");
            }
            return Optional.empty();
        }

        public void close() {}
    }

    @Test
    void aSiteWithNoLimitSourceReadsNothingAndSaysNothing() throws Exception {
        var props = new SourcesProperties(Map.of(), null, Map.of(), Duration.ofSeconds(1), null, new LinkedHashMap<>(), null, "off", null,
                Duration.ZERO);
        try (var registry = new SourceRegistry(List.of(), props, new JsonCodec(), com.ash.drishtiplatform.tools.concurrent.RetryPolicy.defaults(),
                new OfflineMode(false, Set.of())); var exec = Executors.newVirtualThreadPerTaskExecutor()) {
            TemporaryLimits limits = new TemporaryLimits(new SourceRouter(registry, props, exec), "var-limit", (d, n) -> null);
            String before = limits.revision();
            assertNull(limits.on(LocalDate.parse("2026-10-05"), "A"));
            assertEquals(before, limits.revision(), "kept answers stay usable");
        }
    }

    @Test
    void aFailingSourceIsSaidAndTheRevisionMovesButAMissingRecordIsNeither() throws Exception {
        var connectors = new LinkedHashMap<String, SourcesProperties.ConnectorSettings>();
        connectors.put("limit-store", new SourcesProperties.ConnectorSettings("limits", true, List.of("var-limit"), Map.of()));
        var plain = Map.of("limits", new SourcesProperties.PluginSettings(false, Map.of()));
        var props = new SourcesProperties(Map.of("var-limit", "limit-store"), null, plain, Duration.ofSeconds(1), null, connectors, null, "off", null,
                Duration.ZERO);
        try (var registry = new SourceRegistry(List.of(new Limits()), props, new JsonCodec(),
                com.ash.drishtiplatform.tools.concurrent.RetryPolicy.defaults(), new OfflineMode(false, Set.of()));
                var exec = Executors.newVirtualThreadPerTaskExecutor()) {
            TemporaryLimits limits = new TemporaryLimits(new SourceRouter(registry, props, exec), "var-limit", (d, n) -> null);
            LocalDate date = LocalDate.parse("2026-10-05");
            String before = limits.revision();
            assertNull(limits.on(date, "A"), "no record: the standing limit, nothing to say");
            assertEquals(before, limits.revision());
            Limits.down = true;
            TemporaryLimits.Applied a = limits.on(date, "B");
            assertNotNull(a, "a failed read is not an absent record");
            Map<String, Object> out = new LinkedHashMap<>();
            TemporaryLimits.say(out, 8_000_000, a);
            assertNotNull(out.get("limitWarning"));
            assertNotEquals(before, limits.revision(), "answers kept under the old revision are not served again");
        }
    }
}
