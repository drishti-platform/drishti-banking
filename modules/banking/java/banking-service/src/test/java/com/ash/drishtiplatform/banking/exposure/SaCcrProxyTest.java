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


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.api.kernel.services.Engines;
import com.ash.drishtiplatform.api.kernel.services.Kernel;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * The exposure proxy's SA-CCR scales come from the SA-CCR module by engine id, or the ask is refused in words: no engine host, the module not
 * installed or off, the module refusing, an answer short of a candidate. The candidates go as the module's descriptor names its fields.
 */
class SaCcrProxyTest {

    private final SaCcrProxy.Candidate fx = new SaCcrProxy.Candidate("C1", "FX", 1e7, 1, 1);
    private final Principal alfa = new Principal("alfa-user", List.of("alfa"), null);
    private final SaCcrProxy.Candidate rates = new SaCcrProxy.Candidate("C2", "Rates", 5e6, -1, 4.75);

    @AfterEach
    void back() {
        SaCcrStandIn.installed(true);
    }

    private static Engines host() {
        return new SaCcrStandIn.Wrapped(Mockito.mock(Engines.class));
    }

    @Test
    void theModuleAnswersEachCandidatesScaleInOrder() {
        double[] s = new SaCcrProxy(SaCcrProxyTest::host).scales(alfa, List.of(fx, rates));
        assertThat(s[0]).isEqualTo(400_000.0);
        assertThat(s[1]).isEqualTo(0.005 * 5e6 * (1 - Math.exp(-0.05 * 4.75)) / 0.05);
    }

    @Test
    void theCandidatesGoAsTheModulesFieldsAndTheCallerAsks() {
        Engines e = Mockito.mock(Engines.class);
        Mockito.when(e.running("sa-ccr")).thenReturn(true);
        Mockito.when(e.ask(Mockito.eq(alfa), Mockito.eq("sa-ccr"), Mockito.eq(List.of("saccr-proxy")), Mockito.anyMap(), Mockito.anyMap()))
                .thenAnswer(i -> host().ask(alfa, "sa-ccr", List.of("saccr-proxy"), i.getArgument(3), Map.of()));
        assertThat(new SaCcrProxy(() -> e).scales(alfa, List.of(fx))).containsExactly(400_000.0);
        Mockito.verify(e).ask(Mockito.eq(alfa), Mockito.eq("sa-ccr"), Mockito.eq(List.of("saccr-proxy")),
                Mockito.eq(Map.of("candidates", List.of(Map.of("id", "C1", "asset-class", "FX", "notional", 1e7, "delta", 1.0, "life-years", 1.0)))),
                Mockito.eq(Map.of()));
    }

    @Test
    void theModuleIsNeverAskedWithoutACaller() {
        assertThatThrownBy(() -> new SaCcrProxy(SaCcrProxyTest::host).scales(null, List.of(fx))).isInstanceOf(NullPointerException.class)
                .hasMessageContaining("asked as the caller");
    }

    @Test
    void withoutTheModuleTheProxyIsRefusedInWords() {
        SaCcrStandIn.installed(false);
        for (SaCcrProxy p : List.of(new SaCcrProxy(SaCcrProxyTest::host), new SaCcrProxy(() -> null))) {
            assertThat(p.here()).isFalse();
            assertThatThrownBy(() -> p.scales(alfa, List.of(fx))).isInstanceOfSatisfying(DrishtiException.class, x -> {
                assertThat(x.errorCode()).isEqualTo(ErrorCode.ENGINE_BLOCKED);
                assertThat(x.getMessage()).contains("SA-CCR module").contains("not installed or is off").contains("LIKE a booked trade")
                        .contains(SaCcrProxy.INSTALL);
            });
        }
    }

    @Test
    void theInstallCommandIsTheOneTheRefusalNames() {
        assertThat(SaCcrProxy.INSTALL).isEqualTo("python tools/drishti.py module add sa_ccr_py");
    }

    @Test
    void aRefusalOrAShortAnswerOfTheModuleIsRefusedInWords() {
        Engines e = Mockito.mock(Engines.class);
        Mockito.when(e.running("sa-ccr")).thenReturn(true);
        Mockito.when(e.ask(Mockito.eq(alfa), Mockito.anyString(), Mockito.anyList(), Mockito.anyMap(), Mockito.anyMap()))
                .thenThrow(new Kernel.Refused(422, "", "candidate 1: NOTIONAL must be a number"));
        assertThatThrownBy(() -> new SaCcrProxy(() -> e).scales(alfa, List.of(fx))).isInstanceOfSatisfying(DrishtiException.class,
                x -> assertThat(x.getMessage()).contains("refused the candidates: candidate 1: NOTIONAL must be a number"));
        Engines one = Mockito.mock(Engines.class);
        Mockito.when(one.running("sa-ccr")).thenReturn(true);
        Mockito.when(one.ask(Mockito.eq(alfa), Mockito.anyString(), Mockito.anyList(), Mockito.anyMap(), Mockito.anyMap()))
                .thenAnswer(i -> host().ask(alfa, "sa-ccr", List.of("saccr-proxy"), Map.of("candidates", List.of(Map.of("asset-class", "FX",
                        "notional", 1.0, "delta", 1.0, "life-years", 1.0))), Map.of()));
        assertThatThrownBy(() -> new SaCcrProxy(() -> one).scales(alfa, List.of(fx, rates))).isInstanceOfSatisfying(DrishtiException.class,
                x -> assertThat(x.getMessage()).contains("answered no scale for 1 of 2 candidates"));
    }
}
