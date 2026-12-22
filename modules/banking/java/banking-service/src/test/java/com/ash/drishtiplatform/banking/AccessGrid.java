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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * The access grid (tests/access/access_grid.tsv at the repository's root): one row for each module x way out x role class with the result
 * the cell must give. A family's grid test reads the cells whose evidence names it and runs each against its one server: a cell it does not
 * know fails, so a row added to the grid is a check to write, never a cell passed by silence.
 */
public final class AccessGrid {

    private AccessGrid() {}

    /** The grid file, found from the working folder up (the module's folder in a Maven run, the repository's in an IDE). */
    public static Path file() {
        for (Path p = Path.of("").toAbsolutePath(); p != null; p = p.getParent()) {
            Path f = p.resolve("tests/access/access_grid.tsv");
            if (Files.isRegularFile(f)) {
                return f;
            }
        }
        throw new IllegalStateException("no tests/access/access_grid.tsv above " + Path.of("").toAbsolutePath());
    }

    /** The ids of the cells whose evidence names {@code test} (path#test), in the file's order. */
    public static Stream<String> cells(String test) {
        List<String> out = new ArrayList<>();
        try {
            List<String> lines = Files.readAllLines(file(), StandardCharsets.UTF_8);
            List<String> head = null;
            for (String line : lines) {
                if (line.startsWith("#") || line.isBlank()) {
                    continue;
                }
                List<String> cols = List.of(line.split("\t", -1));
                if (head == null) {
                    head = cols;
                    continue;
                }
                String evidence = cols.get(head.indexOf("evidence"));
                for (String e : evidence.split(";")) {
                    if (e.endsWith("#" + test)) {
                        out.add(cols.get(head.indexOf("id")));
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (out.isEmpty()) {
            throw new IllegalStateException("no cell of the access grid names " + test);
        }
        return out.stream();
    }
}
