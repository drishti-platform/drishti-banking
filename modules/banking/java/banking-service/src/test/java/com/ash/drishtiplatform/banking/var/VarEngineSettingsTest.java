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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.ColumnSet;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** What the server hands the market-risk engine, and what it reads before it takes the engine's answer. */
@Tag("module")
@Tag("module-banking")
class VarEngineSettingsTest {

    private static MockEnvironment site(String... settings) {
        MockEnvironment env = new MockEnvironment();
        for (int i = 0; i < settings.length; i += 2) {
            env.setProperty(settings[i], settings[i + 1]);
        }
        new VarConfiguration().varProperties(env);
        return env;
    }

    private static final String RANK = "drishti.module.banking.var.rank-rule";
    private static final String WINDOW = "drishti.var.component-window";

    @Test
    void theEngineGetsTheSitesSettingsInItsOwnWords() {
        for (String[] w : new String[][] {{"kth-worst", "kth-worst"}, {"KTH-WORST", "kth-worst"}, {"interp", "interpolated"}, {"Interpolated", "interpolated"},
                {"INTERPOLATION", "interpolated"}}) {
            assertThat(site(RANK, w[0]).getProperty("drishti.banking.market-risk.rank-rule")).as(w[0]).isEqualTo(w[1]);
        }
        assertThat(site().getProperty("drishti.banking.market-risk.rank-rule")).isEqualTo("kth-worst");
        assertThat(site(WINDOW, "0").getProperty("drishti.banking.market-risk.component-window")).as("0 is the server's default").isEqualTo("5");
        assertThat(site(WINDOW, "50", VarEnginePath.SETTING, "engine").getProperty("drishti.banking.market-risk.component-window")).isEqualTo("50");
        assertThat(site("drishti.var.component-scale-to-var", "false").getProperty("drishti.banking.market-risk.scale-to-var")).isEqualTo("false");
    }

    @Test
    void whatTheEngineCannotHonourStopsTheStart() {
        assertThatThrownBy(() -> site(RANK, "median")).rootCause().hasMessageContaining(RANK).hasMessageContaining("median");
        assertThatThrownBy(() -> site(WINDOW, "51", VarEnginePath.SETTING, "engine")).hasMessageContaining(WINDOW + " is 51").hasMessageContaining("50");
        assertThatThrownBy(() -> site(WINDOW, "51", VarEnginePath.CONSUMERS_SETTING, "engine")).hasMessageContaining(WINDOW + " is 51");
        assertThat(site(WINDOW, "51").getProperty(WINDOW)).as("the server's own route takes it").isEqualTo("51");
    }

    /** {@link VarAccess#everyRow} looks at the row rules of every kind the engine's file names. */
    @Test
    void everyKindTheEngineReadsIsLookedAtForARowRule() throws Exception {
        String file = Files.readString(Path.of(TestRoots.module()).resolve("../../engines/market-risk.yaml").normalize());
        Matcher m = Pattern.compile("^        ([a-z-]+): \\{ kinds: \\[ ([a-z-]+|\"[^\"]*\") ]", Pattern.MULTILINE).matcher(file);
        List<String> looked = new VarAccess(site2(), null).engineKinds();
        int n = 0;
        while (m.find()) {
            n++;
            assertThat(looked).as(m.group(1)).contains(m.group(2).startsWith("\"") ? "var-official" : m.group(2));
        }
        assertThat(n).as("the inputs of engines/market-risk.yaml").isEqualTo(9);
    }

    private static VarProperties site2() {
        return new VarConfiguration().varProperties(new MockEnvironment());
    }

    private static ColumnSet runs(String incomplete, String... runKinds) {
        return new ColumnSet(new String[runKinds.length], Map.of(), Map.of("RUN_KIND", runKinds), null, incomplete);
    }

    /** "No update" is said only of rows that were all read. */
    @Test
    void aLookThatCouldNotReadSaysSo() {
        assertThat(VarEngineAsk.updates(null)).as("failed, or took too long").isEqualTo(VarEngineAsk.Updates.UNREAD);
        assertThat(VarEngineAsk.updates(runs("2 unreadable lines", "FULL"))).isEqualTo(VarEngineAsk.Updates.UNREAD);
        assertThat(VarEngineAsk.updates(runs("2 unreadable lines", "FULL", "INTRADAY"))).isEqualTo(VarEngineAsk.Updates.SOME);
        assertThat(VarEngineAsk.updates(new ColumnSet(new String[1], Map.of(), Map.of(), null))).as("without the column").isEqualTo(VarEngineAsk.Updates.UNREAD);
        assertThat(VarEngineAsk.updates(runs(null, "FULL", null))).isEqualTo(VarEngineAsk.Updates.NONE);
        assertThat(VarEngineAsk.updates(runs(null))).isEqualTo(VarEngineAsk.Updates.NONE);
    }
}
