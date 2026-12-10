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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Banking's own Sutras and pack tests through the framework's headless {@code sutra} command, run as a real process of the install's exec jar over the modules'
 * packages (no server, no port): {@code sutra lint} over the trading systems' packs (each pack's fragments under its own namespace: {@code trading/events@1}) and
 * the banking packs, {@code sutra test} over every pack of this application that has a {@code tests/} folder and over its Rachana examples. (The command's own
 * behaviour, exit codes, JUnit XML and snapshots, is the framework's SutraCliTest.)
 */
@Tag("module")
@Tag("module-banking")
class PackSutrasCliTest {

    private static final Path REPO = PackagedServer.REPO;

    private static Path base() throws IOException {
        return Files.createDirectories(Path.of(System.getProperty("drishti.test.dir", System.getProperty("java.io.tmpdir"))));
    }

    private record Run(int code, String out, String err) {}

    private static Run sutra(String... args) throws IOException, InterruptedException {
        Path work = Files.createTempDirectory(base(), "sutra-cli-");
        Path out = work.resolve("out.txt");
        Path err = work.resolve("err.txt");
        List<String> cmd = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Xmx2g",
                "-Ddrishti.home=" + PackagedServer.FW, "-Ddrishti.modules.home=" + System.getProperty("drishti.modules.home"), "-Ddrishti.data.dir=" + work.resolve("data"),
                "-jar", PackagedServer.execJar().toString(), "sutra"));
        cmd.addAll(List.of(args));
        Process p = new ProcessBuilder(cmd).directory(work.toFile()).redirectOutput(out.toFile()).redirectError(err.toFile()).start();
        if (!p.waitFor(10, TimeUnit.MINUTES)) {
            p.destroyForcibly().waitFor();
            throw new IllegalStateException("the sutra command did not end in 10 minutes: " + String.join(" ", args));
        }
        return new Run(p.exitValue(), Files.readString(out, StandardCharsets.UTF_8), Files.readString(err, StandardCharsets.UTF_8));
    }

    @Test
    void lintOverThePacksRootsResolvesPackQualifiedFragmentsAndFindsNoProblem() throws Exception {
        Run all = sutra("lint", REPO.resolve("modules/trading_systems/packs").toString(), REPO.resolve("modules/banking/packs").toString());
        assertThat(all.code()).as(all.err().lines().filter(l -> !l.contains(" WARN ")).limit(40).toList().toString()).isZero();
        assertThat(all.out()).contains("murex/sutras/infl-linked-bond.v1.sutra.yaml").doesNotContain("PROBLEM ");
        assertThat(all.out().lines().filter(l -> (l.startsWith("ok") || l.startsWith("PROBLEM")) && l.contains("/tests/")).toList()).as("a Sutra listed from a pack's tests/ folder").isEmpty();
    }

    @Test
    void sutraTestPassesOverEveryPackWithATestsFolderAndTheExamples() throws Exception {
        List<String> targets = new ArrayList<>();
        for (String root : List.of("modules/trading_systems/packs", "modules/banking/packs")) {
            try (Stream<Path> packs = Files.list(REPO.resolve(root))) {
                packs.filter(p -> Files.isDirectory(p.resolve("tests"))).sorted().forEach(p -> targets.add(p.toString()));
            }
        }
        assertThat(targets).as("packs with a tests/ folder").hasSizeGreaterThanOrEqualTo(2);
        targets.add(REPO.resolve("modules/banking/examples/rachana").toString());
        Path xml = Files.createTempFile(base(), "banking-sutra-test", ".xml");
        List<String> args = new ArrayList<>(List.of("test"));
        args.addAll(targets);
        args.addAll(List.of("--junit", xml.toString()));
        Run r = sutra(args.toArray(String[]::new));
        assertThat(r.code()).as(r.err() + r.out()).isZero();
        assertThat(Files.readString(xml)).doesNotContain("<failure");
    }
}
