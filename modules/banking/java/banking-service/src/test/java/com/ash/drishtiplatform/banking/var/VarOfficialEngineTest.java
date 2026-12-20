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
import com.ash.drishtiplatform.api.kernel.services.Engines;
import com.ash.drishtiplatform.banking.official.RiskEngineJars;
import com.ash.drishtiplatform.framework.engine.source.SourceRegistry;
import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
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

/** The official VaR record of the engine route with Drishti Risk's own market-risk engine in the server: what its answers say they read is compared with the record. */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-currency-ahead", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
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
class VarOfficialEngineTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-currency-ahead");
    }

    static Path lake;
    private static final LocalDate DAY = VarLakeFixture.DAY;
    /** A date that also holds trade P2, in CAD: the date has no scenario FX of CAD, only its FX history. */
    private static final LocalDate CAD_DAY = DAY.plusDays(7);
    /** A date that also holds trade P6, whose pricer failed. */
    private static final LocalDate FAILED_DAY = DAY.plusDays(14);

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-official-engine-" + System.nanoTime())).toAbsolutePath();
        write(1);
        VarLakeFixture.write(lake, CAD_DAY, 1, false, VarLakeFixture.wholeTrades());
        VarPvFixture.write(lake, CAD_DAY, 1, List.of("P1", "P2"));
        VarLakeFixture.write(lake, FAILED_DAY, 1, false, VarLakeFixture.wholeTrades());
        VarPvFixture.write(lake, FAILED_DAY, 1, List.of("P1", "P6"));
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        Path engines = RiskEngineJars.folder("market");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    private static void write(double factor) throws Exception {
        VarLakeFixture.write(lake, DAY, factor, false, VarLakeFixture.wholeTrades());
        VarPvFixture.write(lake, DAY, factor, List.of("P1"));
    }

    @Autowired VarService service;
    @Autowired VarOfficial official;
    @Autowired SourceRouter router;
    @Autowired SourceRegistry registry;
    @Autowired Engines engines;
    @Autowired VarEnginePath path;

    private String lakeVersion(String kind) {
        return router.dataVersion(kind, AsOf.of(DAY)).orElseThrow();
    }

    /** The record as soon as the engine has opened what the lake holds (it prepares in the background), or the last reason why not. */
    private Map<?, ?> record() throws Exception {
        return record(DAY);
    }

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

    @Test
    void theRealEnginesAnswersNameTheVersionsOfTheRecord() throws Exception {
        assertThat(engines.running("market-risk")).as("the engine runs in this server").isTrue();
        Map<?, ?> first = record();
        for (String kind : List.of("pnl-vector", "scenario-pv")) {
            assertThat(((Map<?, ?>) first.get("inputs")).get(kind)).as(kind).isEqualTo(lakeVersion(kind));
        }
        String before = lakeVersion("pnl-vector");
        write(5);
        long end = System.nanoTime() + 30_000_000_000L;
        while (lakeVersion("pnl-vector").equals(before)) {
            registry.written("pnl-vector");
            assertThat(System.nanoTime()).as("the load is seen").isLessThan(end);
            Thread.sleep(20);
        }
        String loaded = lakeVersion("pnl-vector");
        while (!loaded.equals(service.date(DAY).inputs().get("pnl-vector"))) {             // the open date notices the load when it is asked for
            assertThat(System.nanoTime()).as("the server has opened the new load").isLessThan(end);
            Thread.sleep(20);
        }
        Map<?, ?> second = record();
        assertThat(((Number) second.get("resultVersion")).longValue()).isGreaterThan(((Number) first.get("resultVersion")).longValue());
        assertThat(((Map<?, ?>) second.get("inputs")).get("pnl-vector")).as("the load the engine's figures are of").isEqualTo(lakeVersion("pnl-vector"));
    }

    /** The count of the trades left out goes with the figure and the record: the engine's, 0 said as 0. */
    @Test
    void theFailedTradesAreCountedBesideTheFigureAndInTheRecord() throws Exception {
        assertThat(record().get("failed")).as("none failed on " + DAY).isEqualTo(0);
        Map<?, ?> rec = record(FAILED_DAY);
        assertThat(rec.get("failed")).as("P6").isEqualTo(1);
        Map<String, Object> a = path.headline(EngineVectors.SYSTEM, "BANK", FAILED_DAY, null, (String) null);
        Map<?, ?> prov = (Map<?, ?>) a.get("provenance");
        assertThat(prov.get("failed")).isEqualTo(1);
    }

    /**
     * A trade the host's book holds and the engine's does not: no record is made of the others, and the refusal names the trade, the engine's own (it has
     * no rates for the trade's currency) or the host's (the engine's answer lacks the trade), whichever the ask meets first.
     */
    @Test
    void aRecordNeverLacksATradeTheEngineDoesNotHold() throws Exception {
        long end = System.nanoTime() + 90_000_000_000L;
        String why = "";
        while (!why.contains("P2")) {
            assertThat(System.nanoTime()).as("the refusal names the trade, it said: " + why).isLessThan(end);
            Thread.sleep(20);
            try {
                Map<String, Object> out = official.capture(CAD_DAY);
                assertThat(out.get("status")).as("no record without P2: " + out).isEqualTo("skipped");
                why = String.valueOf(out.get("reason"));
            } catch (com.ash.drishtiplatform.api.error.DrishtiException e) {
                why = e.getMessage();
            }
        }
        assertThat(service.official().index(CAD_DAY, VarDate.USD)).as("nothing is written").isEmpty();
    }
}
