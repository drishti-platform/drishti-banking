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
import static org.assertj.core.api.Assertions.catchThrowable;

import com.ash.drishtiplatform.api.hot.HotInputs;
import com.ash.drishtiplatform.banking.hot.OneVersion;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Two requests of one date that found different inputs: the file the hot memory has named for the one is never built by the other's plan. */
@Tag("module")
@Tag("module-banking")
class VarPlanTest {

    private static final LocalDate DAY = LocalDate.of(2026, 9, 30);

    @TempDir
    Path tmp;

    private static HotInputs inputs() {
        return new HotInputs(VarTier.TARGET, DAY, Map.of(), Map.of());
    }

    private static VarTier.Hot.Plan plan(String name) {
        return new VarTier.Hot.Plan(name, () -> {
            throw new IllegalStateException("built by " + name);
        });
    }

    @Test
    void theFileNamedForOneRequestIsBuiltByItsPlan() {
        VarTier.Hot hot = new VarTier.Hot(new VarTier(new VarProperties.Tier("mapped", tmp.toString()), null, tmp, java.util.List.of()));
        VarTier.Hot.Plan one = plan("one");
        hot.register(DAY, "", one);
        String digest = hot.inputsDigest(inputs());
        hot.register(DAY, "", plan("two"));                          // the date was loaded again: a second request found other inputs
        assertThat(catchThrowable(() -> hot.build(inputs(), digest, tmp.resolve("f")))).hasMessage("built by one");
        hot.unregister(DAY, "", one);
        assertThat(catchThrowable(() -> hot.build(inputs(), digest, tmp.resolve("f")))).as("nobody can build those inputs any more")
                .isInstanceOf(OneVersion.Moved.class);
    }
}
