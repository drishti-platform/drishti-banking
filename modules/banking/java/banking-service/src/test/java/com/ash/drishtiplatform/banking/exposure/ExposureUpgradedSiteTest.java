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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.ash.drishtiplatform.banking.official.RiskEngineJars;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.framework.server.security.TokenVerifier;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * An upgraded site on the shipped route: its own {@code config/engines/ccr.yaml} is the one of Banking 1.4.0, over the shipped file, and it has changed
 * {@code limit-confidence}. The engine runs and computes at the site's value.
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/exposure-pre-deal-api", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.simulation-run=ccr-lake", "drishti.sources.routes.exposure-path=ccr-lake",
        "drishti.sources.routes.netting-set=ccr-lake", "drishti.sources.routes.csa=ccr-lake", "drishti.sources.routes.collateral-balance=ccr-lake",
        "drishti.sources.routes.counterparty=ccr-lake", "drishti.sources.routes.counterparty-group=ccr-lake",
        "drishti.sources.routes.credit-limit=ccr-lake", "drishti.sources.routes.exposure-result=exposure-engine",
        "drishti.ccr.exposure.official.on-start=false", "drishti.ccr.exposure.close-grace-seconds=0", "drishti.var.official.on-start=false",
        "drishti.module.banking.exposure.route=engine", "drishti.engine-lib.poll-seconds=1",
        "DRISHTI_ENGINES_DIR=${drishti.test.dir}/site-engines/exposure-upgraded-server", "drishti.module.banking.exposure.limit-confidence=0.75",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.roles.admin.kinds[0]=*", "drishti.security.roles.admin.raw=true", "drishti.security.roles.admin.admin=true",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class ExposureUpgradedSiteTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("exposure-pre-deal-api");
        try (var old = ExposureUpgradedSiteTest.class.getResourceAsStream("/site-engines/ccr-1.4.0.yaml")) {
            Files.write(com.ash.drishtiplatform.framework.server.TestRun.dir("site-engines/exposure-upgraded-server").resolve("ccr.yaml"), old.readAllBytes());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "exposure-upgraded-" + System.nanoTime())).toAbsolutePath();
        ExposureAccessEngineRouteTest.write(lake);
        r.add("test-connectors.ccr-lake.root", lake::toString);
        r.add("drishti.ccr.exposure.official.root", lake::toString);
        Path engines = RiskEngineJars.folder("ccr");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;

    private String ask(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + tokens.mint("ada", List.of("admin"), 300))).andReturn().getResponse().getContentAsString();
    }

    @Test
    void theEngineRunsAtTheSitesValue() throws Exception {
        String why = "";
        for (JsonNode e : new ObjectMapper().readTree(ask(get("/api/v1/admin/engines/host"))).findParents("problems")) {
            why += "ccr".equals(e.path("id").asText()) ? e.path("problems").toString() : "";
        }
        assertThat(why).as("what the host has against the engine").isIn("", "[]");
        JsonNode a = null;
        long end = System.nanoTime() + 90_000_000_000L;
        while (a == null || a.path("epe").isMissingNode() && System.nanoTime() < end) {
            a = new ObjectMapper().readTree(ask(get("/api/v1/risk/exposure/scope").param("scope", "CPTY:CP-ALFA").param("asOf", LocalDate.of(2026, 10, 2).toString())));
            Thread.sleep(250);
        }
        assertThat(a.path("path").asText()).as(a.toString()).isEqualTo("engine");
        assertThat(a.path("confidence").asDouble()).isEqualTo(0.75);
        JsonNode own = new ObjectMapper().readTree(ask(get("/api/v1/risk/exposure/scope").param("scope", "CPTY:CP-ALFA").param("asOf", "2026-10-02").param("path", "in-tree")));
        assertThat(a.get("peakPfe")).isEqualTo(own.get("peakPfe"));
    }
}
