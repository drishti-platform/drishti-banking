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
package com.ash.drishtiplatform.banking.hot;

import com.ash.drishtiplatform.api.pluginkit.DataDir;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.PropertyResolver;

/**
 * The folder a tier kept its hot files in before the node's hot memory (i12): {@code <data folder>/<sub>}, the data folder being this server's
 * own ({@code drishti.data.dir}, a site's YAML included). Its files of the old layout are removed once, at start; the hot memory writes its own.
 *
 * <p>It deletes files, so it is narrow: only that one folder, only names with the old tier's endings, never through a link that leaves the data
 * folder, and never when the hot memory's folder is that folder or lies in it. A folder a site named with the old key is left as it is; one line
 * says it can be removed by hand.
 */
public final class OldHotFolder {

    private static final Logger LOG = LoggerFactory.getLogger(OldHotFolder.class);

    private OldHotFolder() {
    }

    /**
     * Removes the old files of one tier; returns how many. Never throws for what it finds on the disk.
     *
     * @param env the server's settings; null (a tier made without a server): nothing is done
     * @param key the old setting of the folder, and {@code variable} its old environment variable
     * @param sub the folder under the data folder, e.g. {@code var/hot}
     * @param hotRoot the hot memory's folder
     * @param endings the endings of the old tier's own files
     */
    public static int tidy(PropertyResolver env, String key, String variable, String sub, Path hotRoot, List<String> endings) {
        if (env == null) {
            return 0;
        }
        Path data = Path.of(env.getProperty("drishti.data.dir", DataDir.root())).toAbsolutePath().normalize();
        Path old = data.resolve(sub);
        String named = env.getProperty(key, env.getProperty(variable, ""));
        if (!named.isBlank() && !Path.of(named.trim()).toAbsolutePath().normalize().equals(old)) {
            LOG.info("hot files: the folder {} ({}) is no longer used and is left as it is; it can be removed by hand", named.trim(), key);
            return 0;
        }
        if (!Files.isDirectory(old) || hotRoot.toAbsolutePath().normalize().startsWith(old)) {
            return 0;
        }
        int n = 0;
        try {
            if (!old.toRealPath().startsWith(data.toRealPath())) {
                LOG.info("hot files: the old folder {} is a link out of the data folder and is left as it is; it can be removed by hand", old);
                return 0;
            }
            List<Path> all;
            try (Stream<Path> s = Files.walk(old)) {                      // links are not followed; the deepest first
                all = s.sorted(Comparator.reverseOrder()).toList();
            }
            for (Path p : all) {
                if (Files.isRegularFile(p, java.nio.file.LinkOption.NOFOLLOW_LINKS) && endings.stream().anyMatch(p.getFileName().toString()::endsWith)) {
                    Files.deleteIfExists(p);
                    n++;
                } else if (Files.isDirectory(p, java.nio.file.LinkOption.NOFOLLOW_LINKS) && empty(p)) {
                    Files.deleteIfExists(p);
                }
            }
        } catch (IOException e) {
            LOG.warn("hot files: the old folder {} could not be tidied: {}", old, e.toString());
        }
        if (n > 0) {
            LOG.info("hot files: {} files of the old folder {} removed (the files live in {} now)", n, old, hotRoot);
        }
        return n;
    }

    private static boolean empty(Path dir) throws IOException {
        try (Stream<Path> in = Files.list(dir)) {
            return in.findAny().isEmpty();
        }
    }
}
