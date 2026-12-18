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
import static org.mockito.Mockito.mock;

import com.ash.drishtiplatform.api.hot.HotScope;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.banking.hot.TestReaderScope;
import com.ash.drishtiplatform.framework.server.approvals.ApprovalProperties;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * i12 H8-4 gate: the approval sources are driven from a bare thread with strict reader scopes on ({@link TestReaderScope.Off}): they read run
 * records and proposals, never a hot book, so no read is refused and none is counted unscoped.
 */
@Tag("module")
@Tag("module-banking")
@TestReaderScope.Off
class ApprovalSourcesBareThreadTest {

    @Test
    @SuppressWarnings("unchecked")
    void theApprovalSourcesAskedFromABareThreadReadNoHotBook() {
        assertThat(HotScope.strict()).isTrue();
        Principal rita = new Principal("rita", List.of("risk"), null);
        ObjectProvider<VarRegulatory> regulatory = mock(ObjectProvider.class);
        ObjectProvider<VarService> var = mock(ObjectProvider.class);
        ObjectProvider<VarStressWindowController> windows = mock(ObjectProvider.class);
        long before = HotScope.unscopedReads();
        assertThat(new VarReportApprovals(regulatory, var, new ApprovalProperties(null, null, null, null, null)).items(rita, 10)).isEmpty();
        assertThat(new StressWindowApprovals(windows).items(rita, 10)).isEmpty();
        assertThat(HotScope.unscopedReads()).isEqualTo(before);
    }
}
