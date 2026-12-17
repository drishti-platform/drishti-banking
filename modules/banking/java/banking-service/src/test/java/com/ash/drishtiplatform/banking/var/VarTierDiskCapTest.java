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

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import com.ash.drishtiplatform.framework.server.disk.DiskBudget;
import com.ash.drishtiplatform.framework.server.disk.DiskProperties;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The VaR hot files and the free-space guard (2.9.7, CLUSTER_GUIDE.md section 7.2, O5): a build that would leave the disk under the guard is
 * refused with {@code DRS-5218} before anything is written. The cap in bytes, the least recently used going first and the purge of a date are
 * the hot memory's now (HotDiskBudgetTest); what a build reserves stays Banking's.
 */
@Tag("module")
@Tag("module-banking")
class VarTierDiskCapTest {

    @TempDir
    Path dir;

    private VarTier tier(double maxGb) {
        return VarHotNode.tier(new VarProperties.Tier("mapped", dir.toString(), 60, true, 0, maxGb), dir).start();
    }

    @Test
    void whatABuildReservesIsThreeTimesTheLargestFileAtLeastTheFloor() {
        assertThat(VarTier.estimate(100 * 1024)).as("three times the largest file, at least the first build's floor (2.9.9)")
                .isEqualTo(Math.max(VarTier.FIRST_BUILD_BYTES, 3 * 100 * 1024));
        assertThat(VarTier.estimate(0)).isEqualTo(VarTier.FIRST_BUILD_BYTES);
        assertThat(VarTier.estimate(1L << 30)).isEqualTo(3L << 30);
    }

    @Test
    void aBuildThatWouldFillTheDiskIsRefusedWithAReason() throws Exception {
        DiskBudget tight = new DiskBudget(new DiskProperties(0.0, 1e9, null, null, null), dir);        // a guard of 1,000 PB: never fits
        VarTier t = tier(1).budget(tight);
        assertThatThrownBy(() -> t.target(LocalDate.of(2026, 10, 1), VarDate.USD, "ab".repeat(32))).isInstanceOf(DrishtiException.class)
                .satisfies(e -> assertThat(((DrishtiException) e).errorCode()).isEqualTo(ErrorCode.DISK_GUARD))
                .hasMessageContaining("not enough free disk to build the VaR hot file of 2026-10-01").hasMessageContaining("needed")
                .hasMessageContaining("guard");
        assertThat(dir.resolve("building")).as("nothing written").doesNotExist();
        DiskBudget roomy = new DiskBudget(DiskProperties.defaults(), dir);
        VarTier ok = tier(1).budget(roomy);
        if (DiskBudget.usable(dir) > roomy.guardBytes(dir) + (1L << 30)) {    // a workstation with room: the build goes ahead
            assertThat(ok.target(LocalDate.of(2026, 10, 1), VarDate.USD, "ab".repeat(32)).file().getFileName().toString()).startsWith("inputs-");
            ok.cleanScratch();
        }
        assertThat(roomy.describe()).containsKeys("freeBytes", "guardBytes", "folders");
        assertThat(roomy.folders()).extracting(DiskBudget.Folder::name).contains("var/hot");
        assertThat(Files.isDirectory(dir.resolve("building")) ? Files.list(dir.resolve("building")).count() : 0).as("the scratch is removed").isZero();
    }
}
