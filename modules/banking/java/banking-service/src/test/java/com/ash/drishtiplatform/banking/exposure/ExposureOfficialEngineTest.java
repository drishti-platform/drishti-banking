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

/** The official exposure record of the engine route with Drishti Risk's own ccr engine in the server: what its answers say they read is compared with the record. */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/exposure-api", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.simulation-run=ccr-lake", "drishti.sources.routes.exposure-path=ccr-lake",
        "drishti.sources.routes.netting-set=ccr-lake", "drishti.sources.routes.csa=ccr-lake", "drishti.sources.routes.collateral-balance=ccr-lake",
        "drishti.sources.routes.counterparty=ccr-lake", "drishti.sources.routes.counterparty-group=ccr-lake",
        "drishti.sources.routes.exposure-result=exposure-engine",
        "drishti.ccr.exposure.official.on-start=false", "drishti.module.banking.exposure.route=engine",
        "drishti.engine-lib.poll-seconds=1", "drishti.ccr.exposure.version-check=1s", "drishti.var.official.on-start=false",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.redact[0]=NAME",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.security.roles.masked.kinds[0]=*", "drishti.security.roles.masked.raw=false",
        "drishti.security.roles.agg.kinds[0]=*", "drishti.security.roles.agg.raw=true", "drishti.ccr.exposure.access.agg[CP-1]=aggregate",
        "drishti.security.roles.other.kinds[0]=*", "drishti.security.roles.other.raw=true", "drishti.ccr.exposure.access.other[CP-2]=trades",
        "drishti.security.roles.curves.kinds[0]=curve",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@Import({PinnedBusinessDate.class, com.ash.drishtiplatform.banking.OlderLoadNote.class})
class ExposureOfficialEngineTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("exposure-api");
    }

    static Path lake;
    private static final LocalDate DAY = ExposureLakeFixture.DAY;

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "exposure-official-engine-" + System.nanoTime())).toAbsolutePath();
        write(1);
        ExposureLakeFixture.write(lake, FAILED_DAY, 1, null, true, true);
        ExposureLakeFixture.write(lake, NOTED_DAY, 1, null, true);
        r.add("test-connectors.ccr-lake.root", lake::toString);
        r.add("drishti.ccr.exposure.official.root", lake::toString);
        Path engines = RiskEngineJars.folder("ccr");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    /** A date with a trade F whose simulator failed at one grid point. */
    private static final LocalDate FAILED_DAY = DAY.minusDays(7);

    /** A date no other test makes a record of. */
    private static final LocalDate NOTED_DAY = DAY.minusDays(14);

    private static void write(double factor) throws Exception {
        ExposureLakeFixture.write(lake, DAY, factor, null, true);
    }

    @Autowired ExposureService service;
    @Autowired ExposureOfficial official;
    @Autowired SourceRouter router;
    @Autowired SourceRegistry registry;
    @Autowired Engines engines;
    @Autowired ExposureEnginePath path;

    private static final com.ash.drishtiplatform.api.kernel.security.Principal SERVER = new com.ash.drishtiplatform.api.kernel.security.Principal("system:test", List.of("*"));
    @Autowired org.springframework.core.env.Environment env;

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
                return service.official().index(day).orElseThrow();
            }
            assertThat(System.nanoTime()).as("the record is made: " + out.get("reason")).isLessThan(end);
            Thread.sleep(250);
        }
    }

    @Test
    void theRealEnginesAnswersNameTheVersionsOfTheRecord() throws Exception {
        assertThat(engines.running("ccr")).as("the engine runs in this server").isTrue();
        Map<?, ?> first = record();
        for (String kind : List.of("exposure-path", "simulation-run")) {
            assertThat(((Map<?, ?>) first.get("inputs")).get(kind)).as(kind).isEqualTo(lakeVersion(kind));
        }
        String before = lakeVersion("exposure-path");
        write(5);
        long end = System.nanoTime() + 30_000_000_000L;
        while (lakeVersion("exposure-path").equals(before)) {
            registry.written("exposure-path");
            assertThat(System.nanoTime()).as("the load is seen").isLessThan(end);
            Thread.sleep(20);
        }
        String loaded = lakeVersion("exposure-path");
        while (!loaded.equals(service.date(DAY).inputs().get("exposure-path"))) {          // the open date notices the load when it is asked for
            assertThat(System.nanoTime()).as("the server has opened the new load").isLessThan(end);
            Thread.sleep(20);
        }
        Map<?, ?> second = record();
        assertThat(((Number) second.get("resultVersion")).longValue()).isGreaterThan(((Number) first.get("resultVersion")).longValue());
        assertThat(((Map<?, ?>) second.get("inputs")).get("exposure-path")).as("the load the engine's figures are of").isEqualTo(lakeVersion("exposure-path"));
    }

    /** The count of the trades left out goes with the figure: the engine's for the run, the whole trade out at every grid point, 0 said as 0. */
    @Test
    void theFailedTradesAreCountedBesideTheFigure() throws Exception {
        assertThat(record().get("failed")).asString().isEqualTo("0");
        Map<String, Object> clean = path.scope(SERVER, "BANK", DAY, new ExposureEnginePath.Measures(null, null));
        assertThat(((Map<?, ?>) clean.get("provenance")).get("failedTrades")).isEqualTo(0);
        assertThat(record(FAILED_DAY).get("failed")).as("the engine's count in the record").asString().isEqualTo("1");
        Map<String, Object> a = path.scope(SERVER, "BANK", FAILED_DAY, new ExposureEnginePath.Measures(null, null));
        Map<?, ?> prov = (Map<?, ?>) a.get("provenance");
        assertThat(prov.get("failedTrades")).isEqualTo(1);
        assertThat(((Map<?, ?>) prov.get("intake")).get("failed")).isEqualTo(1);
        assertThat(a.get("eepe")).as("F is in no figure: NS-X 1.4m and, of NS-Y, trade C alone 0.45m").isEqualTo(1_850_000L);
    }

    /** The engine's figure of the load before the newest says so; when the newest cannot be opened, no record is made of it. */
    @Test
    void aFigureOfTheLoadBeforeSaysSo() throws Exception {
        record();
        Map<String, Object> a = com.ash.drishtiplatform.banking.OlderLoadNote.with(com.ash.drishtiplatform.banking.OlderLoadNote.PREPARING,
                () -> com.ash.drishtiplatform.banking.EngineNews.listening(() -> path.scope(SERVER, "BANK", NOTED_DAY, new ExposureEnginePath.Measures(null, null))));
        assertThat(String.valueOf(((Map<?, ?>) a.get("provenance")).get("warnings"))).contains("not of the newest load").contains("since 2026-12-20T06:14:05Z");
        Map<String, Object> out = com.ash.drishtiplatform.banking.OlderLoadNote.with(com.ash.drishtiplatform.banking.OlderLoadNote.FAILED,
                () -> official.capture(NOTED_DAY));
        assertThat(out.get("status")).isEqualTo("skipped");
        assertThat(String.valueOf(out.get("reason"))).contains("ENG-9000");
    }

    /** What Banking ships sets none of the old hot-file settings: a node with its defaults starts without a warning about one. */
    @Test
    void bankingsOwnSettingsNameNoOldHotKey() {
        List<String> warnings = new java.util.ArrayList<>();
        com.ash.drishtiplatform.framework.server.hot.HotKeyAliases.apply(env::getProperty, warnings::add);
        assertThat(warnings).isEmpty();
    }
}
