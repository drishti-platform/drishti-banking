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
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.spy;

import com.ash.drishtiplatform.api.kernel.hot.HotFilter;
import com.ash.drishtiplatform.api.kernel.hot.HotMemory;
import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * The first start of a node, its hot folder empty: the exposure books of the window's dates are built by the warm-up, with nobody asking, and the first
 * answer of each date comes from its file. No request builds one.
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
        "drishti.hot.warmup.at=", "drishti.hot.freshness.interval=1h",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@Import(PinnedBusinessDate.class)
class ExposureWarmStartTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("exposure-api");
    }

    private static final List<LocalDate> DAYS = List.of(ExposureLakeFixture.DAY.minusDays(14), ExposureLakeFixture.DAY.minusDays(7), ExposureLakeFixture.DAY);

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "exposure-warm-start-" + System.nanoTime())).toAbsolutePath();
        for (LocalDate d : DAYS) {
            ExposureLakeFixture.write(lake, d, 1);
        }
        r.add("test-connectors.ccr-lake.root", lake::toString);
        r.add("drishti.ccr.exposure.official.root", lake::toString);
    }

    @Autowired ExposureService service;
    @Autowired SourceRouter router;
    @Autowired HotMemory hot;

    /** The base books that are hot: the date and when its file was built. */
    private Map<LocalDate, Object> books() {
        Map<LocalDate, Object> out = new TreeMap<>();
        hot.status(HotFilter.ALL).entries().stream().filter(e -> e.target().equals(ExposureTier.TARGET) && e.variant().isEmpty() && e.stamp() != null)
                .forEach(e -> out.put(e.date(), List.of(e.stamp().inputsDigest(), e.stamp().refreshedAt())));
        return out;
    }

    @Test
    void theFirstAnswerOfAWindowDateComesFromAFileNoRequestBuilt() throws Exception {
        long end = System.nanoTime() + 60_000_000_000L;
        while (!books().keySet().containsAll(DAYS)) {
            assertThat(System.nanoTime()).as(() -> "the warm-up built the books: " + books().keySet() + " "
                    + hot.status(HotFilter.ALL).targets()).isLessThan(end);
            Thread.sleep(20);
        }
        Map<LocalDate, Object> before = books();
        SourceRouter watched = spy(router);
        ReflectionTestUtils.setField(service.loader(), "router", watched);
        try {
            for (LocalDate d : DAYS) {
                assertThat(service.date(d).date()).isEqualTo(d);
            }
        } finally {
            ReflectionTestUtils.setField(service.loader(), "router", router);
        }
        assertThat(books()).as("the same files").isEqualTo(before);
        assertThat(mockingDetails(watched).getInvocations().stream().filter(i -> i.getMethod().getName().equals("vectors")))
                .as("no request read the paths a book is built from").isEmpty();
    }

    /**
     * The freshness check asks it of every date that is hot, every interval: while nothing moved no path, no column and no row set of a table is read. It
     * asks for the tables' versions, dates and row counts, and for a few sample rows to pick the connector.
     */
    @Test
    void checkingADateWhoseTablesDidNotMoveReadsNoPathsAndNoColumns() {
        Map<LocalDate, String> first = new TreeMap<>();
        DAYS.forEach(d -> first.put(d, service.loader().warmPlan(d).digest()));
        SourceRouter watched = spy(router);
        ReflectionTestUtils.setField(service.loader(), "router", watched);
        try {
            DAYS.forEach(d -> assertThat(service.loader().warmPlan(d).digest()).isEqualTo(first.get(d)));
        } finally {
            ReflectionTestUtils.setField(service.loader(), "router", router);
        }
        assertThat(mockingDetails(watched).getInvocations().stream().map(i -> i.getMethod().getName()).distinct())
                .as("what is asked of the sources").isSubsetOf("dataVersion", "editRevision", "heldDates", "holds", "rowEstimate", "columnar", "candidates", "picked", "samples");   // editRevision: the corrections' revision; the last three pick the connector
    }
}
