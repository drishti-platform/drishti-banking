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
package com.ash.drishtiplatform.banking.simm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.quant.simm.Simm;
import com.ash.drishtiplatform.quant.simm.SimmChoices;
import com.ash.drishtiplatform.quant.simm.SimmExamples;
import com.ash.drishtiplatform.quant.simm.SimmInput;
import com.ash.drishtiplatform.quant.simm.SimmParams;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The texts Drishti Quant's refusals show in Banking (M5 gate F3): the summary of what SIMM left out (its codes counted, its texts listed)
 * and the refusal of a parameter file as the service tells it. The literals were captured BEFORE Banking's own copies of the SIMM maths
 * were deleted and are the i10b texts; they must not change when Banking uses Drishti Quant.
 */
class QuantTextsTest {

    private static final String PARAMETERS_REFUSED = "DRS-5333 SIMM X is refused: FX.high-volatility-currencies is missing; regimes is missing (the structure); InterestRate.tenors is missing (the structure); InterestRate.buckets is missing (the structure); CreditQ.tenors is missing (the structure); CreditQ.buckets is missing (the structure); CreditNonQ.buckets is missing (the structure); Equity.buckets is missing (the structure); Commodity.buckets is missing (the structure); risk-class-correlation.InterestRate.InterestRate is missing; risk-class-correlation.InterestRate.CreditQ is missing; risk-class-correlation.InterestRate.CreditNonQ is missing; risk-class-correlation.InterestRate.Equity is missing; risk-class-correlation.InterestRate.Commodity is missing; risk-class-correlation.InterestRate.FX is missing; risk-class-correlation.CreditQ.InterestRate is missing; risk-class-correlation.CreditQ.CreditQ is missing; risk-class-correlation.CreditQ.CreditNonQ is missing; risk-class-correlation.CreditQ.Equity is missing; risk-class-correlation.CreditQ.Commodity is missing; risk-class-correlation.CreditQ.FX is missing; risk-class-correlation.CreditNonQ.InterestRate is missing; risk-class-correlation.CreditNonQ.CreditQ is missing; risk-class-correlation.CreditNonQ.CreditNonQ is missing; risk-class-correlation.CreditNonQ.Equity is missing (and 74 more)";

    private static SimmParams toy() throws Exception {
        return SimmParams.parse(Files.readAllBytes(SimmTestData.toyDir().resolve("simm-toy.yaml")), Map.of(), com.ash.drishtiplatform.api.engine.text.StrictYaml::read);
    }

    @Test
    void theLeftOutSummaryKeepsItsCodesCountsAndTexts() throws Exception {
        SimmInput in = new SimmInput(List.of(new SimmInput.Trade("T-REF", "RatesFX", Map.of("PRODUCT_GROUP", "RatesFX"))), List.of(
                new SimmInput.Element(0, null, "DV01", 1000, Double.NaN),
                new SimmInput.Element(0, SimmExamples.irCurve("USD", "5y", "ZZ"), "DV01", 1000, Double.NaN),
                new SimmInput.Element(0, SimmExamples.irVol("USD", "1y"), "VEGA", 1000, Double.NaN),
                new SimmInput.Element(0, SimmExamples.irCurve("USD", "5y", "1"), "DV01", 1000, Double.NaN)), "USD", SimmInput.AddOns.NONE);
        Simm.Result r = Simm.run(in, toy(), SimmChoices.defaults(), false);
        assertThat(SimmService.leftOut(r)).isEqualTo("3 {DRS-5331=2, DRS-5336=1}: DRS-5331 a factor not in the dictionary has no SIMM bucket; left out of SIMM; "
                + "DRS-5331 IR/CURVE/USD/OIS/5Y is in rates bucket ZZ, not one of [1, 2, 3]; DRS-5336 VOL/IR/USD/OIS/1Y/10Y: a rates vega without IMPLIED_VOL");
        assertThat(SimmService.leftOut(Simm.run(SimmExamples.worked(), toy(), SimmChoices.defaults(), false))).isEqualTo("0");
    }

    @Test
    void aRecipesRefusedParameterFileIsToldWithItsCode() throws Exception {
        SimmService svc = SimmTestData.service();
        assertThatThrownBy(() -> svc.resolve(null, null, "version: X\n".getBytes(StandardCharsets.UTF_8))).isInstanceOf(DrishtiException.class)
                .hasMessage("DRS-1003 " + PARAMETERS_REFUSED);
    }
}
