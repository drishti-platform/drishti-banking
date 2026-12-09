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
package com.ash.drishtiplatform.banking.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Banking holds no package of the framework (i10 design section 4, "Six Banking tests"): an application reaches the framework through HTTP
 * or the kernel API, never from inside its packages, so package-private code is not part of what a test may touch. The one exception is
 * PythonBiTest, which follows BI out of the kernel in W6; the ratchet falls to 0 then and is never raised.
 */
@Tag("module")
@Tag("module-banking")
class NoFrameworkPackageGuardTest {

    /** The files still declaring a {@code com.ash.drishtiplatform.framework.*} package (the count only falls: lower it, never raise it). */
    static final int MAX_LEFT = 1;
    /** The single allowed file, until BI leaves the kernel (W6). */
    static final List<String> ALLOWED = List.of("PythonBiTest.java");
    static final String DECLARATION = "package com.ash.drishtiplatform.framework";

    @Test
    void bankingDeclaresNoFrameworkPackageButTheRatchet() throws IOException {
        List<String> left = new java.util.ArrayList<>();
        Path root = PackagedServer.REPO;
        try (Stream<Path> files = Files.walk(root)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).filter(p -> !p.toString().contains("/target/")).toList()) {
                boolean declares = Files.readAllLines(f).stream().anyMatch(l -> l.startsWith(DECLARATION + ".") || l.startsWith(DECLARATION + ";"));
                if (declares) {
                    left.add(root.relativize(f).toString());
                }
            }
        }
        assertThat(left.size()).as("framework packages held by Banking (only falls from %s): %s", MAX_LEFT, left).isLessThanOrEqualTo(MAX_LEFT);
        assertThat(left).allMatch(p -> ALLOWED.stream().anyMatch(p::endsWith));
    }
}
