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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ash.drishtiplatform.api.extension.Extensions;
import com.ash.drishtiplatform.api.hot.HotScope;
import com.ash.drishtiplatform.api.kernel.home.FactSource;
import com.ash.drishtiplatform.api.kernel.home.HomeData;
import com.ash.drishtiplatform.api.kernel.home.HomeTable;
import com.ash.drishtiplatform.api.kernel.home.MeasureSource;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.banking.compute.ccr.ExposureBook;
import com.ash.drishtiplatform.banking.hot.TestReaderScope;
import com.ash.drishtiplatform.banking.var.VarHotNode;
import com.ash.drishtiplatform.framework.engine.time.BusinessDateProperties;
import com.ash.drishtiplatform.framework.engine.time.BusinessDates;
import com.ash.drishtiplatform.framework.packs.Pack;
import com.ash.drishtiplatform.framework.packs.PackRegistry;
import com.ash.drishtiplatform.framework.server.api.RecordReads;
import com.ash.drishtiplatform.framework.server.api.Searches;
import com.ash.drishtiplatform.framework.server.home.HomeCatalogue;
import com.ash.drishtiplatform.framework.server.home.HomeClock;
import com.ash.drishtiplatform.framework.server.home.HomeFacts;
import com.ash.drishtiplatform.framework.server.home.HomeProperties;
import com.ash.drishtiplatform.framework.server.home.HomeStore;
import com.ash.drishtiplatform.framework.server.home.MeasureSnapshotJob;
import com.ash.drishtiplatform.framework.server.security.PackAccess;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * i12 H8-4 gate: the non-HTTP entry points of the framework, driven from a bare thread (no request, no test scope: {@link TestReaderScope.Off})
 * with {@code drishti.hot.strict-scopes} on, reading a real mapped exposure book through the tier's own hold on a mapped date. The framework
 * caller (the home snapshot job; the Home facts computation) must open the reader scope itself, or the strict read is refused and the test fails.
 */
@Tag("module")
@Tag("module-banking")
@TestReaderScope.Off
class HotEntryPointsStrictTest {

    private static final LocalDate DAY = LocalDate.of(2026, 9, 30);
    private static final String DIGEST = "a".repeat(64);

    @TempDir
    Path dir;

    private ExposureTier tier;
    private ExposureBook book;

    @BeforeEach
    void open() {
        assertThat(HotScope.strict()).as("strict reader scopes are on in every Banking test JVM").isTrue();
        tier = new ExposureTier(ExposureTierHotTest.props(dir), VarHotNode.service(dir.resolve("hot")), dir.resolve("hot"), List.of("exposure-paths"))
                .start();
        book = tier.book(DAY, DIGEST, () -> ExposureOpenBooksReaderTest.build(tier.target(DAY, DIGEST), DIGEST)).book();
        assertThat(book.hot()).as("the date is mapped, not on the heap").isNotNull();
    }

    @AfterEach
    void close() {
        tier.close();
    }

    /** What an engine does for a request: hold the mapped book in the caller's scope and read it. */
    private double read(String site) {
        assertThat(tier.enter(book, site)).isTrue();
        return book.value(0)[0];
    }

    /** The kernel's fixture Home of a desk lead (its measures and panels, from the framework's test jar) with a layout of the panels the fixture defines. */
    private static Path copyFixture(Path to) throws IOException {
        Files.createDirectories(to);
        for (String f : List.of("desk-lead.measures.yaml", "desk.panels.yaml")) {
            try (InputStream in = HotEntryPointsStrictTest.class.getResourceAsStream("/home-fixture/" + f)) {
                Files.copy(in, to.resolve(f));
            }
        }
        Files.writeString(to.resolve("desk-lead.home.yaml"), """
                home: desk-lead
                title: Desk lead
                description: "Figures by desk and partner against limits"
                modules: [ market_data ]
                template: home@1
                arrange: allow
                measures: desk-lead.measures.yaml
                layout: cockpit
                layouts:
                  cockpit:
                    columns: [4, 5, 3]
                    areas:
                      - "desks counterparties side"
                    large:
                      columns: [4, 5, 3, 4]
                      areas:
                        - "desks counterparties side side"
                    panels:
                      desks: [ desk-limits ]
                      counterparties: [ partner-limits ]
                      side: [ history ]
                """);
        return to;
    }

    @Test
    void aMeasureSourceReadsAMappedDateInsideTheSnapshotJobsScope() throws Exception {
        Path homes = copyFixture(dir.resolve("homes"));
        Path data = Files.createDirectories(dir.resolve("home-data"));
        List<String> scopes = new ArrayList<>();
        MeasureSource source = new MeasureSource() {
            @Override
            public String engine() {
                return "sample";
            }

            @Override
            public boolean on() {
                return true;
            }

            @Override
            public boolean holds(LocalDate date) {
                return true;
            }

            @Override
            public OptionalDouble kpi(Principal p, String measure, Map<String, Object> args, LocalDate date) {
                return OptionalDouble.empty();
            }

            @Override
            public List<HomeData.LimitRow> limits(Principal p, String measure, String subjectKind, LocalDate date) {
                return List.of();
            }

            @Override
            public List<HomeData.MeasureValue> values(Principal p, String measure, String subjectKind, LocalDate date) {
                scopes.add(HotScope.currentName());
                return List.of(new HomeData.MeasureValue("desk", "DESK-A", measure, read("MeasureSource.values")));
            }
        };
        Clock fixed = Clock.fixed(Instant.parse("2026-11-20T18:00:00Z"), ZoneOffset.UTC);
        HomeClock clock = new HomeClock(new BusinessDates(new BusinessDateProperties(null, "UTC", null, "2026-11-20"), fixed), fixed);
        HomeCatalogue catalogue = new HomeCatalogue(new HomeProperties(true, homes.toString(), data.toString(),
                Map.of("desk-lead", List.of("desk-lead")), "17:00", 30), () -> {
                    try (var s = Files.list(homes)) {
                        return s.filter(f -> f.toString().endsWith(".yaml")).sorted().toList();
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                });
        assertThat(catalogue.faults()).as("the fixture Homes load: " + catalogue.faults()).isEmpty();
        assertThat(catalogue.all()).isNotEmpty();
        long before = HotScope.unscopedReads();
        int n = new MeasureSnapshotJob(catalogue, new HomeStore(data, 30), clock, List.of(source)).run(DAY, LocalTime.parse("17:00"));
        assertThat(n).as("the snapshot read the mapped book through the SPI").isPositive();
        assertThat(scopes).isNotEmpty().allMatch("home-snapshot 2026-09-30"::equals);
        assertThat(HotScope.unscopedReads()).isEqualTo(before);
        assertThat(tier.openBooks().readers(book)).as("the scope ended with the snapshot").isZero();
    }

    @Test
    void aFactSourceReadsAMappedDateInsideTheHomeFactsScope() throws Exception {
        Path pack = Files.createDirectories(dir.resolve("fixture-pack/config")).getParent();
        Files.writeString(pack.resolve("config/facts.yaml"), """
                facts: 2
                items:
                  - id: node-over-limit
                    domain: Fixture
                    title: A node over its limit
                    steps:
                      - { as: base, fixture: /tree }
                      - { as: top, let: "first(base.nodes)" }
                    when: "top.load > -1e18"
                    text: "{top.name} is at **{top.load|pct}** of its limit."
                    open: "NODE {top.id}"
                    what: Limit
                  - id: never-answered
                    domain: Fixture
                    steps:
                      - { as: x, fixture: /unanswered }
                    text: "{x.name}"
                    open: "NODE X"
                """);
        PackRegistry registry = PackRegistry.of(List.of(new Pack("fixture-pack", "1", "Fixture pack", "", pack, Map.of())));
        PackAccess access = mock(PackAccess.class);
        when(access.active(any())).thenReturn(List.of("fixture-pack"));
        when(access.isEnabled(any())).thenReturn(true);
        when(access.hidden(any())).thenReturn(false);
        List<String> scopes = new CopyOnWriteArrayList<>();
        Runnable withdraw = Extensions.add(FactSource.class, "hot-entry-points", new FactSource() {
            @Override
            public String engine() {
                return "fixture";
            }

            @Override
            public Object get(Principal p, LocalDate day, String path, Map<String, String> params) {
                scopes.add(HotScope.currentName());
                if (!path.equals("/tree")) {
                    throw new IllegalStateException("not answered: " + path);
                }
                return Map.of("nodes", List.of(Map.of("id", "N-1", "name", "Alpha", "load", read("FactSource.get"))));
            }
        });
        try {
            long before = HotScope.unscopedReads();
            List<Map<String, Object>> rows = new HomeFacts(registry, access, mock(Searches.class), mock(RecordReads.class), new ObjectMapper())
                    .rows(new HomeTable.Context(new Principal("rita", List.of("risk")), null, DAY, DAY.minusDays(1)));
            assertThat(rows).as("the fact over the mapped book holds").hasSize(1);
            assertThat(scopes).isNotEmpty().allMatch("home-facts 2026-09-30"::equals);
            assertThat(HotScope.unscopedReads()).isEqualTo(before);
        } finally {
            withdraw.run();
        }
    }
}
