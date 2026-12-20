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
package com.ash.drishtiplatform.banking.hot;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.env.MockEnvironment;

/** The old tier folder is tidied once, and only there: this code deletes files, so every case says what stays. */
@Tag("module")
@Tag("module-banking")
@ExtendWith(OutputCaptureExtension.class)
class OldHotFolderTest {

    static final String KEY = "drishti.var.tier.dir";
    static final String VARIABLE = "DRISHTI_VAR_HOT_DIR";

    @TempDir
    Path dir;

    private int tidy(MockEnvironment env, Path hotRoot) {
        return OldHotFolder.tidy(env, KEY, VARIABLE, "var/hot", hotRoot, List.of(".vhot", ".part"));
    }

    private static Path file(Path p) throws IOException {
        Files.createDirectories(p.getParent());
        return Files.writeString(p, "x");
    }

    @Test
    void theDataFolderOfASitesYamlIsTheOneThatIsTidied() throws Exception {
        Path mine = file(dir.resolve("site/var/hot/2026-09-30/a.vhot"));
        Path processes = file(dir.resolve("install/var/hot/2026-09-30/b.vhot"));
        String before = System.getProperty("drishti.data.dir");
        System.setProperty("drishti.data.dir", dir.resolve("install").toString());       // the process's own data folder: another node's
        try {
            assertThat(tidy(new MockEnvironment().withProperty("drishti.data.dir", dir.resolve("site").toString()), dir.resolve("site/hot"))).isEqualTo(1);
        } finally {
            if (before == null) {
                System.clearProperty("drishti.data.dir");
            } else {
                System.setProperty("drishti.data.dir", before);
            }
        }
        assertThat(mine).doesNotExist();
        assertThat(dir.resolve("site/var/hot")).as("empty folders go with their files").doesNotExist();
        assertThat(processes).as("the process's default data folder is not this server's").exists();
    }

    @Test
    void onlyTheOldTiersFilesInThatFolderGo() throws Exception {
        MockEnvironment env = new MockEnvironment().withProperty("drishti.data.dir", dir.resolve("data").toString());
        file(dir.resolve("data/var/hot/2026-09-30/a.vhot"));
        file(dir.resolve("data/var/hot/2026-09-30/EUR/b.part"));
        List<Path> stay = List.of(file(dir.resolve("data/var/hot/2026-09-30/notes.txt")), file(dir.resolve("data/var/other/c.vhot")), file(dir.resolve("data/d.vhot")),
                file(dir.resolve("data/hot/banking/var/2026-09-30/DRSHVAR1-1.vhot")), file(dir.resolve("outside/e.vhot")));
        Files.createSymbolicLink(dir.resolve("data/var/hot/link"), dir.resolve("outside"));
        Files.createSymbolicLink(dir.resolve("data/var/hot/link.vhot"), dir.resolve("outside/e.vhot"));
        assertThat(tidy(env, dir.resolve("data/hot"))).isEqualTo(2);
        assertThat(stay).allSatisfy(p -> assertThat(p).exists());
        assertThat(dir.resolve("data/var/hot/2026-09-30/EUR")).doesNotExist();
    }

    @Test
    void anOldFolderThatIsALinkOutOfTheDataFolderIsLeftAsItIs() throws Exception {
        Path other = file(dir.resolve("outside/2026-09-30/a.vhot"));
        Files.createDirectories(dir.resolve("data/var"));
        Files.createSymbolicLink(dir.resolve("data/var/hot"), dir.resolve("outside"));
        assertThat(tidy(new MockEnvironment().withProperty("drishti.data.dir", dir.resolve("data").toString()), dir.resolve("data/hot"))).isZero();
        assertThat(other).exists();
    }

    @Test
    void aFolderTheSiteNamedIsLeftAsItIsAndSaid(CapturedOutput out) throws Exception {
        Path named = file(dir.resolve("elsewhere/2026-09-30/a.vhot"));
        Path dflt = file(dir.resolve("data/var/hot/2026-09-30/b.vhot"));
        for (String by : List.of(KEY, VARIABLE)) {
            MockEnvironment env = new MockEnvironment().withProperty("drishti.data.dir", dir.resolve("data").toString()).withProperty(by, dir.resolve("elsewhere").toString());
            assertThat(tidy(env, dir.resolve("data/hot"))).isZero();
        }
        assertThat(named).exists();
        assertThat(dflt).exists();
        assertThat(out.getAll().lines().filter(l -> l.contains("can be removed by hand")).toList()).as("one line each time").hasSize(2)
                .allSatisfy(l -> assertThat(l).contains(dir.resolve("elsewhere").toString()).contains(KEY));
    }

    @Test
    void noOldFolderMeansNothingHappens(CapturedOutput out) {
        assertThat(tidy(new MockEnvironment().withProperty("drishti.data.dir", dir.resolve("data").toString()), dir.resolve("data/hot"))).isZero();
        assertThat(dir.resolve("data")).as("nothing is made either").doesNotExist();
        assertThat(OldHotFolder.tidy(null, KEY, VARIABLE, "var/hot", dir, List.of(".vhot"))).isZero();
        assertThat(out.getAll()).doesNotContain("hot files:");
    }

    @Test
    void theHotMemorysOwnFolderIsNeverTidied() throws Exception {
        MockEnvironment env = new MockEnvironment().withProperty("drishti.data.dir", dir.resolve("data").toString());
        Path live = file(dir.resolve("data/var/hot/now/banking/var/2026-09-30/a.vhot"));
        assertThat(tidy(env, dir.resolve("data/var/hot"))).isZero();
        assertThat(tidy(env, dir.resolve("data/var/hot/now"))).isZero();
        assertThat(live).exists();
    }
}
