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

import com.ash.drishtiplatform.framework.engine.source.SourceRegistry;
import com.ash.drishtiplatform.framework.packs.Pack;
import com.ash.drishtiplatform.framework.packs.PackRegistry;
import com.ash.drishtiplatform.framework.registry.AccessRegistry;
import com.ash.drishtiplatform.framework.server.engines.EngineRegistry;
import com.ash.drishtiplatform.framework.server.security.TokenVerifier;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The news_and_events module off (a content module: the news-and-markets, official-news and gdelt-events packs, their functions): every
 * one of its packs and their connectors is gone and its functions are off, while the external_data module (the world, development, central
 * bank, statistics and OECD packs and both lenses), the banking module (its beans, engines and API) and the reference data are unaffected.
 */
@Tag("module")
@Tag("module-banking")
@SpringBootTest(properties = {"drishti.modules.news_and_events.enabled=false", "drishti.rachana.hot-reload=false",
        "drishti.packs.enabled=core,market_data,gleif,us-equities,world-economy,news-and-markets,world-development,central-banks,"
                + "national-statistics,oecd,official-news,gdelt-events",
        "drishti.sources.plugins.demo.enabled=false",
        "drishti.security.enabled=true", "drishti.security.secret=test-secret-that-is-at-least-32-bytes-long",
        "drishti.identity.database-url=jdbc:sqlite:target/identity-${random.uuid}/identity.db"})
@AutoConfigureMockMvc
class NewsAndEventsModuleOffTest {

    static final List<String> PACKS = List.of("news-and-markets", "official-news", "gdelt-events");

    @Autowired AccessRegistry registry;
    @Autowired PackRegistry packs;
    @Autowired SourceRegistry sources;
    @Autowired EngineRegistry engines;
    @Autowired MockMvc mvc;
    @Autowired TokenVerifier tokens;

    @Test
    void everyPackOfItAndItsConnectorsAreGone() throws Exception {
        assertThat(registry.moduleOn("news_and_events")).isFalse();
        List<String> loaded = packs.packs().stream().map(Pack::name).toList();
        assertThat(loaded).contains("core", "market_data", "gleif", "us-equities", "world-economy", "central-banks").doesNotContainAnyElementsOf(PACKS);
        List<String> theirs = new ArrayList<>();
        ObjectMapper yaml = new ObjectMapper(new YAMLFactory());
        for (String p : PACKS) {
            JsonNode pack = yaml.readTree(com.ash.drishtiplatform.framework.common.resolution.ConfigResolution.repository(Path.of(System.getProperty("drishti.packs.dir", "../../../../config/packs")).toAbsolutePath().normalize().getParent().getParent()).packDir(p).resolve("pack.yaml").toFile());
            assertThat(pack.path("domain").asText()).as(p).isEqualTo("news_and_events");
            pack.path("connectors").fieldNames().forEachRemaining(theirs::add);
        }
        assertThat(theirs).containsExactlyInAnyOrder("news-feed-store", "news-lookup", "news-lookup-cache", "news-store", "officialnews-store", "gdelt-store");
        assertThat(sources.connectorStatuses().keySet()).doesNotContainAnyElementsOf(theirs);
    }

    @Test
    void itsFunctionsAreGoneAndTheOthersAndBothLensesStay() {
        for (String w : List.of("NEWS", "PRESS", "PREL", "GDELT")) {
            assertThat(registry.functionOn(w)).as(w).isFalse();
        }
        for (String w : List.of("VAR", "EXP", "TRD", "USEQ", "LEI", "BI", "ECON", "WDI", "CBANK", "NSTAT", "OECD")) {
            assertThat(registry.functionOn(w)).as(w).isTrue();
        }
        assertThat(registry.lensOffered("publicsector")).isTrue();
        assertThat(registry.lensOffered("world")).isTrue();
        assertThat(registry.lensOffered("risk")).isTrue();
    }

    @Test
    void bankingIsUnaffected() throws Exception {
        assertThat(registry.moduleOn("banking")).isTrue();
        assertThat(engines.state("var")).isNotEqualTo(EngineRegistry.State.NOT_INSTALLED);
        String auth = "Bearer " + tokens.mint("rita", List.of("admin"), 300);
        assertThat(mvc.perform(get("/api/v1/risk/exposure/status").header("Authorization", auth)).andReturn().getResponse().getStatus()).isEqualTo(200);
    }
}
