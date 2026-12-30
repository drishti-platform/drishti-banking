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

import com.ash.drishtiplatform.api.hot.HotScope;
import com.ash.drishtiplatform.api.kernel.hot.HotHealth;
import com.ash.drishtiplatform.api.kernel.hot.HotMemory;
import com.ash.drishtiplatform.banking.compute.ccr.ExposureBook;
import com.ash.drishtiplatform.banking.hot.TestReaderScope;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * i12 H8-4 gate: a pinned exposure date opened by the pin keeper's worker, driven from a bare thread ({@link TestReaderScope.Off}) with
 * {@code drishti.hot.strict-scopes} on, over a date the exposure tier holds mapped: it reads in a reader scope of its own, so no strict read is
 * refused, none is counted unscoped, the scope ends with the read and the hot memory's health stays UP.
 */
@Tag("module")
@Tag("module-banking")
@TestReaderScope.Off
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/exposure-api", "drishti.rachana.hot-reload=false",
        "drishti.packs.enabled=finance", "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.simulation-run=ccr-lake",
        "drishti.sources.routes.exposure-path=ccr-lake", "drishti.sources.routes.netting-set=ccr-lake", "drishti.sources.routes.csa=ccr-lake",
        "drishti.sources.routes.collateral-balance=ccr-lake", "drishti.sources.routes.counterparty=ccr-lake",
        "drishti.sources.routes.counterparty-group=ccr-lake", "drishti.sources.routes.exposure-result=exposure-engine",
        "drishti.ccr.exposure.official.on-start=false", "drishti.ccr.exposure.close-grace-seconds=0", "drishti.var.official.on-start=false",
        "drishti.hot.warmup.at=", "drishti.hot.freshness.interval=1h",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@Import(PinnedBusinessDate.class)
class ExposureBareThreadScopeTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("exposure-api");
    }

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "exposure-bare-thread-" + System.nanoTime())).toAbsolutePath();
        ExposureLakeFixture.write(lake, ExposureLakeFixture.DAY, 1);
        r.add("test-connectors.ccr-lake.root", lake::toString);
        r.add("drishti.ccr.exposure.official.root", lake::toString);
    }

    @Autowired ExposureService service;
    @Autowired HotMemory hot;

    @Test
    void aPinnedDateOpenedByThePinKeeperHoldsAReaderScopeOfItsOwn() {
        assertThat(HotScope.strict()).as("strict reader scopes are on in every Banking test JVM").isTrue();
        ExposureBook book;
        try (HotScope s = HotScope.open("test: open the date")) {
            book = service.date(ExposureLakeFixture.DAY).book();
        }
        assertThat(book.hot()).as("the date is a mapped hot file, not a heap book").isNotNull();
        assertThat(HotScope.active()).as("a bare thread: no scope bound").isFalse();
        long before = HotScope.unscopedReads();

        service.openPinned(ExposureLakeFixture.DAY);

        assertThat(HotScope.unscopedReads()).as("no hot read went uncounted").isEqualTo(before);
        assertThat(HotScope.active()).as("the read's scope ended with it").isFalse();
        assertThat(service.loader().tier().openBooks().readers(book)).as("no reader left counted on the book").isZero();
        HotHealth h = hot.health();
        assertThat(h.reasons()).noneMatch(r -> r.contains("no reader scope"));
        assertThat(h.level()).as("the hot memory's health: " + h.reasons()).isEqualTo(HotHealth.Level.UP);
    }
}
