<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Changelog

## i10 (unreleased)

- **C1 rest: the retired example packs' generators are Banking's.** `tools/packgen/{climate,liquidity,oprisk,retail}` (the climate-risk, liquidity-risk, operational-risk and retail-banking packs in `examples/packs`, which this repository already held) come from the framework, and `tools/packgen/example_packs.py` puts this repository's generator folders first and the framework's `packgen/common` (the pack builder `packbuild.py`) after them; the builder writes here through `DRISHTI_GENERATORS_ROOT`. The four `--check` runs are green (retail-banking's eight Sutras are regenerated at the newest Rachana level, 1.5). `make_sutras.py`, `trades/tests.py` read the licence header from the framework; `trades/endur.py` reaches the framework's `comswap_synth.py`; `make_testdata.py` reaches the framework's tool folders; `tools/framework.py` shares `tools/testdata`. `checksums/moved-files.sha256` lists the moved generators.

- **W7 (C1 and carry-in 20): the generators and the trade-grain stack are Banking's.** `tests/console/trade_grain_stack.py` (was in the framework's console tests, where `tools/pvgen/morning.py` does not exist: 8 tests skipped) reads `tools/pvgen/morning.py` of this repository, and the pvgen tools reach the framework's helpers through `framework.reach()`. The test-data universe (`tools/testdata/universe.py`, `make_testdata.py`, `history.py`, `marketdays.py`, `test_testdata.py`, `test_market_quotes.py`) comes from the framework, which no longer holds it.

## 1.0.0 (2026-12-09; for Drishti framework i9f, `v2.9.11.i_9f`; Drishti Risk 0.2.4)

- First release as its own repository. The banking and trading-systems modules, the console plugin, the Drishti Risk pin, the Banking distribution
  (`drishti.banking.yaml`, with `drishti.risk.yaml`), the banking guides, lenses, mock-ups and test data moved out of the Drishti framework, which is
  now domain-free. The history of every moved code, config, test and document file is kept.
- The `var`, `exposure`, `sens`, `frtb`, `simm` and `play` command groups ship in the package: `module.yaml` declares `cli:` (the four files now in
  `modules/banking/cli/`, their tests stay in `tools/`), so a packaged install has them; `tests/test_packaged_cli.py` proves it.
- `tools/app.py` builds, packs, installs and tests the application against one exact framework revision (`.mvn/maven.config`); a `.dmod` is packed
  against the exec jar of the install it runs on.
- `tools/drill.py`: the application's proof set (build, pack, install, start, goldens, risk side by sides, tests) in parts, with a resumable journal.
- `config/acceptance.yaml` holds the golden figures: VaR 99% 167,372,692 and expected shortfall 97.5% 210,131,972, unchanged by the move.
- `docs/UPGRADE_FROM_SINGLE_INSTALL.md`: moving a running single install (backup, framework upgrade, application install, `plugins.dirs`, the upgrade
  report, verification, roll back).
- Following framework i9f: the revision is `2.9.11.i9f`; the Risk distribution names its Domains menu `Risk` (`menus: domain:`); the P&L explain panel is a
  waterfall; Help pages name their packs (`pack:`), the Help tile is `Risk measures`; the four Rachana examples carry their notes
  (`modules/banking/examples/rachana/README.md`); the guide `CORRELATION_AND_BETA_GUIDE.md` holds CORRC and EQB (moved from the framework's groupings guide);
  the recorded answers are re-made from real servers (a server lists the modules and commands of the distribution it runs).
- The VaR settings take the module's keys (`DRISHTI_MODULE_BANKING_VAR_*`); the `DRISHTI_VAR_*` variables are retired.
