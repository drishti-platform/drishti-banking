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

import com.ash.drishtiplatform.framework.server.PinnedBusinessDate;
import com.ash.drishtiplatform.framework.server.security.TokenVerifier;
import com.ash.drishtiplatform.lake.tck.TestRoots;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** The what-if's answer on {@link VarLakeFixture}: its exact bytes without a {@code limit}, and the figures at one that is asked. */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.sources.connectors-dir=${drishti.test.dir}/connectors/var-deleted-date", "drishti.rachana.hot-reload=false", "drishti.packs.enabled=finance",
        "drishti.sources.plugins.demo.enabled=false", "drishti.sources.routes.pnl-vector=risk-lake", "drishti.sources.routes.position=var-positions",
        "drishti.sources.routes.scenario-set=risk-lake", "drishti.sources.routes.var-limit=risk-lake", "drishti.sources.routes.fx-scenario=risk-lake",
        "drishti.var.hierarchies.MGMT.title=Management", "drishti.var.hierarchies.MGMT.levels=DESK > TT_BOOK",
        "drishti.var.hierarchies.MGMT.level-names=desk > book", "drishti.var.hierarchies.MGMT.ids=leaf",
        "drishti.var.hierarchies.MGMT.limits=var-limit", "drishti.sources.routes.var-result=var-engine",
        "drishti.var.official.on-start=false",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.security.roles.risk.kinds[0]=*", "drishti.security.roles.risk.raw=true",
        "drishti.module.banking.var.threads=2", "drishti.var.tier.close-grace-seconds=0",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
@Import(PinnedBusinessDate.class)
class VarWhatIfLimitTest {

    static {
        com.ash.drishtiplatform.framework.server.ConnectorFixtures.copy("var-deleted-date");
    }

    @DynamicPropertySource
    static void lake(DynamicPropertyRegistry r) throws Exception {
        Path lake = Files.createDirectories(Path.of(TestRoots.module(), "target", "var-whatif-lake-" + System.nanoTime())).toAbsolutePath();
        VarLakeFixture.write(lake);
        VarPvFixture.writeRates(lake, VarLakeFixture.DAY);                 // the scenario FX the engine route reads for the fixture's EUR trades
        r.add("test-connectors.risk-lake.root", lake::toString);
        r.add("drishti.var.official.root", lake::toString);
        r.add("lake.var.official.root", lake::toString);
    }

    private static final String ASK = "\"scope\": \"DESK:DESK-X\", \"items\": [{\"copyOf\": \"T1\", \"factor\": -1}]";

    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;

    private String whatIf(String body, int expected) throws Exception {
        return mvc.perform(post("/api/v1/risk/var/what-if").param("asOf", VarLakeFixture.DAY.toString())
                        .header("Authorization", "Bearer " + tokens.mint("rita", List.of("risk"), 300))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expected)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** What every answer of the fixture's day says: two of its records cannot be used (VarLakeFixture: T7's short vector, T8's null). */
    static final String LEFT_OUT = "2 of 9 records of the morning run of 2026-09-30 are left out of the figures: they cannot be used, the first: "
            + "DRS-5201 T7: the vector has 19 values; the scenario set has 20";

    /** The answer without a limit on the server's own route, byte for byte (the scope as asked is its canonical text); the engine route's twin has its own. */
    String golden() {
        return "{\"scope\":\"DESK:DESK-X\",\"canonical\":\"DESK:DESK-X\",\"businessDate\":\"2026-09-30\",\"currency\":\"USD\",\"confidence\":0.99,\"esConfidence\":0.975,\"before\":{\"var\":390,\"es\":390,\"stressedVar\":390},\"after\":{\"var\":360,\"es\":360,\"stressedVar\":360},\"change\":{\"var\":-30,\"es\":-30},\"items\":[{\"label\":\"-1 × T1\",\"factor\":-1.0,\"standaloneVar\":600,\"incrementalVar\":-30,\"incrementalAlone\":-30,\"componentVar\":600}],\"limit\":{\"limit\":1000,\"limitApplied\":\"standing\",\"useBefore\":0.39,\"useAfter\":0.36,\"statusBefore\":\"within\",\"status\":\"within\",\"near\":0.8},\"engine\":\"Java VaR engine (the server)\",\"note\":\"each hypothetical trade is a copy of a booked trade's P&L vector over the 20 scenario days, scaled by its factor, added to the scope; incremental VaR in the order listed; the stressed VaR is the largest VaR over any 20 consecutive scenario days\",\"warnings\":[\"" + LEFT_OUT + "\"]}";
    }

    @Test
    void withoutALimitTheAnswerIsByteForByteWhatItWas() throws Exception {
        assertThat(whatIf("{" + ASK + "}", 200)).isEqualTo(golden());
        assertThat(whatIf("{" + ASK + ", \"limit\": null}", 200)).isEqualTo(golden());
    }

    /** DESK-X is 390 before and 360 after (its own limit of 1000 is not used): 375 is breached before (1.04) and near after (0.96). */
    @Test
    void atATriedLimitTheServerSaysUseStatusAndHeadroom() throws Exception {
        String answer = whatIf("{" + ASK + ", \"limit\": 375}", 200);
        assertThat(answer).contains("\"limit\":{\"limit\":375,\"useBefore\":1.04,\"useAfter\":0.96,\"statusBefore\":\"breach\",\"status\":\"near\","
                + "\"headroomBefore\":-15,\"headroomAfter\":15,\"near\":0.8,\"whatIf\":true}");
        assertThat(whatIf("{" + ASK + ", \"limit\": \"360\"}", 200)).contains("\"status\":\"near\"").contains("\"headroomAfter\":0,");   // at the limit: not a breach
        assertThat(whatIf("{" + ASK + "}", 200)).contains("\"limit\":{\"limit\":1000,");                                    // nothing was kept
    }

    @Test
    void aLimitThatIsNotAPositiveNumberIsRefused() throws Exception {
        for (String bad : new String[] {"0", "-5", "0.5", "1e-320", "1e16", "\"much\"", "true", "\"NaN\""}) {
            assertThat(whatIf("{" + ASK + ", \"limit\": " + bad + "}", 400)).as(bad).contains("a what-if limit is a positive number");
        }
    }
}
