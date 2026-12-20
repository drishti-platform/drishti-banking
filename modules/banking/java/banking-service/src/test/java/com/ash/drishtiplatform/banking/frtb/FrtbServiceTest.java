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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.data.Offset.offset;

import com.ash.drishtiplatform.api.AsOf;
import com.ash.drishtiplatform.quant.frtb.FrtbChoices;
import com.ash.drishtiplatform.quant.frtb.FrtbCompare;
import com.ash.drishtiplatform.banking.var.VarService;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The FRTB-SA service over the demo sensitivities (no server): the load and its refusals, sums by bucket for a scope, a desk's charge
 * equal to its positions as a basket, contributions that add up, an override never regulatory, and a recipe replayed byte-equal.
 */
@Tag("module")
@Tag("module-banking")
class FrtbServiceTest {

    static final LocalDate COB = LocalDate.of(2026, 9, 30);

    @TempDir
    Path dir;

    @AfterAll
    static void releaseData() {
        FrtbTestData.release();
    }

    @Test
    void theDemoLoadsWithEveryElementPlacedAndNothingRefused() {
        FrtbService svc = FrtbTestData.service(null);
        FrtbData.Day day = svc.data().day(new AsOf(COB, null));
        assertThat(day.dictionary().size()).isGreaterThan(850);
        assertThat(day.records()).hasSize(8052);
        assertThat(day.refusals()).isEmpty();
        assertThat(day.proxied()).isPositive();
        FrtbService.Run bank = svc.run(null, "BANK", COB, null, "USD", FrtbChoices.defaults());
        assertThat(bank.result().sbm().model.refusals).isEmpty();
        assertThat(bank.result().sbm().sbm()).isPositive();
        Map<String, Object> c = FrtbAnswer.contributions(bank, "DESK");
        assertThat((Boolean) c.get("addsUp")).isTrue();
    }

    @Test
    void sumsByBucketAndTheSourceNamesMapToOneFactor() {
        FrtbService svc = FrtbTestData.service(null);
        Map<String, Object> s = svc.sums(null, "DESK:DESK-RATES", COB, "BUCKET", "USD");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) s.get("rows");
        assertThat(rows).isNotEmpty();
        assertThat(rows).anyMatch(r -> r.get("key").equals("GIRR USD") && r.get("measure").equals("DV01"));
        FrtbData.Day day = svc.data().day(new AsOf(COB, null));
        assertThat(day.dictionary().resolve("MX:IR:CURVE-USD-SOFR-10Y").name()).isEqualTo("IR/CURVE/USD/SOFR/10Y");
        assertThat(day.dictionary().resolve("10Y_SOFR_USD_CURVE_IR").name()).isEqualTo("IR/CURVE/USD/SOFR/10Y");
    }

    @Test
    void aDeskEqualsItsPositionsAsABasketAndTheVarResolverIsUsedWhenPresent() {
        FrtbService plain = FrtbTestData.service(null);
        FrtbService.Run desk = plain.run(null, "BOOK:BOOK-EQD-1", COB, null, "USD", FrtbChoices.defaults());
        Set<String> ids = new java.util.LinkedHashSet<>();
        desk.records().forEach(r -> ids.add(r.positionKey()));
        // the VaR resolver's answer for a made-up scope word: the same positions
        FrtbService viaVar = FrtbTestData.service((p, scope, date) -> new VarService.ScopeMembers(COB, "BASKET:TEST", Set.of(), ids, Map.of(), 0));
        FrtbService.Run basket = viaVar.run(null, "BASKET:TEST", COB, null, "USD", FrtbChoices.defaults());
        assertThat(basket.result().total()).isEqualTo(desk.result().total());
        assertThat(basket.result().sbm().total).containsExactly(desk.result().sbm().total);
        assertThat(basket.result().rrao().delivered()).isTrue();                 // derived from the VaR book's notionals (none mapped here)
        assertThatThrownBy(() -> plain.run(null, "NODE:MGMT~X", COB, null, "USD", FrtbChoices.defaults())).hasMessageContaining("VaR engine");
    }

    @Test
    void anOverrideIsNeverRegulatoryAndTheComparisonSaysWhere() {
        FrtbService svc = FrtbTestData.service(null);
        FrtbService.Run base = svc.run(null, "BOOK:BOOK-RATES-1", COB, null, "USD", FrtbChoices.defaults());
        FrtbChoices o = new FrtbChoices(null, null, null, null, null, Map.of("GIRR.delta.across-buckets", "0.9"));
        FrtbService.Run alt = svc.run(null, "BOOK:BOOK-RATES-1", COB, null, "USD", o);
        Map<String, Object> a = FrtbAnswer.sa(alt);
        assertThat(a.get("regulatory")).isEqualTo(false);
        assertThat((String) a.get("notRegulatory")).contains("not the regulatory figure");
        assertThat(alt.provenance()).containsKey("Overrides (not the regulatory figure)");
        FrtbCompare.Diff d = FrtbCompare.compare(base.result(), alt.result(), "GIRR γ 0.5 → 0.9");
        assertThat(d.lines()).isNotEmpty();
        assertThat(d.lines().get(0).cls()).isEqualTo("GIRR");
        assertThat(d.words()).contains("GIRR");
    }

    @Test
    void aSavedRecipeReplaysByteEqualAndAChangedParameterFileDoesNotChangeIt() throws Exception {
        FrtbService svc = FrtbTestData.service(null);
        FrtbRecipes recipes = new FrtbRecipes(dir, svc);
        FrtbChoices c = FrtbChoices.defaults().with("girr-correlation", "exact");
        FrtbService.Run run = svc.run(null, "BOOK:BOOK-FI-1 + BOOK:BOOK-COMM-2", COB, null, "USD", c);
        FrtbRecipes.Recipe r = recipes.save(run, svc.sbmBytes(), svc.drcBytes(), null);
        assertThat(r.id()).startsWith("FR-");
        FrtbRecipes.Replay rp = new FrtbRecipes(dir, FrtbTestData.service(null)).replay(r.id(), null);
        assertThat(rp.inputsEqual()).isTrue();
        assertThat(rp.figuresEqual()).as(String.valueOf(rp.differences())).isTrue();
        assertThat(rp.run().result().total()).isEqualTo(run.result().total());
        assertThat(rp.run().result().choices().girrCorrelation()).isEqualTo("exact");
        assertThat(rp.run().result().params().hash).isEqualTo(run.result().params().hash);
        assertThatThrownBy(() -> recipes.get("FR-NOPE-1")).hasMessageContaining("no recipe");
        assertThat(FrtbAnswer.sa(rp.run()).get("total")).isEqualTo(run.result().total());
    }

    @Test
    void aSitesOwnFolderIsReadInsteadOfTheFilesDrishtiRiskCarriesAndAMissingOneIsNamed(@org.junit.jupiter.api.io.TempDir Path site) throws Exception {
        FrtbService missing = FrtbTestData.service(null, site.toString());
        assertThat(missing.problem()).startsWith("DRS-5329").contains(site.toString());
        byte[] sbm = com.ash.drishtiplatform.quant.frtb.FrtbParams.builtIn(com.ash.drishtiplatform.quant.frtb.FrtbParams.SBM_RESOURCE);
        java.nio.file.Files.write(site.resolve("frtb-sa-sbm.yaml"), (new String(sbm, java.nio.charset.StandardCharsets.UTF_8) + "# the site's copy\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        java.nio.file.Files.write(site.resolve("frtb-sa-drc-rrao.yaml"), com.ash.drishtiplatform.quant.frtb.FrtbParams.builtIn(com.ash.drishtiplatform.quant.frtb.FrtbParams.DRC_RESOURCE));
        FrtbService own = FrtbTestData.service(null, site.toString());
        FrtbService carried = FrtbTestData.service(null);
        assertThat(own.problem()).isNull();
        assertThat(carried.problem()).isNull();
        assertThat(own.params().hash).isNotEqualTo(carried.params().hash);       // the site's file was read
        assertThat(own.run(null, "BOOK:BOOK-RATES-1", COB, null, "USD", FrtbChoices.defaults()).result().total())
                .isEqualTo(carried.run(null, "BOOK:BOOK-RATES-1", COB, null, "USD", FrtbChoices.defaults()).result().total());
    }

    /** The data is read as the server: a person who may not open a kind gets no figure made of its records, and is told which kind. */
    @Test
    void aKindThePersonMayNotOpenGivesNoFigure() {
        var ann = new com.ash.drishtiplatform.api.kernel.security.Principal("ann", List.of("reader"));
        Map<String, List<com.ash.drishtiplatform.api.DataNode>> more = Map.of(
                "default-risk", List.of(node(Map.of("DEFAULT_RISK_ID", "D1", "TRADE_ID", "1000003", "CURRENCY", "USD", "OBLIGOR", "O", "NOTIONAL", 1.0))),
                "residual-risk", List.of(node(Map.of("RESIDUAL_RISK_ID", "R1", "TRADE_ID", "1000003", "CURRENCY", "USD", "NOTIONAL", 1.0))));
        for (String closed : List.of("position-sensitivity", "default-risk", "residual-risk")) {
            FrtbService svc = FrtbTestData.service(null, null, more, (p, kind) -> !kind.equals(closed));
            assertThatThrownBy(() -> svc.run(ann, "BOOK:BOOK-RATES-1", COB, null, "USD", FrtbChoices.defaults())).as(closed)
                    .hasMessageContaining("may not open the kind " + closed);
        }
        FrtbService sums = FrtbTestData.service(null, null, more, (p, kind) -> !kind.equals("position-sensitivity"));
        assertThatThrownBy(() -> sums.sums(ann, "BOOK:BOOK-RATES-1", COB, null, "USD")).hasMessageContaining("may not open the kind position-sensitivity");
        FrtbService undelivered = FrtbTestData.service(null, null, Map.of(), (p, kind) -> !kind.equals("default-risk"));
        assertThat(undelivered.run(ann, "BOOK:BOOK-RATES-1", COB, null, "USD", FrtbChoices.defaults()).result().total())
                .as("a kind no connector serves is in no figure: nothing to refuse").isPositive();
    }

    @Test
    void theExampleScopeRunsTheHandBuiltCases() {
        FrtbService svc = FrtbTestData.service(null);
        FrtbService.Run ex = svc.run(null, "EXAMPLE", null, null, "USD", FrtbChoices.defaults());
        assertThat(ex.result().total()).isCloseTo(566_732.73, offset(0.005));
        assertThat(ex.result().drc().total()).isCloseTo(126_177.32, offset(0.005));
        assertThat(ex.result().rrao().total()).isCloseTo(150_000, offset(0.005));
    }

    private static com.ash.drishtiplatform.api.DataNode node(Map<String, Object> m) {
        return com.ash.drishtiplatform.api.DataNode.of(m);
    }

    @Test
    void theRowsInNoFigureAreCountedBesideItAndAnInputNotReadIsNeverZero() {
        // the demo: every sensitivity in a currency with a rate, no default-risk or residual-risk rows, no VaR book for the notionals
        FrtbService.Run demo = FrtbTestData.service(null).run(null, "BOOK:BOOK-COMM-1", COB, null, "USD", FrtbChoices.defaults());
        assertThat(demo.leftOut()).isEqualTo(new FrtbService.LeftOut(0, null, null, null));
        Map<String, Object> sens = Map.of("SENSITIVITY_ID", "SENS-X", "GRAIN", "TRADE", "POSITION_ID", "POS-X", "TRADE_ID", "X", "BUSINESS_DATE", COB.toString(),
                "BATCH_ID", "B-SENS-2026-09-30-01", "STATUS", "ok", "TT_BOOK", "BOOK-COMM-1", "SENSITIVITIES",
                List.of(Map.of("RISK_FACTOR", "FX/SPOT/EUR", "MEASURE", "DELTA", "VALUE", 5.0, "CURRENCY", "ZZZ")));
        Map<String, List<com.ash.drishtiplatform.api.DataNode>> more = Map.of("position-sensitivity", List.of(node(sens)),
                "default-risk", List.of(node(Map.of("DEFAULT_RISK_ID", "D1", "TRADE_ID", "1000003", "CURRENCY", "ZZZ", "OBLIGOR", "O", "NOTIONAL", 1.0))),
                "residual-risk", List.of(node(Map.of("TRADE_ID", "1000003", "CURRENCY", "ZZZ", "RRAO_CLASS", "OTHER", "GROSS_NOTIONAL", 1000.0)),
                        node(Map.of("TRADE_ID", "X", "CURRENCY", "YYY", "RRAO_CLASS", "OTHER", "GROSS_NOTIONAL", 1000.0)),
                        node(Map.of("TRADE_ID", "NOT-IN-SCOPE", "CURRENCY", "ZZZ", "RRAO_CLASS", "OTHER", "GROSS_NOTIONAL", 1000.0))));
        FrtbService.Run run = FrtbTestData.service(null, null, more).run(null, "BOOK:BOOK-COMM-1", COB, null, "USD", FrtbChoices.defaults());
        assertThat(run.leftOut()).isEqualTo(new FrtbService.LeftOut(1, 1, 2, null));
        assertThat(run.provenance().get("Refused when converted")).asString().contains("DRS-5324 no FX rate for a residual-risk row's currency=2", "ZZZ");
        Map<String, Object> a = FrtbAnswer.sa(run);
        assertThat(a.get("leftOut")).asString().isEqualTo("{sensitivitiesNoFx=1, defaultRiskNoFx=1, residualRiskNoFx=2, positionsNoNotional=null}");
    }

    @Test
    void aResidualRiskPositionWithoutANotionalIsCounted() {
        FrtbService plain = FrtbTestData.service(null);
        FrtbService.Run all = plain.run(null, "BANK", COB, null, "USD", FrtbChoices.defaults());
        Set<String> types = all.result().params().rraoTypes.keySet();
        List<String> ids = all.result().input().positions().stream().filter(p -> p.productType() != null
                && types.contains(p.productType().toUpperCase(java.util.Locale.ROOT))).map(p -> p.id()).toList();
        assertThat(ids).as("the demo holds residual-risk types " + types).hasSizeGreaterThan(1);
        Set<String> every = new java.util.LinkedHashSet<>();
        all.records().forEach(r -> every.add(r.positionKey()));
        FrtbService.Run one = FrtbTestData.service((p, scope, date) -> new VarService.ScopeMembers(COB, "BASKET:TEST", Set.of(), every, Map.of(ids.get(0), 1e6), 0))
                .run(null, "BASKET:TEST", COB, null, "USD", FrtbChoices.defaults());
        long with = ids.stream().filter(ids.get(0)::equals).count();
        assertThat(one.leftOut().positionsNoNotional()).isEqualTo((int) (ids.size() - with));
        assertThat(one.leftOut().residualRiskNoFx()).as("no residual-risk rows read").isNull();
    }
}
