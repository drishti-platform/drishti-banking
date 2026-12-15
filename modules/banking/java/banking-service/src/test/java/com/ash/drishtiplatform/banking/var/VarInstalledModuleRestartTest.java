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

import com.ash.drishtiplatform.framework.module.runtime.FirstParty;
import com.ash.drishtiplatform.framework.module.runtime.ModulePack;
import com.ash.drishtiplatform.framework.testkit.ModuleFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The daily-loads rehearsal's release blocker: the banking module INSTALLED from its {@code .dmod} must serve VaR from its packs' connector
 * templates at every start. The package once dropped the packs' {@code connectors:} section, and the server writes no connector file
 * (KERNEL_AND_MODULES.md section 18.5), so after the first restart risk-store, var-engine, var-positions, var-system-baskets, var-results and
 * mr-derived were gone and VaR answered 404 DRS-1001. Here the package is made by the same packer and holds every template, and the product's
 * first-party list (which the install writes beside the packages) vouches for it. A server that starts the package cannot run in this test's
 * JVM: banking's own classes and connector plugins are on its class path, and the kernel refuses a module whose connector type is already
 * installed; the running installed module, restarted over the same folders, is proved by the packaged-server tests of tests/it.
 */
@Tag("module")
@Tag("module-banking")
class VarInstalledModuleRestartTest {

    static final List<String> MARKET_RISK = List.of("risk-store", "var-engine", "var-positions", "var-system-baskets", "var-results", "mr-derived");

    @TempDir
    Path work;

    @Test
    void theInstalledModuleKeepsTheConnectorTemplatesOfItsPacksAndTheKernelTakesItAsFirstParty() throws Exception {
        Path repo = TestDataBook.root();
        Path source = repo.resolve("modules/banking");
        List<String> jars = new java.util.ArrayList<>();
        new com.fasterxml.jackson.databind.ObjectMapper(new com.fasterxml.jackson.dataformat.yaml.YAMLFactory())
                .readTree(source.resolve("module.yaml").toFile()).path("java").path("jars").forEach(j -> jars.add(j.asText()));
        assertThat(jars).as("module.yaml java.jars").contains("drishti-banking.jar", "drishti-compute-banking.jar", "risk-quant.jar");
        Path modules = install(source, work, jars.toArray(String[]::new));
        Path dmod;   // the package carries the module's version (module.yaml), not a literal here
        try (java.util.stream.Stream<Path> s = java.nio.file.Files.list(modules)) {
            dmod = s.filter(x -> x.getFileName().toString().matches("banking-[0-9][^/]*\\.dmod")).findFirst().orElse(modules.resolve("banking.dmod"));
        }
        assertThat(dmod).isRegularFile();

        // the package's market-risk pack still holds every connector template the VaR needs (the once-dropped connectors: section)
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(dmod.toFile())) {
            java.util.zip.ZipEntry pack = z.getEntry("packs/market-risk/pack.yaml");
            assertThat(pack).as("packs/market-risk/pack.yaml in the package").isNotNull();
            JsonNode connectors = new com.fasterxml.jackson.databind.ObjectMapper(new com.fasterxml.jackson.dataformat.yaml.YAMLFactory())
                    .readTree(z.getInputStream(pack)).path("connectors");
            List<String> names = new java.util.ArrayList<>();
            connectors.fieldNames().forEachRemaining(names::add);
            assertThat(names).containsAll(MARKET_RISK);
        }

        // and a kernel with the product's first-party list (the install writes it: module first-party) takes it as first-party, with its allowance;
        // a package alone is a third-party module and may use only the kernel API (DRS-1025). The running installed module is proved by the
        // packaged-server tests of tests/it (a server whose class path holds no banking class: PreparedDateTest restarts one over the same folders)
        Path list = ModulePack.firstParty(modules, null);
        assertThat(FirstParty.read(list).ids()).contains("banking");
    }

    /**
     * The module packed by the one packer (ModulePack) and dropped into a modules folder: {@code <modules>/banking-1.0.0.dmod}. Its
     * jars are stand-ins: the test's server has banking's classes already.
     */
    static Path install(Path source, Path work, String... jarNames) throws Exception {
        Path jars = Files.createDirectories(work.resolve("jars"));
        List<Path> stand = new java.util.ArrayList<>();
        for (String name : jarNames) {
            stand.add(jar(jars.resolve(name)));
        }
        Path dmod = ModuleFixtures.pack(source, stand, work.resolve("dist"), "test-kernel-build");
        Path modules = Files.createDirectories(work.resolve("modules"));
        Files.copy(dmod, modules.resolve(dmod.getFileName()));
        return modules;
    }

    private static Path jar(Path file) throws Exception {
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(file))) {
            out.putNextEntry(new java.util.jar.JarEntry("META-INF/"));
            out.closeEntry();
        }
        return file;
    }
}
