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
package com.ash.drishtiplatform.banking;

import com.ash.drishtiplatform.framework.server.DrishtiApplication;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Import;

/**
 * The server the in-process tests of this module start (a {@code @SpringBootTest} under {@code com.ash.drishtiplatform.banking} finds it by its package):
 * the framework's whole application, its modules loaded by the module host from the packaged {@code .dmod} files in {@code drishti.modules.home}
 * (banking, its trading systems, rupaka and the framework's stock modules), as a server loads them.
 */
@SpringBootConfiguration
@Import(DrishtiApplication.class)
public class BankingItTestServer {
}
