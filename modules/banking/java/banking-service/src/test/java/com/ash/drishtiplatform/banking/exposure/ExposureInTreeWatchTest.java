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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.framework.server.security.TokenVerifier;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The server's own route on a date whose newest run cannot be used: every answer says which figures it has, and nothing is made to keep of them. */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/exposure-api", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.simulation-run=ccr-lake", "drishti.sources.routes.exposure-path=ccr-lake",
        "drishti.sources.routes.netting-set=ccr-lake", "drishti.sources.routes.csa=ccr-lake", "drishti.sources.routes.collateral-balance=ccr-lake",
        "drishti.sources.routes.counterparty=ccr-lake", "drishti.sources.routes.counterparty-group=ccr-lake",
        "drishti.sources.routes.exposure-result=exposure-engine", "drishti.module.banking.exposure.route=in-tree",
        "drishti.ccr.exposure.official.on-start=false", "drishti.ccr.exposure.close-grace-seconds=0", "drishti.var.official.on-start=false",
        "drishti.ccr.exposure.version-check=10s",                        // a new try says "loading" again: longer than the asks after the failure
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.security.roles.agg.kinds[0]=*", "drishti.security.roles.agg.raw=true", "drishti.ccr.exposure.access.agg[CP-1]=aggregate",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class ExposureInTreeWatchTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("exposure-api");
    }

    private static final String EXP = "/api/v1/risk/exposure";
    private static final String HEADER = "X-Drishti-Warning";
    private static final LocalDate DAY = LocalDate.of(2026, 10, 2);     // the Homes' today
    private static final LocalDate BEFORE = DAY.minusDays(1);
    static Path lake;

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "exposure-in-tree-watch-" + System.nanoTime())).toAbsolutePath();
        ExposureLakeFixture.write(lake, BEFORE, 2, null, true);
        ExposureLakeFixture.write(lake, DAY, 1, null, true);
        r.add("test-connectors.ccr-lake.root", lake::toString);
        r.add("drishti.ccr.exposure.official.root", lake::toString);
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired ExposureService service;
    @Autowired ExposureHomeMeasures homes;
    @Autowired ExposureFigures pages;
    final ObjectMapper json = new ObjectMapper();

    private MockHttpServletResponse as(String role, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + tokens.mint("rita", List.of(role), 300))).andReturn().getResponse();
    }

    private MockHttpServletResponse scope(String role, String scope) throws Exception {
        return as(role, get(EXP + "/scope").param("scope", scope).param("asOf", DAY.toString()));
    }

    private MockHttpServletResponse capture() throws Exception {
        return as("risk", post(EXP + "/captures").contentType("application/json").content("{\"scope\": \"BANK\"}").param("asOf", DAY.toString()));
    }

    private static void aRunThatCannotBeUsed() throws Exception {
        ExposureLakeFixture.table(lake, lake.resolve("_work"), "simulation-run", "RUN_ID", List.of(Map.of("RUN_ID", "XR-" + DAY + "-02", "BUSINESS_DATE", DAY.toString(),
                "PATHS", ExposureLakeFixture.P, "CURRENCY", "EUR", "BATCH_ID", "XB-2", "COMPUTED_AT", DAY + "T23:50:00Z", "STATUS", "complete")), List.of(), null);
    }

    private String note() throws Exception {
        var doc = new com.ash.drishtiplatform.api.EntityDocument(new com.ash.drishtiplatform.api.EntityRef("counterparty", "CP-1"),
                new com.ash.drishtiplatform.api.DataNode.Obj(Map.of()), null, false);
        return com.ash.drishtiplatform.api.compute.Viewer.call(new com.ash.drishtiplatform.api.compute.Viewer("rita", List.of("risk"), ""),
                () -> String.valueOf(pages.augment(doc, com.ash.drishtiplatform.api.AsOf.of(DAY)).data()));
    }

    /** Nothing is kept of figures said to be of an earlier load; what was kept before is still read. */
    private void nothingIsKept(String kept, String said) throws Exception {
        MockHttpServletResponse refused = capture();
        assertThat(refused.getStatus()).as("a capture: the inconsistent run's refusal").isEqualTo(409);
        assertThat(refused.getContentAsString()).contains(said);
        assertThat(as("risk", get(EXP + "/captures/" + kept + "/csv")).getStatus()).as("the capture made before").isEqualTo(200);
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();       // the test thread's one request keeps its answers: a Home is asked anew
        Principal rita = new Principal("rita", List.of("risk"), null);
        assertThat(homes.kpi(rita, "PFE", Map.of(), DAY)).isEmpty();
        assertThat(homes.kpi(rita, "CPTY", Map.of(), DAY)).isEmpty();
        assertThat(note()).contains(said);
    }

    /** First the open date's new version fails (the version before answers), then the date is opened anew (the date before answers). */
    @Test
    void ofARunThatCannotBeUsedNothingIsKept() throws Exception {
        MockHttpServletResponse first = scope("risk", "BANK");
        assertThat(first.getStatus()).as(first.getContentAsString()).isEqualTo(200);
        assertThat(first.getHeader(HEADER)).as("the newest").isNull();
        JsonNode newest = json.readTree(first.getContentAsString());
        MockHttpServletResponse c = capture();
        assertThat(c.getStatus()).as(c.getContentAsString()).isLessThan(300);
        String kept = json.readTree(c.getContentAsString()).get("id").asText();
        assertThat(homes.kpi(new Principal("rita", List.of("risk"), null), "PFE", Map.of(), DAY)).isPresent();

        aRunThatCannotBeUsed();
        long end = System.nanoTime() + 60_000_000_000L;
        MockHttpServletResponse a = scope("risk", "BANK");
        while (a.getHeader(HEADER) == null || !a.getHeader(HEADER).contains("could not be loaded")) {
            assertThat(System.nanoTime()).as("the failed load is said: " + a.getHeader(HEADER)).isLessThan(end);
            Thread.sleep(200);
            a = scope("risk", "BANK");
        }
        JsonNode said = json.readTree(a.getContentAsString());
        assertThat(said.get("peakPfe")).as("the figure of the version before").isEqualTo(newest.get("peakPfe"));
        assertThat(a.getHeader(HEADER)).as("the cause can name a row: not in the header").doesNotContain("EUR");
        assertThat(said.get("warnings")).as("said once").hasSize(1);
        assertThat(said.at("/provenance/warnings").toString()).as("who sees everything is told why").contains("EUR").containsOnlyOnce("could not be loaded");
        assertThat(newest.get("flags").toString()).doesNotContain("stale-run");
        assertThat(said.get("flags").toString()).as("also where the answer was kept from before").contains("stale-run");
        MockHttpServletResponse limited = scope("agg", "CPTY:CP-1");
        assertThat(limited.getStatus()).as(limited.getContentAsString()).isEqualTo(200);
        assertThat(limited.getContentAsString() + limited.getHeader(HEADER)).contains("could not be loaded").doesNotContain("EUR").doesNotContain("XR-" + DAY + "-02");
        nothingIsKept(kept, "could not be loaded");

        service.reload(DAY);
        MockHttpServletResponse b = scope("risk", "BANK");
        assertThat(b.getStatus()).as(b.getContentAsString()).isEqualTo(200);
        JsonNode before = json.readTree(b.getContentAsString());
        assertThat(before.get("businessDate").asText()).isEqualTo(BEFORE.toString());
        assertThat(before.at("/provenance/warnings").toString()).contains("EUR").contains("answered from " + BEFORE + " instead");
        assertThat(b.getHeader(HEADER)).isEqualTo("the newest run is not consistent; answered from " + BEFORE + " instead");
        limited = scope("agg", "CPTY:CP-1");
        assertThat(limited.getContentAsString() + limited.getHeader(HEADER)).contains("answered from " + BEFORE + " instead").doesNotContain("EUR");
        nothingIsKept(kept, "the newest run is not consistent");
    }
}
