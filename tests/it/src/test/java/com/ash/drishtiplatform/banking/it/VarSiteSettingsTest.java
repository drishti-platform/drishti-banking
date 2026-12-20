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
import java.util.List;
import java.util.Map;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * A site's own VaR settings ({@code config/engines/var.yaml}) in a packaged server, where Banking starts after the engine host has read the engine files: the
 * market-risk engine's answers are the server's own route's, also beside a {@code market-risk.yaml} kept from Banking 1.4.0. A spelling the engine does not
 * take closes the engine route only.
 */
@Tag("module")
@Tag("module-banking")
class VarSiteSettingsTest {

    private static final String VAR = "/api/v1/risk/var";
    private static final String DAY = "&asOf=" + PackagedServer.DATA_AS_OF;

    /** The data once, before the first server's own time limit runs. */
    @BeforeAll
    static void lake() throws Exception {
        PackagedServer.sharedLake();
    }

    private static PackagedServer start(String name, String rule, int window, boolean scale, boolean older) throws Exception {
        Path work = Path.of(System.getProperty("drishti.g14.dir")).toAbsolutePath().resolve("var-settings-" + name);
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
        Files.writeString(engines.resolve("var.yaml"), "drishti:\n  module:\n    banking:\n      var:\n        confidence: 0.95\n        rank-rule: " + rule
                + "\n  var:\n    component-window: " + window + "\n    component-scale-to-var: " + scale + "\n    access:\n      nobody:\n        level: aggregate\n");
        if (older) {
            Path old = Path.of(System.getProperty("user.dir")).toAbsolutePath();
            while (!Files.isDirectory(old.resolve("modules/banking"))) {
                old = old.getParent();
            }
            Files.copy(old.resolve("modules/banking/java/banking-service/src/test/resources/site-engines/market-risk-1.4.0.yaml"), engines.resolve("market-risk.yaml"),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        return PackagedServer.start(work, PackagedServer.sharedLake(), PackagedServer.DATA_AS_OF, Map.of());
    }

    /** The answer once the engine has opened the date. */
    private static JsonNode ask(PackagedServer s, String path) throws Exception {
        long end = System.nanoTime() + 300_000_000_000L;
        while (true) {
            PackagedServer.Answer a = s.exchange("GET", path, null);
            if (a.status() == 200) {
                return a.json();
            }
            assertThat(a.text()).as(path).contains("\"busy\":true");
            assertThat(System.nanoTime()).as(path + ": " + a.text()).isLessThan(end);
            Thread.sleep(500);
        }
    }

    private static void same(PackagedServer s, String rule, int window) throws Exception {
        SoftAssertions soft = new SoftAssertions();
        JsonNode root = null;
        for (String by : List.of("/scope?scope=NODE:MGMT~BANK", "/scope/contributions?by=child&scope=NODE:MGMT~BANK", "/scope/contributions?by=position&scope=NODE:MGMT~BANK")) {
            JsonNode engine = ask(s, VAR + by + DAY);
            JsonNode own = ask(s, VAR + by + DAY + "&path=in-tree");
            soft.assertThat(engine.path("path").asText()).as(by).isEqualTo("engine");
            if (root == null) {
                root = engine;
                soft.assertThat(engine.path("confidence").asDouble()).isEqualTo(0.95);
                for (String f : List.of("var", "es", "k", "confidence", "esConfidence")) {
                    soft.assertThat(engine.get(f)).as(f).isNotNull().isEqualTo(own.get(f));
                }
                soft.assertThat(engine.at("/provenance/method").asText().contains("interpolated")).as("the rule's label: " + engine.at("/provenance/method")).isEqualTo(rule.equals("interpolated"));
                soft.assertThat(engine.at("/provenance/components").asText()).contains("on the " + window + " scenarios");
            } else {
                soft.assertThat(engine.path("rows").size()).as(by).isEqualTo(own.path("rows").size()).isPositive();
                for (int i = 0; i < own.path("rows").size(); i++) {
                    for (String f : List.of("key", "component")) {
                        soft.assertThat(engine.path("rows").get(i).get(f)).as(by + " " + i + " " + f).isEqualTo(own.path("rows").get(i).get(f));
                    }
                }
            }
        }
        soft.assertAll();
        System.out.println("site settings: " + rule + " " + window + ", VaR " + root.path("var"));
    }

    @Test
    void theSitesSettingsAreTheEnginesBesideAnOlderEngineFile() throws Exception {
        try (PackagedServer s = start("older", "interpolated", 3, false, true)) {
            same(s, "interpolated", 3);
        }
    }

    @Test
    void theOtherDocumentedWord() throws Exception {
        try (PackagedServer s = start("kth", "kth-worst", 1, true, false)) {
            same(s, "kth-worst", 1);
        }
    }

    @Test
    void aSpellingTheEngineDoesNotTakeClosesItsRouteOnly() throws Exception {
        try (PackagedServer s = start("spelling", "Interp", 5, true, false)) {
            PackagedServer.Answer a = s.exchange("GET", VAR + "/scope?scope=NODE:MGMT~BANK" + DAY, null);
            assertThat(a.status()).as(a.text()).isEqualTo(503);
            assertThat(a.json().path("detail").asText()).contains("config/engines/var.yaml").contains("drishti.module.banking.var.rank-rule is 'Interp'").contains("Write interpolated there");
            assertThat(ask(s, VAR + "/scope?scope=NODE:MGMT~BANK" + DAY + "&path=in-tree").at("/provenance/method").asText()).contains("interpolated");
            assertThat(s.get("/api/v1/risk/exposure/scope?scope=BANK" + DAY).path("path").asText()).as("exposure").isEqualTo("engine");
        }
    }
}
