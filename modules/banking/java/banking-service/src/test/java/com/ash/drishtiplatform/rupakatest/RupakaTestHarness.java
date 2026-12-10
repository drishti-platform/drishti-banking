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
package com.ash.drishtiplatform.rupakatest;

import com.ash.drishtiplatform.banking.BankingTestHarness;

import com.ash.drishtiplatform.api.kernel.services.ModuleExecutors;
import com.ash.drishtiplatform.framework.server.modules.ConditionalOnModule;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Rupaka (which banking requires) in the test server's context, only while the site's switch says it is on, as the module host loads it; and the executors it
 * takes from the module host (named apart from banking: a banking-off test scans the banking package for beans).
 * The executors rupaka takes from the module host, for the tests that serve rupaka while the banking module is off (the module-off
 * tests, a distribution without banking). While banking is on, its harness's executors serve both: one bean of the type, as the in-process server has.
 */
@AutoConfiguration(after = BankingTestHarness.class)
@ConditionalOnModule("rupaka")
@Import(com.ash.drishtiplatform.rupaka.RupakaAutoConfiguration.class)
public class RupakaTestHarness {

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean(ModuleExecutors.class)
    com.ash.drishtiplatform.framework.server.modules.host.ModuleExecutorsImpl rupakaTestExecutors() {
        return new com.ash.drishtiplatform.framework.server.modules.host.ModuleExecutorsImpl("rupaka");
    }
}
