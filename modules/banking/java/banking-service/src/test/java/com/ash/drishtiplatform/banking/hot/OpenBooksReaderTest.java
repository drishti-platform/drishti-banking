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
package com.ash.drishtiplatform.banking.hot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.hot.HotInputs;
import com.ash.drishtiplatform.api.hot.HotScope;
import com.ash.drishtiplatform.api.hot.HotStamping;
import com.ash.drishtiplatform.api.kernel.hot.HotFilter;
import com.ash.drishtiplatform.api.kernel.hot.HotStatus;
import com.ash.drishtiplatform.framework.compute.vector.MappedMatrix;
import com.ash.drishtiplatform.framework.server.hot.HotConfig;
import com.ash.drishtiplatform.framework.server.hot.HotMappers;
import com.ash.drishtiplatform.framework.server.hot.HotMemoryService;
import com.ash.drishtiplatform.framework.server.hot.HotPaths;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The open hot books and their readers (i12 H8-4, queue rulings batch 3), run for VaR ({@code DRSHVAR1}) and exposure ({@code DRSHXPO1}) over a
 * real hot memory and real mapped files: a book's lease is released at once when nobody reads it, else by its last reader leaving; no timer.
 * Each test asserts straight after the scope or the retire returns: no sleep, no wait over a second.
 *
 * @param <B> the engine's book
 */
@TestReaderScope.Off                                                    // it opens its own scopes and asserts the unscoped read
public abstract class OpenBooksReaderTest<B> {

    protected static final LocalDate D = LocalDate.of(2026, 9, 30);
    protected static final String DIGEST_A = "a".repeat(64);
    protected static final String DIGEST_B = "b".repeat(64);

    @TempDir
    protected Path dir;

    protected final List<String> audit = new ArrayList<>();
    protected HotMemoryService hot;
    private final boolean strictBefore = HotScope.strict();

    /** The hot memory over {@code dir/hot}, its builds inline on a small pool, its audit lines kept. */
    protected HotMemoryService service() {
        try {
            Path hotDir = dir.resolve("hot");
            Map<String, String> cfg = Map.of("drishti.hot.dir", hotDir.toString(), "drishti.hot.resident.mode", "off");
            hot = new HotMemoryService(HotConfig.from(cfg::get, dir), new HotPaths(hotDir, List.of()), HotMappers.files(),
                    (spec, d) -> new HotInputs(spec.target(), d, ((HotStamping) spec.builder()).dayStamps(d), Map.of()),
                    Executors.newCachedThreadPool(r -> {
                        Thread t = new Thread(r, "test-hot-build");
                        t.setDaemon(true);
                        return t;
                    }), java.time.Clock.systemUTC(), l -> {
                        synchronized (audit) {
                            audit.add(l);
                        }
                    });
            return hot;
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** The book of {@link #D} built from inputs of {@code digest} (built once, then found in the hot memory). */
    protected abstract B acquire(String digest);

    protected abstract OpenBooks<B> books();

    /** The engine tier's hand-out count (what {@code VarService.date} / {@code ExposureService.date} call). */
    protected abstract boolean enter(B book);

    protected abstract void retire(B book, boolean delete);

    /** Every value of the book, read from its mapped matrices. */
    protected abstract double[] read(B book);

    /** The same values from a heap build of the same rows. */
    protected abstract double[] expected();

    protected abstract String target();

    protected abstract Path file(B book);

    /** The tier's source file (the no-timer guard). */
    protected abstract String tierSource();

    protected abstract void closeTier();

    @AfterEach
    void tearDown() {
        HotScope.strict(strictBefore);
        closeTier();
    }

    private HotFilter dateFilter() {
        return new HotFilter(Optional.of("banking"), Optional.of(target()), Optional.of(D));
    }

    private HotStatus.Entry entry(Path file) {
        return hot.status(dateFilter()).entries().stream().filter(e -> dir.resolve("hot").resolve(e.file()).toAbsolutePath().normalize().equals(file)).findFirst()
                .orElse(null);
    }

    private static boolean mapped(Path f) throws IOException {
        Path maps = Path.of("/proc/self/maps");
        String path = f.toAbsolutePath().normalize().toString();
        return Files.isReadable(maps) && Files.readAllLines(maps).stream().anyMatch(l -> l.contains(path));
    }

    private void assertBitEqual(double[] got) {
        double[] want = expected();
        assertThat(got).hasSameSizeAs(want);
        for (int i = 0; i < want.length; i++) {
            if (Double.doubleToRawLongBits(got[i]) != Double.doubleToRawLongBits(want[i])) {
                throw new AssertionError("value " + i + ": " + got[i] + " read, " + want[i] + " from the heap build");
            }
        }
    }

    private long auditLines(String part) {
        synchronized (audit) {
            return audit.stream().filter(a -> a.contains(part)).count();
        }
    }

    @Test
    void aNormalEndThenRetireClosesTheLeaseInTheSameCall() throws Exception {
        B b = acquire(DIGEST_A);
        Path f = file(b);
        try (HotScope s = HotScope.open("GET /api/v1/" + target())) {
            assertThat(enter(b)).isTrue();
            assertBitEqual(read(b));
            assertThat(books().readers(b)).isEqualTo(1);
            assertThat(entry(f).readers()).as("status shows the reader").isEqualTo(1);
            assertThat(entry(f).oldestReader()).isEqualTo("GET /api/v1/" + target());
        }
        assertThat(books().readers(b)).isZero();
        hot.delete(dateFilter());                                        // the date leaves (an admin delete): the tier's lease keeps it
        assertThat(f).exists();
        retire(b, false);
        assertThat(books().leases()).as("released in the retire call").isZero();
        assertThat(mapped(f)).as("nothing of the file stays mapped").isFalse();
        assertThat(f).doesNotExist();
    }

    @Test
    void aReaderThatThrowsLeavesAndTheRetireReleasesAtOnce() throws Exception {
        B b = acquire(DIGEST_A);
        Path f = file(b);
        assertThatThrownBy(() -> {
            try (HotScope s = HotScope.open("failing page")) {
                enter(b);
                read(b);
                throw new IllegalStateException("the page failed");
            }
        }).isInstanceOf(IllegalStateException.class);
        assertThat(books().readers(b)).isZero();
        hot.delete(dateFilter());
        retire(b, false);
        assertThat(books().leases()).isZero();
        assertThat(mapped(f)).isFalse();
        assertThat(f).doesNotExist();
    }

    @Test
    void aSlowReaderOutlivesTheEvictionAndTheLastToLeaveReleases() throws Exception {
        B b = acquire(DIGEST_A);
        Path f = file(b);
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch go = new CountDownLatch(1);
        AtomicReference<Throwable> failed = new AtomicReference<>();
        AtomicReference<HotScope> scope = new AtomicReference<>();
        Thread slow = new Thread(() -> {
            HotScope s = HotScope.open("slow report");
            scope.set(s.detach());                                      // ended by the test thread, straight after the read
            try (HotScope.Binding bound = scope.get().bind()) {
                assertThat(enter(b)).isTrue();
                inside.countDown();
                assertThat(go.await(10, TimeUnit.SECONDS)).isTrue();
                assertBitEqual(read(b));                                // every value, bit-equal, after the eviction
            } catch (Throwable t) {
                failed.set(t);
            }
        });
        slow.start();
        assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
        retire(b, false);                                               // evicted: parked for the reader
        hot.delete(dateFilter());                                       // and deleted by an admin
        assertThat(f).as("a file still read is never deleted").exists();
        assertThat(mapped(f)).isTrue();
        HotStatus.Entry closing = entry(f);
        assertThat(closing.state()).isEqualTo("CLOSING");
        assertThat(closing.readers()).isEqualTo(1);
        assertThat(closing.oldestReader()).isEqualTo("slow report");
        B fresh = acquire(DIGEST_B);                                     // a new request: a fresh entry, never the closing one
        assertThat(fresh).isNotSameAs(b);
        assertThat(file(fresh)).isNotEqualTo(f);
        go.countDown();
        slow.join(10_000);
        assertThat(failed.get()).isNull();
        assertThat(f).as("the reader is still in its scope").exists();
        scope.get().close();                                            // the reader leaves
        assertThat(mapped(f)).as("unmapped by the last reader leaving").isFalse();
        assertThat(f).doesNotExist();
        assertThat(auditLines("hot file deleted after its last lease")).isEqualTo(1);
        retire(fresh, false);
        assertThat(books().leases()).isZero();
    }

    @Test
    void noTimerHoldsALease() throws Exception {
        Path root = Path.of(System.getProperty("lake.module.root", ".")).resolve("src/main/java/com/ash/drishtiplatform/banking");
        for (Path src : List.of(root.resolve(tierSource()), root.resolve("hot/OpenBooks.java"))) {
            String text = Files.readString(src);
            assertThat(text).as(src.getFileName() + ": no hand-over timer").doesNotContain("HANDOVER").doesNotContain("schedule(")
                    .doesNotContain("close-grace").doesNotContain("ScheduledExecutorService");
        }
        for (java.lang.reflect.Field fd : OpenBooks.class.getDeclaredFields()) {
            assertThat(java.util.concurrent.ScheduledExecutorService.class.isAssignableFrom(fd.getType())).as(fd.getName()).isFalse();
        }
    }

    @Test
    void eightReadersRaceTheReloads() throws Exception {
        AtomicReference<B> current = new AtomicReference<>(acquire(DIGEST_A));
        AtomicInteger closedSeen = new AtomicInteger();
        AtomicReference<Throwable> failed = new AtomicReference<>();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<java.util.concurrent.Future<?>> fs = new ArrayList<>();
        for (int t = 0; t < 8; t++) {
            fs.add(pool.submit(() -> {
                for (int round = 0; round < 1000 && failed.get() == null; round++) {
                    try (HotScope s = HotScope.open("reader")) {
                        B b = current.get();
                        while (!enter(b)) {
                            b = current.get();                          // retired between the look and the count: the fresh one
                        }
                        assertBitEqual(read(b));
                    } catch (MappedMatrix.Closed e) {
                        closedSeen.incrementAndGet();
                    } catch (Throwable e) {
                        failed.compareAndSet(null, e);
                    }
                }
            }));
        }
        int reloads = 0;
        try {
            while (fs.stream().anyMatch(x -> !x.isDone()) && reloads < 200) {
                B old = current.get();
                B fresh = acquire(reloads % 2 == 0 ? DIGEST_B : DIGEST_A);   // two inputs in turn: the file name of a retired book comes back while its readers are inside
                current.set(fresh);
                retire(old, false);                                     // the old book leaves: released by its last reader
                reloads++;
            }
            for (var x : fs) {
                x.get(120, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(failed.get()).isNull();
        assertThat(closedSeen.get()).as("no reader is told the book closed under it").isZero();
        retire(current.get(), false);
        assertThat(books().leases()).isZero();
    }

    @Test
    void aStreamKeepsItsBookThroughAnEvictionAndACancelReleasesIt() throws Exception {
        B b = acquire(DIGEST_A);
        Path f = file(b);
        // a Flight stream as ServerFlightBackend makes it: the scope opened around the form's open, detached, bound around every next()
        HotScope opened = HotScope.open("flight " + target() + " part 0");
        assertThat(enter(b)).isTrue();
        HotScope stream = opened.detach();
        ExecutorService grpc = Executors.newSingleThreadExecutor();
        try {
            for (int batch = 0; batch < 3; batch++) {
                if (batch == 1) {
                    retire(b, false);                                   // evicted mid-stream
                    hot.delete(dateFilter());
                }
                grpc.submit(() -> {
                    try (HotScope.Binding bound = stream.bind()) {
                        assertBitEqual(read(b));                        // every row arrives
                    }
                }).get(10, TimeUnit.SECONDS);
            }
            assertThat(f).exists();
            stream.close();                                             // the stream ends
            assertThat(mapped(f)).isFalse();
            assertThat(f).doesNotExist();

            B next = acquire(DIGEST_B);
            Path g = file(next);
            HotScope o2 = HotScope.open("flight " + target() + " part 1");
            assertThat(enter(next)).isTrue();
            HotScope s2 = o2.detach();
            grpc.submit(() -> {
                try (HotScope.Binding bound = s2.bind()) {
                    read(next);                                         // one batch, then the client cancels
                }
            }).get(10, TimeUnit.SECONDS);
            hot.delete(dateFilter());
            retire(next, false);
            assertThat(g).as("the cancelled stream still holds it").exists();
            s2.close();                                                 // BatchSource.close() on the cancel
            assertThat(books().readers(next)).isZero();
            assertThat(books().leases()).isZero();
            assertThat(mapped(g)).isFalse();
            assertThat(g).doesNotExist();
        } finally {
            grpc.shutdownNow();
        }
    }

    @Test
    void aStrictReadWithNoScopeIsRefusedNamingTheHandOut() {
        HotScope.strict(true);
        B b = acquire(DIGEST_A);
        assertThatThrownBy(() -> enter(b)).isInstanceOf(IllegalStateException.class).hasMessageContaining("no reader scope")
                .hasMessageContaining(Thread.currentThread().getName());
        retire(b, false);
        assertThat(books().leases()).isZero();
    }
}
