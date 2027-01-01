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
package com.ash.drishtiplatform.banking.packs.distribution;

import com.ash.drishtiplatform.framework.packs.distribution.Distribution;
import com.ash.drishtiplatform.framework.packs.distribution.Distributions;
import com.ash.drishtiplatform.framework.packs.distribution.ModuleManifests;

import com.ash.drishtiplatform.lake.tck.TestRoots;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ash.drishtiplatform.framework.packs.PackPaths;
import com.ash.drishtiplatform.framework.packs.edition.Edition;
import com.ash.drishtiplatform.framework.packs.edition.EditionEnvironmentPostProcessor;
import com.ash.drishtiplatform.framework.packs.edition.Editions;
import com.ash.drishtiplatform.framework.server.edition.LensOffer;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

/** The distribution files (docs/architecture/KERNEL_AND_MODULES.md): each boots from its file alone, and each shows only its modules. */
@Tag("module")
@Tag("module-banking")
class DistributionsTest {

    static final Path DIR = Path.of(com.ash.drishtiplatform.banking.it.Roots.viewString(), "config", "distributions");
    static final Path MODULES = Path.of(com.ash.drishtiplatform.banking.it.Roots.viewString(), "modules");
    /** The checkout's modules in source mode (KERNEL_AND_MODULES.md section 4.2.1). */
    static final com.ash.drishtiplatform.framework.common.resolution.ModuleHomes SOURCE = com.ash.drishtiplatform.framework.common.resolution.ModuleHomes.source(com.ash.drishtiplatform.banking.it.Roots.view());
    static final String PRODUCT_DEFAULTS = "Config resource 'class path resource [application.yaml]' via location 'optional:classpath:/'";

    static StandardEnvironment boot(Object... site) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put(Distributions.DIR, DIR.toString());
        s.put(com.ash.drishtiplatform.framework.common.resolution.ModuleHomes.PROPERTY, SOURCE.toProperty());   // the checkout's modules, as a boot gives them
        s.put("drishti.packs.dir", "../../config/packs");
        for (int i = 0; i < site.length; i += 2) {
            s.put((String) site[i], site[i + 1]);
        }
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        env.getPropertySources().addLast(new MapPropertySource("site", s));
        env.getPropertySources().addLast(new MapPropertySource(PRODUCT_DEFAULTS, Map.of("drishti.packs.enabled", "${DRISHTI_PACKS:default}",
                "drishti.branding.product", "${DRISHTI_PRODUCT:Drishti}", "drishti.lenses", "${DRISHTI_LENSES:default}")));
        new EditionEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());
        return env;
    }

    static Distribution read(String name) {
        return Distributions.read(Distributions.file(DIR, name), DIR.resolve(Distributions.KERNEL), SOURCE, Path.of(com.ash.drishtiplatform.banking.it.Roots.viewString(), "config", "packs"));
    }

    @Test
    void eachDistributionBootsFromItsFileAlone() {
        for (String n : List.of("all", "risk", "finance")) {
            StandardEnvironment env = boot("drishti.distribution", n);
            assertThat(env.getProperty(EditionEnvironmentPostProcessor.INFO + ".id")).isEqualTo("drishti." + n);
            assertThat(env.getProperty("drishti.branding.product")).startsWith("Drishti");
        }
        assertThat(boot("distribution", "finance").getProperty("drishti.branding.product")).isEqualTo("Drishti Finance");   // --distribution=
        assertThat(boot("drishti.distribution", com.ash.drishtiplatform.banking.it.Roots.viewString() + "/config/distributions/drishti.risk.yaml").getProperty("drishti.branding.product"))
                .isEqualTo("Drishti Risk");                                                                                // a path
        assertThatThrownBy(() -> boot("drishti.distribution", "nosuch")).hasMessageContaining("no distribution file");
    }

    @Test
    void financeHasNoVarCommandsWordsOrEngines() {
        StandardEnvironment env = boot("drishti.distribution", "finance");
        Edition e = Editions.of(env);
        assertThat(e.distribution()).isTrue();
        assertThat(e.title()).isEqualTo("Drishti Finance");
        for (String c : List.of("VRES", "VOFF", "PNLV", "SPV", "EXP", "XPATH", "FRTB", "SACCR", "TRD", "POS")) {
            assertThat(e.commandShown(c)).as(c).isFalse();
        }
        for (String w : List.of("VAR", "EXP", "SMAT", "PLAY", "FRSA", "MCUBE")) {
            assertThat(e.wordOn(w)).as(w).isFalse();
        }
        assertThat(e.commandShown("USEQ")).isTrue();
        assertThat(e.commandShown("ECON")).isTrue();
        assertThat(e.wordOn("PIVOT")).isTrue();
        assertThat(env.getProperty("drishti.engines.var.enabled")).as("the VaR engine is the banking module's: Finance has no such module, so the kernel has no such switch").isNull();
        assertThat(PackPaths.enabled(env)).doesNotContain("market-risk").contains("market_data", "us-equities", "world-economy");
        assertThat(read("finance").featuresOff()).contains("var", "exposure", "frtb-sa", "sensitivities", "mr-cube");
        assertThat(env.getProperty("drishti.lenses")).isEqualTo("markets,world");          // the Markets lens: capital-markets' own
        assertThat(Editions.lensNames(env)).containsExactly("markets", "world");
    }

    @Test
    void theModulesManifestsDriveTheFilterAndARequiredModuleComesAlong() {
        java.util.Map<String, ModuleManifests.Entry> known = ModuleManifests.read(SOURCE);
        assertThat(known).containsKeys("banking", "market_data", "reference_data", "external_data", "news_and_events", "trading_systems");
        List<String> order = List.copyOf(known.keySet());
        assertThat(order.indexOf("market_data")).isLessThan(order.indexOf("banking"));
        assertThat(known.get("banking").requires()).containsExactlyInAnyOrder("market_data", "reference_data", "trading_systems", "rupaka");
        assertThat(known.get("banking").packs()).doesNotContain("market_data");
        assertThat(known.get("market_data").packs()).containsExactly("market_data");
        assertThat(known.get("external_data").packs()).contains("world-economy", "central-banks");
        assertThat(known.get("news_and_events").packs()).contains("gdelt-events");
        assertThat(DIR.resolve("modules.yaml")).doesNotExist();                       // the hand mapping is gone: one source of truth
        assertThat(ModuleManifests.withRequired(List.of("banking"), known)).containsExactlyInAnyOrder("banking", "market_data", "reference_data", "trading_systems", "rupaka");
        assertThat(read("risk").packs()).contains("market_data", "trading").doesNotContain("world-economy", "us-equities");
        assertThatThrownBy(() -> Distributions.read(Distributions.file(DIR, "risk"), DIR.resolve(Distributions.KERNEL),
                com.ash.drishtiplatform.framework.common.resolution.ModuleHomes.none(), Path.of(com.ash.drishtiplatform.banking.it.Roots.viewString(), "config", "packs")))
                .hasMessageContaining("is not among the modules this server booted");
    }

    /** Risk carries the trade blotter (the trading module) and the six source modules, listed in its file; Finance has neither. */
    @Test
    void riskCarriesTheTradeBlotterAndTheSixSources() throws Exception {
        List<String> mods = read("risk").modules();
        assertThat(mods).contains("trading_systems").doesNotContain("trading", "source_endur", "source_calypso", "source_murex", "source_wss", "source_swapone", "source_ici");
        assertThat(read("risk").spec().path("modules").toString()).contains("\"trading_systems\"");
        assertThat(java.util.stream.StreamSupport.stream(read("risk").spec().path("modules").spliterator(), false).anyMatch(
                m -> "trading_systems".equals(m.path("id").asText()) && m.path("required").asBoolean())).isTrue();
        assertThat(java.nio.file.Files.readString(MODULES.resolve("trading_systems/console/plugin.yaml"))).as("the Risk menu's Trade blotter, from the trading module").contains("Trade blotter", "/live/trade");
        assertThat(read("finance").modules()).doesNotContain("banking", "trading_systems");
    }

    /**
     * A distribution sees a module the boot gave it (a folder of its own, no manifest in the checkout): its function words are the
     * distribution's; a module the boot did not give is refused.
     */
    @Test
    void aBootedModuleIsSeenByADistribution(@org.junit.jupiter.api.io.TempDir Path tmp) throws Exception {
        Path version = java.nio.file.Files.createDirectories(tmp.resolve("freight"));
        java.nio.file.Files.writeString(version.resolve("module.yaml"), "format: 1\nid: freight\nversion: 0.1.0\ndomain: logistics\n"
                + "functions: [{word: SHIP}]\nconsole: {menus: [freight]}\n");
        Path file = tmp.resolve("drishti.freight.yaml");
        java.nio.file.Files.writeString(file, "format: 1\ndistribution: drishti.freight\nbrand: {product: Drishti Freight}\n"
                + "modules:\n  - { id: freight }\nkernel-packs: []\nlenses: {offered: [research], default: research}\n");
        var homes = com.ash.drishtiplatform.framework.common.resolution.ModuleHomes.of(List.of(new com.ash.drishtiplatform.framework.common.resolution.ModuleHomes.Home("freight", "0.1.0",
                version, null, com.ash.drishtiplatform.framework.common.resolution.ModuleHomes.Origin.DEVELOPMENT)));
        StandardEnvironment env = boot("drishti.distribution", file.toString(), com.ash.drishtiplatform.framework.common.resolution.ModuleHomes.PROPERTY, homes.toProperty(),
                "drishti.data.dir", tmp.resolve("data").toString());
        Distribution d = Distributions.of(env);
        assertThat(d.modules()).containsExactly("freight");
        assertThat(d.commands()).contains("SHIP");
        assertThat(d.domains()).containsEntry("freight", "logistics");
        assertThatThrownBy(() -> boot("drishti.distribution", file.toString(), com.ash.drishtiplatform.framework.common.resolution.ModuleHomes.PROPERTY,
                com.ash.drishtiplatform.framework.common.resolution.ModuleHomes.none().toProperty(), "drishti.data.dir", tmp.resolve("data").toString()))
                .hasMessageContaining("is not among the modules this server booted");
    }

    @Test
    void riskHasNoEconomyCommandsAndMarketDataIsInBoth() {
        Edition risk = Editions.of(boot("drishti.distribution", "risk"));
        for (String c : List.of("ECON", "MACRO", "NEWS", "USEQ", "FUND", "GDELT")) {
            assertThat(risk.commandShown(c)).as(c).isFalse();
        }
        assertThat(risk.commandShown("VRES")).isTrue();
        assertThat(risk.wordOn("VAR")).isTrue();
        Edition finance = Editions.of(boot("drishti.distribution", "finance"));
        for (String c : List.of("CRV", "FX", "FXV", "EQ", "CDS", "BND")) {
            assertThat(risk.commandShown(c)).as(c).isTrue();
            assertThat(finance.commandShown(c)).as(c).isTrue();
        }
    }

    @Test
    void riskOffersItsLensesAndTheRequestFallsBackToTheDistribution() {
        StandardEnvironment env = boot("drishti.distribution", "risk");
        assertThat(Editions.lensNames(env)).containsExactly("risk", "trading", "default");
    }

    /** A module installed beside Banking's offers its lens without an edit of the distribution: its list holds the word default. */
    @Test
    void theLensOfAModuleTheListDoesNotNameIsOffered() {
        List<String> files = List.of("a_module_installed_later", "market", "risk", "trading");
        LensOffer.Catalogue installed = new LensOffer.Catalogue() {
            @Override public List<String> offered() { return files; }
            @Override public boolean declared(String name) { return files.contains(name); }
            @Override public List<String> files() { return files; }
            @Override public boolean fileModuleOn(String name) { return true; }
            @Override public boolean offDefault(String name) { return false; }
        };
        for (String distribution : List.of("risk", "banking")) {
            LensOffer offer = LensOffer.of(Editions.lensNames(boot("drishti.distribution", distribution)), installed);
            assertThat(offer.names()).as(distribution).containsExactly("risk", "trading", "a_module_installed_later", "market");
            assertThat(offer.problems()).as(distribution).isEmpty();
        }
    }

    @Test
    void allMatchesToday() {
        StandardEnvironment env = boot();
        assertThat(Editions.of(env)).isSameAs(Edition.NONE);
        assertThat(env.getProperty("drishti.branding.product")).isEqualTo("Drishti");
        assertThat(env.getProperty("drishti.lenses")).isEqualTo("default");          // every lens of the modules that are on (LensOffer)
        assertThat(PackPaths.enabled(env)).isEqualTo(PackPaths.defaultEnabled(env));
        assertThat(PackPaths.enabled(env).split(",")).contains("us-equities");   // every pack on by default (owner 2026-11-28)
        assertThat(read("all").all()).isTrue();
        assertThat(Distributions.builtInAll().all()).isTrue();
    }

    @Test
    void theOldKeysStopTheStartAndNameTheNewOnes() {
        assertThatThrownBy(() -> boot("drishti.edition", "risk", "drishti.branding.tagline", "Our own line"))   // RetiredNames: nothing is read from an old name
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("drishti.edition (set in site) is retired: use a distribution file")
                .hasMessageContaining("drishti.branding.tagline (set in site) is retired: use brand: in the distribution file");
        assertThatThrownBy(() -> boot("drishti.edition", "risk", "drishti.distribution", "finance"))             // a distribution beside it does not excuse it
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("drishti.edition (set in site) is retired");
        assertThat(boot("drishti.distribution", "finance").getProperty("drishti.branding.tagline")).as("the distribution file says it").isNotBlank();
    }

    @Test
    void theFeatureSwitchesAreKernelYamlsAndAnEngineIsPresetOffOnly() throws Exception {
        assertThat(java.nio.file.Files.exists(Path.of(com.ash.drishtiplatform.banking.it.Roots.viewString(), "config", "lenses", "features.yaml"))).as("one home: kernel.yaml's features:").isFalse();
        Map<String, List<String>> server = EditionEnvironmentPostProcessor.featureMapping(DIR, "server");
        assertThat(server).containsEntry("calc", List.of("drishti.calc.enabled")).doesNotContainKey("var");   // an engine's switch is its module's, not the kernel's
        assertThat(EditionEnvironmentPostProcessor.featureMapping(DIR, "console")).containsEntry("build", List.of("features.build"));
        Path dir = java.nio.file.Files.createTempDirectory(java.nio.file.Files.createDirectories(Path.of(TestRoots.module(), "target")), "dist");
        java.nio.file.Files.copy(DIR.resolve(Distributions.KERNEL), dir.resolve(Distributions.KERNEL));
        java.nio.file.Files.writeString(dir.resolve("drishti.mine.yaml"), String.join("\n", "format: 1", "distribution: drishti.mine",
                "brand: { product: Mine }", "modules: [{ id: banking }]", "features: { calc: off, var: on, exposure: off }", ""));
        StandardEnvironment env = boot(Distributions.DIR, dir.toString(), "drishti.distribution", "mine");
        assertThat(env.getProperty("drishti.calc.enabled")).isEqualTo("false");
        assertThat(env.getProperty("drishti.engines.exposure.enabled")).as("an engine's switch is its module's, never the distribution's: off or on, the kernel carries none").isNull();
        assertThat(env.getProperty("drishti.engines.var.enabled")).as("on is the engine switch's to say, never the distribution's").isNull();
    }
}
