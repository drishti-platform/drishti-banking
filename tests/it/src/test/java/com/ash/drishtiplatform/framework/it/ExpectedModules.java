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
package com.ash.drishtiplatform.framework.it;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * The loud check of a packaged-server run (the framework's ExpectedModules of i9d, the packaged-server half): a module of the test install's
 * packages that the server refused (a {@code .dmod} stamped for another exec jar, a broken package) fails the run with the refusal's reason, never
 * a run that carries on without the module. Expected: {@code -Ddrishti.test.expect-modules} (comma list), else every {@code .dmod} of
 * {@code drishti.modules.home} (banking and trading_systems among them).
 */
final class ExpectedModules {

    private static final String REFUSED = "module refused: ";

    private ExpectedModules() {
    }

    /** The module ids expected: the property, or the packages' ids ({@code banking-1.0.0.dmod} is {@code banking}). */
    static Set<String> expected() {
        String set = System.getProperty("drishti.test.expect-modules", "").strip();
        if (!set.isEmpty()) {
            return new TreeSet<>(Arrays.stream(set.split(",")).map(String::strip).filter(x -> !x.isEmpty()).toList());
        }
        Set<String> ids = new TreeSet<>();
        String home = System.getProperty("drishti.modules.home");
        if (home == null || !Files.isDirectory(Path.of(home))) {
            return ids;
        }
        try (Stream<Path> s = Files.list(Path.of(home))) {
            s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".dmod"))
                    .forEach(n -> ids.add(n.substring(0, n.length() - ".dmod".length()).replaceFirst("-\\d[\\w.]*$", "")));
        } catch (IOException e) {
            throw new IllegalStateException("the packages cannot be listed: " + e, e);
        }
        return ids;
    }

    /** Fails with the refusal lines (the reasons) of the expected modules in the server's log. */
    static void check(List<String> logLines, Set<String> expected, String where) {
        List<String> refused = new ArrayList<>();
        for (String line : logLines) {
            int at = line.indexOf(REFUSED);
            if (at >= 0) {
                String rest = line.substring(at + REFUSED.length());
                String id = rest.split("[ :]", 2)[0];
                if (expected.contains(id)) {
                    refused.add(rest);
                }
            }
        }
        if (!refused.isEmpty()) {
            throw new IllegalStateException("an expected module was refused (" + where + "), so this run would go on without it: "
                    + String.join(" | ", refused) + ". Pack the application against this framework's exec jar (python3 tools/app.py pack), or name the "
                    + "modules this run expects with -Ddrishti.test.expect-modules=");
        }
    }

    /** The check of a server that is ready: its log ({@code <work>/server.log}), against the expected modules. */
    static void check(Path work) {
        Path log = work.resolve("server.log");
        try {
            check(Files.exists(log) ? List.of(new String(Files.readAllBytes(log), StandardCharsets.UTF_8).split("\n")) : List.of(), expected(), log.toString());
        } catch (IOException e) {
            throw new IllegalStateException("the server log cannot be read: " + e, e);
        }
    }
}
