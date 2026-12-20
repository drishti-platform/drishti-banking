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

import com.ash.drishtiplatform.api.hot.HotInputs;
import com.ash.drishtiplatform.api.hot.HotStamping;
import com.ash.drishtiplatform.framework.server.hot.HotConfig;
import com.ash.drishtiplatform.framework.server.hot.HotMappers;
import com.ash.drishtiplatform.framework.server.hot.HotMemoryService;
import com.ash.drishtiplatform.framework.server.hot.HotPaths;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/** A hot memory of its own in a folder, as the node makes it (the builders run inline), and a VaR tier over it, for the tests that make the tier alone. */
public final class VarHotNode {

    private VarHotNode() {
    }

    /** The hot memory over {@code hotDir}. */
    public static HotMemoryService service(Path hotDir) {
        return service(hotDir, java.time.Clock.systemUTC());
    }

    /** The same with the clock its checks go by. */
    static HotMemoryService service(Path hotDir, java.time.Clock clock) {
        try {
            Map<String, String> cfg = Map.of("drishti.hot.dir", hotDir.toString());
            return new HotMemoryService(HotConfig.from(cfg::get, hotDir.getParent()), new HotPaths(hotDir, List.of()), HotMappers.files(),
                    (spec, d) -> new HotInputs(spec.target(), d, ((HotStamping) spec.builder()).dayStamps(d), Map.of()),
                    Executors.newCachedThreadPool(r -> {
                        Thread t = new Thread(r, "test-hot-build");
                        t.setDaemon(true);
                        return t;
                    }), clock, x -> { });
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** A VaR tier over a hot memory in {@code hotDir}. */
    static VarTier tier(VarProperties.Tier settings, Path hotDir) {
        return new VarTier(settings, service(hotDir), hotDir,
                List.of("var-test"));
    }
}
