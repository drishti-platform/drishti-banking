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

import com.ash.drishtiplatform.api.kernel.preview.DesktopSource;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

/**
 * {@code var.scenario-pnl} in a running server (VAR_GUIDE.md section 9, "Desktop analysis"), on the server's own route here and on the shipped
 * route in {@link VarDesktopSourceEngineRouteTest}: the module's own bean over the real {@link VarService}, its views and its cache. Two people
 * ask the same scope, each before and after the other: each gets their own rows (DESK-Y's person never a DESK-X row, whoever asked
 * first), their second ask is answered from the cache under their own view, and every person's vectors add up to the scope's figure on
 * the route that answers them.
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-intraday-api", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.pnl-vector=risk-lake", "drishti.sources.routes.position=var-positions",
        "drishti.sources.routes.scenario-set=risk-lake", "drishti.sources.routes.var-limit=risk-lake",
        "drishti.var.hierarchies.MGMT.title=Management", "drishti.var.hierarchies.MGMT.levels=DESK > TT_BOOK",
        "drishti.var.hierarchies.MGMT.level-names=desk > book", "drishti.var.hierarchies.MGMT.ids=leaf",
        "drishti.var.hierarchies.MGMT.limits=var-limit", "drishti.var.hierarchies.LEGAL.title=Legal entity",
        "drishti.var.hierarchies.LEGAL.levels=LEGAL_ENTITY", "drishti.var.hierarchies.LEGAL.ids=leaf",
        "drishti.var.hierarchies.LEGAL.limits=var-limit",
        "drishti.sources.routes.scenario-pv=risk-lake", "drishti.sources.routes.fx-scenario=risk-lake", "drishti.sources.routes.fx-spot=risk-lake",
        "drishti.var.official.on-start=false", "drishti.var.official.publish=false",
        "drishti.var.version-check=1s",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.module.banking.var.access-default=all",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.security.roles.desk-y.kinds[0]=*", "drishti.security.roles.desk-y.raw=true", "drishti.var.access.desk-y[MGMT~DESK-Y]=positions",
        "drishti.module.banking.var.threads=2", "drishti.var.currencies[0]=USD", "drishti.var.tier.close-grace-seconds=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@TestPropertySource(properties = "drishti.module.banking.var.route=in-tree")
@Import(PinnedBusinessDate.class)
class VarDesktopSourceRoutesTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-intraday-api");
    }

    static final LocalDate DAY = VarLakeFixture.DAY;
    static final Principal RITA = new Principal("rita", List.of("risk"));       // every node at positions level
    static final Principal YAN = new Principal("yan", List.of("desk-y"));       // DESK-Y at positions level

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-desktop-" + System.nanoTime())).toAbsolutePath();
        VarIntradayLake.morning(lake, DAY);
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        r.add("drishti.var.tier.dir", () -> lake.resolve("hot").toString());
    }

    @Autowired VarService svc;
    @Autowired List<DesktopSource> sources;

    DesktopSource source() {
        return sources.stream().filter(s -> s.id().equals(VarDesktopSource.ID)).findFirst().orElseThrow();
    }

    /** The rows a person is sent: position id to its desk and its vector. */
    record Rows(Map<String, String> desks, List<double[]> vectors, DesktopSource.Written written) {}

    Rows rows(Principal p) throws IOException {
        Map<String, String> desks = new java.util.LinkedHashMap<>();
        List<double[]> vectors = new ArrayList<>();
        DesktopSource.Written w = source().write(p, new DesktopSource.Ask(VarDesktopSource.ID, Map.of("scope", "BANK"),
                List.of("POSITION_ID", "DESK", "PNL"), DAY.toString()), b -> {
            String[] ids = ((DesktopSource.Values.Text) b.columns().get(0)).values();
            String[] ds = ((DesktopSource.Values.Text) b.columns().get(1)).values();
            DesktopSource.Values.Float64Vector v = (DesktopSource.Values.Float64Vector) b.columns().get(2);
            for (int i = 0; i < b.rows(); i++) {
                desks.put(ids[i], ds[i]);
                vectors.add(java.util.Arrays.copyOfRange(v.values(), i * v.width(), (i + 1) * v.width()));
            }
            return true;
        });
        return new Rows(desks, vectors, w);
    }

    /** The scope's 1-day vector on the route that answers this person (the server's own here; the engine's in the twin). */
    double[] scopeVector(Principal p) {
        return VarReaderWords.as(p, () -> svc.scoped(p, "BANK", DAY, VarDate.USD, null)).vector();
    }

    static void addsUpTo(Rows r, double[] whole, String who) {
        double[] sum = new double[whole.length];
        for (double[] v : r.vectors()) {
            assertThat(v).as(who + ": one value per scenario").hasSize(whole.length);
            for (int j = 0; j < v.length; j++) {
                sum[j] += v[j];
            }
        }
        for (int j = 0; j < whole.length; j++) {                      // float32 position rows of the hot file against the summed trades
            assertThat(sum[j]).as(who + " scenario " + j).isCloseTo(whole[j], Offset.offset(1e-4 * Math.max(1.0, Math.abs(whole[j]))));
        }
    }

    @Test
    void twoPeopleTwoAnswersThroughTheServicesCache() throws IOException {
        Rows rita = rows(RITA);                                         // the wider viewer first: the caches hold her answers
        Rows yan = rows(YAN);
        Rows ritaAgain = rows(RITA);
        Rows yanAgain = rows(YAN);

        assertThat(rita.desks().values()).contains("DESK-X", "DESK-Y");
        assertThat(yan.desks()).isNotEmpty();
        assertThat(new HashSet<>(yan.desks().values())).containsOnly("DESK-Y");
        assertThat(rita.desks().keySet()).containsAll(yan.desks().keySet());
        assertThat(ritaAgain.desks()).isEqualTo(rita.desks());
        assertThat(yanAgain.desks()).as("no reuse of the wider viewer's answer").isEqualTo(yan.desks());
        assertThat(yan.written().asOf()).isEqualTo(DAY.toString());

        VarService.Scoped yanScope = VarReaderWords.as(YAN, () -> svc.scoped(YAN, "BANK", DAY, VarDate.USD, null));
        VarService.Scoped ritaScope = VarReaderWords.as(RITA, () -> svc.scoped(RITA, "BANK", DAY, VarDate.USD, null));
        assertThat(yanScope.cached()).as("the second ask is warm").isTrue();
        assertThat(yanScope.view().signature()).isNotEqualTo(ritaScope.view().signature());
        assertThat(yanScope.set().size()).isLessThan(ritaScope.set().size());

        Set<String> yanIds = yan.desks().keySet();
        assertThat(source().estimate(YAN, new DesktopSource.Ask(VarDesktopSource.ID, Map.of(), List.of("POSITION_ID"), DAY.toString()), 1_000)
                .rows()).isEqualTo(yanIds.size());
    }

    @Test
    void eachPersonsVectorsAddUpToTheirScope() throws IOException {
        addsUpTo(rows(RITA), scopeVector(RITA), "rita");
        addsUpTo(rows(YAN), scopeVector(YAN), "yan");
    }
}
