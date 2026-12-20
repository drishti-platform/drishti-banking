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

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import com.ash.drishtiplatform.framework.common.support.HotOneSnapshot;
import com.ash.drishtiplatform.api.hot.HotInputs;
import com.ash.drishtiplatform.api.hot.HotLease;
import com.ash.drishtiplatform.api.hot.HotMapper;
import com.ash.drishtiplatform.api.hot.HotSpec;
import com.ash.drishtiplatform.api.hot.HotStamping;
import com.ash.drishtiplatform.api.hot.HotView;
import com.ash.drishtiplatform.api.hot.Tier;
import com.ash.drishtiplatform.api.kernel.hot.HotFilter;
import com.ash.drishtiplatform.api.kernel.hot.HotMemory;
import com.ash.drishtiplatform.api.kernel.hot.HotStatus;
import com.ash.drishtiplatform.banking.compute.ccr.ExposureBook;
import com.ash.drishtiplatform.banking.compute.ccr.ExposureHotFile;
import com.ash.drishtiplatform.banking.hot.OneVersion;
import com.ash.drishtiplatform.banking.hot.OpenBooks;
import com.ash.drishtiplatform.tools.codec.Hashes;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The exposure engine's hot files (EXPOSURE_GUIDE.md section 26.2) on the node's hot memory (i12 H9), as VaR's {@link com.ash.drishtiplatform.banking.var.VarTier}:
 * the target {@code exposure} of the module {@code banking}, one file per loaded business date named by the digest of the inputs it was built
 * from, under {@code <hot.dir>/banking/exposure/<date>/}. The hot memory opens, caps, cleans up, pins and deletes the files; this class keeps
 * the open books with their readers ({@link OpenBooks}, i12 H8-4: a retired book's lease is released at once when nobody reads it, else by the
 * last reader leaving; no timer) and the build the engine's load makes.
 * The old per-module hot keys are mapped or ignored, and logged, by the hot memory's alias table (CONFIGURATION.md, old hot memory keys).
 */
final class ExposureTier implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(ExposureTier.class);
    private OptionalInt window = OptionalInt.empty();
    static final String PREFIX = "run-";
    /** The target and the module of the exposure hot files. */
    static final String TARGET = "exposure";
    static final String MODULE = "banking";
    /** The folder's name in the disk budget. */
    static final String FOLDER = "ccr/hot";
    /** What a build reserves when no hot file is on disk yet to measure by. */
    static final long FIRST_BUILD_BYTES = 64L << 20;

    private final ExposureProperties props;
    private final Path root;
    private final HotMemory hot;
    private final List<String> tables;
    private final Hot builder = new Hot(this);
    private final OpenBooks<ExposureBook> open = new OpenBooks<>("exposure", this::deleteIfSame);
    private final java.util.concurrent.atomic.AtomicLong built = new java.util.concurrent.atomic.AtomicLong();
    private final java.util.concurrent.atomic.AtomicLong reopened = new java.util.concurrent.atomic.AtomicLong();
    private final ThreadLocal<Path> scratch = new ThreadLocal<>();
    private volatile com.ash.drishtiplatform.framework.server.disk.DiskBudget budget;
    private volatile Supplier<Set<LocalDate>> pinned = Set::of;
    private final Set<LocalDate> pinsHeld = new java.util.TreeSet<>();

    /** What a request got: the book, and whether this very call built it. */
    record Acquired(ExposureBook book, boolean built) {
    }

    /**
     * @param hot    the node's hot memory
     * @param root   the hot folder of the node ({@code drishti.hot.dir}): the scratch of a build is made in its {@code building} folder
     * @param tables the symbolic tables the files are built from
     */
    ExposureTier(ExposureProperties props, HotMemory hot, Path root,
            List<String> tables) {
        this.props = props;
        this.hot = hot;
        this.root = root.toAbsolutePath().normalize();
        this.tables = List.copyOf(tables);
    }

    /** The target's own hot window ({@code HotSpec.windowDates}), set before {@link #start()}: {@link com.ash.drishtiplatform.banking.hot.SiteHotDates#of} gives it (empty = the server's window). */
    ExposureTier window(OptionalInt dates) {
        this.window = dates == null ? OptionalInt.empty() : dates;
        return this;
    }

    Path root() {
        return root;
    }

    /** The exposure target is declared to the hot memory, its window to be built ahead of the first request; the files of the old folder are removed once (HM section 11.2). */
    ExposureTier start() {
        if (window.isPresent()) {
            LOG.info("exposure hot files: the target's hot window is {} dates (drishti.ccr.exposure.hot-dates is set)", window.getAsInt());
        }
        hot.register(new HotSpec(TARGET, MODULE, tables, builder, OptionalInt.empty(), window, props.mapped()));
        removeOldFolder();
        return this;
    }

    /** Registers the hot files as the folder {@code ccr/hot} of the disk budget (the hot memory frees them, by its own cap and floor). */
    ExposureTier budget(com.ash.drishtiplatform.framework.server.disk.DiskBudget b) {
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

    /** The pinned dates (VAR_GUIDE.md section 26.8): their hot files are pinned in the hot memory (never cleaned up). */
    ExposureTier pinned(Supplier<Set<LocalDate>> dates) {
        this.pinned = dates == null ? Set::of : dates;
        return this;
    }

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

    /** True when a hot file of the date is on disk, whatever its inputs. */
    boolean hasFile(LocalDate date) {
        return entries().stream().anyMatch(e -> e.date().equals(date) && !"DELETED".equals(e.state()));
    }

    /** Every hot file's bytes of the target. */
    long diskBytes() {
        return entries().stream().mapToLong(HotStatus.Entry::bytes).sum();
    }

    /** One business date's hot files go (a leased one when released); returns the files deleted or marked. */
    int purgeDate(LocalDate date) {
        var r = hot.delete(new HotFilter(java.util.Optional.of(MODULE), java.util.Optional.of(TARGET), java.util.Optional.of(date)));
        return r.deleted() + r.marked();
    }

    /** Purges a date's files (Admin, Caches): leased ones go once the readers release them. */
    void purgeDateLater(LocalDate date) {
        purgeDate(date);
    }

    /** Per business date: files, bytes, open or on disk, digest (Admin, Caches). */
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
            es.stream().filter(e -> e.stamp() != null).findFirst()
                    .ifPresent(e -> m.put("digest", e.stamp().inputsDigest().substring(0, Math.min(16, e.stamp().inputsDigest().length()))));
            out.add(m);
        });
        return out;
    }

    /** The digest of what a date is built from: its inputs' data versions, the run, the collateral and IM models, the file format. */
    static String digest(LocalDate date, Map<String, String> versions, String runId, String collateral, String im) {
        String key = "format=" + ExposureHotFile.VERSION + "|date=" + date + "|run=" + runId + "|collateral=" + collateral + "|im=" + im + "|"
                + new TreeMap<>(versions);
        return Hashes.sha256Hex(key);
    }

    /** Where a new load of the date writes its file: a scratch folder of the hot folder, the hot memory takes the finished file. */
    Path target(LocalDate date, String digest) {
        com.ash.drishtiplatform.framework.server.disk.DiskBudget b = budget;
        if (b != null) {
            b.reserve(FOLDER, Math.max(FIRST_BUILD_BYTES, 2 * entries().stream().mapToLong(HotStatus.Entry::bytes).max().orElse(0)),
                    "build the exposure hot file of " + date);
        }
        built.incrementAndGet();
        try {
            Path dir = Files.createDirectories(root.resolve("building").resolve("banking-exposure-" + java.util.UUID.randomUUID()));
            scratch.set(dir);
            return dir.resolve(PREFIX + digest.substring(0, 16) + ExposureHotFile.SUFFIX);
        } catch (IOException e) {
            throw new UncheckedIOException("the exposure hot folder " + root + " cannot be written: " + e.getMessage(), e);
        }
    }

    /** Removes the scratch folder of the build this thread ran. */
    void cleanScratch() {
        Path dir = scratch.get();
        scratch.remove();
        if (dir == null) {
            return;
        }
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path p : s.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        } catch (IOException e) {
            LOG.debug("exposure hot files: scratch {} not removed now ({})", dir, e.toString());
        }
    }

    /** The loader's plan of a date's book, for the builds the hot memory starts itself (warm-up, refresh). */
    void defaults(java.util.function.Function<LocalDate, Hot.Plan> plans) {
        builder.defaults(plans);
    }

    /** The dates the hot memory may build a book for with nobody asking: every table it needs is loaded. */
    void ready(Supplier<java.util.Optional<java.util.Collection<LocalDate>>> dates) {
        builder.ready(dates);
    }

    /**
     * The book of a date for these inputs: the hot memory finds the file built from them (opened by mapping, no lake read) or runs
     * {@code build} once (the engine's load, writing through {@link #target}); a request that comes while it builds joins it. The book is
     * leased until it is {@link #retire retired}.
     */
    Acquired book(LocalDate date, String digest, Supplier<ExposureBook> build) {
        boolean[] mine = {false};
        Hot.Plan p = new Hot.Plan(digest, () -> {
            mine[0] = true;
            return build.get();
        });
        builder.register(date, p);
        try {
            syncPins();
            try {
                OpenBooks.ready(hot, TARGET, date, "", p.digest());
            } catch (CompletionException e) {
                throw failure(e.getCause() == null ? e : e.getCause(), date);
            }
            HotLease lease = hot.lease(TARGET, date, "");
            ExposureBook book = lease.view(Hot.View.class).book();
            open.add(book, lease.view(HotView.class), new OpenBooks.Held(lease, date, "", book.hot() == null ? "" : book.hot().header().digest()));
            if (!mine[0]) {
                reopened.incrementAndGet();
            }
            return new Acquired(book, mine[0]);
        } catch (IOException e) {
            throw failure(e, date);
        } finally {
            builder.unregister(date, p);
        }
    }

    private static RuntimeException failure(Throwable t, LocalDate date) {
        if (t instanceof RuntimeException r && !(t instanceof com.ash.drishtiplatform.api.hot.HotUnavailable)) {
            return r;
        }
        return new DrishtiException(ErrorCode.EXPOSURE_CAPACITY, "the exposure hot file of " + date + " cannot be built or opened: " + t.getMessage());
    }

    /**
     * A date leaves the open tier: its lease is released now when no reader scope reads the book, else when the last one leaves (H8-4, no
     * timer); the hot memory unmaps the file when its entry is retired and the last lease is gone. With {@code delete} the entry is deleted
     * too when it still is the one this book was opened from.
     */
    void retire(ExposureBook book, boolean delete) {
        if (book.hot() == null) {
            return;
        }
        open.retire(book, delete);
    }

    /** Counts this thread's reader scope on an open book (at {@code ExposureService.date}): false when retired in between. Heap: always true. */
    boolean enter(ExposureBook book, String site) {
        return book.hot() == null || open.enter(book, site);
    }

    /** The open books and their readers (tests, status). */
    OpenBooks<ExposureBook> openBooks() {
        return open;
    }

    private void deleteIfSame(OpenBooks.Held h) {
        if (entries().stream().anyMatch(e -> e.date().equals(h.date()) && e.stamp() != null && e.stamp().inputsDigest().equals(h.digest()))) {
            hot.delete(new HotFilter(java.util.Optional.of(MODULE), java.util.Optional.of(TARGET), java.util.Optional.of(h.date())));
        }
    }

    /** The files on disk and the dates open, for the status answer. */
    Map<String, Object> describe() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<HotStatus.Entry> es = entries();
        m.put("mode", props.tier());
        m.put("folder", root.toString());
        m.put("keepOnShutdown", props.keepOnShutdown());
        m.put("built", built.get());
        m.put("reopened", reopened.get());
        m.put("files", es.size());
        m.put("open", open.open());
        m.put("diskBytes", es.stream().mapToLong(HotStatus.Entry::bytes).sum());
        m.put("hotMemory", "drishti.hot.* (Admin, Caches, Hot memory)");
        return m;
    }

    /**
     * The old folder (the default {@code <data>/ccr/hot}): its files of the old layout are removed once; a folder a site set is logged and kept.
     */
    private void removeOldFolder() {
        Path old = Path.of(props.hotFolder()).toAbsolutePath().normalize();
        if (old.equals(root) || !Files.isDirectory(old)) {
            return;
        }
        if (!old.equals(Path.of(com.ash.drishtiplatform.api.pluginkit.DataDir.under("ccr/hot")).toAbsolutePath().normalize())) {
            LOG.info("exposure hot files: the old folder {} (drishti.ccr.exposure.hot-folder) is no longer used; its files are kept, delete it when ready", old);
            return;
        }
        int n = 0;
        try (Stream<Path> s = Files.walk(old)) {
            for (Path p : s.filter(Files::isRegularFile).toList()) {
                String f = p.getFileName().toString();
                if (f.endsWith(ExposureHotFile.SUFFIX) || f.endsWith(".part")) {
                    Files.deleteIfExists(p);
                    n++;
                }
            }
            try (Stream<Path> d = Files.walk(old)) {
                for (Path p : d.filter(Files::isDirectory).sorted(Comparator.reverseOrder()).toList()) {
                    try (Stream<Path> in = Files.list(p)) {
                        if (in.findAny().isEmpty()) {
                            Files.deleteIfExists(p);
                        }
                    }
                }
            }
        } catch (IOException e) {
            LOG.warn("exposure hot files: the old folder {} is not fully removed ({})", old, e.toString());
        }
        LOG.info("exposure hot files: {} files of the old folder {} removed; the hot memory keeps them under {}", n, old, root);
    }

    /** At shutdown: every lease released; the files stay (drishti.hot.keep-on-shutdown) and are reused at the next start when their digest matches. */
    @Override
    public void close() {
        open.close();
    }

    /**
     * The exposure hot file ({@code .xhot}, banking-compute {@link ExposureHotFile}) as a {@link HotBuilder} of the node's hot memory: the
     * build is the engine's own load, so a request registers its {@link Plan} (the digest of the inputs and the way to build) before it leases.
     */
    static final class Hot implements HotStamping, HotOneSnapshot, com.ash.drishtiplatform.framework.common.support.HotReadyDates {

        static final String FORMAT = "DRSHXPO1";

        /** What one date is built from: the digest of its inputs and the build (returns the finished book, its file in a scratch folder). */
        record Plan(String digest, Supplier<ExposureBook> build) {
        }

        private final ExposureTier tier;
        /** The plans of the requests waiting for a book, the newest first: two requests of one date may have found different inputs. */
        private final ConcurrentHashMap<LocalDate, List<Plan>> plans = new ConcurrentHashMap<>();
        private volatile java.util.function.Function<LocalDate, Plan> defaults = d -> null;
        private volatile Supplier<java.util.Optional<java.util.Collection<LocalDate>>> ready = java.util.Optional::empty;

        Hot(ExposureTier tier) {
            this.tier = tier;
        }

        void defaults(java.util.function.Function<LocalDate, Plan> d) {
            this.defaults = d == null ? x -> null : d;
        }

        void register(LocalDate date, Plan plan) {
            plans.compute(date, (k, ps) -> java.util.stream.Stream.concat(java.util.stream.Stream.of(plan), ps == null ? java.util.stream.Stream.empty() : ps.stream()).toList());
        }

        void unregister(LocalDate date, Plan plan) {
            plans.computeIfPresent(date, (k, ps) -> {
                List<Plan> left = ps.stream().filter(p -> p != plan).toList();
                return left.isEmpty() ? null : left;
            });
        }

        private Plan plan(LocalDate date) throws IOException {
            List<Plan> ps = plans.get(date);
            Plan p = ps != null ? ps.get(0) : defaults.apply(date);
            if (p == null) {
                throw new IOException("the exposure book of " + date + " is built by the request that asks for it");
            }
            return p;
        }

        /** The plan that builds the file named by {@code digest}: a waiting request's, else the default one while the inputs are still those. */
        private Plan plan(LocalDate date, String digest) {
            for (Plan p : plans.getOrDefault(date, List.of())) {
                if (p.digest().equals(digest)) {
                    return p;
                }
            }
            Plan p = defaults.apply(date);
            if (p == null || !p.digest().equals(digest)) {
                throw new OneVersion.Moved("the inputs of the exposure book of " + date);
            }
            return p;
        }

        /** The dates every table the book needs is loaded for; the loader sets them. */
        void ready(Supplier<java.util.Optional<java.util.Collection<LocalDate>>> dates) {
            this.ready = dates;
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
            try {
                return plan(in.date()).digest();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        public Map<String, String> dayStamps(LocalDate date) {
            Plan p = defaults.apply(date);
            return p == null ? Map.of() : Map.of("exposure-inputs", p.digest());
        }

        @Override
        public void build(HotInputs in, Path out) throws IOException {
            build(in, plan(in.date()).digest(), out);
        }

        @Override
        public void build(HotInputs in, String digest, Path out) throws IOException {
            Plan p = plan(in.date(), digest);
            try {
                ExposureBook book = p.build().get();
                Path file = book.hot().file();
                book.close();                                       // the hot memory opens the finished file itself
                try {
                    Files.move(file, out, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                    Files.move(file, out, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (UncheckedIOException e) {
                throw e.getCause();
            } finally {
                tier.cleanScratch();
            }
        }

        @Override
        public HotView open(Path file, HotMapper mapper) throws IOException {
            return new View(ExposureBook.open(file));
        }

        /** The opened book, closed (unmapped) by the hot memory once the entry is retired and its last lease is released. */
        static final class View implements HotView {
            private final ExposureBook book;

            View(ExposureBook book) {
                this.book = book;
            }

            ExposureBook book() {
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
