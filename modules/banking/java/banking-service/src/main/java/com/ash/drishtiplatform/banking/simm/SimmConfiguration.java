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

import com.ash.drishtiplatform.api.EntityDocument;
import com.ash.drishtiplatform.framework.engine.source.SourceRouter;
import com.ash.drishtiplatform.banking.frtb.FrtbData;
import com.ash.drishtiplatform.banking.frtb.FrtbService;
import com.ash.drishtiplatform.framework.server.loads.LoadService;
import com.ash.drishtiplatform.banking.var.VarService;
import java.nio.file.Path;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of ISDA SIMM ({@link SimmService}) and their settings, {@code drishti.simm}; the sensitivities are FRTB-SA's ({@link FrtbData}). */
@Configuration
public class SimmConfiguration {

    /** The settings: {@code drishti.simm.*}, and the ones the banking module owns from {@code drishti.module.banking.*} (the manifest's settings). */
    @Bean
    public SimmProperties simmProperties(org.springframework.core.env.Environment env) {
        return com.ash.drishtiplatform.banking.ModuleBound.bind(env, "drishti.simm", SimmProperties.class, java.util.Map.ofEntries(java.util.Map.entry("parameters-dir", "simm.parameters-dir"), java.util.Map.entry("default-version", "simm.default-version")));
    }

    @Bean
    SimmService simmService(SimmProperties props, SourceRouter router, FrtbService frtb, ObjectProvider<VarService> var, ObjectProvider<LoadService> loads) {
        FrtbData.Reader reader = (kind, asOf, sink) -> {
            try {
                return router.documents(kind, asOf, (EntityDocument d) -> sink.accept(d.data()));
            } catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(SimmConfiguration.class).debug("{} not read: {}", kind, e.getMessage());
                return false;
            }
        };
        SimmData data = new SimmData(reader, frtb.data(), props);
        VarService v = var.getIfAvailable();
        SimmService svc = new SimmService(data, v == null ? null : v::scopeMembers, props, Path.of(props.parametersDir()));
        LoadService l = loads.getIfAvailable();
        if (l != null) {
            l.onReady(r -> {
                if (data.kinds().contains(r.kind())) {
                    svc.clear();                                      // a new or restated batch, or new netting sets, read again
                }
            });
        }
        return svc;
    }

    /** ISDA SIMM as a compute engine (docs/guides/ADMIN_GUIDE.md): off, its API answers 404 DRS-1020 and what it read is released. */
    @Bean
    public com.ash.drishtiplatform.framework.server.engines.BasicEngine simmComputeEngine(SimmService svc) {
        com.ash.drishtiplatform.framework.server.engines.BasicEngine eng = new com.ash.drishtiplatform.framework.server.engines.BasicEngine("simm").onStop(svc::clear);
        svc.running(() -> eng.on(svc::switchedOn));
        return eng;
    }
}
