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

import com.ash.drishtiplatform.banking.compute.var.PositionRules;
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

    private static java.util.Map<?, ?> shipped() throws Exception {
        Object at = new org.yaml.snakeyaml.Yaml().load(Files.readString(Path.of(TestRoots.module()).resolve("../../engines/market-risk.yaml").normalize()));
        for (String k : List.of("drishti", "engines", "market-risk", "options")) {
            at = ((java.util.Map<?, ?>) at).get(k);
        }
        return (java.util.Map<?, ?>) at;
    }

    private static PositionRules live(String... statuses) {
        return new PositionRules(List.of(statuses), List.of());
    }

    /** The trades that count are the same on both routes: the lists as sets, whichever file names one. */
    @Test
    void theLiveStatusesOfBothFilesAreCompared() throws Exception {
        assertThat(VarConfiguration.otherStatuses(live("AMENDED", "new", "VALIDATED"), shipped())).as("equal").isNull();
        assertThat(VarConfiguration.otherStatuses(live("NEW", "VALIDATED"), shipped())).as("different")
                .contains("drishti.var.positions.live-statuses (config/engines/var.yaml").contains("is [NEW, VALIDATED]").contains("[AMENDED, NEW, VALIDATED]")
                .contains("options.live-statuses in config/engines/market-risk.yaml").contains("in both files");
        assertThat(VarConfiguration.otherStatuses(live("NEW", "BOOKED"), java.util.Map.of("live-statuses", List.of("BOOKED", "NEW")))).as("a site's own in both").isNull();
        assertThat(VarConfiguration.otherStatuses(live("NEW"), java.util.Map.of())).as("only in Banking's: the engine's default").contains("is [NEW]");
        assertThat(VarConfiguration.otherStatuses(PositionRules.defaults(), java.util.Map.of("live-statuses", List.of("NEW")))).as("only in the engine's").contains("statuses [NEW]");
        assertThat(VarConfiguration.otherStatuses(PositionRules.defaults(), java.util.Map.of())).as("in neither").isNull();
    }

    private static Hierarchies own(String id, String levels, String names) {
        return Hierarchies.parse(java.util.Map.of(id, java.util.Map.of("levels", levels, "level-names", names)), "a test");
    }

    /** One level name is one column on both routes; a level or a hierarchy that one file has alone is not compared. */
    @Test
    void aLevelNameOfBothFilesIsOneColumn() throws Exception {
        assertThat(VarConfiguration.otherLevel(own("MGMT", "DIVISION > DESK > TT_BOOK", "division > desk > book"), shipped())).as("equal").isNull();
        assertThat(VarConfiguration.otherLevel(own("MGMT", "DESK > TT_BOOK", "desk > book"), shipped())).as("fewer levels").isNull();
        assertThat(VarConfiguration.otherLevel(own("MGMT", "DIVISION > TRADING_UNIT > TT_BOOK", "division > desk > book"), shipped())).as("different")
                .contains("the level desk of the hierarchy MGMT").contains("is TRADING_UNIT").contains("reads DESK").contains("options.hierarchies in config/engines/market-risk.yaml")
                .contains("in both files");
        assertThat(VarConfiguration.otherLevel(own("REGION", "REGION > TRADING_UNIT", "region > desk"), shipped())).as("a hierarchy only Banking has").isNull();
        assertThat(VarConfiguration.otherLevel(Hierarchies.none(), shipped())).as("hierarchies only the engine has").isNull();
        assertThat(VarConfiguration.otherLevel(own("MGMT", "DESK", "desk"), java.util.Map.of())).as("none in the engine's file").isNull();
    }

    private static VarProperties site2() {
        return new VarConfiguration().varProperties(new MockEnvironment());
    }
}
