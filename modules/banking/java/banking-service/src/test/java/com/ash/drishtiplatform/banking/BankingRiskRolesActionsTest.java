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
package com.ash.drishtiplatform.banking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.ash.drishtiplatform.framework.server.security.TokenVerifier;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The roles the market-risk pack ships, on a server with editing on: the limit breach actions are offered to the risk manager and the risk
 * officer and to nobody who only reads. No role is defined here: they are the pack's own.
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.rachana.hot-reload=false", "drishti.packs.enabled=core,market_data,trading,market-risk,counterparty-risk",
        "drishti.sources.plugins.demo.enabled=false", "drishti.genui.enabled=true",
        "drishti.edit.file=${user.dir}/src/test/resources/edit/edit.yaml", "DRISHTI_EDIT_ENABLED=true",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
class BankingRiskRolesActionsTest {

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;

    private List<String> offeredTo(String role) throws Exception {
        String out = mvc.perform(get("/api/v1/genui/actions").header("Authorization", "Bearer " + tokens.mint("rita", List.of(role), 300)))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode answer = new ObjectMapper().readTree(out);
        assertThat(answer.has("actions")).as(out).isTrue();
        return answer.path("actions").findValuesAsText("id");
    }

    @Test
    void theLimitActionsAreTheManagersAndTheOfficersAndNeverTheViewers() throws Exception {
        for (String role : List.of("risk-manager", "risk-officer")) {
            assertThat(offeredTo(role)).as(role).contains("var-limit.explain-breach", "var-limit.request-increase");
        }
        assertThat(offeredTo("risk-viewer")).doesNotContain("var-limit.explain-breach", "var-limit.request-increase");
    }
}
