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
package com.ash.drishtiplatform.banking.exposure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import com.ash.drishtiplatform.api.AsOf;
import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import com.ash.drishtiplatform.banking.official.EngineVersions;
import com.ash.drishtiplatform.framework.engine.source.SourceRegistry;
import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * A date's exposure on the in-tree route is of one version of every table it reads, on real Delta tables: the run, the paths and the netting
 * sets' reference are never of two loads, a date whose tables keep moving is refused and asked again, and an official record names the versions its
 * figures were computed from. The loads are placed by the loader's own reads (no timing).
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/exposure-api", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.simulation-run=ccr-lake", "drishti.sources.routes.exposure-path=ccr-lake",
        "drishti.sources.routes.netting-set=ccr-lake", "drishti.sources.routes.csa=ccr-lake", "drishti.sources.routes.collateral-balance=ccr-lake",
        "drishti.sources.routes.counterparty=ccr-lake", "drishti.sources.routes.counterparty-group=ccr-lake",
        "drishti.sources.routes.exposure-result=exposure-engine",
        "drishti.ccr.exposure.official.on-start=false", "drishti.ccr.exposure.close-grace-seconds=0", "drishti.var.official.on-start=false",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.redact[0]=NAME",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.security.roles.masked.kinds[0]=*", "drishti.security.roles.masked.raw=false",
        "drishti.security.roles.agg.kinds[0]=*", "drishti.security.roles.agg.raw=true", "drishti.ccr.exposure.access.agg[CP-1]=aggregate",
        "drishti.security.roles.other.kinds[0]=*", "drishti.security.roles.other.raw=true", "drishti.ccr.exposure.access.other[CP-2]=trades",
        "drishti.security.roles.curves.kinds[0]=curve",
        // no book is built ahead: the loads are placed inside the builds the tests ask for
        "drishti.hot.target.exposure.resident-dates=0", "drishti.hot.target.exposure.window-dates=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@Import(PinnedBusinessDate.class)
class ExposureOneLoadTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("exposure-api");
    }

    static Path lake;
    private static final AtomicInteger DAYS = new AtomicInteger();
    private static final List<String> KINDS = List.of("simulation-run", "exposure-path", "netting-set", "csa", "collateral-balance", "counterparty",
            "counterparty-group");

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "exposure-one-load-" + System.nanoTime())).toAbsolutePath();
        ExposureLakeFixture.write(lake);
        r.add("test-connectors.ccr-lake.root", lake::toString);
        r.add("drishti.ccr.exposure.official.root", lake::toString);
    }

    @Autowired ExposureService service;
    @Autowired ExposureOfficial official;
    @Autowired SourceRouter router;
    @Autowired SourceRegistry registry;

    LocalDate day;
    private SourceRouter watched;

    @BeforeEach
    void aDayOfItsOwn() throws Exception {
        day = ExposureLakeFixture.DAY.minusDays(7L * DAYS.incrementAndGet());
        load(1);
        watched = spy(router);
        ReflectionTestUtils.setField(service.loader(), "router", watched);
    }

    private final List<org.assertj.core.api.ThrowingConsumer<SourceRouter>> hooks = new java.util.ArrayList<>();

    /** Adds a hook to the loader's router: on a new spy, put in place when it is complete (a background check of the hot memory may be reading). */
    private void hook(org.assertj.core.api.ThrowingConsumer<SourceRouter> h) {
        hooks.add(h);
        SourceRouter s = spy(router);
        hooks.forEach(x -> x.accept(s));
        watched = s;
        ReflectionTestUtils.setField(service.loader(), "router", s);
    }

    @AfterEach
    void theRealRouterAgain() {
        ReflectionTestUtils.setField(service.loader(), "router", router);
        official.engine(null);
    }

    /** A load of the day commits (its paths times {@code factor}) and its tables' new versions are seen. */
    private void load(double factor) throws Exception {
        commit(KINDS, () -> ExposureLakeFixture.write(lake, day, factor));
    }

    /** Commits {@code write} and returns once the connector serves the new version of each table (it looks every second). */
    private void commit(List<String> kinds, org.assertj.core.api.ThrowableAssert.ThrowingCallable write) throws Exception {
        Map<String, Object> before = new LinkedHashMap<>();
        kinds.forEach(k -> before.put(k, router.dataVersion(k, AsOf.of(day))));
        try {
            write.call();
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
        long end = System.nanoTime() + 30_000_000_000L;
        for (String k : kinds) {
            registry.written(k);
            while (router.dataVersion(k, AsOf.of(day)).equals(before.get(k)) || !router.heldDates(k).orElse(new java.util.TreeSet<>()).contains(day)) {
                assertThat(System.nanoTime()).as("the connector sees the load of " + k).isLessThan(end);
                Thread.sleep(20);
            }
        }
    }

    /** Runs {@code then} each time the loader is about to read the day's paths: the run and the reference are read already. */
    private void beforeThePaths(org.assertj.core.api.ThrowableAssert.ThrowingCallable then) throws Exception {
        hook(r -> doAnswer(inv -> {
            if (day.equals(inv.<AsOf>getArgument(3).businessDate())) {
                try {
                    then.call();
                } catch (Throwable e) {
                    throw new IllegalStateException(e);
                }
            }
            return inv.callRealMethod();
        }).when(r).vectors(any(), any(), any(), any(), any()));
    }

    private Map<String, Object> lakeVersions() {
        Map<String, Object> out = new LinkedHashMap<>();
        KINDS.forEach(k -> out.put(k, router.dataVersion(k, AsOf.of(day)).orElseThrow()));
        return out;
    }

    private Map<String, Object> named(ExposureDate d) {
        Map<String, Object> out = new LinkedHashMap<>();
        KINDS.forEach(k -> out.put(k, d.versions().get(k)));
        return out;
    }

    @Test
    void aLoadBetweenTheRunAndThePathsIsNeverHalfInTheBook() throws Exception {
        AtomicInteger loads = new AtomicInteger();
        beforeThePaths(() -> {
            if (loads.getAndIncrement() == 0) {
                load(5);
            }
        });
        ExposureDate d = service.date(day);
        assertThat(loads.get()).isPositive();
        assertThat(d.date()).isEqualTo(day);
        assertThat(named(d)).as("the paths are the second load's, so is everything the date names").isEqualTo(lakeVersions());
    }

    @Test
    void aDateWhoseTablesMoveInEveryBuildIsRefusedAndAnsweredOnceTheyRest() throws Exception {
        AtomicInteger loads = new AtomicInteger(1);
        beforeThePaths(() -> load(loads.incrementAndGet()));
        Throwable t = catchThrowable(() -> service.date(day));
        assertThat(t).isInstanceOf(DrishtiException.class).hasMessageContaining("changed while").hasMessageContaining("ask again");
        assertThat(loads.get()).as("built again once, then refused").isEqualTo(3);
        theRealRouterAgain();
        assertThat(named(service.date(day))).as("the refusal is not remembered").isEqualTo(lakeVersions());
    }

    @Test
    void everyTableALoadReadsIsOneItsVersionsName() {
        ExposureDate d = service.date(day);
        java.util.Set<String> read = new java.util.TreeSet<>();
        mockingDetails(watched).getInvocations().forEach(i -> {
            switch (i.getMethod().getName()) {
                case "vectors", "columns", "documents", "listAcross", "bulk", "scan" -> read.add(String.valueOf((Object) i.getArgument(0)));
                case "fetchAll" -> ((java.util.Collection<?>) i.getArgument(0)).forEach(r -> read.add(((com.ash.drishtiplatform.api.EntityRef) r).kind()));
                default -> { }
            }
        });
        assertThat(read).containsAll(KINDS);
        assertThat(d.versions().keySet()).as("a table read without being listed can change under a build unseen").containsAll(read);
    }

    @Test
    void noOfficialRecordIsMadeOfAnEngineRunOfAnotherLoadThanTheBook() throws Exception {
        String first = router.dataVersion("exposure-path", AsOf.of(day)).orElseThrow();
        load(5);
        java.util.concurrent.atomic.AtomicReference<String> ran = new java.util.concurrent.atomic.AtomicReference<>(first);
        ExposureEnginePath engine = mock(ExposureEnginePath.class);
        when(engine.engine(any())).thenReturn(true);
        when(engine.officialFigures(any(), any(), any())).thenAnswer(inv -> {
            EngineAnswer a = mock(EngineAnswer.class);
            when(a.inputStamps()).thenReturn(Map.of("paths", "exposure-path=" + ran.get()));
            EngineVersions.saw(a);
            return new ExposureOfficial.Figures() {
                @Override
                public Map<String, Object> of(String scope) {
                    return Map.of("ce", 1L, "epe", 1L, "eepe", 1L, "peakEe", 1L, "eadImm", 1L, "profile", List.of(), "nettingSets", 1, "trades", 1, "partialSets", 0);
                }

                @Override
                public Map<String, Object> trades() {
                    return Map.of();
                }

                @Override
                public Integer failed() {
                    return 0;
                }
            };
        });
        official.engine(() -> engine);
        Map<String, Object> out = official.capture(day);
        assertThat(service.official().index(day)).as("two loads in one record").isEmpty();
        assertThat(out.get("status")).isEqualTo("skipped");
        assertThat(String.valueOf(out.get("reason"))).contains("exposure-path");
    }

    @Test
    void noOfficialRecordIsMadeWhenTheEngineDoesNotSayWhatItRead() {
        ExposureEnginePath engine = mock(ExposureEnginePath.class);
        when(engine.engine(any())).thenReturn(true);
        when(engine.officialFigures(any(), any(), any())).thenAnswer(inv -> {
            EngineAnswer a = mock(EngineAnswer.class);
            when(a.inputStamps()).thenReturn(Map.of("paths", "exposure-path=?", "run", "simulation-run=" + router.dataVersion("simulation-run", AsOf.of(day)).orElseThrow()));
            EngineVersions.saw(a);
            ExposureOfficial.Figures f = mock(ExposureOfficial.Figures.class);
            when(f.of(any())).thenReturn(Map.of("ce", 1L, "epe", 1L, "eepe", 1L, "peakEe", 1L, "eadImm", 1L, "profile", List.of(), "nettingSets", 1, "trades", 1, "partialSets", 0));
            when(f.trades()).thenReturn(Map.of());
            return f;
        });
        official.engine(() -> engine);
        Map<String, Object> out = official.capture(day);
        assertThat(service.official().index(day)).as("nothing was compared").isEmpty();
        assertThat(out.get("status")).isEqualTo("skipped");
        assertThat(String.valueOf(out.get("reason"))).contains("do not name the version of exposure-path");
    }

    /** A record of the release before names fewer tables (no counterparty, no group): the upgrade alone writes no new version of it. */
    @Test
    void aRecordThatNamesFewerTablesIsNotMadeAgainByAnUpgrade() {
        assertThat(official.capture(day).get("status")).isNotEqualTo("skipped");
        Map<String, Object> index = new LinkedHashMap<>(service.official().index(day).orElseThrow());
        Map<String, Object> before = new LinkedHashMap<>();
        ((Map<?, ?>) index.get("inputs")).forEach((k, v) -> before.put(String.valueOf(k), v));
        assertThat(before.keySet()).contains("counterparty", "counterparty-group");
        before.keySet().removeAll(List.of("counterparty", "counterparty-group"));
        index.put("inputs", before);
        service.official().putIndex(day, index);
        assertThat(official.capture(day).get("status")).isEqualTo("unchanged");
        assertThat(service.official().index(day).orElseThrow().get("resultVersion")).isEqualTo(index.get("resultVersion"));
    }
}
