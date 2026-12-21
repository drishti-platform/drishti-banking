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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.error.EnginePreparing;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import com.ash.drishtiplatform.api.kernel.services.Engines;
import com.ash.drishtiplatform.api.kernel.services.Person;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * A date's build on the shipped route belongs to the server, as on its own route (VAR_GUIDE.md section 26.10): the market-risk engine builds a
 * date's book inside the first ask that needs it, and that ask runs on the server's threads. A person waits {@code build-wait-seconds} (1 here),
 * then is told "Preparing" in the server route's words while the build goes on; a second asker joins the same ask; an asker who leaves stops
 * nothing; the next ask after the build is answered; the server's own work waits to the end. The engine is a stand-in whose ask holds until released.
 */
class VarEngineBuildWaitTest {

    static final LocalDate D = LocalDate.of(2026, 9, 30);
    static final Principal RITA = new Principal("rita", List.of("risk"));

    /** An engine whose ask of the date holds until {@link #release}, counting the asks that reach it and those that ended. */
    static final class Held implements Engines {
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicInteger asked = new AtomicInteger();
        final AtomicInteger ended = new AtomicInteger();
        final EngineAnswer answer = org.mockito.Mockito.mock(EngineAnswer.class);

        @Override
        public boolean running(String engine) {
            return true;
        }

        @Override
        public EngineAnswer ask(Person p, String engine, List<String> outputs, Map<String, Object> params, Map<String, String> snapshot) {
            throw new UnsupportedOperationException();
        }

        @Override
        public EngineAnswer ask(Principal p, String engine, List<String> outputs, Map<String, Object> params, Map<String, String> snapshot) {
            asked.incrementAndGet();
            try {
                release.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                throw new IllegalStateException("the build was interrupted", e);
            }
            ended.incrementAndGet();
            return answer;
        }

        @Override
        public EngineAnswer ask(Principal p, String engine, List<String> outputs, Map<String, Object> params, Map<String, String> snapshot,
                Map<String, String> rowRules) {
            return ask(p, engine, outputs, params, snapshot);
        }
    }

    final Held engine = new Held();
    final VarEngineAsk asks = new VarEngineAsk(new StaticListableBeanFactory().getBeanProvider(Engines.class),
            new MockEnvironment().withProperty(VarDatesAhead.BUILD_WAIT, "1"), new StaticListableBeanFactory().getBeanProvider(VarService.class),
            new StaticListableBeanFactory().getBeanProvider(com.ash.drishtiplatform.banking.RiskLimits.class)) { };

    @AfterEach
    void done() {
        engine.release.countDown();
        RequestContextHolder.resetRequestAttributes();
    }

    /** A person's ask of the date's headline, on this thread as an HTTP request's. */
    private EngineAnswer person() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        try {
            return asks.built(engine, RITA, List.of("node-var"), Map.of("window", 250), Map.of("date", D.toString()), D);
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void twoAskersJoinOneBuildThatGoesOnWhenTheyLeave() throws Exception {
        long t0 = System.nanoTime();
        assertThatThrownBy(this::person).isInstanceOfSatisfying(EnginePreparing.class, e -> {
            assertThat(e.title()).isEqualTo("Preparing " + D);
            assertThat(e.because()).startsWith("being built, for ").contains("the build goes on whether or not this page waits");
        });
        assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0)).as("the person waited build-wait-seconds").isBetween(900L, 5_000L);
        assertThat(asks.beingBuilt(D)).as("the asker left: the build goes on").isTrue();
        assertThatThrownBy(this::person).as("a second asker joins").isInstanceOf(EnginePreparing.class)
                .satisfies(e -> assertThat(((EnginePreparing) e).because()).doesNotContain("for 0 s"));
        assertThat(engine.asked.get()).as("one build for both askers").isEqualTo(1);
        engine.release.countDown();
        for (long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10); asks.beingBuilt(D) && System.nanoTime() < end; ) {
            Thread.sleep(20);
        }
        assertThat(engine.ended.get()).as("the build ended though nobody waited").isEqualTo(1);
        assertThat(person()).as("the next ask is answered").isSameAs(engine.answer);
    }

    @Test
    void theServersOwnWorkWaitsForTheBuildToItsEnd() throws Exception {
        java.util.concurrent.CompletableFuture<EngineAnswer> own = java.util.concurrent.CompletableFuture.supplyAsync(
                () -> asks.built(engine, EngineVectors.SYSTEM, List.of("node-var"), Map.of(), Map.of("date", D.toString()), D));
        Thread.sleep(1_500);
        assertThat(own).as("past build-wait-seconds, still waiting").isNotDone();
        engine.release.countDown();
        assertThat(own.get(10, TimeUnit.SECONDS)).isSameAs(engine.answer);
    }

    @Test
    void aLimitedViewerIsToldTheDateAndTheSecondsAlone() {
        java.time.Instant since = java.time.Instant.parse("2026-09-30T10:00:00Z");
        java.time.Instant now = since.plusSeconds(14);
        EnginePreparing limited = VarDatesAhead.beingBuilt(D, since, 3_000_000_000L, false, now);
        assertThat(limited.title()).isEqualTo("Preparing 2026-09-30");
        assertThat(limited.because()).isEqualTo("being built, for 14 s; the build goes on whether or not this page waits");
        assertThat(VarDatesAhead.beingBuilt(D, since, 3_000_000_000L, true, now).because()).as("a full reader also reads the rows read so far")
                .contains("3,000 MB of its rows read so far");
    }
}
