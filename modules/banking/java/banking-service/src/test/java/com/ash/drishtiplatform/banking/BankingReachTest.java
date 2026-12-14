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

import com.ash.drishtiplatform.lake.tck.TestRoots;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Banking's sources build as their own unit (modules/banking, KERNEL_AND_MODULES.md section 8.10) against the kernel API and a recorded
 * list of the kernel internals they still reach: {@code modules/banking/java/kernel-internals.txt}, one package per line. The list stays true
 * both ways: a package banking starts to reach must be added on purpose (in review), and a package it no longer reaches must be removed
 * (the list only shrinks towards the kernel API alone, which banking needs to become a {@code .dmod} that passes conformance check C1).
 */
@Tag("module")
@Tag("module-banking")
class BankingReachTest {

    private static final Path BANKING = Path.of(TestRoots.module(), "..").toAbsolutePath().normalize();
    private static final Pattern REF = Pattern.compile("\\bcom\\.ash\\.drishtiplatform\\.((?:[a-z0-9_]+\\.)*[a-z0-9_]+)\\.[A-Z]");

    @Test
    void theKernelInternalsBankingReachesAreExactlyTheRecordedList() throws IOException {
        Set<String> reached = new TreeSet<>();
        for (String part : new String[] {"banking-compute", "banking-service"}) {
            try (Stream<Path> files = Files.walk(BANKING.resolve(part).resolve("src/main/java"))) {
                for (Path f : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".java"))::iterator) {
                    for (String line : Files.readAllLines(f)) {
                        String t = line.trim();
                        if (t.startsWith("*") || t.startsWith("/*") || t.startsWith("//")) {
                            continue;                                       // Javadoc and comments name classes without reaching them
                        }
                        Matcher m = REF.matcher(line);
                        while (m.find()) {
                            String pkg = "com.ash.drishtiplatform." + m.group(1);
                            // the kernel API (drishti-kernel-api and drishti-api: ModuleClassLoader.KERNEL_API) is every module's to use, banking's own
                            // packages are its own, and the libraries of the platform's other repositories (tools, rachana, lake, math: the kernel gives it to every module) are not kernel internals;
                            // neither is Drishti Quant, the calculation library of Drishti Risk's risk-quant jar (VaR, exposure, FRTB-SA, SIMM): banking uses it as a
                            // library, exact-pinned and carried in its .dmod (apps may use Drishti artifacts), named here so no other risk package slips in
                            if (!pkg.equals("com.ash.drishtiplatform.api") && !pkg.startsWith("com.ash.drishtiplatform.api.")
                                    && !pkg.startsWith("com.ash.drishtiplatform.banking") && !pkg.startsWith("com.ash.drishtiplatform.tools.")
                                    && !pkg.startsWith("com.ash.drishtiplatform.rachana.") && !pkg.startsWith("com.ash.drishtiplatform.lake.")
                                    && !pkg.startsWith("com.ash.drishtiplatform.math.")
                                    && !pkg.equals("com.ash.drishtiplatform.quant") && !pkg.startsWith("com.ash.drishtiplatform.quant.")) {
                                reached.add(pkg);
                            }
                        }
                    }
                }
            }
        }
        Set<String> recorded = new TreeSet<>();
        for (String line : Files.readAllLines(BANKING.resolve("kernel-internals.txt"))) {
            assertThat(line).as("the kernel's libraries reach every module through its class loader: no \"# library\" line in "
                    + "kernel-internals.txt").doesNotContain("# library");
            // a "# bytecode" line is for the package's allowance (what the compiled classes reach), not the sources
            if (!line.isBlank() && !line.startsWith("#") && !line.contains("#")) {
                recorded.add(line.trim());
            }
        }
        Set<String> added = new TreeSet<>(reached);
        added.removeAll(recorded);
        Set<String> gone = new TreeSet<>(recorded);
        gone.removeAll(reached);
        assertThat(added).as("banking reaches kernel internals that are not in modules/banking/java/kernel-internals.txt: use the kernel API "
                + "(drishti-kernel-api) instead, or add the package to the list on purpose").isEmpty();
        assertThat(gone).as("banking no longer reaches these packages: remove them from modules/banking/java/kernel-internals.txt "
                + "(the list only shrinks)").isEmpty();
    }
}
