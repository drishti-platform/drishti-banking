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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import com.ash.drishtiplatform.api.kernel.services.Engines;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * i9a drill (test_exposure_explorer_browser, every morning before the end-of-day load): the engine path reads the date as the in-tree
 * route does ({@code ExposureService.date}): no asOf, or one after the newest date the lake holds (business today), asks the ccr engine
 * for the newest; an earlier date is asked as it is; no exposure paths at all is said in the in-tree words.
 */
@Tag("module")
@Tag("module-banking")
class ExposureEngineDateTest {

    private static final LocalDate NEWEST = LocalDate.of(2026, 11, 6);

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T t) {
        ObjectProvider<T> p = mock(ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(t);
        when(p.getObject()).thenReturn(t);
        return p;
    }

    @Test
    void noDateAndADateAfterTheNewestAskTheNewest() {
        ExposureService es = mock(ExposureService.class);
        ExposureLoader loader = mock(ExposureLoader.class);
        when(es.loader()).thenReturn(loader);
        when(loader.latest()).thenReturn(NEWEST);
        Engines engines = mock(Engines.class);
        when(engines.running("ccr")).thenReturn(true);
        EngineAnswer empty = mock(EngineAnswer.class);                 // no table: the route's own "no counterparty exposure on <date>"
        when(engines.ask(org.mockito.ArgumentMatchers.<Principal>any(), eq("ccr"), any(), any(), any(), any())).thenReturn(empty);
        ExposureEnginePath path = new ExposureEnginePath(provider(engines), new org.springframework.mock.env.MockEnvironment(), provider(es),
                provider(mock(ExposureViews.class)));

        assertThat(path.dateOf(null)).isEqualTo(NEWEST);
        assertThat(path.dateOf(LocalDate.of(2026, 11, 30))).isEqualTo(NEWEST);
        assertThat(path.dateOf(LocalDate.of(2026, 11, 4))).as("an earlier date is the one asked").isEqualTo(LocalDate.of(2026, 11, 4));

        for (LocalDate asked : new LocalDate[] {null, LocalDate.of(2026, 11, 30)}) {
            assertThatThrownBy(() -> path.counterparties(null, asked, new ExposureEnginePath.Measures(null, null)))
                    .hasMessageContaining("on " + NEWEST);
        }
        verify(engines, org.mockito.Mockito.times(2)).ask(org.mockito.ArgumentMatchers.<Principal>any(), eq("ccr"), eq(List.of("counterparty-summary")),
                any(), eq(Map.of("date", NEWEST.toString())), any());
    }

    @Test
    void noExposurePathsAtAllIsSaidInTheInTreeWords() {
        ExposureService es = mock(ExposureService.class);
        ExposureLoader loader = mock(ExposureLoader.class);
        when(es.loader()).thenReturn(loader);
        when(es.props()).thenReturn(mock(ExposureProperties.class, org.mockito.Mockito.RETURNS_DEEP_STUBS));
        Engines engines = mock(Engines.class);
        when(engines.running("ccr")).thenReturn(true);
        ExposureEnginePath path = new ExposureEnginePath(provider(engines), new org.springframework.mock.env.MockEnvironment(),
                provider(es), provider(mock(ExposureViews.class)));
        assertThatThrownBy(() -> path.dateOf(LocalDate.of(2026, 11, 30))).hasMessageContaining("no exposure paths in any connector");
    }

    /** RiskOffTest: without the engine its absence is named first, before the lake's dates are looked at. */
    @Test
    void theEnginesAbsenceIsNamedBeforeTheDate() {
        ExposureService es = mock(ExposureService.class);
        ExposureLoader loader = mock(ExposureLoader.class);
        when(es.loader()).thenReturn(loader);                          // no exposure paths either: the engine is still named first
        when(es.props()).thenReturn(mock(ExposureProperties.class, org.mockito.Mockito.RETURNS_DEEP_STUBS));
        for (Engines engines : new Engines[] {mock(Engines.class), null}) {
            ExposureEnginePath path = new ExposureEnginePath(provider(engines), new org.springframework.mock.env.MockEnvironment(),
                    provider(es), provider(mock(ExposureViews.class)));
            assertThatThrownBy(() -> path.scope(null, "CPTY:C1", null, new ExposureEnginePath.Measures(null, null)))
                    .isInstanceOfSatisfying(com.ash.drishtiplatform.api.error.DrishtiException.class,
                            x -> assertThat(x.errorCode()).isEqualTo(com.ash.drishtiplatform.api.error.ErrorCode.ENGINE_BLOCKED))
                    .hasMessageContaining("the engine ccr is not running here");
            assertThatThrownBy(() -> path.counterparties(null, null, new ExposureEnginePath.Measures(null, null)))
                    .hasMessageContaining("the engine ccr is not running here");
        }
        org.mockito.Mockito.verifyNoInteractions(loader);
    }

    /** i9c item 11 b: a wholly unknown scope name is a 404 in words even when the engine refuses the resolution ask itself, never a 503. */
    @Test
    void aWhollyUnknownScopeIsA404EvenWhenTheEngineRefusesTheResolutionAsk() {
        ExposureService es = mock(ExposureService.class);
        ExposureLoader loader = mock(ExposureLoader.class);
        when(es.loader()).thenReturn(loader);
        when(loader.latest()).thenReturn(NEWEST);
        ExposureProperties props = mock(ExposureProperties.class, org.mockito.Mockito.RETURNS_DEEP_STUBS);
        when(props.limitConfidence()).thenReturn(0.95);
        when(props.collateralModel()).thenReturn("none");
        when(es.props()).thenReturn(props);
        Engines engines = mock(Engines.class);
        when(engines.running("ccr")).thenReturn(true);
        when(engines.ask(org.mockito.ArgumentMatchers.<Principal>any(), eq("ccr"), any(), any(), any(), any()))
                .thenThrow(new com.ash.drishtiplatform.api.kernel.services.Kernel.Refused(503, "RSK-3101", "the scope names nothing the date holds"));
        ExposureEnginePath path = new ExposureEnginePath(provider(engines), new org.springframework.mock.env.MockEnvironment(), provider(es),
                provider(mock(ExposureViews.class)));
        assertThatThrownBy(() -> path.figures(null, "CPTY:ZZ-NOWHERE", null))
                .isInstanceOfSatisfying(com.ash.drishtiplatform.api.error.DrishtiException.class,
                        x -> assertThat(x.errorCode()).isEqualTo(com.ash.drishtiplatform.api.error.ErrorCode.ENTITY_NOT_FOUND))
                .hasMessageContaining("ZZ-NOWHERE").hasMessageContaining(NEWEST.toString());
    }

    /** A row the engine cannot use (RSK-3105) is said to the user as the in-tree route says a run it does not load, with the engine's row and trade; it was "engine blocked". */
    @Test
    void aRowTheEngineRefusesIsTheHostsInconsistentRunWithTheTradesName() {
        ExposureService es = mock(ExposureService.class);
        ExposureLoader loader = mock(ExposureLoader.class);
        when(es.loader()).thenReturn(loader);
        when(loader.latest()).thenReturn(NEWEST);
        Engines engines = mock(Engines.class);
        when(engines.running("ccr")).thenReturn(true);
        String why = "the trade T2 of the run XR-2: its vector at grid index 1 holds 1 values and the run's PATHS needs 2";
        when(engines.ask(org.mockito.ArgumentMatchers.<Principal>any(), eq("ccr"), any(), any(), any(), any()))
                .thenThrow(new com.ash.drishtiplatform.api.kernel.services.Kernel.Refused(409, "RSK-3105", why));
        ExposureEnginePath path = new ExposureEnginePath(provider(engines), new org.springframework.mock.env.MockEnvironment(), provider(es),
                provider(mock(ExposureViews.class)));
        assertThatThrownBy(() -> path.counterparties(null, NEWEST, new ExposureEnginePath.Measures(null, null)))
                .isInstanceOfSatisfying(com.ash.drishtiplatform.api.error.DrishtiException.class,
                        x -> assertThat(x.errorCode()).isEqualTo(com.ash.drishtiplatform.api.error.ErrorCode.EXPOSURE_INCONSISTENT_RUN))
                .hasMessageContaining("the exposure run of " + NEWEST + " is not loaded").hasMessageContaining(why);

        // a viewer with access levels is told that a row stops the date, not which: the trade may be another counterparty's
        ExposureAccess access = mock(ExposureAccess.class, org.mockito.Mockito.CALLS_REAL_METHODS);
        Principal alan = new Principal("alan", List.of("alfa"), null);
        org.springframework.test.util.ReflectionTestUtils.setField(access, "props", new ExposureConfiguration().exposureProperties(new org.springframework.mock.env.MockEnvironment()));
        var entitlements = mock(com.ash.drishtiplatform.framework.server.security.Entitlements.class);
        when(entitlements.mayOpen(any(), any())).thenReturn(true);
        when(entitlements.rowRule(any(), any())).thenReturn(java.util.Optional.empty());
        org.springframework.test.util.ReflectionTestUtils.setField(access, "entitlements", entitlements);
        org.mockito.Mockito.doReturn(Map.of("CP-ALFA", "trades")).when(access).levels(alan);
        when(es.access()).thenReturn(access);
        ExposureDate held = new ExposureDate(NEWEST, null, Map.of(), Map.of(), Map.of(), Map.of(), "v", null, 0, Map.of(), Map.of(), List.of());
        when(loader.reference(NEWEST)).thenReturn(new ExposureLoader.ExposureReference(held, "XR-2", null, Map.of(), Map.of(), Map.of(), Map.of(), Map.of()));
        assertThatThrownBy(() -> path.counterparties(alan, NEWEST, new ExposureEnginePath.Measures(null, null)))
                .isInstanceOfSatisfying(com.ash.drishtiplatform.api.error.DrishtiException.class,
                        x -> assertThat(x.errorCode()).isEqualTo(com.ash.drishtiplatform.api.error.ErrorCode.EXPOSURE_INCONSISTENT_RUN))
                .hasMessageContaining("the exposure run of " + NEWEST + " is not loaded").hasMessageNotContaining("T2");

        // and so for any other refusal of the date, the engine's and the server's own; one that names nothing keeps its words
        org.mockito.Mockito.reset(engines);
        when(engines.running("ccr")).thenReturn(true);
        when(engines.ask(org.mockito.ArgumentMatchers.<Principal>any(), eq("ccr"), any(), any(), any(), any()))
                .thenThrow(new com.ash.drishtiplatform.api.kernel.services.Kernel.Refused(503, "ENG-2010", "exposure-path could not be read: the trade T2"));
        ExposureEnginePath.Measures none = new ExposureEnginePath.Measures(null, null);
        assertThatThrownBy(() -> path.counterparties(null, NEWEST, none)).hasMessageContaining("T2");
        assertThatThrownBy(() -> path.counterparties(alan, NEWEST, none)).hasMessageContaining(NEWEST.toString()).hasMessageNotContaining("T2");
        for (var code : com.ash.drishtiplatform.api.error.ErrorCode.values()) {
            var e = new com.ash.drishtiplatform.api.error.DrishtiException(code, "words on T2");
            boolean kept = java.util.Set.of("ENTITY_NOT_FOUND", "FORBIDDEN", "BAD_REQUEST", "EXPOSURE_BAD_PARAMETER").contains(code.name());
            assertThat(access.told(alan, NEWEST, e).getMessage().contains("T2")).as(code.name()).isEqualTo(kept);
            assertThat(access.told(alan, NEWEST, e).errorCode()).isEqualTo(code);
            assertThat(access.told(null, NEWEST, e)).as("the server itself").isSameAs(e);
        }
        var room = new com.ash.drishtiplatform.framework.server.caches.RefusedForNow(com.ash.drishtiplatform.api.error.ErrorCode.EXPOSURE_CAPACITY, "words on T2", 42);
        assertThat(access.told(alan, NEWEST, room)).isInstanceOfSatisfying(com.ash.drishtiplatform.framework.server.caches.RefusedForNow.class,
                x -> assertThat(x.retryAfterSeconds()).isEqualTo(42)).hasMessageNotContaining("T2");

        // the status' list of refused dates too
        ExposureService listed = mock(ExposureService.class, org.mockito.Mockito.CALLS_REAL_METHODS);
        org.springframework.test.util.ReflectionTestUtils.setField(listed, "access", access);
        List<Map<String, Object>> rows = List.of(Map.of("businessDate", NEWEST.toString(), "refused", "words on T2"), Map.of("businessDate", "2026-01-02", "trades", 3));
        assertThat(listed.nameless(alan, rows).toString()).doesNotContain("T2").contains(NEWEST.toString(), "trades=3");
        Principal rita = new Principal("rita", List.of("risk"), null);
        org.mockito.Mockito.doReturn(Map.of()).when(access).levels(rita);
        assertThat(listed.nameless(rita, rows)).isEqualTo(rows);
    }
}
