/*
 * Drishti Risk · market and counterparty risk as engines.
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
package com.ash.drishtiplatform.banking.compute.quantcheck;

import com.ash.drishtiplatform.banking.compute.frtb.FrtbParams;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** The FRTB parameter files as Drishti Quant carries them (Banking's copy has no built-in): the bytes the golden hashes were taken over. */
final class Own {

    private Own() {}

    static byte[] bytes(String name) {
        try {
            return Files.readAllBytes(Path.of(System.getProperty("quant.params.dir")).resolve(name));
        } catch (IOException e) {
            throw new IllegalArgumentException("the product lacks its parameter file " + name, e);
        }
    }

    static FrtbParams builtIn() {
        return FrtbParams.parse(bytes("frtb-sa-sbm.yaml"), bytes("frtb-sa-drc-rrao.yaml"), Map.of());
    }
}
