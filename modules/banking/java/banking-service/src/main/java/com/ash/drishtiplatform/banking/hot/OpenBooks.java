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

import com.ash.drishtiplatform.api.hot.HotLease;
import com.ash.drishtiplatform.api.hot.HotScope;
import com.ash.drishtiplatform.api.hot.HotView;
import com.ash.drishtiplatform.api.kernel.hot.HotMemory;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

/**
 * The open hot books of one engine (VaR, exposure) and their readers (i12 H8-4, the queue rulings' batch 3): per open book the kernel leases
 * it holds (one per hand-over of the book from the hot memory), the readers counted on it now (one per reader scope, {@link HotScope}) and
 * the leases retired while readers were still inside. No clock: {@link #retire} releases a lease at once when nobody reads the book, else the
 * last reader leaving releases it.
 *
 * <p>A reader enters through {@link #enter} at a hand-out (the service's {@code date(...)}): false when the book was retired in between (the
 * caller resolves again and gets a fresh book). The reader leaves when its scope closes (the request ends, the stream closes, the background
 * unit of work finishes).
 *
 * @param <B> the engine's book type (identity is the key)
 */
public final class OpenBooks<B> implements AutoCloseable {

    /** One lease a book holds: the kernel lease, the date and variant of its entry, the inputs digest it was opened from. */
    public record Held(HotLease lease, LocalDate date, String variant, String digest) {
    }

    /** A retired lease waiting for the book's readers: deleted after it is released when {@code delete}. */
    private record Parked(Held held, boolean delete) {
    }

    private static final class Open {
        final Object key;
        final Deque<Held> leases = new ArrayDeque<>();
        final List<Parked> parked = new ArrayList<>();
        int readers;

        Open(Object key) {
            this.key = key;
        }
    }

    private final String engine;
    private final Consumer<Held> delete;
    private final ReentrantLock lock = new ReentrantLock();
    private final Map<B, Open> open = new IdentityHashMap<>();

    /**
     * @param engine the engine's name in messages ({@code VaR}, {@code exposure})
     * @param delete deletes a released lease's entry (the tier's own check that the entry still is the one opened, then the hot memory's delete)
     */
    public OpenBooks(String engine, Consumer<Held> delete) {
        this.engine = engine;
        this.delete = delete;
    }

    /**
     * Has the hot memory open or build a date's book for the inputs {@code digest} names. A build already in flight is joined; it may have begun before
     * those inputs were loaded, and then the next one is asked for. After three the entry is what it is: the caller compares the book's versions.
     */
    public static void ready(HotMemory hot, String target, LocalDate date, String variant, String digest) {
        for (int n = 0; n < 3; n++) {
            if (hot.warm(target, date, variant).join().inputsDigest().equals(digest)) {
                return;
            }
        }
    }

    /** A lease the hot memory handed over for {@code book}; {@code view} is its entry's view (the key the status counts readers by). */
    public void add(B book, HotView view, Held held) {
        lock.lock();
        try {
            open.computeIfAbsent(book, b -> new Open(view == null ? b : view)).leases.add(held);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Counts the reader scope of this thread on {@code book}, once per scope; false when the book has no lease left (retired in between: the
     * caller resolves the date again). {@code site} names the hand-out for a read with no scope.
     */
    public boolean enter(B book, String site) {
        Object key;
        lock.lock();
        try {
            Open o = open.get(book);
            if (o == null || o.leases.isEmpty()) {
                return false;
            }
            key = o.key;
        } finally {
            lock.unlock();
        }
        return HotScope.hold(key, engine + " " + site, () -> {
            lock.lock();
            try {
                Open o = open.get(book);
                if (o == null || o.leases.isEmpty()) {
                    return null;                                       // retired between the look and the count
                }
                o.readers++;
                return () -> leave(book);
            } finally {
                lock.unlock();
            }
        });
    }

    private void leave(B book) {
        List<Parked> go = List.of();
        lock.lock();
        try {
            Open o = open.get(book);
            if (o == null) {
                return;
            }
            o.readers--;
            if (o.readers == 0 && !o.parked.isEmpty()) {
                go = new ArrayList<>(o.parked);
                o.parked.clear();
                if (o.leases.isEmpty()) {
                    open.remove(book);
                }
            }
        } finally {
            lock.unlock();
        }
        release(go);
    }

    /**
     * The book leaves the open tier (evicted, reloaded, restated): one of its leases is released now when nobody reads it, else when the
     * last reader leaves; with {@code delete} its entry is deleted once released.
     */
    public void retire(B book, boolean delete) {
        List<Parked> go = List.of();
        lock.lock();
        try {
            Open o = open.get(book);
            Held h = o == null ? null : o.leases.poll();
            if (h == null) {
                return;
            }
            Parked p = new Parked(h, delete);
            if (o.readers == 0) {
                go = List.of(p);
                if (o.leases.isEmpty() && o.parked.isEmpty()) {
                    open.remove(book);
                }
            } else {
                o.parked.add(p);
            }
        } finally {
            lock.unlock();
        }
        release(go);
    }

    private void release(List<Parked> go) {
        for (Parked p : go) {
            p.held().lease().close();
            if (p.delete()) {
                delete.accept(p.held());
            }
        }
    }

    /** The books open now (with a lease not retired). */
    public int open() {
        lock.lock();
        try {
            return (int) open.values().stream().filter(o -> !o.leases.isEmpty()).count();
        } finally {
            lock.unlock();
        }
    }

    /** Every kernel lease held now, retired ones waiting for their readers included. */
    public int leases() {
        lock.lock();
        try {
            return open.values().stream().mapToInt(o -> o.leases.size() + o.parked.size()).sum();
        } finally {
            lock.unlock();
        }
    }

    /** The readers counted on {@code book} now. */
    public int readers(B book) {
        lock.lock();
        try {
            Open o = open.get(book);
            return o == null ? 0 : o.readers;
        } finally {
            lock.unlock();
        }
    }

    /** At shutdown: every lease released (nothing reads any more); no delete. */
    @Override
    public void close() {
        List<Held> all = new ArrayList<>();
        lock.lock();
        try {
            for (Open o : open.values()) {
                all.addAll(o.leases);
                o.parked.forEach(p -> all.add(p.held()));
            }
            open.clear();
        } finally {
            lock.unlock();
        }
        all.forEach(h -> h.lease().close());
    }
}
