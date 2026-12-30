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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.api.kernel.services.Engines;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.env.MockEnvironment;

/** Node rules ({@code drishti.var.access}) that cannot be read: the viewer is refused, the engine is not asked, whichever route the request names. */
@Tag("module")
@Tag("module-banking")
class VarNodeRulesUnreadableTest {

    private static final LocalDate DAY = LocalDate.of(2026, 9, 30);
    private final Engines engines = mock(Engines.class);
    private final Principal person = new Principal("yan", List.of("desk-y"));

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> p = mock(ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(value);
        return p;
    }

    private void refused(VarService svc) {
        when(engines.running(VarEngineAsk.ENGINE)).thenReturn(true);
        VarEnginePath path = new VarEnginePath(provider(engines), new MockEnvironment().withProperty("drishti.module.banking.var.route", "engine"),
                provider(svc), provider(null));
        for (ThrowingCallable ask : List.<ThrowingCallable>of(() -> path.engine(null, DAY, person), () -> path.engine("engine", DAY, person),
                () -> path.ask(person, List.of("headline"), Map.of(), Map.of("date", DAY.toString())))) {
            assertThatThrownBy(ask).isInstanceOfSatisfying(DrishtiException.class, e -> {
                assertThat(e.errorCode()).isEqualTo(ErrorCode.FORBIDDEN);
                assertThat(e.getMessage()).contains("drishti.var.access", "cannot be read");
            });
        }
        verify(engines, never()).ask(any(Principal.class), any(), any(), any(), any());
    }

    @Test
    void noVarService() {
        refused(null);
    }

    @Test
    void noRules() {
        refused(mock(VarService.class));
    }

    @Test
    void rulesThatFailToRead() {
        VarService svc = mock(VarService.class);
        VarAccess access = mock(VarAccess.class);
        when(svc.access()).thenReturn(access);
        // the node levels are the engine's to apply; the server reads the closed and row rules first, and a failure there refuses (fails closed)
        when(access.closed(any())).thenThrow(new IllegalStateException("not readable"));
        when(access.ruled(any())).thenThrow(new IllegalStateException("not readable"));
        refused(svc);
    }

    /** Node levels that cannot be read: a scope that names trades and an ask over single rows are refused in words (fails closed), never a 500. */
    @Test
    void nodeLevelsThatFailToRead() {
        VarService svc = mock(VarService.class);
        VarAccess access = mock(VarAccess.class);
        when(svc.access()).thenReturn(access);
        when(access.levels(any())).thenThrow(new IllegalStateException("not readable"));
        when(engines.running(VarEngineAsk.ENGINE)).thenReturn(true);
        VarEnginePath path = new VarEnginePath(provider(engines), new MockEnvironment().withProperty("drishti.module.banking.var.route", "engine"),
                provider(svc), provider(null));
        EngineScopeBook book = new EngineScopeBook(mock(com.ash.drishtiplatform.api.kernel.services.EngineAnswer.class));
        for (ThrowingCallable ask : List.<ThrowingCallable>of(() -> path.resolve(person, book, "TRD:T1", DAY),
                () -> path.ask(person, List.of("scope-row-values"), Map.of("rows", List.of(0)), Map.of("date", DAY.toString())))) {
            assertThatThrownBy(ask).isInstanceOfSatisfying(DrishtiException.class, e -> {
                assertThat(e.errorCode()).isEqualTo(ErrorCode.FORBIDDEN);
                assertThat(e.getMessage()).contains("drishti.var.access", "cannot be read");
            });
        }
        verify(engines, never()).ask(any(Principal.class), any(), any(), any(), any());
    }
}
