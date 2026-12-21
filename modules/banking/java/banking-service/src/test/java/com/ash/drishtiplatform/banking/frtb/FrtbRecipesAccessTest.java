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
package com.ash.drishtiplatform.banking.frtb;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.banking.var.VarService;
import com.ash.drishtiplatform.quant.frtb.FrtbChoices;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The access grid's FRTB official-record cells (tests/access/access_grid.tsv): a recipe kept by one person and replayed by another, over the
 * demo's sensitivities. The scopes stand in for the VaR book's (FrtbService.Scopes): rita sees desk DESK-RATES, yan none of it. The replay is
 * the reader's own run; the recorded figures are the maker's and are not told to a reader who reads other inputs.
 */
@Tag("module")
@Tag("module-banking")
class FrtbRecipesAccessTest {

    static final LocalDate COB = LocalDate.of(2026, 9, 30);
    static final Principal RITA = new Principal("rita", List.of("risk"));
    static final Principal YAN = new Principal("yan", List.of("desk-y"));

    @TempDir
    Path dir;

    @AfterAll
    static void releaseData() {
        FrtbTestData.release();
    }

    /** The scope's members as the VaR book gives them to each person: rita every record of the desk, yan none (all hidden). */
    static VarService.ScopeMembers members(Principal p, String scope, LocalDate date) {
        Set<String> keys = new LinkedHashSet<>();
        for (var n : FrtbTestData.read("position-sensitivity")) {
            if ("DESK-RATES".equals(n.get("DESK").asText()) && scope.equals("DESK:DESK-RATES")) {
                keys.add(n.get("POSITION_ID").isNull() ? n.get("TRADE_ID").asText() : n.get("POSITION_ID").asText());
            }
        }
        boolean theirs = p != null && p.user().equals("rita");
        return new VarService.ScopeMembers(COB, scope, Set.of(), theirs ? keys : Set.of(), Map.of(), theirs ? 0 : keys.size());
    }

    @Test
    void theAccessGridsFrtbRecipeCells() {
        FrtbService svc = FrtbTestData.service(FrtbRecipesAccessTest::members, null, Map.of(), (p, kind) -> !p.user().equals("nobody"));
        FrtbRecipes recipes = new FrtbRecipes(dir, svc);
        FrtbService.Run run = svc.run(RITA, "DESK:DESK-RATES", COB, null, "USD", FrtbChoices.defaults());
        assertThat(run.result().total()).as("the desk has capital").isPositive();
        FrtbRecipes.Recipe kept = recipes.save(run, svc.sbmBytes(), svc.drcBytes(), RITA);

        FrtbRecipes.Replay own = recipes.replay(kept.id(), RITA);
        assertThat(own.figuresEqual()).as("the maker's replay: " + own.differences()).isTrue();

        FrtbRecipes.Replay theirs = recipes.replay(kept.id(), YAN);
        assertThat(theirs.run().result().total()).as("the reader's own run: nothing of a desk they do not see").isZero();
        assertThat(theirs.figuresEqual()).isFalse();
        String told = String.join("; ", theirs.differences());
        long sbm = (long) run.result().sbm().sbm();
        assertThat(told).as("what the reader is told").doesNotContain(": recorded ").doesNotContain(Long.toString(sbm)).contains("not shown");
        assertThat(FrtbRecipes.figures(theirs.run().result()).toString()).doesNotContain(Long.toString(sbm));

        Principal none = new Principal("nobody", List.of("trades"));            // the grid's "none": may not open the sensitivities
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> recipes.replay(kept.id(), none)).as("a role without the kind")
                .isInstanceOf(com.ash.drishtiplatform.api.error.DrishtiException.class).hasMessageContaining("may not open");
    }
}
