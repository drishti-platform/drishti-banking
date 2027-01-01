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
package com.ash.drishtiplatform.banking.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.ColumnSet;
import com.ash.drishtiplatform.api.VectorSink;
import com.ash.drishtiplatform.api.engine.Answer;
import com.ash.drishtiplatform.api.engine.EngineException;
import com.ash.drishtiplatform.api.engine.Visibility;
import com.ash.drishtiplatform.api.engine.host.EngineFile;
import com.ash.drishtiplatform.framework.enginehost.EngineHost;
import com.ash.drishtiplatform.framework.enginehost.EngineHostSettings;
import com.ash.drishtiplatform.framework.enginehost.HostedEngine;
import com.ash.drishtiplatform.framework.enginehost.KindContracts;
import com.ash.drishtiplatform.framework.enginehost.KindData;
import com.ash.drishtiplatform.framework.enginehost.Outputs;
import com.ash.drishtiplatform.framework.enginehost.PackUses;
import com.ash.drishtiplatform.framework.enginehost.RowRule;
import com.ash.drishtiplatform.framework.enginehost.ViewerAccess;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.PropertyPlaceholderHelper;

/**
 * The time a date's first build may take ({@code limits.request-seconds} of the packed {@code engines/market-risk.yaml}), on the real engine host and
 * Drishti Risk's JAR. The source of the scenario rows is slowed by a fixed delay, so a small date builds as long as a large one does: under a shorter
 * limit the ask ends at its deadline, nothing is kept and the engine goes on; under the shipped limit the same build ends, is kept, and is never made again.
 */
@Tag("module")
@Tag("module-banking")
class MarketRiskBuildTimeTest {

    private static final String LIMIT = "DRISHTI_MARKET_RISK_REQUEST_SECONDS";
    private static final int SHIPPED = 600;
    private static final LocalDate DAY = LocalDate.of(2026, 1, 13);
    private static final int ROWS = 2_000;
    private static final int SCENARIOS = 300;
    private static final int PIECES = 40;
    private static final long PIECE_MILLIS = 75;                             // 3 s for the whole date: three times the short limit below

    @TempDir
    Path home;

    /** The engine file inside the package the servers here install, not the one in the sources. */
    private static String packed() throws IOException {
        try (Stream<Path> s = Files.list(Path.of(System.getProperty("drishti.modules.home")))) {
            Path dmod = s.filter(p -> p.getFileName().toString().matches("banking-.*\\.dmod")).findFirst().orElseThrow();
            try (ZipFile zip = new ZipFile(dmod.toFile())) {
                var entry = zip.stream().filter(e -> e.getName().endsWith("engines/market-risk.yaml")).findFirst().orElseThrow();
                return new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);
            }
        }
    }

    private static Function<String, String> placeholders(Map<String, String> settings) {
        PropertyPlaceholderHelper h = new PropertyPlaceholderHelper("${", "}", ":", null, true);
        return text -> h.replacePlaceholders(text, settings::get);
    }

    private static int limit(Map<String, String> settings) throws Exception {
        return EngineFile.read("market-risk", placeholders(settings).apply(packed())).limits().requestSeconds();
    }

    @Test
    void thePackageAllowsADatesFirstBuildMinutesAndASiteMaySetAnotherLimit() throws Exception {
        assertThat(limit(Map.of())).isEqualTo(SHIPPED);
        assertThat(limit(Map.of(LIMIT, "45"))).isEqualTo(45);
    }

    /** The setting reaches the engine of a running server: a value that is no limit is said on its card, by name. */
    @Test
    void theSettingReachesTheEngineOfAServer() throws Exception {
        String jars = SideBySide.riskJars();
        SideBySide.requireRiskJars(jars);
        Path work = Path.of(System.getProperty("drishti.g14.dir")).toAbsolutePath().resolve("var-request-seconds");
        RiskSideBySideTest.deleteTree(work);
        SideBySide.dropJars(Path.of(jars), work);
        try (PackagedServer s = PackagedServer.start(work, PackagedServer.sharedLake(), PackagedServer.DATA_AS_OF, Map.of(LIMIT, "0"))) {
            assertThat(s.exchange("GET", PreparedDateTest.CARD, null).text()).contains("limits.request-seconds").contains("a whole number, 1 or more");
        }
    }

    @Test
    void aBuildLongerThanTheLimitEndsAtTheDeadlineKeepsNothingAndLeavesTheEngineRunning() throws Exception {
        SlowDate data = new SlowDate();
        EngineHostSettings settings = install();
        try (EngineHost host = host(settings, data, Map.of(LIMIT, "1"))) {
            HostedEngine engine = started(host);
            for (int i = 0; i < 3; i++) {                                    // more often than limits.stuck-requests, which counts only requests that do not stop
                long t0 = System.nanoTime();
                assertThatThrownBy(() -> engine.ask(headline(), VIEWER)).isInstanceOf(EngineException.class)
                        .extracting(e -> ((EngineException) e).code()).isEqualTo("ENG-5011");
                assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0)).as("ended at the deadline, not at the build's end").isBetween(900L, 2_900L);
                data.idle();
            }
            assertThat(data.whole.get()).as("no build read the date to its end").isZero();
            assertThat(engine.state()).as(engine.words()).isEqualTo("running");
            assertThat(engine.stuckRequests()).isEmpty();
            assertThat(engine.keptImages()).isEmpty();
            assertThat(keptBytes(settings)).as("no image and no part of one on the disk").isLessThan(100_000);
        }
    }

    @Test
    void theShippedLimitLetsTheSameBuildEndAndItIsMadeOnce() throws Exception {
        SlowDate data = new SlowDate();
        EngineHostSettings settings = install();
        double[] first;
        try (EngineHost host = host(settings, data, Map.of()); ExecutorService two = Executors.newFixedThreadPool(2)) {
            HostedEngine engine = started(host);
            Future<Answer> one = two.submit(() -> engine.ask(headline(), VIEWER));
            assertThat(data.reading.await(30, TimeUnit.SECONDS)).as("the build reads").isTrue();
            Future<Answer> during = two.submit(() -> engine.ask(nodes(), VIEWER));        // another question of the same date, while it is built
            first = figures(one.get(60, TimeUnit.SECONDS));
            assertThat(during.get(60, TimeUnit.SECONDS).table("node-var").rows()).isPositive();
            assertThat(data.started.get()).as("one build served both").isEqualTo(1);
            assertThat(data.whole.get()).isEqualTo(1);
            assertThat(keptBytes(settings)).as("the date is kept on the disk").isGreaterThan(1_000_000);
        }
        // a restart: another host over the same folder maps the kept file
        try (EngineHost host = host(settings, data, Map.of())) {
            assertThat(figures(started(host).ask(headline(), VIEWER))).containsExactly(first);
            assertThat(data.started.get()).as("no second build").isEqualTo(1);
        }
    }

    // ---- the host and the date -----------------------------------------------------------------------------------------------------

    private static HostedEngine.Ask headline() {
        return new HostedEngine.Ask(List.of("headline"), Map.of(), Map.of("date", DAY.toString()), null, false);
    }

    private static HostedEngine.Ask nodes() {
        return new HostedEngine.Ask(List.of("node-var"), Map.of(), Map.of("date", DAY.toString()), null, false);
    }

    private static double[] figures(Answer a) {
        assertThat(a.table("headline").rows()).isPositive();
        return a.table("headline").numbers("VAR");
    }

    private EngineHostSettings install() throws Exception {
        String jars = SideBySide.riskJars();
        SideBySide.requireRiskJars(jars);
        Path lib = Files.createDirectories(home.resolve("lib/engines"));
        try (Stream<Path> s = Files.list(Path.of(jars))) {
            for (Path j : s.filter(p -> p.getFileName().toString().startsWith("drishti-risk-market-")).toList()) {
                Files.copy(j, lib.resolve(j.getFileName()));
            }
        }
        // the package's file without what asks by itself (the preparations at a start, on new data and at night): the tests ask
        // cut from the text, as the server reads the text: written out again by a YAML library, a number's ${...} would come back as a quoted text
        String file = packed();
        int from = file.indexOf("\n      triggers:");
        int to = file.indexOf("\n      snapshot:");
        assertThat(file.indexOf("\n      asks:")).as("triggers, asks, snapshot follow each other").isBetween(from + 1, to - 1);
        Files.writeString(Files.createDirectories(home.resolve("config/engines")).resolve("market-risk.yaml"), file.substring(0, from) + file.substring(to));
        return EngineHostSettings.of(k -> null, home, home.resolve("config"), home.resolve("data"));
    }

    private static EngineHost host(EngineHostSettings s, KindData data, Map<String, String> settings) {
        return new EngineHost(s, MarketRiskBuildTimeTest.class.getClassLoader(), new EngineHost.Ports(data, KindContracts.NONE, PackUses.NONE, t -> RowRule.ALL,
                new Outputs(null), null, Set.of("row-rules"), placeholders(settings), id -> false, null));
    }

    private static HostedEngine started(EngineHost host) throws Exception {
        host.start();
        HostedEngine e = host.require("market-risk");
        assertThat(e.state()).as(e.words()).isEqualTo("running");
        return e;
    }

    private static long keptBytes(EngineHostSettings s) throws IOException {
        if (!Files.isDirectory(s.keptRoot())) {
            return 0;
        }
        try (Stream<Path> files = Files.walk(s.keptRoot())) {
            long sum = 0;
            for (Path f : files.filter(Files::isRegularFile).toList()) {
                sum += Files.size(f);
            }
            return sum;
        }
    }

    private static final ViewerAccess VIEWER = new ViewerAccess() {
        @Override public String actor() { return "risk"; }
        @Override public Set<String> roles() { return Set.of("risk"); }
        @Override public boolean admin() { return true; }
        @Override public boolean mayOpen(String kind) { return true; }
        @Override public RowRule rows(String kind) { return RowRule.ALL; }
        @Override public boolean masked(String field) { return false; }
        /** Every node: a caller the host cannot place sees none, and a limited caller has a book of their own rows beside the date's. */
        @Override public Visibility.Grants grants(EngineFile.GrantsFrom from) { return Visibility.Grants.ALL; }
    };

    /** One date of {@link #ROWS} positions by {@link #SCENARIOS} scenarios whose vectors come in pieces, each after a fixed delay. */
    private static final class SlowDate implements KindData {

        private final CountDownLatch reading = new CountDownLatch(1);
        private final AtomicInteger started = new AtomicInteger();
        private final AtomicInteger whole = new AtomicInteger();
        private final AtomicInteger now = new AtomicInteger();

        /** Until no read runs: a build cancelled at its deadline stops at its next look. */
        void idle() throws InterruptedException {
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (now.get() > 0) {
                assertThat(System.nanoTime()).as("the cancelled build stops").isLessThan(end);
                Thread.sleep(20);
            }
        }

        @Override public boolean serves(String kind) { return Set.of("pnl-vector", "scenario-set", "fx-scenario").contains(kind); }
        @Override public Optional<LocalDate> latest(String kind) { return serves(kind) ? Optional.of(DAY) : Optional.empty(); }
        @Override public Optional<String> stamp(String kind, LocalDate date) { return serves(kind) ? Optional.of("v1") : Optional.empty(); }

        @Override
        public Optional<ColumnSet> columns(String kind, Collection<String> paths, LocalDate date) {
            if (!serves(kind)) {
                return Optional.empty();
            }
            if (kind.equals("fx-scenario")) {                                // a headline needs the date's rates, also when every position is in USD
                return Optional.of(new ColumnSet(new String[] {"FX-EUR"}, Map.of("RATE", new double[] {1.1}), Map.of("FX_SCENARIO_ID", new String[] {"FX-EUR"},
                        "SCENARIO_SET_ID", new String[] {"HS-" + SCENARIOS}, "CURRENCY", new String[] {"EUR"}), DAY));
            }
            boolean set = kind.equals("scenario-set");
            String[] ids = new String[set ? 1 : ROWS];
            Map<String, String[]> texts = new HashMap<>();
            for (int i = 0; i < ids.length; i++) {
                ids[i] = set ? "HS-" + SCENARIOS : "V" + i;
                for (String p : paths) {
                    String v = set ? ofSet(p) : ofRow(p, i);
                    if (v != null) {
                        texts.computeIfAbsent(p, k -> new String[ids.length])[i] = v;
                    }
                }
            }
            return Optional.of(new ColumnSet(ids, Map.of(), texts, DAY));
        }

        @Override
        public boolean vectors(String kind, String column, List<String> texts, LocalDate date, VectorSink sink) throws Exception {
            if (kind.equals("fx-scenario")) {
                double[] rates = new double[SCENARIOS];
                Arrays.fill(rates, 1.1);
                sink.row("FX-EUR", rates, SCENARIOS, texts.stream().map(t -> t.equals("FX_SCENARIO_ID") ? "FX-EUR" : null).toArray(String[]::new));
                return true;
            }
            if (!kind.equals("pnl-vector")) {
                return false;
            }
            started.incrementAndGet();
            now.incrementAndGet();
            reading.countDown();
            try {
                double[] values = new double[SCENARIOS];
                for (int i = 0; i < ROWS; i++) {
                    if (i % (ROWS / PIECES) == 0) {
                        Thread.sleep(PIECE_MILLIS);
                    }
                    for (int s = 0; s < SCENARIOS; s++) {
                        values[s] = (((i * 7_919L + s * 104_729L) % 2_001) - 1_000) * 1.5;
                    }
                    int row = i;
                    sink.row("V" + i, values, SCENARIOS, texts.stream().map(t -> ofRow(t, row)).toArray(String[]::new));
                }
                whole.incrementAndGet();
                return true;
            } finally {
                now.decrementAndGet();
            }
        }

        private static String ofSet(String column) {
            return switch (column) {
                case "SCENARIO_SET_ID" -> "HS-" + SCENARIOS;
                case "SET_TYPE" -> "HISTORICAL";
                case "SCENARIO_DATES" -> String.join(",", scenarioDays());
                default -> null;
            };
        }

        private static String ofRow(String column, int i) {
            return switch (column) {
                case "VECTOR_ID" -> "V" + i;
                case "SCENARIO_SET_ID" -> "HS-" + SCENARIOS;
                case "POSITION_ID" -> "P" + i;
                case "TRADE_STATUS" -> "NEW";
                case "CURRENCY" -> "USD";
                case "DIVISION" -> "Markets";
                case "LEGAL_ENTITY" -> "LE1";
                case "DESK" -> "D" + i % 37 % 5;            // a book sits under one desk (the MGMT hierarchy names its nodes by their own value)
                case "TT_BOOK" -> "B" + i % 37;
                case "LIMIT_LETTER" -> "L" + i % 3;
                default -> null;
            };
        }

        private static List<String> scenarioDays() {
            List<String> out = new ArrayList<>();
            for (LocalDate d = DAY.minusDays(1); out.size() < SCENARIOS; d = d.minusDays(1)) {
                if (d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY) {
                    out.addFirst(d.toString());
                }
            }
            return out;
        }
    }
}
