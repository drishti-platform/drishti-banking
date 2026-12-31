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
 * The first start of a node, its hot folder empty: the VaR books of the window's dates are built by the warm-up, with nobody asking, and the first
 * answer of each date comes from its file. No request builds one.
 */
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
        "drishti.var.official.on-start=false",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.module.banking.var.threads=2", "drishti.var.currencies[0]=USD", "drishti.var.tier.close-grace-seconds=0",
        "drishti.var.preload-previous-date=false", "drishti.hot.warmup.at=", "drishti.hot.freshness.interval=1h",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@Import(PinnedBusinessDate.class)
class VarWarmStartTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-currency-ahead");
    }

    static final List<LocalDate> DAYS = List.of(VarLakeFixture.DAY, VarLakeFixture.DAY.plusDays(7), VarLakeFixture.DAY.plusDays(14));

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-warm-start-" + System.nanoTime())).toAbsolutePath();
        for (LocalDate d : DAYS) {
            VarLakeFixture.write(lake, d, 1, false, false);
            VarPvFixture.write(lake, d, 1);
        }
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
    }

    @Autowired VarService service;
    @Autowired VarViews views;
    @Autowired SourceRouter router;
    @Autowired HotMemory hot;

    /** The base books that are hot: the date and when its file was built. */
    Map<LocalDate, Object> books() {
        Map<LocalDate, Object> out = new TreeMap<>();
        hot.status(HotFilter.ALL).entries().stream().filter(e -> e.target().equals(VarTier.TARGET) && e.variant().isEmpty() && e.stamp() != null)
                .forEach(e -> out.put(e.date(), List.of(e.stamp().inputsDigest(), e.stamp().refreshedAt())));
        return out;
    }

    /** The books once the warm-up has built them all. */
    Map<LocalDate, Object> built() throws Exception {
        long end = System.nanoTime() + 60_000_000_000L;
        while (!books().keySet().containsAll(DAYS)) {
            assertThat(System.nanoTime()).as(() -> "the warm-up built the books: " + books().keySet() + " "
                    + hot.status(HotFilter.ALL).targets()).isLessThan(end);
            Thread.sleep(20);
        }
        return books();
    }

    @Test
    void theFirstAnswerOfAWindowDateComesFromAFileNoRequestBuilt() throws Exception {
        Map<LocalDate, Object> before = built();
        SourceRouter watched = spy(router);
        ReflectionTestUtils.setField(service.loader(), "router", watched);
        try {
            for (LocalDate d : DAYS) {
                assertThat(views.headline(null, "BANK", d, null).get("var")).as("VaR of " + d).isNotNull();
            }
        } finally {
            ReflectionTestUtils.setField(service.loader(), "router", router);
        }
        assertThat(books()).as("the same files").isEqualTo(before);
        // a date opened from its file goes through the day's vectors once, for its intraday updates: one call, which the router hands on to itself with no
        // key range and the same sink, so the spy sees two. A build asks with the six arguments itself: a call of its own, which is not here.
        List<Object[]> calls = mockingDetails(watched).getInvocations().stream().filter(i -> i.getMethod().getName().equals("vectors")
                && "scenario-pv".equals(i.getArgument(0))).map(i -> i.getArguments()).toList();
        assertThat(calls).as("one read a date, seen twice").hasSize(2 * DAYS.size());
        for (int i = 0; i < calls.size(); i += 2) {
            Object[] asked = calls.get(i);
            Object[] handedOn = calls.get(i + 1);
            assertThat(asked).as("the look for intraday updates").hasSize(5);
            assertThat(((com.ash.drishtiplatform.api.AsOf) asked[3]).businessDate()).isEqualTo(DAYS.get(i / 2));
            assertThat(handedOn).as("the same read: kind, column, texts, date, no key range").startsWith(asked[0], asked[1], asked[2], asked[3], null).hasSize(6);
            assertThat(handedOn[5]).as("into the same sink").isSameAs(asked[4]);
        }
    }

    /**
     * The freshness check asks it of every date that is hot, every interval: while nothing moved no vector, no column and no row set of a table is read. It
     * asks for the tables' versions, dates and row counts, and for a few sample rows to pick the connector.
     */
    @Test
    void checkingADateWhoseTablesDidNotMoveReadsNoVectorsAndNoColumns() {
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
