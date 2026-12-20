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

import com.ash.drishtiplatform.lake.tck.TestRoots;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** What the server takes from the market-risk engine's file. */
@Tag("module")
@Tag("module-banking")
class VarEngineSettingsTest {

    /** {@link VarAccess#everyRow} looks at the row rules of every kind the engine's file names. */
    @Test
    void everyKindTheEngineReadsIsLookedAtForARowRule() throws Exception {
        String file = Files.readString(Path.of(TestRoots.module()).resolve("../../engines/market-risk.yaml").normalize());
        Matcher m = Pattern.compile("^        ([a-z-]+): \\{ kinds: \\[ ([a-z-]+|\"[^\"]*\") ]", Pattern.MULTILINE).matcher(file);
        List<String> looked = new VarAccess(site2(), null, () -> true).engineKinds();
        int n = 0;
        while (m.find()) {
            n++;
            assertThat(looked).as(m.group(1)).contains(m.group(2).startsWith("\"") ? "var-official" : m.group(2));
        }
        assertThat(n).as("the inputs of engines/market-risk.yaml").isEqualTo(9);
    }

    /** Whether a person may open the vectors is asked in one place, {@link VarAccess}. */
    @Test
    void oneClassAsksWhoMayOpenTheVectors() throws Exception {
        List<String> asks = new java.util.ArrayList<>();
        try (var files = Files.list(Path.of(TestRoots.module()).resolve("src/main/java/com/ash/drishtiplatform/banking/var"))) {
            for (Path f : files.filter(x -> x.toString().endsWith(".java")).toList()) {
                if (Pattern.compile("\\b(mayOpen|requireOpen)\\w*\\(").matcher(Files.readString(f)).find()) {
                    asks.add(f.getFileName().toString());
                }
            }
        }
        assertThat(asks).containsExactly("VarAccess.java");
    }

    private static VarProperties site2() {
        return new VarConfiguration().varProperties(new MockEnvironment());
    }
}
