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

import com.ash.drishtiplatform.framework.compute.vector.OrdinalSet;
import java.nio.charset.StandardCharsets;
import java.util.function.IntFunction;

/**
 * The membership hash an answer, a capture and an explanation carry: an order-free sum of a 64-bit mix of each member's key (the trade id), then
 * {@code :size}. It depends on who the members are, never on where their rows sit in a book, so it says nothing of the rows a person does not see
 * (an ordinal of the whole book would: how many rows come before theirs). {@link OrdinalSet#digest()} stays the cache stamp it is.
 */
public final class MemberDigest {

    private MemberDigest() {
    }

    /** The digest of {@code set}, each member named by {@code key} (its ordinal's trade id). */
    public static String of(OrdinalSet set, IntFunction<String> key) {
        long[] sum = {0L};
        set.forEach(o -> sum[0] += mix(key.apply(o)));
        return Long.toHexString(sum[0]) + ":" + set.size();
    }

    /** FNV-1a over the key's bytes, then the SplitMix64 finaliser: a well spread 64-bit value per key. */
    static long mix(String key) {
        long h = 0xcbf29ce484222325L;
        for (byte b : String.valueOf(key).getBytes(StandardCharsets.UTF_8)) {
            h = (h ^ (b & 0xff)) * 0x100000001b3L;
        }
        h = (h ^ (h >>> 30)) * 0xbf58476d1ce4e5b9L;
        h = (h ^ (h >>> 27)) * 0x94d049bb133111ebL;
        return h ^ (h >>> 31);
    }
}
