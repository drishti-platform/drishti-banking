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

import com.ash.drishtiplatform.api.kernel.services.Engines;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

/** Every test of {@link VarIntradayApiTest} again on the shipped route, Drishti Risk's market-risk engine ({@code drishti.module.banking.var.route=engine}). */
@TestPropertySource(properties = {EngineRouteTwin.ROUTE, EngineRouteTwin.CONSUMERS, EngineRouteTwin.POLL, "drishti.var.version-check=1s",
        "drishti.var.positions.rules[0].name=securities", "drishti.var.positions.rules[0].groups[0]=Fixed income",      // as the engine's options derive them
        "drishti.var.positions.rules[0].key[0]=SECURITY_ID",
        "drishti.security.roles.fresh.kinds[0]=*", "drishti.security.roles.fresh.rows.pnl-vector=TRADE_ID <> 'NONE-fresh'",
        "drishti.security.roles.fresh1.kinds[0]=*", "drishti.security.roles.fresh1.rows.pnl-vector=TRADE_ID <> 'NONE-fresh1'",
        "drishti.security.roles.fresh2.kinds[0]=*", "drishti.security.roles.fresh2.rows.pnl-vector=TRADE_ID <> 'NONE-fresh2'",
        "drishti.security.roles.fresh3.kinds[0]=*", "drishti.security.roles.fresh3.rows.pnl-vector=TRADE_ID <> 'NONE-fresh3'"})
class VarIntradayApiEngineRouteTest extends VarIntradayApiTest {

    @DynamicPropertySource
    static void engine(DynamicPropertyRegistry r) throws Exception {
        EngineRouteTwin.jars(r);
    }

    /** In place of the parent's: the same lakes, every row of their morning runs usable. */
    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        VarIntradayLake.whole = true;
        VarIntradayApiTest.lake(r);
    }

    @org.junit.jupiter.api.AfterAll
    static void theFixtureAsItWas() {
        VarIntradayLake.whole = false;
    }

    @Override
    void loadedAgain(java.util.concurrent.Callable<Boolean> newRun) throws Exception {
        long until = System.nanoTime() + 60_000_000_000L;
        long from = System.nanoTime();
        boolean there = newRun.call();
        while (!there && System.nanoTime() < until) {
            Thread.sleep(200);
            there = newRun.call();
        }
        System.out.println("NEW-RUN answered=" + there + " after " + (System.nanoTime() - from) / 1_000_000 + " ms");
        probe(MANY_AS_ONE_RUN, "risk", "fresh");
    }

    private void probe(java.time.LocalDate date, String... roles) {
        var in = svc.scoped(null, "NODE:MGMT~BANK", date, null);
        System.out.println("NEW-RUN in-tree " + date + " var " + in.measures().var() + " versions " + svc.loader().versions(date) + " router "
                + com.ash.drishtiplatform.banking.hot.OneVersion.version(svc.loader().router(), "pnl-vector", date));
        for (String role : roles) {
            try {
                var a = twinEngines.ask(new com.ash.drishtiplatform.api.kernel.security.Principal("who", java.util.List.of(role)), "market-risk", java.util.List.of("node-var"),
                        VarEngineAsk.params(250, VarDate.USD), java.util.Map.of("date", date.toString()));
                System.out.println("NEW-RUN " + role + " " + date + ": " + VarEngineAsk.rows(a, "node-var").stream().filter(r -> "MGMT~BANK".equals(r.get("NODE_ID"))).map(r -> r.get("VAR")).toList()
                        + " notes " + a.notes() + " pnl-vector " + a.inputStamps().get("pnl-vector"));
            } catch (RuntimeException e) {
                System.out.println("NEW-RUN " + role + " " + date + ": " + e);
            }
        }
    }

    /**
     * A new full run over a date that is open, with no data-load signal and nothing else in the lake: 30 s later both routes
     * give the figure of the new rows.
     */
    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.Order(0)
    void aNewFullRunIsAnsweredFromItsOwnRows() throws Exception {
        java.time.LocalDate one = MANY_AS_ONE_RUN;
        var morning = ask("/api/v1/risk/var/scope", "BANK", one, null);
        assertThat(morning.get("path").asText()).isEqualTo("engine");
        // the bank's scenarios are the P&L rows' (which the new run scales) and the PV positions' (which stay)
        double[] bank = svc.scoped(null, "NODE:MGMT~BANK", one, null).vector();
        double[] pnl = new double[bank.length];
        for (var r : VarIntradayLake.morningVectors(one)) {
            if (!"CANCELLED".equals(r.get("TRADE_STATUS"))) {
                double[] row = (double[]) r.get("PNL");
                for (int i = 0; i < pnl.length; i++) {
                    pnl[i] += row[i];
                }
            }
        }
        int k = morning.get("k").asInt();
        assertThat(morning.get("var").asDouble()).as("the rows' own figure").isCloseTo(of(bank, pnl, 1, k), org.assertj.core.api.Assertions.within(0.01));
        java.util.List<String> wrong = new java.util.ArrayList<>();
        for (int f : new int[] {2, 3, 1}) {
            double right = of(bank, pnl, f, k);
            java.util.List<java.util.Map<String, Object>> rows = VarIntradayLake.morningVectors(one);
            rows.forEach(r -> r.put("PNL", VarLakeFixture.scale((double[]) r.get("PNL"), f)));
            VarIntradayLake.writeVectors(lake, rows, "overwrite-dates");
            long from = System.nanoTime();
            java.util.Map<String, String> last = new java.util.TreeMap<>();
            java.util.Map<String, Double> figure = new java.util.TreeMap<>();
            while (System.nanoTime() - from < 30_000_000_000L) {
                for (String route : new String[] {"", "&path=in-tree"}) {
                    var a = ask("/api/v1/risk/var/scope?x=1" + route, "BANK", one, null);
                    figure.put(route, a.get("var").asDouble());
                    String now = a.get("var") + " of " + a.get("version") + ", warnings " + a.get("warnings");
                    if (!now.equals(last.put(route, now))) {
                        System.out.println("NEW-RUN x" + f + " right " + right + " +" + (System.nanoTime() - from) / 1_000_000 + " ms " + (route.isEmpty() ? "engine" : "in-tree") + ": " + now);
                    }
                }
                Thread.sleep(200);
            }
            probe(one, "risk", "fresh" + f);
            figure.forEach((route, var) -> {
                if (Math.abs(var - right) > 0.01) {
                    wrong.add("x" + f + (route.isEmpty() ? " engine " : " in-tree ") + var + ", its rows give " + right);
                }
            });
        }
        assertThat(wrong).as("30 s after each run").isEmpty();
    }

    /** The VaR of the bank when its P&L rows are {@code f} times the morning's: the k-th worst scenario. */
    private static double of(double[] bank, double[] pnl, int f, int k) {
        double[] v = new double[bank.length];
        for (int i = 0; i < v.length; i++) {
            v[i] = bank[i] + (f - 1) * pnl[i];
        }
        java.util.Arrays.sort(v);
        return -v[k - 1];
    }

    @Autowired Engines twinEngines;

    @BeforeEach
    void theEngineRuns() throws Exception {
        EngineRouteTwin.running(twinEngines);
    }
}
