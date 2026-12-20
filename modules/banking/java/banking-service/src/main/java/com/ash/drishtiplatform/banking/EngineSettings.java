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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.env.Environment;

/**
 * A setting of the module that an engine computes with too: the engine's file ({@code config/engines/<engine>.yaml}, {@code options:}) hands it on.
 * When the engine would compute with another value than the module's words and labels say, the server does not start.
 */
public final class EngineSettings {

    private EngineSettings() {}

    /**
     * The options of an engine's file as the host gives them to the engine: the module's default with the site's file over it, key over key, each
     * placeholder read from this environment. Null when there is no such file: the engine does not run then.
     */
    public static Map<String, String> options(Environment env, String engine) {
        List<Path> layers = com.ash.drishtiplatform.framework.packs.PackPaths.scan(env, "engines").stream()
                .filter(l -> l.name().equals(engine + ".yaml")).map(l -> l.path()).toList();
        if (layers.isEmpty()) {
            return null;
        }
        Object at;
        try {
            at = new org.yaml.snakeyaml.Yaml().load(com.ash.drishtiplatform.framework.common.resolution.ModuleResources.merged(layers));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String k : List.of("drishti", "engines", engine, "options")) {
            at = at instanceof Map<?, ?> m ? m.get(k) : null;
        }
        Map<String, String> out = new LinkedHashMap<>();
        if (at instanceof Map<?, ?> m) {
            m.forEach((k, v) -> out.put(String.valueOf(k), v == null ? "" : env.resolvePlaceholders(String.valueOf(v))));
        }
        return out;
    }

    /**
     * Refuses the start unless the engine's option says what the module reads.
     *
     * @param options the engine's options ({@link #options})
     * @param setting the module's setting, as the site writes it
     * @param value what the module made of it
     * @param option the engine's option
     * @param unset what the engine takes without the option
     * @param route the setting that names the route, for the way out in the message
     */
    public static void same(Environment env, String engine, Map<String, String> options, String setting, Object value, String option, Object unset, String route) {
        String told = options.getOrDefault(option, String.valueOf(unset));
        if (!equal(told, value)) {
            throw new IllegalStateException(setting + " is " + env.getProperty(setting, "not set") + ", read as " + value + ", and the engine " + engine
                    + " would compute with " + (told.isBlank() ? "an empty value" : told) + " (options." + option + " in config/engines/" + engine
                    + ".yaml). The figures would not be what their label says, so the server does not start: write a value both take, take options." + option
                    + " out of the site's file, or set " + route + ": in-tree.");
        }
    }

    private static boolean equal(String told, Object value) {
        if (value instanceof Number n) {
            try {
                return Double.parseDouble(told.trim()) == n.doubleValue();
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return told.equals(String.valueOf(value));
    }
}
