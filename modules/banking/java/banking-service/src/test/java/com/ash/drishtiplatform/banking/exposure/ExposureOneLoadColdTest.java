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

import com.ash.drishtiplatform.api.hot.HotScope;
import com.ash.drishtiplatform.api.kernel.hot.HotFilter;
import com.ash.drishtiplatform.framework.server.hot.HotMemoryConfiguration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** {@link ExposureOneLoadTest} with the hot memory switched off ({@code drishti.hot.enabled=false}): exposure answers the same way, and its book is kept only while it is open. */
@Tag("module")
@Tag("module-banking")
@TestPropertySource(properties = "drishti.hot.enabled=false")
class ExposureOneLoadColdTest extends ExposureOneLoadTest {

    @Autowired HotMemoryConfiguration.HotNode hot;

    @Test
    void theBookGoesWithItsDate() throws Exception {
        Thread reader = Thread.ofPlatform().start(() -> {                       // a request of its own: it leaves the book when it ends
            try (HotScope scope = HotScope.open("a request")) {
                service.date(day);
            }
        });
        reader.join();
        assertThat(hot.service().status(HotFilter.ALL).entries()).isNotEmpty();
        service.reload();
        assertThat(hot.service().status(HotFilter.ALL).entries()).as("nothing is kept once the date is dropped").isEmpty();
        assertThat(service.date(day).date()).isEqualTo(day);
    }
}
