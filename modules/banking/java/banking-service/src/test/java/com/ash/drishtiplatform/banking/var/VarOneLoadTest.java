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
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.spy;

import com.ash.drishtiplatform.api.AsOf;
import com.ash.drishtiplatform.api.error.DrishtiException;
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
 * A date's VaR on the in-tree route is of one version of every table it reads, on real Delta tables: a load that commits between two table reads is never
 * half in the number, a date whose tables keep moving is refused and asked again, and the versions a figure names are those it was computed from. The
 * loads are placed by the loader's own reads (no timing).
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
        // no book is built ahead: the loads are placed inside the builds the tests ask for
        "drishti.hot.target.var.resident-dates=0", "drishti.hot.target.var.window-dates=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@Import(PinnedBusinessDate.class)
class VarOneLoadTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-currency-ahead");
    }

    static Path lake;
    /** The fixture's day. Each test has a later day of its own. */
    private static final LocalDate DAY = VarLakeFixture.DAY;
    private static final AtomicInteger DAYS = new AtomicInteger();

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-one-load-" + System.nanoTime())).toAbsolutePath();
        write(DAY, 1);
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
    }

    /** One business load of a day: the P&amp;L vectors and the scenario PVs' moves, both times {@code factor}, under one batch id. */
    private static void write(LocalDate day, double factor) throws Exception {
        VarLakeFixture.write(lake, day, factor, false, false);
        VarPvFixture.write(lake, day, factor);
    }

    @Autowired VarService service;
    @Autowired VarViews views;
    @Autowired VarOfficial official;
    @Autowired SourceRouter router;
    @Autowired SourceRegistry registry;

    LocalDate day;
    private SourceRouter watched;

    @BeforeEach
    void aDayOfItsOwn() throws Exception {
        day = DAY;                                            // the next weekdays, after the fixture's scenario days and, for both classes in one JVM, before today
        for (int n = DAYS.incrementAndGet(); n > 0; n--) {
            day = day.plusDays(day.getDayOfWeek() == java.time.DayOfWeek.FRIDAY ? 3 : 1);
        }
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
    }

    /** A load commits and its tables' new versions are seen (what the connector's refresh and the load signal do). */
    private void load(double factor) throws Exception {
        commit(List.of("pnl-vector", "scenario-pv", "scenario-set", "fx-scenario", "fx-spot", "var-limit"), () -> write(day, factor));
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

    /** Runs {@code then} each time a build of the day's book has read the P&amp;L vectors, before it reads the scenario PVs. */
    private void afterTheVectors(org.assertj.core.api.ThrowableAssert.ThrowingCallable then) throws Exception {
        hook(r -> doAnswer(inv -> {
            Object read = inv.callRealMethod();
            // a reopened book's intraday updates are read through the same call: not a build
            boolean build = StackWalker.getInstance().walk(f -> f.noneMatch(x -> x.getMethodName().equals("readIntraday")));
            if (build && "pnl-vector".equals(inv.getArgument(0)) && day.equals(inv.<AsOf>getArgument(3).businessDate())) {
                try {
                    then.call();
                } catch (Throwable e) {
                    throw new IllegalStateException(e);
                }
            }
            return read;
        }).when(r).vectors(any(), any(), any(), any(), any(), any()));
    }

    /** What a person sees for the bank on the day: the VaR and the data versions it names. */
    private record Seen(Object var, Map<String, Object> versions) {}

    private Seen bank() {
        Map<String, Object> h = views.headline(null, "BANK", day, null);
        Map<String, Object> v = new LinkedHashMap<>();
        service.date(day).versions().forEach((k, x) -> {
            if (List.of("pnl-vector", "scenario-pv").contains(k)) {
                v.put(k, x);
            }
        });
        return new Seen(h.get("var"), v);
    }

    @Test
    void aLoadBetweenTwoTableReadsIsNeverHalfInTheNumber() throws Exception {
        Seen one = bank();
        service.reload(day);
        load(3);                                                       // the state the day is first read in: another than the kept file's
        AtomicInteger loads = new AtomicInteger();
        afterTheVectors(() -> {
            if (loads.getAndIncrement() == 0) {
                load(5);
            }
        });
        Seen during = bank();
        assertThat(loads.get()).isPositive();
        theRealRouterAgain();
        service.reload(day);
        Seen five = bank();
        assertThat(five.var()).isNotEqualTo(one.var());
        assertThat(during).as("the whole second load; a mix of the two names the first").isEqualTo(five);
    }

    @Test
    void aDateWhoseTablesMoveInEveryBuildIsRefusedAndAnsweredOnceTheyRest() throws Exception {
        AtomicInteger loads = new AtomicInteger(1);
        afterTheVectors(() -> load(loads.incrementAndGet()));
        Throwable t = catchThrowable(this::bank);
        assertThat(t).isInstanceOf(DrishtiException.class).hasMessageContaining("changed while").hasMessageContaining("ask again");
        assertThat(loads.get()).as("built again once, then refused").isEqualTo(3);
        theRealRouterAgain();
        Seen after = bank();
        service.reload(day);
        assertThat(after).as("the refusal is not remembered").isEqualTo(bank());
    }

    @Test
    void aReopenedBookNamesTheVersionsItWasBuiltFrom() throws Exception {
        Seen one = bank();
        String label = service.date(day).version();
        service.reload(day);
        AtomicInteger loads = new AtomicInteger();
        hook(r -> doAnswer(inv -> {                                              // the limits are read on reopening, after the file was chosen
            if ("var-limit".equals(inv.getArgument(0)) && loads.getAndIncrement() == 0) {
                load(5);
            }
            return inv.callRealMethod();
        }).when(r).documents(any(), any(), any()));
        VarDate d = service.date(day);
        assertThat(loads.get()).isPositive();
        Seen seen = bank();
        if (seen.var().equals(one.var())) {
            assertThat(d.version()).as("the first load's figures").isEqualTo(label);
            assertThat(seen).isEqualTo(one);
        } else {
            assertThat(d.version()).as("the second load's figures").isNotEqualTo(label);
        }
    }

    @Test
    void everyTableABuildReadsIsOneItsVersionsName() throws Exception {
        VarDate d = service.date(day);
        java.util.Set<String> read = new java.util.TreeSet<>();
        mockingDetails(watched).getInvocations().forEach(i -> {
            switch (i.getMethod().getName()) {
                case "vectors", "columns", "documents", "listAcross", "bulk", "scan" -> read.add(String.valueOf((Object) i.getArgument(0)));
                case "fetchAll" -> ((java.util.Collection<?>) i.getArgument(0)).forEach(r -> read.add(((com.ash.drishtiplatform.api.EntityRef) r).kind()));
                default -> { }
            }
        });
        assertThat(read).contains("pnl-vector", "scenario-pv", "scenario-set", "fx-scenario", "fx-spot", "var-limit");
        assertThat(service.loader().inputKinds(service.loader().hierarchies())).as("a table read without being listed can change under a build unseen").containsAll(read);
        assertThat(d.versions()).containsKeys("pnl-vector", "scenario-pv", "scenario-set", "fx-scenario", "fx-spot", "var-limit");
    }

    /** The engine's run of the day, at {@code pnlVersion} of the P&amp;L vectors: every row the host asks for, as {@code scope-var} answers it. */
    private VarEnginePath engineAt(java.util.function.Supplier<String> pnlVersion) {
        com.ash.drishtiplatform.api.kernel.services.Engines engines = mock(com.ash.drishtiplatform.api.kernel.services.Engines.class, inv -> switch (inv.getMethod().getName()) {
            case "running" -> true;
            case "ask", "askAsServer" -> {                    // the official capture asks as the server itself (askAsServer), a viewer through ask
                var a = mock(com.ash.drishtiplatform.api.kernel.services.EngineAnswer.class);
                org.mockito.Mockito.when(a.inputStamps()).thenReturn(Map.of("pnl-vector", "pnl-vector=" + pnlVersion.get(),
                        "scenario-pv", "scenario-pv=" + router.dataVersion("scenario-pv", AsOf.of(day)).orElseThrow()));
                org.mockito.Mockito.when(a.missing()).thenReturn(List.of());
                var t = mock(com.ash.drishtiplatform.api.kernel.services.EngineTable.class);
                Map<String, Object> row = Map.of("HIDDEN", 0, "VAR", 5000.0, "ES", 6000.0, "PNL", new double[VarLakeFixture.N]);
                org.mockito.Mockito.when(t.columns()).thenReturn(List.copyOf(row.keySet()));
                org.mockito.Mockito.when(t.rows()).thenReturn(1);
                org.mockito.Mockito.when(t.value(any(), org.mockito.ArgumentMatchers.anyInt())).thenAnswer(x -> row.get(x.<String>getArgument(0)));
                org.mockito.Mockito.when(a.table("scope-var")).thenReturn(t);
                yield a;
            }
            default -> org.mockito.Mockito.RETURNS_DEFAULTS.answer(inv);
        });
        org.springframework.mock.env.MockEnvironment env = new org.springframework.mock.env.MockEnvironment().withProperty("drishti.module.banking.var.route", "engine");
        VarEnginePath path = spy(new VarEnginePath(provider(engines), env, provider(service), provider(null)));
        EngineScopeBook index = mock(EngineScopeBook.class);
        org.mockito.Mockito.when(index.tradeOrdinalAnyCase(any())).thenReturn(0);
        org.mockito.Mockito.doReturn(index).when(path).index(any(), any(), any());
        org.mockito.Mockito.doReturn(Map.of("var", 5000L, "es", 6000L)).when(path).headline(any(), any(), any(LocalDate.class), any(), (String) any());
        org.mockito.Mockito.doReturn(Map.of("worst", List.of())).when(path).path(any(), any(), any(LocalDate.class), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt(), any());
        org.mockito.Mockito.doReturn(Map.of("rows", List.of())).when(path).contributions(any(), any(), any(LocalDate.class), any());
        return path;
    }

    @SuppressWarnings("unchecked")
    private static <T> org.springframework.beans.factory.ObjectProvider<T> provider(T value) {
        org.springframework.beans.factory.ObjectProvider<T> p = mock(org.springframework.beans.factory.ObjectProvider.class);
        org.mockito.Mockito.when(p.getIfAvailable()).thenReturn(value);
        return p;
    }

    private String lakeVersion() {
        return router.dataVersion("pnl-vector", AsOf.of(day)).orElseThrow();
    }

    @Test
    void anOfficialRecordNamesTheVersionsItsFiguresWereComputedFrom() throws Exception {
        bank();                                                        // the host's book of the day is open, of the first load
        String first = lakeVersion();
        load(5);
        String second = lakeVersion();
        assertThat(second).isNotEqualTo(first);
        try {
            official.engine(engineAt(() -> second));                   // the engine has opened the second load already; the host's book has not
            Map<String, Object> out = official.capture(day);
            Map<String, Object> record = service.official().index(day, VarDate.USD).orElse(null);
            assertThat(out).isNotNull();
            assertThat(record).as("the engine's version is the lake's: the record can be made, of that load").isNotNull();
            assertThat(((Map<?, ?>) record.get("inputs")).get("pnl-vector")).as("the load the engine's figures are of").isEqualTo(second);
        } finally {
            official.engine(null);
        }
    }

    @Test
    void noOfficialRecordIsMadeOfAnEngineRunOfAnotherLoadThanTheBook() throws Exception {
        String first = lakeVersion();
        load(5);
        try {
            official.engine(engineAt(() -> first));                    // the engine still answers from the first load
            Map<String, Object> out = official.capture(day);
            assertThat(service.official().index(day, VarDate.USD)).as("two loads in one record").isEmpty();
            assertThat(out.get("status")).isEqualTo("skipped");
            assertThat(String.valueOf(out.get("reason"))).contains("pnl-vector");
            official.engine(engineAt(this::lakeVersion));
            assertThat(official.capture(day).get("status")).as("made once the two agree").isNotEqualTo("skipped");
            assertThat(service.official().index(day, VarDate.USD)).isPresent();
        } finally {
            official.engine(null);
        }
    }

    @Test
    void noOfficialRecordIsMadeWhenTheEngineDoesNotSayWhatItRead() throws Exception {
        for (String unsaid : List.of("?", "table:7", "12 dates to " + day)) {
            try {
                official.engine(engineAt(() -> unsaid));
                Map<String, Object> out = official.capture(day);
                assertThat(service.official().index(day, VarDate.USD)).as("nothing was compared (" + unsaid + ")").isEmpty();
                assertThat(out.get("status")).isEqualTo("skipped");
                assertThat(String.valueOf(out.get("reason"))).contains("do not name the version of pnl-vector");
            } finally {
                official.engine(null);
            }
        }
    }

    /** The trade table as the router serves it: at each version another trade is past its maturity; a commit is a new version. */
    private final AtomicInteger tradeVersion = new AtomicInteger(1);

    private void tradeTable(Runnable duringEachRead) throws Exception {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("VECTOR_ID", "PV-PX");
        p.put("POSITION_ID", "PX");
        p.put("GRAIN", "POSITION");
        p.put("SOURCE_SYSTEM", "WSS");
        p.put("TRADE_IDS", List.of("V1", "V2", "V3", "V4", "V5", "V6", "V7", "V8", "V9"));
        p.put("BUSINESS_DATE", day.toString());
        p.put("SCENARIO_SET_ID", "HS-20");
        p.put("BATCH_ID", "B-" + day + "-01");
        p.put("LEGAL_ENTITY", "LE-A");
        p.put("DESK", "DESK-X");
        p.put("TT_BOOK", "BOOK-1");
        p.put("PRODUCT_GROUP", "Rates");
        p.put("PRODUCT_TYPE", "IRS");
        p.put("CURRENCY", "USD");
        p.put("TRADE_STATUS", "VALIDATED");
        p.put("MATURITY_DATE", "2030-01-15");
        p.put("STATUS", "ok");
        p.put("REPORTING_CCY", "USD");
        p.put("PNL", VarLakeFixture.scale(VarLakeFixture.U, 1));
        commit(List.of("pnl-vector"), () -> VarLakeFixture.table(lake, lake.resolve("_work"), "pnl-vector", "VECTOR_ID", List.of(p), List.of("TRADE_ID", "LEGAL_ENTITY", "DESK", "TT_BOOK", "PRODUCT_GROUP",
                "PRODUCT_TYPE", "CURRENCY", "TRADE_STATUS", "MATURITY_DATE", "STATUS", "REPORTING_CCY", "SCENARIO_SET_ID", "BATCH_ID"), "PNL", "append"));
        hook(r -> doAnswer(inv -> "trade".equals(inv.getArgument(0)) ? java.util.Optional.of("trades-" + tradeVersion.get()) : inv.callRealMethod())
                .when(r).dataVersion(any(), any()));
        hook(r -> doAnswer(inv -> {
            if (!"trade".equals(inv.getArgument(0))) {
                return inv.callRealMethod();
            }
            String[] ids = {"V1", "V2", "V3", "V4", "V5", "V6", "V7", "V8", "V9"};
            String[] maturities = new String[ids.length];
            for (int i = 0; i < ids.length; i++) {
                maturities[i] = i + 1 == tradeVersion.get() ? "2020-01-01" : "2040-01-01";
            }
            duringEachRead.run();
            return java.util.Optional.of(new com.ash.drishtiplatform.api.ColumnSet(ids, Map.of(), Map.of("MATURITY_DATE", maturities), day));
        }).when(r).columns(any(), any(), any(), any()));
    }

    /** The one trade flagged on the date, as the version of the trade table it was read at. */
    private static String flagged(VarDate d) {
        VarMatured m = d.intake().matured();
        assertThat(m.check()).isEqualTo(VarMatured.CHECKED);
        return "trades-" + m.listed().get("PX").keySet().iterator().next().substring(1);
    }

    @Test
    void tradesCommittedDuringTheBuildsNeverRefuseAndTheFlagsAgreeWithTheirLabel() throws Exception {
        tradeTable(() -> { });
        AtomicInteger builds = new AtomicInteger();
        afterTheVectors(() -> {
            tradeVersion.incrementAndGet();                             // trades arrive during every build
            if (builds.incrementAndGet() == 1) {
                load2();
            }
        });
        VarDate d = service.date(day);
        assertThat(builds.get()).as("the second build is the P&L load's, not the trades'").isEqualTo(2);
        assertThat(d.versions().get("trade")).isEqualTo("trades-3").isEqualTo(flagged(d));
        tradeVersion.incrementAndGet();                                 // and after it: the open date is out of date, its book is not
        assertThat(service.loader().stampNow(day, d.versions())).isNotEqualTo(service.loader().stamp(d.versions()));
        service.reload(day);
        VarDate again = service.date(day);
        assertThat(again.versions().get("trade")).isEqualTo("trades-" + tradeVersion.get()).isEqualTo(flagged(again));
        assertThat(builds.get()).as("the book is not built again for its flags").isEqualTo(2);
    }

    private void load2() throws Exception {                            // a table of the book moves: its limits, loaded again
        commit(List.of("var-limit"), () -> VarLakeFixture.table(lake, lake.resolve("_work"), "var-limit", "LIMIT_ID", VarLakeFixture.limits(day),
                List.of("HIERARCHY", "NODE_ID", "LIMIT_VAR"), null));
    }

    @Test
    void aTradeTableThatMovesInEveryReadLeavesTheFlagsUncheckedAndSaysSo() throws Exception {
        tradeTable(() -> tradeVersion.incrementAndGet());
        VarDate d = service.date(day);
        assertThat(d.intake().matured().check()).isEqualTo(VarMatured.NOT_CHECKED);
        assertThat(d.intake().matured().why()).contains("changed during each");
        assertThat(d.versions().get("trade")).isEqualTo(VarLoader.TRADES_CHANGING);
    }
}
