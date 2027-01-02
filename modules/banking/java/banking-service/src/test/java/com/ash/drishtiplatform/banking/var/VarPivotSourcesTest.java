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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ash.drishtiplatform.api.analytics.preview.Viewer;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.framework.server.security.Entitlements;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The VaR source is offered only to a person who may see VaR: anyone else's pivot field list has no VaR source, as on a server without it. */
@Tag("module")
@Tag("module-banking")
class VarPivotSourcesTest {

    static final Principal INSIDER = new Principal("insider", List.of());
    static final Principal OUTSIDER = new Principal("outsider", List.of());

    static VarPivotProvider provider() {
        VarProperties props = VarAccessViewsTest.props(null);
        Entitlements entitlements = mock(Entitlements.class);
        when(entitlements.mayOpen(any(), anyString())).thenAnswer(i -> ((Principal) i.getArgument(0)).user().equals(INSIDER.user())
                || !props.kinds().vector().equals(i.getArgument(1)));
        VarService svc = mock(VarService.class);
        when(svc.access()).thenReturn(new VarAccess(props, entitlements, () -> false));
        return new VarPivotProvider(svc);
    }

    @Test
    void onlyAPersonWhoMaySeeVarIsOfferedItsSource() {
        VarPivotProvider var = provider();
        assertThat(var.sources(new Viewer(INSIDER.user(), INSIDER))).containsKey(VarPivotProvider.SOURCE);
        assertThat(var.sources(new Viewer(OUTSIDER.user(), OUTSIDER))).as("as on a server without VaR").isEmpty();
        assertThat(var.sources(new Viewer("nobody", null))).as("nobody signed in").isEmpty();
    }
}
