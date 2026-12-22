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

import com.ash.drishtiplatform.api.hot.HotSpec;
import com.ash.drishtiplatform.api.kernel.hot.HotMemory;
import com.ash.drishtiplatform.banking.hot.SiteHotDates;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

/**
 * G20 ruling (2026-12-19): the tier passes {@code drishti.module.banking.var.hot-dates} as its target's {@code HotSpec.windowDates} only when the site sets the key; not set,
 * the window is empty and the server's {@code drishti.hot.window-dates} applies (the hot memory raises either to the resident count).
 */
@Tag("module")
@Tag("module-banking")
class VarTierWindowTest {

    static final String KEY = "drishti.module.banking.var.hot-dates";

    @TempDir
    Path dir;

    /** A hot memory that only records what is registered with it. */
    private static HotMemory recording(List<HotSpec> specs) {
        return (HotMemory) Proxy.newProxyInstance(HotMemory.class.getClassLoader(), new Class<?>[] {HotMemory.class}, (p, m, a) -> {
            if (m.getName().equals("register")) {
                specs.add((HotSpec) a[0]);
            }
            return null;
        });
    }

    private HotSpec registered(MockEnvironment env, int bound) {
        List<HotSpec> specs = new ArrayList<>();
        new VarTier(new VarProperties.Tier("mapped"), recording(specs), dir, List.of("var-test")).window(SiteHotDates.of(env, KEY, bound)).start();
        assertThat(specs).hasSize(1);
        return specs.get(0);
    }

    @Test
    void theSitesKeyGivesTheTargetItsOwnWindow() {
        HotSpec spec = registered(new MockEnvironment().withProperty(KEY, "12"), 12);
        assertThat(spec.target()).isEqualTo(VarTier.TARGET);
        assertThat(spec.windowDates()).isEqualTo(OptionalInt.of(12));
    }

    @Test
    void theStartUpWorkOfADateWaitsForTheMembersToSettleAndRunsOnlyOnItsBuilder() throws Exception {
        List<HotSpec> specs = new ArrayList<>();
        java.time.LocalDate today = java.time.LocalDate.of(2026, 12, 21);
        java.time.LocalDate before = today.minusDays(3);
        VarTier alone = new VarTier(new VarProperties.Tier("mapped"), recording(specs), dir, List.of("var-test")).aheadHere(d -> d.equals(today));
        assertThat(alone.startWorkHere(today, java.time.Duration.ZERO)).as("no Drishti*net member: no wait, the builder rule alone").isTrue();
        assertThat(alone.startWorkHere(before, java.time.Duration.ZERO)).isFalse();

        VarTier member = new VarTier(new VarProperties.Tier("mapped"), recording(specs), dir, List.of("var-test")).aheadHere(d -> d.equals(today))
                .member(() -> true).start();
        assertThat(member.startWorkHere(before, java.time.Duration.ZERO)).as("members not settled in time: done here, as on a node alone").isTrue();
        ((com.ash.drishtiplatform.framework.common.support.HotBuildsAhead) specs.getLast().builder()).settled();
        assertThat(member.startWorkHere(today, java.time.Duration.ofSeconds(5))).as("settled: the date's builder does it").isTrue();
        assertThat(member.startWorkHere(before, java.time.Duration.ofSeconds(5))).as("settled: another member's date is left to it").isFalse();
    }

    @Test
    void withoutTheKeyTheServersWindowApplies() {
        assertThat(registered(new MockEnvironment(), 10).windowDates()).isEmpty();
        assertThat(registered(new MockEnvironment().withProperty(KEY, " "), 10).windowDates()).isEmpty();
    }
}
