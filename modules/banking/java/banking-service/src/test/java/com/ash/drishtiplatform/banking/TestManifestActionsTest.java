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

import com.ash.drishtiplatform.lake.tck.TestRoots;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * The module tests read Banking's manifest from the test class path (META-INF/drishti/module.yaml, as a jar ships it): its actions are the ones
 * modules/banking/module.yaml declares, so the limit breach flow the tests offer is the one the module ships.
 */
class TestManifestActionsTest {

    @Test
    void theTestManifestDeclaresTheModulesActions() throws Exception {
        ObjectMapper yaml = new ObjectMapper(new YAMLFactory());
        JsonNode shipped = yaml.readTree(Files.readString(Path.of(TestRoots.repo()).resolve("modules/banking/module.yaml"))).path("actions");
        JsonNode copy;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("META-INF/drishti/module.yaml")) {
            copy = yaml.readTree(in).path("module").path("actions");
        }
        assertThat(shipped.isArray() && shipped.size() > 0).as("module.yaml declares actions").isTrue();
        assertThat(copy).isEqualTo(shipped);
    }
}
