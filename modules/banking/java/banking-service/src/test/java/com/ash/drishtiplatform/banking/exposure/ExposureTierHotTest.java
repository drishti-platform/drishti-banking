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
package com.ash.drishtiplatform.banking.exposure;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.api.kernel.hot.HotFilter;
import com.ash.drishtiplatform.banking.var.VarHotNode;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Exposure's hot files on the node's hot memory (i12 H9): the target is declared, the digest is stable, a date nobody asked for is refused in words. */
@Tag("module")
@Tag("module-banking")
class ExposureTierHotTest {

    @TempDir
    Path dir;

    static ExposureProperties props(Path hot) {
        return new ExposureProperties(null, null, null, null, null, null, null, null, null, null, hot.toString(), "mapped", null, true, 0, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    @Test
    void theTargetIsDeclaredAndAnUnplannedDateIsRefusedInWords() {
        var hot = VarHotNode.service(dir);
        ExposureTier tier = new ExposureTier(props(dir), new com.ash.drishtiplatform.framework.server.modules.host.ModuleExecutorsImpl("banking"),
                hot, dir, List.of("exposure-paths")).start();
        assertThat(tier.dates()).isEmpty();
        assertThat(tier.purgeDate(LocalDate.of(2026, 9, 30))).isZero();
        assertThat(tier.describe()).containsEntry("mode", "mapped").containsEntry("files", 0);
        assertThat(hot.status(new HotFilter(java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty())).entries()).isEmpty();
        var e = org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> hot.warm(ExposureTier.TARGET, LocalDate.of(2026, 9, 30), "").join());
        assertThat(e.toString()).contains("built by the request that asks for it");
        String a = ExposureTier.digest(LocalDate.of(2026, 9, 30), Map.of("k", "1"), "R1", "c", "i");
        assertThat(a).hasSize(64).isEqualTo(ExposureTier.digest(LocalDate.of(2026, 9, 30), Map.of("k", "1"), "R1", "c", "i"))
                .isNotEqualTo(ExposureTier.digest(LocalDate.of(2026, 9, 30), Map.of("k", "2"), "R1", "c", "i"));
        tier.close();
    }

    @Test
    void aDefaultPlanLetsTheHotMemoryBuildADateItself() {
        var hot = VarHotNode.service(dir);
        ExposureTier tier = new ExposureTier(props(dir), new com.ash.drishtiplatform.framework.server.modules.host.ModuleExecutorsImpl("banking"),
                hot, dir, List.of("exposure-paths")).start();
        LocalDate held = LocalDate.of(2026, 9, 30);
        tier.defaults(d -> d.equals(held) ? new ExposureTier.Hot.Plan("d1", () -> {
            throw new IllegalStateException("default plan ran for " + d);
        }) : null);
        var planned = org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> hot.warm(ExposureTier.TARGET, held, "").join());
        assertThat(planned.toString()).contains("default plan ran for " + held).doesNotContain("built by the request that asks for it");
        var other = org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> hot.warm(ExposureTier.TARGET, held.minusDays(1), "").join());
        assertThat(other.toString()).contains("built by the request that asks for it");
        tier.close();
    }
}
