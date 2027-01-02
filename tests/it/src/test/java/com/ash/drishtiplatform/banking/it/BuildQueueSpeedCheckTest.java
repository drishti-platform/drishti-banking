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

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * i11 V1 measurements B5 to B8 of the engine build queue (plan i11-v1-plan.md section 6), over a lake of {@code tools/bench/vargen.py} vectors
 * (one OTC trade a position, 509 scenarios) on six business dates (the shared lake's last date and the five before it), one packaged server
 * with the engine route per measurement, the nightly pre-warm off. Gated on {@code -Dspeed.positions} (at most 10,000: the local rule);
 * {@code -Dspeed.label=base|lane} names the run, {@code -Dspeed.out} the folder of the JSON lines (default {@code ~/drishti-bench-scratch/v1}).
 * The same class runs against the base framework (no queue: the {@code engine-images} figure is then absent and its fields are null).
 * Measurements only; the limits are read from the JSON by the lane.
 *
 * <p>B5 the first open of one date at 2,500, 5,000 and 10,000 positions (and a straight line to 1,200,000, EXTRAPOLATED). B6 six threads open six
 * different dates at one instant. B7 two viewers, then two sessions of one person, ask one new date at once. B8 sixteen users clicking nodes
 * across the six dates, 80 % on the two newest (warm) and 20 % on the other four.
 *
 * <p>V2 additions. B5' (inside B5): the heap in use sampled every 100 ms during the first open ({@code jcmd GC.heap_info}; one {@code GC.run} before the start sample), its peak above the
 * start, and the bytes a row (the streamed build keeps the scenario rows on the host's scratch, off the heap). B9: the kept images of one date
 * at {@code -Dspeed.positions}, each part's SHA-256 (the HEAD part's write time, bytes 168 to 175, zeroed) written to {@code B9-<label>.jsonl};
 * the lane run compares them with the base run's line when it is in the folder: every part equal.
 */
@Tag("timing")
@Tag("module")
@Tag("module-banking")
class BuildQueueSpeedCheckTest {

    static final String SECRET = RiskSpeedCheckTest.SECRET;
    static final int MAX = Integer.getInteger("speed.positions", 0);
    static final String LABEL = System.getProperty("speed.label", "lane");
    static final Path OUT = Path.of(System.getProperty("speed.out", System.getProperty("user.home") + "/drishti-bench-scratch/v1"));
    static final String DATE = RiskSpeedCheckTest.DATE;
    /** The six dates, newest first: the shared lake's last and the five business days before it. */
    static final List<String> DATES = dates();
    static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    static List<String> dates() {
        List<String> out = new ArrayList<>();
        LocalDate d = LocalDate.parse(DATE);
        while (out.size() < 6) {
            if (d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY) {
                out.add(d.toString());
            }
            d = d.minusDays(1);
        }
        return out;
    }

    /** What one ask went through: its status, how many times it was told "preparing" or refused for memory, and its wall time with the waits. */
    record Ask(JsonNode body, long ms, int preparing, int memory) { }

    /** One server over the lake of {@code positions} positions, with the admin and a desk-limited viewer. */
    static final class Run implements AutoCloseable {
        final PackagedServer server;
        final Path work;
        final String admin = RiskSpeedCheckTest.bearer("speed-admin", "speed-admin");
        final String desk = RiskSpeedCheckTest.bearer("speed-desk-viewer", "speed-desk");

        Run(int positions, String name) throws Exception {
            Path folder = Path.of(System.getProperty("drishti.g14.dir")).toAbsolutePath().resolve("queue-" + positions);
            String shared = System.getProperty("speed.lake", "");
            Path lake = RiskSpeedCheckTest.buildSpeedLake(folder, shared.isBlank() ? folder : Path.of(shared).resolve("lake-" + positions), positions, DATES);
            work = folder.resolve("server-" + name);
            RiskSideBySideTest.deleteTree(work);
            SideBySide.dropJars(Path.of(SideBySide.riskJars()), work);
            Map<String, String> env = new LinkedHashMap<>();
            env.put("DRISHTI_MODULE_BANKING_VAR_SYSTEM_BASKETS_SEED", "");
            env.put("DRISHTI_VAR_PRELOAD_PREVIOUS_DATE", "false");
            env.put("DRISHTI_MARKET_RISK_PREWARM_DATES", "0");        // the nightly pre-warm off: every first open of an older date is cold
            Map<String, Object> settings = new LinkedHashMap<>();
            settings.put("var", Map.of("official", Map.of("on-start", false)));
            settings.put("security", Map.of("enabled", true, "secret", SECRET, "registered-users-only", false, "roles", Map.of(
                    "speed-admin", Map.of("kinds", List.of("*"), "raw", true, "admin", true),
                    "speed-desk", Map.of("kinds", List.of("*"), "raw", true, "rows", Map.of("pnl-vector", RiskSpeedCheckTest.DESK_RULE,
                            "scenario-pv", RiskSpeedCheckTest.DESK_RULE)))));
            env.put("SPRING_APPLICATION_JSON", PackagedServer.JSON.writeValueAsString(Map.of("drishti", settings,
                    "drishti.var.access.speed-admin[MGMT~BANK]", "positions", "drishti.var.access.speed-desk[MGMT~BANK]", "positions")));   // VaR is closed by default: each role's nodes
            server = PackagedServer.start(work, lake, DATE, env, admin);
            server.get(headline(DATES.get(0)), admin);                // the start's own preparation of the newest date ends first
        }

        @Override
        public void close() {
            server.close();
        }

        /** The bank headline of a date on the engine route, asked as a page does: a "preparing" answer is asked again (up to 8 tries, 2 s growing by half). */
        Ask ask(String date, String node, String token) throws Exception {
            long t0 = System.nanoTime();
            int preparing = 0;
            int memory = 0;
            long wait = 2000;
            HttpResponse<String> r = null;
            for (int i = 0; i < 9; i++) {
                r = HTTP.send(HttpRequest.newBuilder(URI.create(server.base + headline(date, node))).header("Authorization", token)
                        .timeout(Duration.ofMinutes(10)).build(), HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() == 200) {
                    break;
                }
                String b = r.body();
                if (b.contains("ENG-5002") || b.contains("DRS-1022")) {
                    memory++;
                } else if (b.contains("ENG-5025") || b.contains("DRS-1024")) {
                    preparing++;
                } else {
                    throw new IllegalStateException(r.statusCode() + " for " + date + " " + node + ": " + b.substring(0, Math.min(300, b.length())));
                }
                Thread.sleep(wait);
                wait = Math.min(15_000, wait + wait / 2);
            }
            if (r.statusCode() != 200) {
                throw new IllegalStateException("still " + r.statusCode() + " after 9 tries for " + date + " " + node + " (" + preparing + " preparing, " + memory + " memory)");
            }
            return new Ask(PackagedServer.JSON.readTree(r.body()), (System.nanoTime() - t0) / 1_000_000, preparing, memory);
        }

        JsonNode figure() throws Exception {
            return find(server.get("/api/v1/admin/health", admin), "engine-images");
        }

        Map<String, Object> card() throws Exception {
            for (JsonNode e : server.get("/api/v1/admin/engines/host", admin).path("engines")) {
                if (e.path("id").asText().equals("market-risk")) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    e.fields().forEachRemaining(f -> {
                        if (f.getValue().isNumber() || f.getKey().equals("state") || f.getKey().equals("sessions")) {
                            m.put(f.getKey(), PackagedServer.JSON.convertValue(f.getValue(), Object.class));
                        }
                    });
                    return m;
                }
            }
            return Map.of();
        }

        /** Bytes and files of the kept images under the server's folder, wherever its kept folder is. */
        long[] kept() throws IOException {
            try (Stream<Path> s = Files.walk(work)) {
                long[] r = {0, 0};
                s.filter(p -> p.getFileName().toString().endsWith(".kept") || p.getFileName().toString().endsWith(".part")).forEach(p -> {
                    try {
                        r[0] += Files.size(p);
                        r[1]++;
                    } catch (IOException e) {
                        // a file that went meanwhile
                    }
                });
                return r;
            }
        }

        /** The heap in use now, in bytes, from {@code jcmd GC.heap_info} (no collection forced), or -1 when it was not read. */
        long heapUsed() {
            try {
                Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "jcmd").toString(), Long.toString(server.pid()), "GC.heap_info")
                        .redirectErrorStream(true).start();
                String text = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("used (\\d+)K").matcher(text);
                return p.waitFor(30, java.util.concurrent.TimeUnit.SECONDS) && m.find() ? Long.parseLong(m.group(1)) * 1024 : -1;
            } catch (IOException | RuntimeException e) {
                return -1;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return -1;
            }
        }

        /** A full collection in the server ({@code jcmd GC.run}), so the heap in use that follows is what is live, not what is waiting to be collected. */
        void collect() {
            try {
                Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "jcmd").toString(), Long.toString(server.pid()), "GC.run")
                        .redirectErrorStream(true).start();
                p.getInputStream().readAllBytes();
                p.waitFor(60, java.util.concurrent.TimeUnit.SECONDS);
            } catch (IOException | RuntimeException e) {
                // the sample that follows is then taken without it
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        double cpuSeconds() throws IOException {
            String[] f = Files.readString(Path.of("/proc/" + server.pid() + "/stat")).replaceAll("^.*\\) ", "").split(" ");
            return (Long.parseLong(f[11]) + Long.parseLong(f[12])) / 100.0;
        }
    }

    static String headline(String date) {
        return headline(date, "MGMT~BANK");
    }

    static String headline(String date, String node) {
        return "/api/v1/risk/var/scope?scope=" + URLEncoder.encode("NODE:" + node, StandardCharsets.UTF_8) + "&asOf=" + date + "&path=engine";
    }

    static JsonNode find(JsonNode n, String key) {
        if (n.has(key)) {
            return n.get(key);
        }
        for (JsonNode c : n) {
            JsonNode f = find(c, key);
            if (f != null) {
                return f;
            }
        }
        return null;
    }

    static long pct(List<Long> xs, double q) {
        if (xs.isEmpty()) {
            return -1;
        }
        List<Long> s = new ArrayList<>(xs);
        Collections.sort(s);
        return s.get(Math.min(s.size() - 1, (int) Math.ceil(q * s.size()) - 1));
    }

    static void report(String id, Map<String, Object> out) throws IOException {
        out.put("id", id);
        out.put("label", LABEL);
        String line = PackagedServer.JSON.writeValueAsString(out);
        System.out.println("queue speed " + id + ": " + line);
        Files.createDirectories(OUT);
        Files.writeString(OUT.resolve(id + "-" + LABEL + ".jsonl"), line + "\n", java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
    }

    static void need() {
        SideBySide.need(MAX > 0 && MAX <= 10_000, "no queue speed check asked (-Dspeed.positions, at most 10,000)");
        SideBySide.requireRiskJars(SideBySide.riskJars());
    }

    static void figures(Map<String, Object> out, JsonNode fig) {
        if (fig == null) {
            out.put("queue", null);
            return;
        }
        JsonNode b = fig.path("builds");
        out.put("queue_limit", b.path("limit").asInt(-1));
        out.put("queue_by", b.path("by").asText());
        out.put("queue_counts", PackagedServer.JSON.convertValue(b.path("counts"), Object.class));
        out.put("queue_wait_ms", PackagedServer.JSON.convertValue(b.path("waitMillis"), Object.class));
        out.put("queue_build_ms", PackagedServer.JSON.convertValue(b.path("buildMillis"), Object.class));
        out.put("queue_memory_fit", PackagedServer.JSON.convertValue(b.path("memoryFit"), Object.class));
    }

    /** B5: the first open of one date, sequentially, at three sizes; the slope to 1,200,000 positions is EXTRAPOLATED. */
    @Test
    void b5FirstOpenBySize() throws Exception {
        need();
        List<Map<String, Object>> points = new ArrayList<>();
        for (int n : List.of(2_500, 5_000, 10_000)) {
            if (n > MAX) {
                continue;
            }
            try (Run run = new Run(n, "b5")) {
                run.collect();                                  // the start sample is the live heap: the rise per size does not carry garbage of the start-up
                long heap0 = run.heapUsed();
                AtomicLong heapPeak = new AtomicLong(heap0);
                Thread sampler = new Thread(() -> {
                    while (!Thread.currentThread().isInterrupted()) {
                        heapPeak.accumulateAndGet(run.heapUsed(), Math::max);
                        try {
                            Thread.sleep(100);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }
                }, "heap-sampler");
                sampler.setDaemon(true);
                sampler.start();
                Ask a = run.ask(DATES.get(1), "MGMT~BANK", run.admin);
                sampler.interrupt();
                sampler.join(5_000);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("positions", n);
                m.put("first_open_ms", a.ms());
                m.put("preparing", a.preparing());
                m.put("memory_refusals", a.memory());
                m.put("card", run.card());
                m.put("reservation_asked_bytes", 16L * 1024 * 1024 + 2L * 8 * 509 * n);
                m.put("kept_bytes_files", run.kept());
                long rise = heap0 < 0 ? -1 : Math.max(0, heapPeak.get() - heap0);   // B5': the heap above the start, sampled every 100 ms
                m.put("heap_start_bytes", heap0);
                m.put("heap_peak_bytes", heapPeak.get());
                m.put("heap_rise_bytes", rise);
                m.put("heap_rise_bytes_per_row", rise < 0 ? -1 : rise / (double) n);
                figures(m, run.figure());
                points.add(m);
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("points", points);
        if (points.size() >= 2) {
            double[] xs = points.stream().mapToDouble(p -> ((Number) p.get("positions")).doubleValue()).toArray();
            double[] ys = points.stream().mapToDouble(p -> ((Number) p.get("first_open_ms")).doubleValue() / 1000.0).toArray();
            out.put("EXTRAPOLATED_first_open_seconds_at_1200000", line(xs, ys, 1_200_000));
            double[] hs = points.stream().mapToDouble(p -> ((Number) p.get("heap_rise_bytes")).doubleValue()).toArray();
            if (java.util.Arrays.stream(hs).allMatch(h -> h >= 0)) {   // B5': the slope of the heap rise in bytes a position, and its value at 1,200,000 x 509 (labelled)
                out.put("heap_rise_slope_bytes_per_position", line(xs, hs, 1) - line(xs, hs, 0));
                out.put("EXTRAPOLATED_heap_rise_bytes_at_1200000", line(xs, hs, 1_200_000));
            }
        }
        report("B5", out);
    }

    static double line(double[] x, double[] y, double at) {
        double mx = java.util.Arrays.stream(x).average().orElse(0);
        double my = java.util.Arrays.stream(y).average().orElse(0);
        double sxy = 0;
        double sxx = 0;
        for (int i = 0; i < x.length; i++) {
            sxy += (x[i] - mx) * (y[i] - my);
            sxx += (x[i] - mx) * (x[i] - mx);
        }
        double slope = sxx == 0 ? 0 : sxy / sxx;
        return my + slope * (at - mx);
    }

    /** B6: six threads open six different dates at the same instant. */
    @Test
    void b6SixDatesAtOnce() throws Exception {
        need();
        try (Run run = new Run(MAX, "b6")) {
            long[] k0 = run.kept();
            double cpu0 = run.cpuSeconds();
            AtomicInteger maxRunning = new AtomicInteger();
            Thread sampler = new Thread(() -> {
                try {
                    while (!Thread.currentThread().isInterrupted()) {
                        JsonNode f = run.figure();
                        if (f != null) {
                            int n = 0;
                            for (JsonNode r : f.path("builds").path("running")) {
                                n += r.path("nested").asBoolean() ? 0 : 1;
                            }
                            maxRunning.accumulateAndGet(n, Math::max);
                        }
                        Thread.sleep(100);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (Exception e) {
                    // the sample is best effort
                }
            }, "queue-sampler");
            sampler.setDaemon(true);
            sampler.start();
            ExecutorService pool = Executors.newFixedThreadPool(6);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Ask>> asks = new ArrayList<>();
            for (String d : DATES) {
                asks.add(pool.submit(() -> {
                    go.await();
                    return run.ask(d, "MGMT~BANK", run.admin);
                }));
            }
            long t0 = System.nanoTime();
            go.countDown();
            List<Long> ms = new ArrayList<>();
            int preparing = 0;
            int memory = 0;
            for (Future<Ask> f : asks) {
                Ask a = f.get();
                ms.add(a.ms());
                preparing += a.preparing();
                memory += a.memory();
            }
            long wall = (System.nanoTime() - t0) / 1_000_000;
            pool.shutdown();
            sampler.interrupt();
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("positions", MAX);
            out.put("wall_ms", wall);
            out.put("ask_ms", ms);
            out.put("eng_5025_preparing_answers", preparing);
            out.put("eng_5002_memory_refusals", memory);
            out.put("max_builds_at_once_sampled", maxRunning.get());
            out.put("card", run.card());
            out.put("process_cpu_seconds", run.cpuSeconds() - cpu0);
            out.put("kept_bytes_written", run.kept()[0] - k0[0]);
            figures(out, run.figure());
            report("B6", out);
        }
    }

    /** B7: two viewers, then two sessions of one person, ask one new date at the same instant. */
    @Test
    void b7SameDateTwoUsers() throws Exception {
        need();
        try (Run run = new Run(MAX, "b7")) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("positions", MAX);
            for (Object[] pair : new Object[][] {{"admin_and_desk_viewer", DATES.get(2), null}, {"two_admin_sessions", DATES.get(3), null}}) {
                String date = (String) pair[1];
                boolean viewers = pair[0].equals("admin_and_desk_viewer");
                long[] k0 = run.kept();
                JsonNode f0 = run.figure();
                long completed0 = f0 == null ? -1 : f0.path("builds").path("counts").path("completed").asLong();
                ExecutorService pool = Executors.newFixedThreadPool(2);
                CountDownLatch go = new CountDownLatch(1);
                Future<Ask> a = pool.submit(() -> {
                    go.await();
                    return run.ask(date, "MGMT~BANK", run.admin);
                });
                Future<Ask> b = pool.submit(() -> {
                    go.await();
                    return run.ask(date, "MGMT~BANK", viewers ? run.desk : run.admin);
                });
                go.countDown();
                Ask x = a.get();
                Ask y = b.get();
                pool.shutdown();
                JsonNode f1 = run.figure();
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("ask_ms", List.of(x.ms(), y.ms()));
                m.put("builds_completed", f0 == null || f1 == null ? null : f1.path("builds").path("counts").path("completed").asLong() - completed0);
                m.put("kept_files_added", run.kept()[1] - k0[1]);
                m.put("eng_5025_preparing_answers", x.preparing() + y.preparing());
                m.put("eng_5002_memory_refusals", x.memory() + y.memory());
                if (!viewers) {
                    for (String f : List.of("var", "es", "trades")) {
                        assertThat(y.body().path(f).asText()).as("the second session's " + f).isEqualTo(x.body().path(f).asText());
                    }
                }
                m.put("answers_equal", viewers ? "not compared: the desk viewer sees its own rows" : true);
                out.put(pair[0].toString(), m);
            }
            figures(out, run.figure());
            report("B7", out);
        }
    }

    /** B8: sixteen users, sixty node clicks each, think time 0, across the six dates: mix W (80 %, the two newest) and mix C (20 %, the four others). */
    @Test
    void b8SixteenUsersAcrossSixDates() throws Exception {
        need();
        try (Run run = new Run(MAX, "b8")) {
            List<String> nodes = new ArrayList<>();
            for (JsonNode n : run.server.get("/api/v1/risk/var/tree?hierarchy=MGMT&asOf=" + DATES.get(0) + "&path=engine", run.admin).path("nodes")) {
                nodes.add(n.path("id").asText());
            }
            run.ask(DATES.get(1), "MGMT~BANK", run.admin);             // the warm-up of the two newest dates
            List<Long> w = Collections.synchronizedList(new ArrayList<>());
            List<Long> c = Collections.synchronizedList(new ArrayList<>());
            AtomicInteger preparing = new AtomicInteger();
            AtomicInteger memory = new AtomicInteger();
            AtomicLong errors = new AtomicLong();
            ExecutorService pool = Executors.newFixedThreadPool(16);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<?>> all = new ArrayList<>();
            for (int u = 0; u < 16; u++) {
                final int seed = u;
                all.add(pool.submit(() -> {
                    Random rnd = new Random(seed);
                    go.await();
                    for (int i = 0; i < 60; i++) {
                        boolean warm = rnd.nextInt(100) < 80;
                        String date = warm ? DATES.get(rnd.nextInt(2)) : DATES.get(2 + rnd.nextInt(4));
                        String node = nodes.get(rnd.nextInt(nodes.size()));
                        try {
                            Ask a = run.ask(date, node, run.admin);
                            (warm ? w : c).add(a.ms());
                            preparing.addAndGet(a.preparing());
                            memory.addAndGet(a.memory());
                        } catch (IllegalStateException e) {
                            errors.incrementAndGet();
                        }
                    }
                    return null;
                }));
            }
            long t0 = System.nanoTime();
            go.countDown();
            for (Future<?> f : all) {
                f.get();
            }
            pool.shutdown();
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("positions", MAX);
            out.put("nodes", nodes.size());
            out.put("wall_ms", (System.nanoTime() - t0) / 1_000_000);
            for (Map.Entry<String, List<Long>> e : Map.of("W", w, "C", c).entrySet()) {
                out.put("mix_" + e.getKey() + "_n", e.getValue().size());
                out.put("mix_" + e.getKey() + "_p50_ms", pct(e.getValue(), 0.50));
                out.put("mix_" + e.getKey() + "_p95_ms", pct(e.getValue(), 0.95));
                out.put("mix_" + e.getKey() + "_p99_ms", pct(e.getValue(), 0.99));
            }
            out.put("eng_5025_preparing_answers", preparing.get());
            out.put("eng_5002_memory_refusals", memory.get());
            out.put("asks_failed", errors.get());
            out.put("card", run.card());
            figures(out, run.figure());
            report("B8", out);
        }
    }

    /** B9: the kept images of one date, each part's SHA-256 (the HEAD part's write time zeroed); the lane run is compared with the base run's. */
    @Test
    void b9KeptImagesEqualBase() throws Exception {
        need();
        try (Run run = new Run(MAX, "b9")) {
            run.ask(DATES.get(1), "MGMT~BANK", run.admin);
            run.ask(DATES.get(1), "MGMT~BANK", run.admin);
            Map<String, String> shas = new TreeMap<>();
            try (Stream<Path> s = Files.walk(run.work)) {
                for (Path f : s.filter(p -> p.getFileName().toString().endsWith(".kept")).toList()) {
                    shas.put(f.getFileName().toString(), imageSha(f));
                }
            }
            assertThat(shas).as("the kept images of %s", DATES.get(1)).isNotEmpty();
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("positions", MAX);
            out.put("images", shas);
            Path other = OUT.resolve("B9-" + (LABEL.equals("lane") ? "base" : "lane") + ".jsonl");
            report("B9", out);
            if (LABEL.equals("lane") && Files.exists(other)) {
                String[] lines = Files.readString(other).strip().split("\n");
                JsonNode base = PackagedServer.JSON.readTree(lines[lines.length - 1]).path("images");
                for (Map.Entry<String, String> e : shas.entrySet()) {
                    if (base.has(e.getKey())) {
                        assertThat(e.getValue()).as("the kept image %s equals the base's", e.getKey()).isEqualTo(base.get(e.getKey()).asText());
                    }
                }
            }
        }
    }

    /** The SHA-256 of an image's parts (each part's name, length and bytes in order), the HEAD part's write time (bytes 168 to 175) set to zero. */
    static String imageSha(Path f) throws Exception {
        byte[] all = Files.readAllBytes(f);
        java.nio.ByteBuffer prefix = java.nio.ByteBuffer.wrap(all, 0, 24).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        prefix.position(8);
        long at = prefix.getLong();
        long len = prefix.getLong();
        JsonNode header = PackagedServer.JSON.readTree(new String(all, (int) at, (int) len, StandardCharsets.UTF_8));
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        for (JsonNode p : header.path("parts")) {
            int off = p.path("offset").asInt();
            int n = p.path("length").asInt();
            if ("HEAD".equals(p.path("name").asText())) {
                for (int i = 168; i < 176; i++) {
                    all[off + i] = 0;
                }
            }
            d.update((p.path("name").asText() + ":" + n + ":").getBytes(StandardCharsets.UTF_8));
            d.update(all, off, n);
        }
        return HexFormat.of().formatHex(d.digest());
    }
}
