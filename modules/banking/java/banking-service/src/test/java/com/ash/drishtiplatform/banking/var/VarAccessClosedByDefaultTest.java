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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.ash.drishtiplatform.api.kernel.health.HealthFigures;
import com.ash.drishtiplatform.banking.official.RiskEngineJars;
import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.framework.server.security.TokenVerifier;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.assertj.core.api.SoftAssertions;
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

/**
 * VaR closed by default (VAR_GUIDE.md section 9): with {@code drishti.module.banking.var.access-default: none} a role that opens the VaR kind and has no entry in
 * {@code drishti.var.access} sees no node, on the shipped route and the server's own, and is told why in words naming the setting; a role with an
 * entry sees its nodes as before; Admin → Health names the roles without one. (The other tests run with {@code all}: today's figures, unchanged.)
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-intraday-api", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.pnl-vector=risk-lake", "drishti.sources.routes.position=var-positions",
        "drishti.sources.routes.scenario-set=risk-lake", "drishti.sources.routes.var-limit=risk-lake",
        "drishti.var.hierarchies.MGMT.title=Management", "drishti.var.hierarchies.MGMT.levels=DESK > TT_BOOK",
        "drishti.var.hierarchies.MGMT.level-names=desk > book", "drishti.var.hierarchies.MGMT.ids=leaf",
        "drishti.var.hierarchies.MGMT.limits=var-limit", "drishti.var.hierarchies.LEGAL.title=Legal entity",
        "drishti.var.hierarchies.LEGAL.levels=LEGAL_ENTITY", "drishti.var.hierarchies.LEGAL.ids=leaf",
        "drishti.var.hierarchies.LEGAL.limits=var-limit",
        "drishti.sources.routes.scenario-pv=risk-lake", "drishti.sources.routes.fx-scenario=risk-lake", "drishti.sources.routes.fx-spot=risk-lake",
        "drishti.var.official.on-start=false", "drishti.var.official.publish=false",
        "drishti.module.banking.var.route=engine", "drishti.module.banking.var.consumers.route=engine",
        "drishti.engine-lib.poll-seconds=1", "drishti.var.version-check=1s",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.module.banking.var.access-default=none",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.security.roles.desk-y.kinds[0]=*", "drishti.security.roles.desk-y.raw=true", "drishti.var.access.desk-y[MGMT~DESK-Y]=positions",
        "drishti.module.banking.var.threads=2", "drishti.var.currencies[0]=USD", "drishti.var.tier.close-grace-seconds=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class VarAccessClosedByDefaultTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-intraday-api");
    }

    static final LocalDate DAY = VarLakeFixture.DAY;
    private static final String VAR = "/api/v1/risk/var";

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-closed-" + System.nanoTime())).toAbsolutePath();
        VarIntradayLake.morning(lake, DAY);
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        r.add("drishti.var.tier.dir", () -> lake.resolve("hot").toString());
        Path engines = RiskEngineJars.folder("market");
        r.add("drishti.engine-lib.path", engines::toString);
    }

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;
    @Autowired List<HealthFigures> health;
    final ObjectMapper json = new ObjectMapper();

    private MockHttpServletResponse as(String role, MockHttpServletRequestBuilder request, String route) throws Exception {
        MockHttpServletRequestBuilder r = request.param("asOf", DAY.toString()).header("Authorization", "Bearer " + tokens.mint(role + "-user", List.of(role), 300));
        return mvc.perform(route == null ? r : r.param("path", route)).andReturn().getResponse();
    }

    /** The engine answers the role with an entry (its first open of the date may say "Preparing"). */
    private MockHttpServletResponse answered(String role, MockHttpServletRequestBuilder request, String route) throws Exception {
        long end = System.nanoTime() + 90_000_000_000L;
        while (true) {
            MockHttpServletResponse a = as(role, request, route);
            if (a.getStatus() == 200 || System.nanoTime() > end) {
                return a;
            }
            Thread.sleep(250);
        }
    }

    @Test
    void aRoleWithoutAnEntrySeesNoNodeAndIsToldWhyOnBothRoutes() throws Exception {
        MockHttpServletResponse desk = answered("desk-y", get(VAR + "/scope").param("scope", "BANK"), null);
        assertThat(desk.getStatus()).as("a role with an entry sees its nodes: " + desk.getContentAsString()).isEqualTo(200);
        assertThat(json.readTree(desk.getContentAsString()).get("var").asDouble()).isPositive();
        SoftAssertions all = new SoftAssertions();
        for (String way : List.of("/scope?scope=BANK", "/scope/path?scope=BANK", "/scope/contributions?scope=BANK", "/tree?hierarchy=MGMT")) {
            for (String route : new String[] {null, "engine", "in-tree"}) {
                String[] u = way.split("\\?");
                MockHttpServletRequestBuilder r = get(VAR + u[0]);
                if (u.length > 1) {
                    String[] kv = u[1].split("=");
                    r = r.param(kv[0], kv[1]);
                }
                MockHttpServletResponse a = as("risk", r, route);
                all.assertThat(a.getStatus()).as(way + " path=" + route + ": " + a.getContentAsString()).isEqualTo(403);
                all.assertThat(a.getContentAsString()).as(way + " path=" + route).contains("VaR shows you no node", "drishti.module.banking.var.access-default")
                        .doesNotContain("\"var\":");
            }
        }
        all.assertAll();
    }

    @Test
    void healthNamesTheRolesWithoutAnEntry() {
        Object w = health.stream().filter(h -> h.key().equals("varAccessWarnings")).findFirst().orElseThrow().value();
        assertThat(w.toString()).contains("risk", "drishti.module.banking.var.access-default").doesNotContain("desk-y");
    }

    @Test
    void theRuleAlone() {
        assertThat(VarAccess.unlistedWarning(List.of())).isNull();
        assertThat(VarAccess.unlistedWarning(List.of("risk", "trader"))).startsWith("VaR shows no node to the roles risk, trader:");
        org.springframework.mock.env.MockEnvironment env = new org.springframework.mock.env.MockEnvironment().withProperty("drishti.security.enabled", "true");
        assertThat(VarConfiguration.closedByDefault(env)).as("the default: none").isTrue();
        assertThat(VarConfiguration.closedByDefault(env.withProperty(VarAccess.DEFAULT_SETTING, "all"))).as("all: as before").isFalse();
        assertThat(VarConfiguration.closedByDefault(new org.springframework.mock.env.MockEnvironment())).as("security off: nobody to close").isFalse();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> VarConfiguration.closedByDefault(
                new org.springframework.mock.env.MockEnvironment().withProperty(VarAccess.DEFAULT_SETTING, "some"))).hasMessageContaining("none or all");
    }
}
