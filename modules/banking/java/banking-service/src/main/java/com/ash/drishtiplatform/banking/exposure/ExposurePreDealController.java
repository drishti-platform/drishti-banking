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

import com.ash.drishtiplatform.api.AsOf;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The pre-deal service's API (EXPOSURE_GUIDE.md section 18.9), in the exposure engine (the counterparty-risk domain):
 *
 * <pre>
 *   POST /api/v1/risk/exposure/predeal           {command: "PREDEAL CP-ALDERSHOT LIKE 1000001 250M"} or the same as fields: the decision
 *                                           (approve, refer, decline), its reasons, the method and the template, the limit and its
 *                                           buckets before and after, the exposure before, with and incremental; audited (ccr-predeal)
 *   GET  /api/v1/risk/exposure/predeal/grammar   the command's grammar and its words; {@code proxy}: whether a described trade can be checked
 *                                           here (the SA-CCR sample module), with the words to add it when it cannot
 * </pre>
 *
 * Computed as the caller (their entitlements apply; a template is a trade they see), on the request's business date ({@code asOf}).
 */
@RestController
@RequestMapping("/api/v1/risk/exposure/predeal")
public class ExposurePreDealController {

    private final ExposurePreDeal preDeal;
    private final SaCcrProxy saCcr;
    private final ExposureEnginePath enginePath;
    private final double near;

    ExposurePreDealController(ExposureService svc, com.ash.drishtiplatform.banking.RiskLimits limits, ExposureEnginePath enginePath,
            org.springframework.beans.factory.ObjectProvider<com.ash.drishtiplatform.api.kernel.services.Engines> engines) {
        this.saCcr = new SaCcrProxy(engines::getIfAvailable);
        this.preDeal = new ExposurePreDeal(svc, new ExposureWhatIf(svc, engines::getIfAvailable), limits);
        this.enginePath = enginePath;
        this.near = (limits == null ? com.ash.drishtiplatform.banking.RiskLimits.defaults() : limits).limitNear();
    }

    @PostMapping
    public Map<String, Object> check(@RequestBody Map<String, Object> body, AsOf asOf,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String path, @RequestAttribute(Principal.ATTRIBUTE) Principal p) {
        if (enginePath.engine(path, p) && enginePath.seesWhole(p, ExposurePreDealCommand.of(body).counterparty(), asOf == null ? null : asOf.businessDate())) {
            ExposurePreDealCommand cmd = ExposurePreDealCommand.of(body);   // R2: the ccr engine's pre-deal check through the host (ExposureEnginePath)
            if (!cmd.exact() || cmd.mtm() != null) {                   // a proxy or a supplied MtM: this check over the engine's what-if
                return preDeal.check(p, body, asOf == null ? null : asOf.businessDate(), (pp, req, d) -> enginePath.whatIf(pp, req, d, false));
            }
            return enginePath.preDeal(p, body, asOf == null ? null : asOf.businessDate(), near);
        }
        return preDeal.check(p, body, asOf == null ? null : asOf.businessDate());
    }

    @GetMapping("/grammar")
    public Map<String, Object> grammar() {
        boolean proxy = saCcr.here();          // a described trade is offered only where it can be answered
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("word", ExposurePreDealCommand.WORD);
        m.put("usage", ExposurePreDealCommand.usage());
        List<String> words = new java.util.ArrayList<>(List.of("LIKE <trade>", "<notional>", "REVERSE", "IN <netting set>", "MTM <amount>"));
        List<String> examples = new java.util.ArrayList<>(List.of("PREDEAL CP-ALDERSHOT LIKE 1000001 250M",
                "PREDEAL CP-ALDERSHOT LIKE 1000001 100M REVERSE IN NS-ALDERSHOT-LDN"));
        if (proxy) {
            words.addAll(4, List.of("<asset class>", "<maturity>"));
            examples.add("PREDEAL CP-ALDERSHOT RATES 250M 5Y");
            m.put("assetClasses", ExposurePreDealCommand.CLASSES);
        }
        m.put("words", words);
        m.put("examples", examples);
        m.put("proxy", proxy ? Map.of("available", true) : Map.of("available", false, "note", SaCcrProxy.absent()));
        m.put("decisions", Map.of("approve", "exact, within the limit and every bucket", "decline", "exact, over the limit or a bucket",
                "refer", "anything less than exact data: a proxy, no limit, unseen netting sets, a stale run, the netting set not certain"));
        return m;
    }
}
