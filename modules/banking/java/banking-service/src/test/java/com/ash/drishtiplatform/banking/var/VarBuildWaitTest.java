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

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.EnginePreparing;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * A date's build belongs to the server, not to the request (VAR_GUIDE.md section 26.10): two people asking for a date being built join one build and,
 * past {@code build-wait-seconds}, are told "being built" (503 DRS-1024, the page asks again) while it goes on; the askers gone, it finishes and the next
 * ask is answered at once with no second build; the server's own work waits for the same build; a limited viewer's "being built" names the asked date
 * alone, never what the date's rows hold.
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-build-wait", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.pnl-vector=risk-lake", "drishti.sources.routes.position=var-positions",
        "drishti.sources.routes.scenario-set=risk-lake", "drishti.sources.routes.var-limit=risk-lake",
        "drishti.var.hierarchies.MGMT.title=Management", "drishti.var.hierarchies.MGMT.levels=DESK > TT_BOOK",
        "drishti.var.hierarchies.MGMT.level-names=desk > book", "drishti.var.hierarchies.MGMT.ids=leaf",
        "drishti.var.hierarchies.MGMT.limits=var-limit", "drishti.var.hierarchies.LEGAL.title=Legal entity",
        "drishti.var.hierarchies.LEGAL.levels=LEGAL_ENTITY", "drishti.var.hierarchies.LEGAL.ids=leaf",
        "drishti.var.hierarchies.LEGAL.limits=var-limit", "drishti.sources.routes.var-result=var-engine",
        "drishti.var.official.on-start=false", "drishti.var.official.enabled=false", "drishti.var.currencies[0]=USD",
        "drishti.module.banking.var.threads=2", "drishti.var.tier.close-grace-seconds=0", "drishti.module.banking.var.build-wait-seconds=1",
        "drishti.module.banking.var.build-ahead=off",
        "drishti.security.roles.desk-y.kinds[0]=*", "drishti.security.roles.desk-y.raw=true", "drishti.var.access.desk-y[MGMT~DESK-Y]=positions",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@Import(PinnedBusinessDate.class)
class VarBuildWaitTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-build-wait");
    }

    static Path lake;

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-build-wait-" + System.nanoTime())).toAbsolutePath();
        VarLakeFixture.write(lake, VarLakeFixture.DAY, 1.0, false, false);
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        r.add("drishti.var.tier.dir", () -> lake.resolve("hot").toString());
        r.add("test-connectors.risk-lake.id-map-disk.dir", () -> lake.resolve("idmaps").toString());
    }

    @Autowired VarService svc;

    private static final LocalDate D = VarLakeFixture.DAY;
    private static final Principal RITA = new Principal("rita", List.of("risk"));
    private static final Principal DESK_Y = new Principal("yan", List.of("desk-y"));

    @AfterEach
    void open() {
        svc.beforeLoad = d -> { };
    }

    /** A person's ask, as an HTTP request thread makes it: what it got, or the refusal. */
    private CompletableFuture<Object> person(Principal p) {
        return CompletableFuture.supplyAsync(() -> {
            MockHttpServletRequest req = new MockHttpServletRequest();
            req.setAttribute(Principal.ATTRIBUTE, p);
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
            try (com.ash.drishtiplatform.api.hot.HotScope s = com.ash.drishtiplatform.api.hot.HotScope.open("a person's request")) {
                return svc.date(D);
            } catch (DrishtiException e) {
                return e;
            } finally {
                RequestContextHolder.resetRequestAttributes();
            }
        });
    }

    private CountDownLatch holdTheBuild() {
        svc.reload();                                                    // every date closed: the next ask builds
        CountDownLatch gate = new CountDownLatch(1);
        svc.beforeLoad = d -> {
            try {
                gate.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        return gate;
    }

    private void waitUntilBuilt() throws InterruptedException {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
        while (svc.beingBuilt(D) && System.nanoTime() < until) {
            Thread.sleep(20);
        }
        assertThat(svc.beingBuilt(D)).as("the build ended").isFalse();
    }

    @Test
    void twoAskersJoinOneBuildThatGoesOnWhenTheyLeave() throws Exception {
        CountDownLatch gate = holdTheBuild();
        long before = svc.loader().loadsBegun();
        CompletableFuture<Object> one = person(RITA);
        CompletableFuture<Object> two = person(RITA);
        CompletableFuture<VarDate> server = CompletableFuture.supplyAsync(() -> {      // the server's own work: no request, it waits to the end
            try (com.ash.drishtiplatform.api.hot.HotScope s = com.ash.drishtiplatform.api.hot.HotScope.open("the server's own work")) {
                return svc.date(D);
            }
        });
        Object a = one.get(20, TimeUnit.SECONDS);
        Object b = two.get(20, TimeUnit.SECONDS);
        assertThat(List.of(a, b)).allSatisfy(x -> assertThat(x).isInstanceOf(EnginePreparing.class));
        EnginePreparing p = (EnginePreparing) a;
        assertThat(p.title()).isEqualTo("Preparing " + D);
        assertThat(p.because()).contains("being built").contains("the build goes on");
        assertThat(p.retryAfterSeconds()).isPositive();
        assertThat(svc.beingBuilt(D)).as("both askers gone, the build goes on").isTrue();
        assertThat(server).isNotDone();
        gate.countDown();
        waitUntilBuilt();
        assertThat(server.get(30, TimeUnit.SECONDS).date()).isEqualTo(D);
        assertThat(person(RITA).get(20, TimeUnit.SECONDS)).as("answered at once from the finished build").isInstanceOf(VarDate.class);
        assertThat(svc.loader().loadsBegun() - before).as("one build for every asker").isEqualTo(1);
    }

    @Test
    void aLimitedViewerIsToldTheAskedDateAloneNeverWhatItsRowsHold() throws Exception {
        CountDownLatch gate = holdTheBuild();
        Object got = person(DESK_Y).get(20, TimeUnit.SECONDS);
        gate.countDown();
        assertThat(got).isInstanceOf(EnginePreparing.class);
        EnginePreparing p = (EnginePreparing) got;
        String words = p.getMessage() + " " + p.because() + " " + p.title();
        assertThat(words).contains(D.toString()).doesNotContain("MB").doesNotContain("row").doesNotContain("DESK").doesNotContain("trade");
        assertThat(words.replace(D.toString(), "")).as("no other date").doesNotContainPattern("\\d{4}-\\d{2}-\\d{2}");
        waitUntilBuilt();
    }

    @Test
    void theRulesOfBuildingAheadAndOfTheClusterBuilder() {
        assertThat(VarDatesAhead.buildsAhead("auto", 32L << 30)).as("a production heap").isTrue();
        assertThat(VarDatesAhead.buildsAhead("auto", 4L << 30)).as("a laptop").isFalse();
        assertThat(VarDatesAhead.buildsAhead("on", 1L << 30)).isTrue();
        assertThat(VarDatesAhead.buildsAhead("off", 64L << 30)).isFalse();
        List<String> members = List.of("node-a", "node-b", "node-c");
        for (int i = 0; i < 30; i++) {
            LocalDate d = D.minusDays(i);
            String one = VarDatesAhead.builder(d, members, "node-a");
            assertThat(VarDatesAhead.builder(d, List.of("node-c", "node-a", "node-b"), "node-b")).as("the same builder on every member").isEqualTo(one);
            assertThat(members).contains(one);
        }
        assertThat(java.util.stream.IntStream.range(0, 30).mapToObj(i -> VarDatesAhead.builder(D.minusDays(i), members, "node-a")).distinct().count())
                .as("the dates spread over the members").isEqualTo(3);
        assertThat(VarDatesAhead.builder(D, List.of(), "node-a")).as("alone: itself").isEqualTo("node-a");
    }
}
