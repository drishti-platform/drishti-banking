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
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MapPropertySource;

/**
 * The module's settings that an engine computes with too. The engine's file ({@code config/engines/<engine>.yaml}, {@code options:}) takes them in the
 * engine's words ({@link #handOver}); when the site's own file says another value than the module's labels, Banking does not start ({@link #same}).
 */
public final class EngineSettings {

    private EngineSettings() {}

    /**
     * Puts settings as an engine takes them (its words, the module's defaults applied) where the engine's file reads them
     * ({@code ${drishti.banking.<engine>.<option>:...}}): in this environment and, when the module runs in a context of its own, in the server's, which
     * the engine host reads. Done before the engines start. Returns what takes them out again.
     *
     * @param context the context the module runs in; null for this environment alone
     */
    public static Runnable handOver(Environment env, ApplicationContext context, String engine, Map<String, ?> options) {
        Map<String, Object> keys = new LinkedHashMap<>();
        options.forEach((k, v) -> keys.put("drishti.banking." + engine + "." + k, String.valueOf(v)));   // text only: nothing of the module's loader is kept
        String name = "the banking module's settings for the engine " + engine;
        Set<ConfigurableEnvironment> all = Collections.newSetFromMap(new IdentityHashMap<>());
        if (env instanceof ConfigurableEnvironment e) {
            all.add(e);
        }
        for (ApplicationContext c = context; c != null; c = c.getParent()) {
            if (c.getEnvironment() instanceof ConfigurableEnvironment e) {
                all.add(e);
            }
        }
        all.forEach(e -> {
            e.getPropertySources().remove(name);
            e.getPropertySources().addFirst(new MapPropertySource(name, keys));
        });
        return () -> all.forEach(e -> e.getPropertySources().remove(name));
    }

    /**
     * The options of an engine's file as the host gives them to the engine: the module's default with the site's file over it, key over key, each
     * placeholder read from this environment. Null when there is no such file: the engine does not run then.
     */
    public static Map<String, String> options(Environment env, String engine) {
        return block(env, engine, "options");
    }

    /** A block ({@code options}, {@code access}) of an engine's file as the host reads it; null when there is no such file. */
    private static Map<String, String> block(Environment env, String engine, String name) {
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
        for (String k : List.of("drishti", "engines", engine, name)) {
            at = at instanceof Map<?, ?> m ? m.get(k) : null;
        }
        Map<String, String> out = new LinkedHashMap<>();
        if (at instanceof Map<?, ?> m) {
            m.forEach((k, v) -> out.put(String.valueOf(k), v == null ? "" : env.resolvePlaceholders(String.valueOf(v))));
        }
        return out;
    }

    /**
     * Refuses the start when people are limited to a part of the figures and the engine's own routes ({@code /api/v1/engines/<engine>/...}), which do not
     * know those limits, are open to others than administrators: {@code access.direct} in the engine's file is not {@code admin}. No file, no check.
     *
     * @param limited whether any role is limited
     * @param levelsSetting the setting that limits them, for the message
     * @param routeSetting the setting of the module's route to the engine, for the way out in the message
     */
    public static void directAdminOnly(Environment env, String engine, boolean limited, String levelsSetting, String routeSetting) {
        Map<String, String> access = limited ? block(env, engine, "access") : null;
        if (access == null) {
            return;
        }
        String direct = access.getOrDefault("direct", "").trim();
        if (!direct.equals("admin")) {
            throw new IllegalStateException("config/engines/" + engine + ".yaml has drishti.engines." + engine + ".access.direct: " + (direct.isEmpty() ? "(empty)" : direct)
                    + " and " + levelsSetting + " limits what a role sees: the engine's own routes do not know these limits and would show the whole bank, so Banking "
                    + "does not start. Take access.direct out of the site's config/engines/" + engine + ".yaml, or write direct: admin there; or set " + routeSetting
                    + ": in-tree and drishti.engines." + engine + ".enabled: false.");
        }
    }

    /**
     * Refuses the start when the engine's file says another value than the module reads: an option the site wrote in its own file.
     *
     * @param options the engine's options ({@link #options})
     * @param setting the module's setting, as the site writes it
     * @param file the file the module's setting is in, for the message
     * @param value what the module made of it, in the engine's words
     * @param option the engine's option
     * @param unset what the engine takes without the option
     */
    public static void same(String engine, Map<String, String> options, String setting, String file, Object value, String option, Object unset) {
        String told = options.get(option);
        if (told == null && !equal(String.valueOf(unset), value)) {
            throw new IllegalStateException("config/engines/" + engine + ".yaml has no drishti.engines." + engine + ".options." + option + " and " + setting + " is " + value
                    + ": the engine would compute with " + unset + ", so Banking does not start. Its shipped file hands the value on: install the module's "
                    + engine + ".yaml again.");
        }
        if (told != null && !equal(told, value)) {
            throw new IllegalStateException("config/engines/" + engine + ".yaml sets drishti.engines." + engine + ".options." + option + ": "
                    + (told.isBlank() ? "(empty)" : told) + " and " + setting + " is " + value + ": the engine would compute with the one and the labels say the other, "
                    + "so Banking does not start. Take options." + option + " out of the site's config/engines/" + engine + ".yaml and write the value you mean as "
                    + setting + " in " + file + ".");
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
