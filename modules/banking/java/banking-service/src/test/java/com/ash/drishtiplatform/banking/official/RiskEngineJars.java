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
package com.ash.drishtiplatform.banking.official;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** Drishti Risk's engine JARs for the tests that run the real engine in the server: those of the built checkout {@code DRISHTI_RISK_HOME} names. */
public final class RiskEngineJars {

    private RiskEngineJars() {
    }

    /** A folder that holds the JAR of one engine ({@code market} or {@code ccr}) alone; the test fails when it is not built. */
    public static Path folder(String engine) throws IOException {
        String home = System.getenv("DRISHTI_RISK_HOME");
        Path target = Path.of(home == null || home.isBlank() ? "." : home, "java", "risk-engine-" + engine, "target");
        List<Path> jars = List.of();
        if (Files.isDirectory(target)) {
            try (Stream<Path> s = Files.list(target)) {
                jars = s.filter(p -> p.getFileName().toString().matches("drishti-risk-" + engine + "-.*\\.jar")).toList();
            }
        }
        if (jars.size() != 1) {
            throw new IllegalStateException("one drishti-risk-" + engine + " JAR is needed in " + target + " and there are " + jars.size()
                    + ": name a built drishti-risk checkout with DRISHTI_RISK_HOME (cd java; ./mvnw package)");
        }
        Path folder = Files.createTempDirectory(Files.createDirectories(Path.of("target").toAbsolutePath()), "engines-" + engine + "-");
        Files.copy(jars.get(0), folder.resolve(jars.get(0).getFileName()));
        return folder;
    }
}
