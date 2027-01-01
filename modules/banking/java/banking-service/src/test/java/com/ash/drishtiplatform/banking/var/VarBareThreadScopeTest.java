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

import com.ash.drishtiplatform.api.AsOf;
import com.ash.drishtiplatform.api.hot.HotScope;
import com.ash.drishtiplatform.api.kernel.hot.HotHealth;
import com.ash.drishtiplatform.api.kernel.hot.HotMemory;
import com.ash.drishtiplatform.banking.compute.var.VarBook;
import com.ash.drishtiplatform.banking.hot.TestReaderScope;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * i12 H8-4 gate: the VaR reads made off a request, driven from a bare thread ({@link TestReaderScope.Off}) with {@code drishti.hot.strict-scopes}
 * on, over a date the VaR tier holds mapped. The {@code var-positions} connector (its data version is asked at the start and by every round of
 * the Drishti*net digest; its documents and fetches) and a pinned date opened by the pin keeper each hold a reader scope of their own, so no
 * strict read is refused, none is counted unscoped, the scope ends with the read and the hot memory's health stays UP.
 */
@Tag("module")
@Tag("module-banking")
@TestReaderScope.Off
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-deleted-date", "drishti.rachana.hot-reload=false",
        "drishti.packs.enabled=finance", "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.pnl-vector=risk-lake",
        "drishti.sources.routes.position=var-positions", "drishti.sources.routes.scenario-set=risk-lake", "drishti.sources.routes.var-limit=risk-lake",
        "drishti.var.hierarchies.MGMT.title=Management", "drishti.var.hierarchies.MGMT.levels=DESK > TT_BOOK",
        "drishti.var.hierarchies.MGMT.level-names=desk > book", "drishti.var.hierarchies.MGMT.ids=leaf",
        "drishti.var.hierarchies.MGMT.limits=var-limit", "drishti.sources.routes.var-result=var-engine",
        "drishti.var.official.on-start=false", "drishti.module.banking.var.threads=2", "drishti.var.tier.close-grace-seconds=0",
        "drishti.hot.warmup.at=", "drishti.hot.freshness.interval=1h",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@Import(PinnedBusinessDate.class)
class VarBareThreadScopeTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-deleted-date");
    }

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-bare-thread-" + System.nanoTime())).toAbsolutePath();
        VarLakeFixture.write(lake);
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        r.add("lake.var.official.root", lake::toString);
    }

    @Autowired VarService service;
    @Autowired HotMemory hot;

    /** The date's book, opened in a scope of the test's own (closed again): it is mapped, so every read of it needs a reader scope. */
    private VarBook mappedBook() {
        try (HotScope s = HotScope.open("test: open the date")) {
            VarBook b = service.date(VarLakeFixture.DAY).book().morning();
            assertThat(b.hot()).as("the date is a mapped hot file, not a heap book").isNotNull();
            return b;
        }
    }

    @Test
    void theVarReadsOffARequestHoldAReaderScopeOfTheirOwn() {
        assertThat(HotScope.strict()).as("strict reader scopes are on in every Banking test JVM").isTrue();
        VarBook book = mappedBook();
        assertThat(HotScope.active()).as("a bare thread: no scope bound").isFalse();
        long before = HotScope.unscopedReads();
        VarPositionsProvider positions = new VarPositionsProvider();

        // what the start and each net digest round ask of the connector
        assertThat(positions.dataVersion("position", VarLakeFixture.DAY)).isPresent();
        // its documents and one fetch (a search, a listing, a page link off a request)
        List<String> ids = new ArrayList<>();
        assertThat(positions.documents("position", AsOf.of(VarLakeFixture.DAY), d -> ids.add(d.ref().id()))).isTrue();
        assertThat(ids).as("the date's positions").isNotEmpty();
        assertThat(positions.fetch(com.ash.drishtiplatform.api.EntityRef.of("position", ids.get(0)), AsOf.of(VarLakeFixture.DAY))).isPresent();
        // a pinned date opened by the pin keeper's worker
        service.openPinned(VarLakeFixture.DAY);

        assertThat(HotScope.unscopedReads()).as("no hot read went uncounted").isEqualTo(before);
        assertThat(HotScope.active()).as("each read's scope ended with it").isFalse();
        // the pin keeper's own worker (a low-priority thread of its own) may be inside its read of the date right now: its scope ends with that read,
        // so the count falls to zero within moments; a reader scope that never ends keeps it above zero and fails here
        long until = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
        while (service.loader().tier().openBooks().readers(book) != 0 && System.nanoTime() < until) {
            java.util.concurrent.locks.LockSupport.parkNanos(java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(20));
        }
        assertThat(service.loader().tier().openBooks().readers(book)).as("no reader left counted on the book").isZero();
        HotHealth h = hot.health();
        assertThat(h.reasons()).noneMatch(r -> r.contains("no reader scope"));
        assertThat(h.level()).as("the hot memory's health: " + h.reasons()).isEqualTo(HotHealth.Level.UP);
    }
}
