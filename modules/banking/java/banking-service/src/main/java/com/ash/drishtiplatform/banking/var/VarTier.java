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

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import com.ash.drishtiplatform.api.hot.HotInputs;
import com.ash.drishtiplatform.api.hot.HotMapper;
import com.ash.drishtiplatform.api.hot.HotStamping;
import com.ash.drishtiplatform.api.hot.HotView;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import com.ash.drishtiplatform.api.hot.HotLease;
import com.ash.drishtiplatform.api.hot.HotSpec;
import com.ash.drishtiplatform.api.hot.Tier;
import com.ash.drishtiplatform.api.kernel.hot.HotFilter;
import com.ash.drishtiplatform.api.kernel.hot.HotMemory;
import com.ash.drishtiplatform.api.kernel.hot.HotStatus;
import com.ash.drishtiplatform.banking.compute.var.VarBook;
import com.ash.drishtiplatform.banking.hot.OneVersion;
import com.ash.drishtiplatform.banking.hot.OpenBooks;
import com.ash.drishtiplatform.banking.compute.var.VarHotFile;
import com.ash.drishtiplatform.framework.common.TempFiles;
import com.ash.drishtiplatform.framework.common.support.HotOneSnapshot;
import com.ash.drishtiplatform.tools.codec.Hashes;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The VaR engine's side of the node's hot memory (i12 H8, VAR_GUIDE.md section 26): one hot file per loaded business date, and per currency
 * and shard book as a variant of the date, are the entries of the target {@code var} of the module {@code banking}; the
 * {@link Hot} builds and opens the {@code DRSHVAR1} file, the hot memory owns its folder, window, tiers, clean-up, disk cap and
 * delete. What stays here is the engine's: the plan of a build (the digest of its inputs, {@link #digest}), the refusal of a build that cannot
 * fit ({@code DRS-5218} before it, {@code DRS-5204} while its rows stream in), the pins of the pinned dates, the currency retention and the
 * open books with their readers ({@link OpenBooks}, i12 H8-4): an evicted book's lease is released at once when nobody reads it, else by the
 * last reader leaving; no timer.
 */
final class VarTier implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(VarTier.class);
    private OptionalInt window = OptionalInt.empty();
    private boolean ahead = true;
    private org.springframework.core.env.PropertyResolver site;
    static final String PREFIX = "inputs-";
    /** The target and the module of the VaR hot files. */
    static final String TARGET = "var";
    static final String MODULE = "banking";

    private final VarProperties.Tier settings;
    private final Path root;
    private final HotMemory hot;
    private final Hot builder = new Hot(this);
    /** The leases the open books hold (a book may be leased more than once: each is released on its own) and the readers on each. */
    private final OpenBooks<VarBook> open = new OpenBooks<>("VaR", this::deleteIfSame);
    private final java.util.concurrent.atomic.AtomicLong built = new java.util.concurrent.atomic.AtomicLong();
    private final java.util.concurrent.atomic.AtomicLong reopened = new java.util.concurrent.atomic.AtomicLong();
    private final ThreadLocal<Path> scratch = new ThreadLocal<>();
    /** The dates being built here and the bytes of their rows read so far (the "being built" answer, VAR_GUIDE.md section 26.10). */
    private final Map<LocalDate, java.util.concurrent.atomic.AtomicLong> reading = new ConcurrentHashMap<>();
    private final ThreadLocal<LocalDate> buildingDate = new ThreadLocal<>();
    /** Whether this node builds a date of the window ahead (a cluster without sharding: the date's one builder); the others build it when asked. */
    private volatile java.util.function.Predicate<LocalDate> aheadHere = d -> true;
    /** Open once the hot memory's warm-up has started (a Drishti*net member: once its members have settled, HotBuildsAhead.settled). */
    private final java.util.concurrent.CountDownLatch settled = new java.util.concurrent.CountDownLatch(1);
    /** True on a Drishti*net member (drishti.net on): only there does the start-up work wait for {@link #settled}. */
    private volatile java.util.function.BooleanSupplier member = () -> false;
    private final List<String> tables;

    /** Whether the site's route is the engine, and how a date is made ready on it ({@link #engineAhead}); null: no engine entry. */
    private volatile java.util.function.BooleanSupplier engineRoute = () -> false;
    private volatile java.util.function.Consumer<LocalDate> engineAhead;

    /**
     * The shipped route's dates in the same window (VAR_GUIDE.md section 26.10): while {@code route} says the site's route is the engine, each date of
     * the window has a second entry, the variant {@link Hot#ENGINE}, built by {@code prepare} (the engine builds and keeps the date's book; the entry
     * is a small marker of it), by the same job, the same builder of a cluster and the same admin view as the server's own books.
     */
    VarTier engineAhead(java.util.function.BooleanSupplier route, java.util.function.Consumer<LocalDate> prepare) {
        this.engineRoute = route == null ? () -> false : route;
        this.engineAhead = prepare;
        return this;
    }

    /** The hot memory's builder of this target (tests: the window's entries). */
    Hot builder() {
        return builder;
    }

    /** What a request got: the book, and whether this very call built it (else it was found, or built by another request). */
    record Acquired(VarBook book, boolean built) {
    }

    /**
     * @param hot  the node's hot memory
     * @param root the hot folder of the node ({@code drishti.hot.dir}): the scratch of a build is made in its {@code building} folder
     * @param tables the symbolic tables the files are built from
     */
    VarTier(VarProperties.Tier settings, HotMemory hot, Path root,
            List<String> tables) {
        this.settings = settings;
        this.hot = hot;
        this.root = root.toAbsolutePath().normalize();
        this.tables = List.copyOf(tables);
    }

    /** The target's own hot window ({@code HotSpec.windowDates}), set before {@link #start()}: {@link com.ash.drishtiplatform.banking.hot.SiteHotDates#of} gives it (empty = the server's window). */
    VarTier window(OptionalInt dates) {
        this.window = dates == null ? OptionalInt.empty() : dates;
        return this;
    }

    /** Whether the books of the window are built before anyone asks (the default, on the mapped tier); set before {@link #start()}. Off on a node that holds shards. */
    VarTier ahead(boolean on) {
        this.ahead = on;
        return this;
    }

    /** Whether this node is a Drishti*net member (its start-up work then waits for the members to settle). */
    VarTier member(java.util.function.BooleanSupplier on) {
        this.member = on == null ? () -> false : on;
        return this;
    }

    /** Which dates of the window this node builds ahead ({@link VarDatesAhead#builder}); the rest are built here when somebody asks. */
    VarTier aheadHere(java.util.function.Predicate<LocalDate> dates) {
        this.aheadHere = dates == null ? d -> true : dates;
        return this;
    }

    /**
     * Whether work done once per cluster at start for {@code date} (the official capture of the newest date, the date before opened) runs on
     * this node: it waits until the members have settled (at most {@code wait}; then it runs here, as on a node alone), then the date's one
     * builder ahead ({@link #aheadHere}) is the member that does it. Alone, always true.
     */
    boolean startWorkHere(LocalDate date, java.time.Duration wait) throws InterruptedException {
        if (member.getAsBoolean() && !settled.await(wait.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS)) {
            LOG.warn("VaR: the Drishti*net members did not settle in {} s; the start-up work of {} runs here", wait.toSeconds(), date);
            return true;
        }
        try {
            return aheadHere.test(date);
        } catch (RuntimeException e) {
            return true;                                                // the members cannot be read now: done here, as before
        }
    }

    /** The bytes of the date's rows read so far by a build running here; 0 when none runs (or it has not spilled its first 64 MB). */
    long readBytes(LocalDate date) {
        java.util.concurrent.atomic.AtomicLong n = reading.get(date);
        return n == null ? 0 : n.get();
    }

    /** The server's settings, set before {@link #start()}: where the old tier folder was ({@link com.ash.drishtiplatform.banking.hot.OldHotFolder}). */
    VarTier site(org.springframework.core.env.PropertyResolver env) {
        this.site = env;
        return this;
    }

    /** The disk budget the tier registers with and reserves from (2.9.7); none in tests that make the tier alone. */
    private volatile com.ash.drishtiplatform.framework.server.disk.DiskBudget budget;

    /** Registers the hot files as the folder {@code var/hot} of the disk budget (the hot memory frees them, by its own cap and floor). */
    VarTier budget(com.ash.drishtiplatform.framework.server.disk.DiskBudget b) {
        this.budget = b;
        if (b != null) {
            b.register(new com.ash.drishtiplatform.framework.server.disk.DiskBudget.Folder() {
                public String name() {
                    return FOLDER;
                }

                public Path path() {
                    return root;
                }

                public long limitBytes() {
                    return 0;
                }

                public long usedBytes() {
                    return diskBytes();
                }

                public long free(long target) {
                    return 0;
                }

                public String oldest() {
                    return "";
                }
            });
        }
        return this;
    }

    /** The folder's name in the disk budget. */
    static final String FOLDER = "var/hot";

    /**
     * Before a date (or a currency's or shard's book) is built: {@code bytes} reserved under the free-space guard; refused with
     * {@code DRS-5218} when even freeing every folder would leave the disk under the guard. No budget (a test): always fits.
     */
    void reserve(LocalDate date, long bytes, String what) {
        com.ash.drishtiplatform.framework.server.disk.DiskBudget b = budget;
        if (b != null) {
            b.reserve(FOLDER, bytes, "build " + what + " of " + date);
        }
    }

    /** What a first build reserves when no hot file is on disk yet to measure by: the rows are checked while they stream in. */
    static final long FIRST_BUILD_BYTES = 256L << 20;

    /**
     * What a build will write, estimated before its rows are read: three times the largest hot file of the target (the float64 spill is twice
     * the float32 file), at least {@link #FIRST_BUILD_BYTES} (no file yet: the disk is checked again every 64 MB while the rows stream in,
     * {@link #spillRoom}).
     */
    long estimate() {
        return estimate(entries().stream().mapToLong(HotStatus.Entry::bytes).max().orElse(0));
    }

    /** {@link #estimate()} for a largest file of {@code largestBytes}. */
    static long estimate(long largestBytes) {
        return Math.max(FIRST_BUILD_BYTES, 3 * largestBytes);
    }

    /**
     * The disk checked while a build's rows stream in (a hard limit, VAR_GUIDE.md section 26.8): with {@code written} bytes of float64 rows
     * spilled, the rest of the build needs about half as much again (the float32 file) and a margin; when the disk would fall under the
     * guard, the load is refused ({@code DRS-5204}, naming the bytes needed and free) and its files are deleted.
     */
    void spillRoom(LocalDate date, long written) {
        com.ash.drishtiplatform.framework.server.disk.DiskBudget b = budget;
        if (b == null) {
            return;
        }
        long need = written / 2 + (64L << 20);
        if (!b.fits(root, need)) {
            long free = b.usableBytes(root);
            throw new DrishtiException(ErrorCode.VAR_CAPACITY, String.format(java.util.Locale.ROOT,
                    "the VaR hot file of %s needs about %.2f GB more, %.2f GB free in %s (guard %.2f GB, drishti.disk.min-free-percent and "
                            + "min-free-gb): free disk there, lower drishti.hot.disk.max-gb for other files, or purge a date in Admin > Caches",
                    date, need / 1e9, free / 1e9, root, b.guardBytes(root) / 1e9));
        }
    }

    /** The pinned dates (VAR_GUIDE.md section 26.8): their hot files are pinned in the hot memory (never cleaned up). */
    private volatile Supplier<Set<LocalDate>> pinned = Set::of;
    private final Set<LocalDate> pinsHeld = new java.util.TreeSet<>();

    VarTier pinned(Supplier<Set<LocalDate>> dates) {
        this.pinned = dates == null ? Set::of : dates;
        return this;
    }

    /** Pins the pinned dates and unpins the ones no rule names any more (the keeper's {@code pin()}); called before a date is leased. */
    private void syncPins() {
        Set<LocalDate> now;
        try {
            now = pinned.get();
        } catch (RuntimeException e) {
            return;                                                       // the lake not readable now: the pins stay as they are
        }
        synchronized (pinsHeld) {
            for (LocalDate d : now) {
                if (pinsHeld.add(d)) {
                    hot.pin(TARGET, d, Tier.MAPPED);
                }
            }
            for (LocalDate d : new ArrayList<>(pinsHeld)) {
                if (!now.contains(d)) {
                    pinsHeld.remove(d);
                    hot.unpin(TARGET, d);
                }
            }
        }
    }

    private List<HotStatus.Entry> entries() {
        return hot.status(new HotFilter(java.util.Optional.of(MODULE), java.util.Optional.of(TARGET), java.util.Optional.empty())).entries();
    }

    /** True when a hot file of the date's base book (USD) is on disk, whatever its inputs. */
    boolean hasFile(LocalDate date) {
        return entries().stream().anyMatch(e -> e.date().equals(date) && e.variant().isEmpty() && !"DELETED".equals(e.state()));
    }

    /** Every hot file's bytes of the target (open or not). */
    long diskBytes() {
        return entries().stream().mapToLong(HotStatus.Entry::bytes).sum();
    }

    /** Purges one business date's hot files (every currency and shard): leased ones are removed when released. Returns the files and marks. */
    int purgeDate(LocalDate date) {
        var r = hot.delete(new HotFilter(java.util.Optional.of(MODULE), java.util.Optional.of(TARGET), java.util.Optional.of(date)));
        return r.deleted() + r.marked();
    }

    /** Purges a date's files (Admin, Caches, "Purge a date"): leased ones go once the readers release them. */
    void purgeDateLater(LocalDate date) {
        purgeDate(date);
    }

    /** Per business date: its files, bytes, open or on disk, when last used, its digest (Admin, Caches, the drill-down). */
    List<Map<String, Object>> dates() {
        Map<LocalDate, List<HotStatus.Entry>> by = new TreeMap<>(Comparator.reverseOrder());
        for (HotStatus.Entry e : entries()) {
            by.computeIfAbsent(e.date(), d -> new ArrayList<>()).add(e);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        by.forEach((d, es) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("date", d.toString());
            m.put("state", es.stream().anyMatch(e -> e.leases() > 0) ? "open" : "disk");
            m.put("files", es.size());
            m.put("sizeBytes", es.stream().mapToLong(HotStatus.Entry::bytes).sum());
            es.stream().filter(e -> e.variant().isEmpty() && e.stamp() != null).findFirst()
                    .ifPresent(e -> m.put("digest", e.stamp().inputsDigest().substring(0, Math.min(16, e.stamp().inputsDigest().length()))));
            out.add(m);
        });
        return out;
    }

    boolean mapped() {
        return settings.mapped();
    }

    Path root() {
        return root;
    }

    VarProperties.Tier settings() {
        return settings;
    }

    /** At start: the VaR target is declared to the hot memory, its window to be built ahead of the first request; the files the old tier folder left are removed once. */
    VarTier start() {
        if (window.isPresent()) {
            LOG.info("VaR hot files: the target's hot window is {} dates (drishti.module.banking.var.hot-dates is set)", window.getAsInt());
        }
        hot.register(new HotSpec(TARGET, MODULE, tables, builder, OptionalInt.empty(), window, ahead && mapped()));
        com.ash.drishtiplatform.banking.hot.OldHotFolder.tidy(site, "drishti.var.tier.dir", "DRISHTI_VAR_HOT_DIR", "var/hot", root, List.of(VarHotFile.SUFFIX, ".part", ".f64"));
        return this;
    }

    /** The loader's plan of the base book of a date, for the builds the hot memory starts itself (warm-up, refresh). */
    void defaults(java.util.function.Function<LocalDate, Hot.Plan> plans) {
        builder.defaults(plans);
    }

    /** The dates the hot memory may build a book for with nobody asking: every table it needs is loaded. */
    void ready(Supplier<java.util.Optional<java.util.Collection<LocalDate>>> dates) {
        builder.ready(dates);
    }

    /**
     * The digest of the inputs a date is built from: the data versions of its vectors, hierarchy and scenario set, the position rules'
     * digest and the file format. Empty when the vectors' connector cannot say its version (such a date is always built from the lake).
     */
    static String digest(LocalDate date, String vectors, String hierarchy, String scenarioSet, String rules) {
        if (vectors == null || vectors.isBlank()) {
            return "";
        }
        String key = "format=" + VarHotFile.VERSION + "|date=" + date + "|vectors=" + vectors + "|hierarchy=" + hierarchy + "|scenario-set="
                + scenarioSet + "|rules=" + rules;
        return Hashes.sha256Hex(key);
    }

    /** The variant of a date's file: {@code ""} for its USD book, a lower-case currency (or {@code stress}), and {@code shard-<i>} for a shard ({@code eur-shard-3}). */
    static String variant(String currency, int shard) {
        String c = VarDate.USD.equals(currency) ? "" : currency.toLowerCase(java.util.Locale.ROOT);
        return shard < 0 ? c : c.isEmpty() ? "shard-" + shard : c + "-shard-" + shard;
    }

    /** Where a date's USD book writes. */
    VarBook.HotTarget target(LocalDate date, String digest) {
        return target(date, VarDate.USD, digest);
    }

    /** Where a shard's book writes (a scratch folder of the hot folder; the hot memory takes the finished file). */
    VarBook.HotTarget target(LocalDate date, String currency, int shard, String digest) {
        return scratchTarget(date, digest, "the VaR shard book S" + shard + (VarDate.USD.equals(currency) ? "" : " in " + currency));
    }

    /** Where a date's book in a currency writes. */
    VarBook.HotTarget target(LocalDate date, String currency, String digest) {
        return scratchTarget(date, digest, VarDate.USD.equals(currency) ? "the VaR hot file" : "the VaR book in " + currency);
    }

    private VarBook.HotTarget scratchTarget(LocalDate date, String digest, String what) {
        reserve(date, estimate(), what);
        built.incrementAndGet();
        try {
            Path dir = Files.createDirectories(root.resolve("building").resolve("banking-var-" + java.util.UUID.randomUUID()));
            scratch.set(dir);
            buildingDate.set(date);
            java.util.concurrent.atomic.AtomicLong read = reading.computeIfAbsent(date, x -> new java.util.concurrent.atomic.AtomicLong());
            String d = digest.isEmpty() ? "unversioned-" + System.nanoTime() : digest;
            Path spill = TempFiles.createFile(dir, "spill-", ".f64");
            Path part = TempFiles.createFile(dir, "build-", ".w");
            Path file = dir.resolve(PREFIX + (digest.isEmpty() ? d : digest.substring(0, 16)) + VarHotFile.SUFFIX);
            return new VarBook.HotTarget(spill, part, file, d, written -> {
                read.accumulateAndGet(written, Math::max);
                spillRoom(date, written);
            });
        } catch (IOException e) {
            throw new UncheckedIOException("the VaR hot folder " + root + " cannot be written: " + e.getMessage(), e);
        }
    }

    /** A scratch folder of the hot folder (a shard skeleton fetched from a peer is written there, then read and deleted). */
    Path scratchDir() throws IOException {
        return Files.createDirectories(root.resolve("building").resolve("banking-var-skeleton"));
    }

    /** Removes the scratch folder of the build this thread ran (its spill and part are gone with the build; a failed build leaves nothing). */
    void cleanScratch() {
        Path dir = scratch.get();
        scratch.remove();
        LocalDate d = buildingDate.get();
        buildingDate.remove();
        if (d != null) {
            reading.remove(d);
        }
        if (dir == null) {
            return;
        }
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path p : s.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        } catch (IOException e) {
            LOG.debug("VaR hot files: scratch {} not removed now ({})", dir, e.toString());
        }
    }

    /** The plan a book is built by, with the scratch cleaned when the build ends (also on a refusal that wrote nothing). */
    Hot.Plan plan(String digest, Supplier<VarBook> build) {
        return new Hot.Plan(digest.isEmpty() ? "unversioned-" + System.nanoTime() : digest, build);
    }

    /**
     * The book of a date's variant for these inputs: the hot memory finds the file built from them (opened by mapping, no lake read) or runs
     * {@code build} once (the engine's load, writing through {@link #target}); a request that comes while it builds joins it. The book is
     * leased until it is {@link #retire retired}. Failures reach the caller as they are ({@code DRS-5218}, {@code DRS-5204}, the intake's).
     */
    Acquired book(LocalDate date, String variant, String digest, Supplier<VarBook> build) {
        boolean[] mine = {false};
        Hot.Plan p = plan(digest, () -> {
            mine[0] = true;
            return build.get();
        });
        builder.register(date, variant, p);
        try {
            syncPins();
            try {
                OpenBooks.ready(hot, TARGET, date, variant, p.digest());
            } catch (CompletionException e) {
                throw failure(e.getCause() == null ? e : e.getCause(), date);
            }
            HotLease lease = hot.lease(TARGET, date, variant);
            VarBook book = lease.view(Hot.View.class).book();
            open.add(book, lease.view(HotView.class), new OpenBooks.Held(lease, date, variant, book.hot() == null ? "" : book.hot().digest()));
            if (!mine[0]) {
                reopened.incrementAndGet();
            }
            // built here: this request's own file, not one built for other inputs and swapped in since
            return new Acquired(book, mine[0] && (digest.isEmpty() || book.hot() == null || digest.equals(book.hot().digest())));
        } catch (IOException e) {
            throw failure(e, date);
        } finally {
            builder.unregister(date, variant, p);
        }
    }

    private static RuntimeException failure(Throwable t, LocalDate date) {
        if (t instanceof RuntimeException r && !(t instanceof com.ash.drishtiplatform.api.hot.HotUnavailable)) {
            return r;
        }
        return new DrishtiException(ErrorCode.VAR_CAPACITY, "the VaR hot file of " + date + " cannot be built or opened: " + t.getMessage());
    }

    /**
     * A date leaves the open tier (evicted, reloaded, restated): its lease is released now when no reader scope reads the book, else when the
     * last one leaves (H8-4, no timer); the hot memory unmaps the file when its entry is retired and the last lease is gone. With
     * {@code delete} the file is deleted too when the entry still is the one this book was opened from.
     */
    void retire(VarBook book, boolean delete) {
        if (book.hot() == null) {
            return;
        }
        open.retire(book, delete);
    }

    /**
     * Counts this thread's reader scope on an open book (at a hand-out: {@code VarService.date}, the shard books): false when it was retired
     * between its lookup and now (the caller resolves again). A heap book is not managed: always true.
     */
    boolean enter(VarBook book, String site) {
        return book.hot() == null || open.enter(book, site);
    }

    /** The open books and their readers (tests, status). */
    OpenBooks<VarBook> openBooks() {
        return open;
    }

    private void deleteIfSame(OpenBooks.Held h) {
        if (entries().stream().anyMatch(e -> e.date().equals(h.date()) && e.variant().equals(h.variant()) && e.stamp() != null
                && e.stamp().inputsDigest().equals(h.digest()))) {
            hot.delete(new HotFilter(java.util.Optional.of(MODULE), java.util.Optional.of(TARGET), java.util.Optional.of(h.date()),
                    java.util.Optional.of(h.variant())));
        }
    }

    /**
     * The retention of the currencies built ahead (VAR_GUIDE.md section 15.11), Banking's policy executed through the hot memory: the files of
     * {@code currencies} (not USD) of every date not in {@code keep} are deleted ({@code HotMemory.delete} with the variant), a leased one when
     * released. Returns the files deleted or marked.
     */
    int pruneCurrencies(Set<LocalDate> keep, Collection<String> currencies) {
        int n = 0;
        for (HotStatus.Entry e : entries()) {
            boolean ccy = !e.variant().isEmpty() && !e.variant().startsWith("shard-") && currencies.contains(e.variant().toUpperCase(java.util.Locale.ROOT))
                    && !VarDate.USD.equals(e.variant().toUpperCase(java.util.Locale.ROOT));
            if (ccy && !keep.contains(e.date())) {
                var r = hot.delete(new HotFilter(java.util.Optional.of(MODULE), java.util.Optional.of(TARGET), java.util.Optional.of(e.date()),
                        java.util.Optional.of(e.variant())));
                n += r.deleted() + r.marked();
            }
        }
        return n;
    }

    /** The bytes and files a date's books in other currencies take on disk, for the status answer. */
    Map<String, Object> currencyFiles() {
        long bytes = 0;
        int files = 0;
        for (HotStatus.Entry e : entries()) {
            if (!e.variant().isEmpty() && !e.variant().startsWith("shard-") && !Hot.ENGINE.equals(e.variant()) && !"DELETED".equals(e.state())) {
                bytes += e.bytes();
                files++;
            }
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("files", files);
        m.put("bytes", bytes);
        return m;
    }

    /** The files on disk and the dates open, for the status answer. */
    Map<String, Object> describe() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<HotStatus.Entry> es = entries();
        m.put("mode", settings.mode());
        m.put("mapping", com.ash.drishtiplatform.framework.compute.vector.MappedMatrix.mappingMethod());
        m.put("built", built.get());
        m.put("reopened", reopened.get());
        m.put("files", es.size());
        m.put("open", open.open());
        m.put("diskBytes", es.stream().mapToLong(HotStatus.Entry::bytes).sum());
        m.put("currencies", currencyFiles());
        m.put("hotMemory", "drishti.hot.* (Admin, Caches, Hot memory)");
        return m;
    }

    /** At shutdown: every lease released; the files always stay and are reused at the next start when their digest matches. */
    @Override
    public void close() {
        open.close();
    }

    /**
     * The VaR hot file ({@code DRSHVAR1}, banking-compute {@link VarHotFile}) as a {@link HotOneSnapshot} builder of the node's hot memory (i12 H8): the
     * build is the engine's own load (the intake streaming the lake's rows into the file, VAR_GUIDE.md section 26), so a request that asks for a
     * date registers its {@link Plan} (the digest of the inputs and the way to build) before it leases; a build the hot memory starts itself (the
     * warm-up of a date) takes the plan the loader makes by default. The currency and shard books are variants of the date.
     */
    static final class Hot implements HotStamping, HotOneSnapshot, com.ash.drishtiplatform.framework.common.support.HotReadyDates,
            com.ash.drishtiplatform.framework.common.support.HotBuildsAhead,
            com.ash.drishtiplatform.framework.common.support.HotOnRequest {

        static final String FORMAT = "DRSHVAR1";

        /** What one date's book is built from: the digest of its inputs and the build (returns the finished book, its file in a scratch folder). */
        record Plan(String digest, Supplier<VarBook> build) {
        }

        private record Key(LocalDate date, String variant) {
        }

        private final VarTier tier;
        /** The plans of the requests waiting for a book, the newest first: two requests of one date may have found different inputs. */
        private final ConcurrentHashMap<Key, List<Plan>> plans = new ConcurrentHashMap<>();
        private volatile Function<LocalDate, Plan> defaults = d -> null;
        private volatile Supplier<java.util.Optional<java.util.Collection<LocalDate>>> ready = java.util.Optional::empty;

        Hot(VarTier tier) {
            this.tier = tier;
        }

        /** The plan of the base book the hot memory builds on its own (warm-up, refresh); the loader sets it. */
        void defaults(Function<LocalDate, Plan> d) {
            this.defaults = d == null ? x -> null : d;
        }

        void register(LocalDate date, String variant, Plan plan) {
            plans.compute(new Key(date, variant), (k, ps) -> Stream.concat(Stream.of(plan), ps == null ? Stream.empty() : ps.stream()).toList());
        }

        void unregister(LocalDate date, String variant, Plan plan) {
            plans.computeIfPresent(new Key(date, variant), (k, ps) -> {
                List<Plan> left = ps.stream().filter(p -> p != plan).toList();
                return left.isEmpty() ? null : left;
            });
        }

        /** The variant of a date made ready on the engine (the shipped route): a marker file; the engine keeps the book. */
        static final String ENGINE = "engine";
        private static final byte[] ENGINE_MAGIC = "DRSHVENG".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

        /** The engine's entry of each date while the site's route is the engine ({@link VarTier#engineAhead}). */
        @Override
        public List<String> variants(LocalDate date) {
            return tier.engineAhead != null && tier.engineRoute.getAsBoolean() ? List.of(ENGINE) : List.of();
        }

        /** A currency's, a stress set's or a shard's book: only the request that opens it knows its inputs. The engine's entry is the window's. */
        @Override
        public boolean onRequest(LocalDate date, String variant) {
            return !variant.isEmpty() && !ENGINE.equals(variant) && !plans.containsKey(new Key(date, variant));
        }

        private Plan plan(LocalDate date, String variant) throws IOException {
            List<Plan> ps = plans.get(new Key(date, variant));
            Plan p = ps != null ? ps.get(0) : variant.isEmpty() ? defaults.apply(date) : null;
            if (p == null) {
                throw new IOException("the VaR book of " + date + (variant.isEmpty() ? "" : " (" + variant + ")") + " is built by the request that asks for it");
            }
            return p;
        }

        /** The plan that builds the file named by {@code digest}: a waiting request's, else the default one while the inputs are still those. */
        private Plan plan(LocalDate date, String variant, String digest) throws IOException {
            for (Plan p : plans.getOrDefault(new Key(date, variant), List.of())) {
                if (p.digest().equals(digest)) {
                    return p;
                }
            }
            Plan p = variant.isEmpty() ? defaults.apply(date) : null;
            if (p == null || !p.digest().equals(digest)) {
                throw new OneVersion.Moved("the inputs of the VaR book of " + date);
            }
            return p;
        }

        /** The dates every table the book needs is loaded for; the loader sets them. */
        void ready(Supplier<java.util.Optional<java.util.Collection<LocalDate>>> dates) {
            this.ready = dates;
        }

        @Override
        public boolean buildsAhead(LocalDate date) {
            return tier.aheadHere.test(date);
        }

        @Override
        public void settled() {
            tier.settled.countDown();
        }

        @Override
        public java.util.Optional<java.util.Collection<LocalDate>> readyDates() {
            return ready.get();
        }

        @Override
        public String formatId() {
            return FORMAT;
        }

        @Override
        public String inputsDigest(HotInputs in) {
            if (ENGINE.equals(in.variant())) {
                Plan p = defaults.apply(in.date());                     // the same inputs as the date's own book: a new load builds both again
                if (p == null) {
                    throw new UncheckedIOException(new IOException("the inputs of " + in.date() + " are not loaded"));
                }
                return p.digest() + "|" + ENGINE;
            }
            try {
                return plan(in.date(), in.variant()).digest();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        public Map<String, String> dayStamps(LocalDate date) throws IOException {
            Plan p = defaults.apply(date);
            return p == null ? Map.of() : Map.of("var-inputs", p.digest());
        }

        @Override
        public void build(HotInputs in, Path out) throws IOException {
            build(in, plan(in.date(), in.variant()).digest(), out);
        }

        @Override
        public void build(HotInputs in, String digest, Path out) throws IOException {
            if (ENGINE.equals(in.variant())) {
                java.util.function.Consumer<LocalDate> prepare = tier.engineAhead;
                if (prepare == null) {
                    throw new IOException("the engine's entry of " + in.date() + " has nobody to build it");
                }
                try {
                    prepare.accept(in.date());                          // the engine builds and keeps the date's book; the server waits to the end
                } catch (RuntimeException e) {
                    throw new IOException("the engine did not make " + in.date() + " ready: " + e.getMessage(), e);
                }
                Files.write(out, (new String(ENGINE_MAGIC, java.nio.charset.StandardCharsets.US_ASCII) + "\n" + in.date() + "\n" + digest + "\n")
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                return;
            }
            Plan p = plan(in.date(), in.variant(), digest);
            try {
                VarBook book = p.build().get();
                Path built = book.hot().file();
                book.close();                                       // the hot memory opens the finished file itself
                try {
                    Files.move(built, out, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                    Files.move(built, out, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (UncheckedIOException e) {
                throw e.getCause();                                  // a full disk reaches the hot memory as the IOException it is (one clean-up, one retry)
            } finally {
                tier.cleanScratch();
            }
        }

        @Override
        public HotView open(Path file, HotMapper mapper) throws IOException {
            if (engineMarker(file)) {
                return () -> { };                                       // the engine holds the book: nothing is mapped here
            }
            // the matrices are mapped through the hot memory's mapper: its entry holds the mappings (resident lock and touch cover VaR as any module)
            return new View(VarHotFile.open(file, 0, (offset, length) -> mapper.map(file, offset, length).buffer()));
        }

        /** True for the engine's entry of a date ({@link #ENGINE}). */
        static boolean engineMarker(Path file) throws IOException {
            byte[] head = new byte[ENGINE_MAGIC.length];
            try (java.io.InputStream in = Files.newInputStream(file)) {
                return in.readNBytes(head, 0, head.length) == head.length && java.util.Arrays.equals(head, ENGINE_MAGIC);
            }
        }

        /** The opened book, closed (unmapped) by the hot memory once the entry is retired and its last lease is released. */
        static final class View implements HotView {
            private final VarBook book;

            View(VarBook book) {
                this.book = book;
            }

            VarBook book() {
                return book;
            }

            @Override
            public void close() {
                book.close();
            }

            @Override
            public void closeThen(Runnable afterUnmap) {
                book.closeThen(afterUnmap);
            }
        }
    }
}
