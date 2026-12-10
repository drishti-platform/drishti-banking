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
package com.ash.drishtiplatform.banking.it;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * The roots the tests of this project read, explicit: {@link #app} (this repository), {@link #framework} (the pinned framework, -Ddrishti.framework)
 * and {@link #view}, the repository as a framework checkout with this application in it: links only, written once per JVM under
 * {@code -Ddrishti.it.view.dir} (the root's target/it-view). In the view, {@code config/} is the site config the test servers get (the framework's with this repository's over
 * it, its {@code distributions/} with this repository's {@code distribution/} files), {@code modules/} holds this repository's two modules and the
 * framework's others (sources), {@code data/testdata} is the merged test data of the lake (tools/itlake.py), and docs, examples, the console,
 * tools and lib are the framework's. A test written for "the repository" (ConfigResolution.repository, ModuleHomes.source, the shipped packs,
 * the Help centre's files) reads the view.
 */
public final class Roots {

    private Roots() {
    }

    public static Path app() {
        return PackagedServer.REPO;
    }

    public static Path framework() {
        return PackagedServer.FW;
    }

    private static volatile Path VIEW;

    /** The repository view (see the class comment), as a string for the APIs that take one. */
    public static String viewString() {
        return view().toString();
    }

    public static synchronized Path view() {
        if (VIEW != null) {
            return VIEW;
        }
        try {
            Path fw = framework();
            Path app = app();
            Path dir = Path.of(System.getProperty("drishti.it.view.dir", System.getProperty("drishti.g14.dir") + "/view")).resolve("repository-" + ProcessHandle.current().pid())
                    .toAbsolutePath().normalize();
            if (Files.exists(dir)) {
                delete(dir);
            }
            Path config = Files.createDirectories(dir.resolve("config"));
            Path site = PackagedServer.siteConfig();
            try (Stream<Path> s = Files.list(site)) {
                for (Path c : s.toList()) {
                    if (!c.getFileName().toString().equals("distributions")) {
                        Files.createSymbolicLink(config.resolve(c.getFileName()), c);
                    }
                }
            }
            Path dist = Files.createDirectories(config.resolve("distributions"));
            for (Path from : List.of(site.resolve("distributions"), app.resolve("distribution"))) {
                try (Stream<Path> s = Files.list(from)) {
                    for (Path f : s.filter(Files::isRegularFile).toList()) {
                        Files.deleteIfExists(dist.resolve(f.getFileName()));
                        Files.createSymbolicLink(dist.resolve(f.getFileName()), f);
                    }
                }
            }
            Path modules = Files.createDirectories(dir.resolve("modules"));
            Set<String> mine = new TreeSet<>();
            try (Stream<Path> s = Files.list(app.resolve("modules"))) {
                for (Path m : s.filter(Files::isDirectory).toList()) {
                    mine.add(m.getFileName().toString());
                    Files.createSymbolicLink(modules.resolve(m.getFileName()), m);
                }
            }
            String rupaka = System.getenv("DRISHTI_RUPAKA_HOME");     // banking requires rupaka: its checkout's module folder joins the view
            if (rupaka != null && Files.isDirectory(Path.of(rupaka, "modules", "rupaka")) && mine.add("rupaka")) {
                Files.createSymbolicLink(modules.resolve("rupaka"), Path.of(rupaka, "modules", "rupaka"));
            }
            try (Stream<Path> s = Files.list(fw.resolve("modules"))) {
                for (Path m : s.filter(Files::isDirectory).toList()) {
                    if (!mine.contains(m.getFileName().toString())) {
                        Files.createSymbolicLink(modules.resolve(m.getFileName()), m);
                    }
                }
            }
            for (String part : List.of("docs", "examples", "drishti-console", "tools", "lib", "kernel", "drishti-sdk")) {
                if (Files.exists(fw.resolve(part))) {
                    Files.createSymbolicLink(dir.resolve(part), fw.resolve(part));
                }
            }
            Files.createDirectories(dir.resolve("data"));
            Files.createSymbolicLink(dir.resolve("data").resolve("testdata"), mergedTestData());
            VIEW = dir;
            return dir;
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException("the repository view cannot be written: " + e, e);
        }
    }

    /** The merged test data folder of tools/itlake.py (the framework's stock datasets and this repository's testdata/). */
    static Path mergedTestData() throws IOException, InterruptedException {
        Process p = new ProcessBuilder(PackagedServer.lakePython(), app().resolve("tools/itlake.py").toString(), "--framework", framework().toString(), "--merged-only")
                .redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).strip();
        if (p.waitFor() != 0) {
            throw new IllegalStateException("tools/itlake.py --merged-only failed: " + out);
        }
        String[] lines = out.split("\n");
        return Path.of(lines[lines.length - 1].strip());
    }

    private static void delete(Path dir) throws IOException {
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path p : s.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.delete(p);
            }
        }
    }
}
