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

import com.ash.drishtiplatform.framework.compute.worker.ReadOnly;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Closing an own server leaves nothing under its folder read-only. */
class PackagedServerCloseTest {

    @Test
    void closeGivesWritePermissionBackUnderTheWorkFolder(@TempDir Path work) throws Exception {
        Path code = Files.createDirectories(work.resolve("data/engines/work/engine/code/pkg"));
        Files.writeString(code.resolve("Module.class"), "code");
        ReadOnly.apply(work.resolve("data/engines/work/engine/code"));
        Process ended = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-version")
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();

        new PackagedServer(work, ended, 1, null).close();

        try (Stream<Path> tree = Files.walk(work)) {
            assertThat(tree.filter(p -> !p.toFile().canWrite() || !Files.isWritable(p)).toList()).isEmpty();
        }
    }
}
