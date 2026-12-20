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
import com.ash.drishtiplatform.banking.official.RiskEngineJars;
import com.ash.drishtiplatform.framework.engine.source.SourceRegistry;
import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import com.ash.drishtiplatform.framework.lakehost.DrishtiLake;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.lake.delta.NativeEngine;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The official VaR record of the engine route when rows of the lake's table are deleted in place (a deletion vector, as Spark or Databricks delete). */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-intraday-api", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.pnl-vector=risk-lake", "drishti.sources.routes.position=var-positions",
        "drishti.sources.routes.scenario-set=risk-lake", "drishti.sources.routes.var-limit=risk-lake",
        "drishti.var.hierarchies.MGMT.title=Management", "drishti.var.hierarchies.MGMT.levels=DESK > TT_BOOK",
        "drishti.var.hierarchies.MGMT.level-names=desk > book", "drishti.var.hierarchies.MGMT.ids=leaf",
        "drishti.var.hierarchies.MGMT.limits=var-limit", "drishti.var.hierarchies.LEGAL.title=Legal entity",
        "drishti.var.hierarchies.LEGAL.levels=LEGAL_ENTITY", "drishti.var.hierarchies.LEGAL.ids=leaf",
        "drishti.var.hierarchies.LEGAL.limits=var-limit",
        "drishti.sources.routes.scenario-pv=risk-lake",
        "drishti.sources.routes.fx-scenario=risk-lake", "drishti.sources.routes.fx-spot=risk-lake",
        "drishti.sources.routes.var-result=var-engine",
        "drishti.var.positions.rules[0].name=securities", "drishti.var.positions.rules[0].groups[0]=Fixed income",
        "drishti.var.positions.rules[0].key[0]=SECURITY_ID",
        "drishti.var.official.on-start=false", "drishti.module.banking.var.route=engine",
        "drishti.engine-lib.poll-seconds=1", "drishti.var.version-check=1s",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.module.banking.var.threads=2", "drishti.var.currencies[0]=USD",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@Import(PinnedBusinessDate.class)
class VarDeletedRowEngineTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-intraday-api");
    }

    static Path lake;
    /** A date one of whose rows is deleted after its record was made, a date beside it, and one written after that. */
    private static final LocalDate DELETED_DAY = VarLakeFixture.DAY;
    private static final LocalDate BESIDE = DELETED_DAY.minusDays(1);
    private static final LocalDate NEXT_DAY = DELETED_DAY.plusDays(1);

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-deleted-row-" + System.nanoTime())).toAbsolutePath();
        for (LocalDate d : List.of(DELETED_DAY, BESIDE)) {
            VarLakeFixture.write(lake, d, 1, false, VarLakeFixture.wholeTrades());
            VarPvFixture.write(lake, d, 1, List.of("P1"));
        }
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        Path engines = RiskEngineJars.folder("market");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    @Autowired VarService service;
    @Autowired VarOfficial official;
    @Autowired SourceRouter router;
    @Autowired SourceRegistry registry;
    @Autowired VarEnginePath path;

    private Map<?, ?> record(LocalDate day) throws Exception {
        long end = System.nanoTime() + 90_000_000_000L;
        while (true) {
            Map<String, Object> out = official.capture(day);
            if (!"skipped".equals(out.get("status"))) {
                return service.official().index(day, VarDate.USD).orElseThrow();
            }
            assertThat(System.nanoTime()).as("the record is made: " + out.get("reason")).isLessThan(end);
            Thread.sleep(250);
        }
    }

    /** Whether the engine gives a figure of the date. */
    private boolean answered(LocalDate day) {
        try {
            return "engine".equals(path.headline(EngineVectors.SYSTEM, "BANK", day, null, (String) null).get("path"));
        } catch (com.ash.drishtiplatform.api.error.DrishtiException refused) {
            return false;
        }
    }

    /** What an official capture of the date comes to; "refused" when its figures are. */
    private String recorded(LocalDate day) {
        try {
            return String.valueOf(official.capture(day).get("status"));
        } catch (com.ash.drishtiplatform.api.error.DrishtiException refused) {
            return "refused";
        }
    }

    private void seen(LocalDate day, String before) throws Exception {
        long end = System.nanoTime() + 30_000_000_000L;
        while (router.dataVersion("pnl-vector", AsOf.of(day)).orElse("none").equals(before)) {
            registry.written("pnl-vector");
            assertThat(System.nanoTime()).as("the change is seen").isLessThan(end);
            Thread.sleep(20);
        }
    }

    /**
     * A row of the date deleted in place (a deletion vector, as Spark or Databricks delete) and not written into the files: the engine gives no figure of
     * the date, and its official record is neither restated nor lost. A commit to another date of that table changes neither.
     */
    @Test
    void aRowDeletedInPlaceLeavesNoFigureAndTheRecordAsItWas() throws Exception {
        Map<?, ?> first = record(DELETED_DAY);
        Map<?, ?> other = record(BESIDE);
        assertThat(answered(DELETED_DAY)).isTrue();
        assertThat(answered(BESIDE)).isTrue();
        String before = router.dataVersion("pnl-vector", AsOf.of(DELETED_DAY)).orElseThrow();
        assertThat(((Map<?, ?>) first.get("inputs")).get("pnl-vector")).isEqualTo(before);
        try (NativeEngine writer = NativeEngine.create(DrishtiLake.runtime())) {
            DeletionVectorFixture.delete(writer, lake.resolve("risk/pnl-vector"), DELETED_DAY.toString(), "PV-T5");
        }
        seen(DELETED_DAY, before);
        long end = System.nanoTime() + 60_000_000_000L;
        while (answered(DELETED_DAY)) {                                 // the engine opens the new version in the background
            assertThat(System.nanoTime()).as("the deletion is seen").isLessThan(end);
            Thread.sleep(250);
        }
        assertThat(recorded(DELETED_DAY)).as("no record is made of a date that is refused").isNotIn("created", "restated");
        assertThat(service.official().index(DELETED_DAY, VarDate.USD).orElseThrow()).as("its record stays").isEqualTo(first);
        assertThat(recorded(BESIDE)).as("a date without a deleted row").isNotIn("created", "restated");
        assertThat(service.official().index(BESIDE, VarDate.USD).orElseThrow()).isEqualTo(other);

        VarLakeFixture.write(lake, NEXT_DAY, 1, false, VarLakeFixture.wholeTrades());
        seen(NEXT_DAY, "none");
        Thread.sleep(1_500);                                            // the versions are read once a second
        assertThat(recorded(DELETED_DAY)).as("another date's commit").isNotIn("created", "restated");
        assertThat(service.official().index(DELETED_DAY, VarDate.USD).orElseThrow()).isEqualTo(first);
    }
}
