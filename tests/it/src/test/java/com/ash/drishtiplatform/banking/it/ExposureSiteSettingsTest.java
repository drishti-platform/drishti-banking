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
package com.ash.drishtiplatform.banking.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * A site's own exposure settings ({@code config/engines/exposure.yaml}) in a packaged server, where Banking starts after the engine host has read the
 * engine files: at the server's start and after an administrator stopped and started the engine, the ccr engine's answers that name no measure are the
 * server's own route's. A spelling the engine does not take closes the engine route only.
 */
@Tag("module")
@Tag("module-banking")
class ExposureSiteSettingsTest {

    private static final String EXP = "/api/v1/risk/exposure";
    private static final String DAY = "&asOf=" + PackagedServer.DATA_AS_OF;
    private static final String CARD = "/api/v1/admin/engines/ccr/lifecycle";

    private static PackagedServer start(String name, String limit, String rule, String model) throws Exception {
        Path work = Path.of(System.getProperty("drishti.g14.dir")).toAbsolutePath().resolve("exposure-settings-" + name);
        RiskSideBySideTest.deleteTree(work);
        Path engines = Files.createDirectories(work.resolve("config").resolve("engines"));
        Path committed = PackagedServer.siteConfig().resolve("engines");
        if (Files.isDirectory(committed)) {
            try (var s = Files.list(committed)) {
                for (Path f : s.toList()) {
                    Files.copy(f, engines.resolve(f.getFileName()));
                }
            }
        }
        Files.writeString(engines.resolve("exposure.yaml"), "drishti:\n  module:\n    banking:\n      exposure:\n        limit-confidence: " + limit + "\n        rank-rule: " + rule
                + "\n  ccr:\n    exposure:\n      collateral-model: " + model + "\n");
        return PackagedServer.start(work, PackagedServer.sharedLake(), PackagedServer.DATA_AS_OF, Map.of());
    }

    /** The answers that name no measure, by the two routes: the same figures, under the site's own labels. */
    private static void same(PackagedServer s, String when, double limit, String rule, String model) throws Exception {
        SoftAssertions soft = new SoftAssertions();
        for (String scope : List.of("BANK", "CPTY:CP-ALDERSHOT", "NSET:NS-ALDERSHOT-LDN")) {
            JsonNode engine = s.get(EXP + "/scope?scope=" + scope + DAY);
            JsonNode inTree = s.get(EXP + "/scope?scope=" + scope + DAY + "&path=in-tree");
            String at = when + ", " + scope + " ";
            soft.assertThat(engine.path("path").asText()).as(at + "route").isEqualTo("engine");
            soft.assertThat(engine.path("confidence").asDouble()).as(at + "label").isEqualTo(limit);
            for (String f : List.of("/confidence", "/collateralModel", "/epe", "/eepe", "/eadImm", "/peakEe", "/peakPfe", "/peakPfeDate")) {
                soft.assertThat(inTree.at(f).isMissingNode()).as(at + f + " is in the answer").isFalse();
                soft.assertThat(engine.at(f)).as(at + f).isEqualTo(inTree.at(f));
            }
            soft.assertThat(engine.at("/collateralModel").asText()).as(at + "model").isEqualTo(model);
            soft.assertThat(engine.path("profile").size()).as(at + "profile").isEqualTo(inTree.path("profile").size()).isPositive();
            for (int i = 0; i < inTree.path("profile").size(); i++) {
                soft.assertThat(engine.at("/profile/" + i + "/pfe")).as(at + "pfe " + i).isEqualTo(inTree.at("/profile/" + i + "/pfe"));
            }
            soft.assertThat(engine.toString().contains("PFE interpolated")).as(at + "the rule's label").isEqualTo(rule.equals("interpolated"));
        }
        soft.assertAll();
        System.out.println("site settings, " + when + ": " + limit + " " + rule + " " + model + ", BANK peak PFE " + s.get(EXP + "/scope?scope=BANK" + DAY).path("peakPfe"));
    }

    /** The prepare asks of the engine's file ({@code asks:}, the settings in quotes) ran: a date is ready on the engine's card and none is refused. */
    private static void prepared(PackagedServer s, String when) throws Exception {
        long end = System.nanoTime() + 300_000_000_000L;
        while (true) {
            JsonNode card = s.get(CARD);
            assertThat(card.path("problems").toString()).as(when).isIn("", "[]");
            boolean ready = false;
            for (JsonNode st : card.path("sessionStates")) {
                ready |= st.path("state").asText().equals("ready");
            }
            if (ready && card.path("preparing").isEmpty()) {
                return;
            }
            assertThat(System.nanoTime()).as(when + ": no date ready: " + card).isLessThan(end);
            Thread.sleep(500);
        }
    }

    private static void ok(PackagedServer s, String path, String json) throws Exception {
        PackagedServer.Answer a = s.exchange("POST", path, json);
        assertThat(a.status()).as(path + " " + a.text()).isEqualTo(200);
    }

    @Test
    void theSitesSettingsAreTheEnginesAtEveryStart() throws Exception {
        try (PackagedServer s = start("other", "0.9713", "interpolated", "none")) {
            prepared(s, "server start");
            same(s, "server start", 0.9713, "interpolated", "none");
            Map<String, JsonNode> shipped = new LinkedHashMap<>();
            shipped.put("limit-confidence", s.get(EXP + "/scope?scope=BANK&q=0.95" + DAY));
            shipped.put("collateral-model", s.get(EXP + "/scope?scope=BANK&collateral=lagged" + DAY));
            JsonNode now = s.get(EXP + "/scope?scope=BANK" + DAY);
            try (PackagedServer k = start("kth", ".97130", "kth", "none")) {              // the number written another way
                same(k, "kth", 0.9713, "kth", "none");
                assertThat(k.get(EXP + "/scope?scope=BANK" + DAY).path("peakPfe")).as("rank-rule changes the figure").isNotEqualTo(now.path("peakPfe"));
            }
            shipped.forEach((k, v) -> assertThat(v.path("peakPfe")).as(k + " changes the figure").isNotEqualTo(now.path("peakPfe")));

            ok(s, "/api/v1/admin/engines", "{\"reason\": \"test\", \"changes\": [{\"engine\": \"ccr\", \"on\": false}]}");
            assertThat(s.exchange("GET", EXP + "/scope?scope=BANK" + DAY, null).status()).as("the engine is off").isNotEqualTo(200);
            ok(s, "/api/v1/admin/engines", "{\"reason\": \"test\", \"changes\": [{\"engine\": \"ccr\", \"on\": true}]}");
            same(s, "engine off and on", 0.9713, "interpolated", "none");
        }
    }

    @Test
    void aSpellingTheEngineDoesNotTakeClosesItsRouteOnly() throws Exception {
        try (PackagedServer s = start("spelling", "0.975", "Interp", "none")) {
            PackagedServer.Answer a = s.exchange("GET", EXP + "/scope?scope=BANK" + DAY, null);
            assertThat(a.status()).as(a.text()).isEqualTo(503);
            assertThat(a.json().path("detail").asText()).contains("config/engines/exposure.yaml").contains("drishti.module.banking.exposure.rank-rule is 'Interp'")
                    .contains("Write interpolated there");
            JsonNode own = s.get(EXP + "/scope?scope=BANK" + DAY + "&path=in-tree");
            assertThat(own.path("confidence").asDouble()).isEqualTo(0.975);
            assertThat(own.toString()).contains("PFE interpolated");
            assertThat(s.get("/api/v1/risk/var/scope?scope=NODE:MGMT~BANK" + DAY).path("path").asText()).as("VaR").isEqualTo("engine");
        }
    }
}
