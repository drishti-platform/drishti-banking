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

import com.ash.drishtiplatform.api.error.EnginePreparing;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.framework.compute.shard.ShardOwners;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * The VaR dates made ready before people ask, and a build that belongs to the server, not to its asker (VAR_GUIDE.md section 26.10):
 * <ul>
 * <li>whether this server builds the hot window ahead ({@code drishti.module.banking.var.build-ahead}: {@code auto}, the default, builds ahead on a
 * server-sized heap of at least {@link #SERVER_HEAP_GB} GB and not on a laptop; {@code on}; {@code off});</li>
 * <li>which member of a cluster without sharding builds a date ahead: one, by rendezvous hashing of the date over the live members (the others build it
 * only when a person asks them; with sharding each shard's owner builds it);</li>
 * <li>the words of a date still being built when a person's wait ({@code build-wait-seconds}) is over: {@code 503 DRS-1024} "Preparing", which the
 * pages ask again by themselves, while the build goes on.</li>
 * </ul>
 */
final class VarDatesAhead {

    /** The heap from which {@code auto} builds ahead: a server's (production runs 32 GB), never a laptop's. */
    static final long SERVER_HEAP_GB = 8;
    static final String BUILD_AHEAD = "drishti.module.banking.var.build-ahead";
    static final String BUILD_WAIT = "drishti.module.banking.var.build-wait-seconds";
    /** A person's wait for a date being built before the answer says "being built" (the build goes on). */
    static final int DEFAULT_WAIT_SECONDS = 10;
    /** The ask-again the answer suggests; the page waits half as long again each time. */
    static final long RETRY_SECONDS = 3;

    private VarDatesAhead() {
    }

    /** True when the window is built ahead here: {@code on}, {@code off}, or {@code auto} (a heap of at least {@link #SERVER_HEAP_GB} GB). */
    static boolean buildsAhead(String setting, long maxHeapBytes) {
        String s = setting == null || setting.isBlank() ? "auto" : setting.trim().toLowerCase(Locale.ROOT);
        return switch (s) {
            case "on", "true" -> true;
            case "off", "false" -> false;
            case "auto" -> maxHeapBytes >= SERVER_HEAP_GB << 30;
            default -> throw new IllegalArgumentException(BUILD_AHEAD + " is auto, on or off, not " + setting);
        };
    }

    /**
     * The member that builds {@code date} ahead in a cluster without sharding: the heaviest by rendezvous hashing of the date over {@code members}
     * (the same answer on every member that sees the same members); {@code self} when there are none.
     */
    static String builder(LocalDate date, Collection<String> members, String self) {
        List<ShardOwners.Candidate> c = members.stream().map(n -> new ShardOwners.Candidate(n, "")).toList();
        return c.isEmpty() ? self : ShardOwners.owners("var-ahead|" + date, c, 1, null).get(0);
    }

    /**
     * The answer to a person whose wait for {@code date} is over while it is still built: the build goes on, the page asks again. Its words name the asked
     * date and how long it has been built; the bytes of the date's rows read so far only to a reader who may see every row of it ({@code full}).
     */
    static EnginePreparing beingBuilt(LocalDate date, Instant since, long bytesRead, boolean full, Instant now) {
        return beingBuilt(date, since, full && bytesRead > 0 ? String.format(Locale.ROOT, "%,.0f MB of its rows read so far", bytesRead / 1e6) : null, now);
    }

    private static EnginePreparing beingBuilt(LocalDate date, Instant since, String progress, Instant now) {
        long secs = since == null ? 0 : Math.max(0, Duration.between(since, now).toSeconds());
        String read = progress == null ? "" : ", " + progress;
        String because = "being built, for " + secs + " s" + read + "; the build goes on whether or not this page waits";
        return new EnginePreparing("Preparing " + date, because, RETRY_SECONDS,
                "the VaR of " + date + " is being built (" + secs + " s so far" + read + "): ask again in a few seconds");
    }

    /** The person of a request on this thread (the one work runs for, else the HTTP request's); null for the server's own work. */
    static Principal person() {
        Principal p = VarReaderWords.reader();
        if (p != null) {
            return p;
        }
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        Object a = attrs == null ? null : attrs.getAttribute(Principal.ATTRIBUTE, org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
        return a instanceof Principal x ? x : null;
    }

    /** True on a thread that answers an HTTP request: only a person's request is told "being built"; the server's own work waits for the build. */
    static boolean interactive() {
        return org.springframework.web.context.request.RequestContextHolder.getRequestAttributes() != null;
    }
}
