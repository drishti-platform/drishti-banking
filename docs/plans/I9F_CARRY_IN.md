<!--
  Project Drishti · Any data. Any domain. One grammar.
  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
-->

# Drishti Banking: tests carried into i9f

A test is parked only with its row here and `@Disabled` naming the row; nothing is parked by leaving it red. The release notes list each
row under known issues.

| Row | Test | Cause | Decision |
|---|---|---|---|
| C1 | `tests/it` `AboutPacksTest.everyGuideTheTextPointsToExistsInTheHelpCentre` | The market-risk and counterparty-risk kinds' about text names the guides by their old Help addresses (`docs-guides-var-guide`, `docs-guides-exposure-guide`, ...). Since phase 0 R5 the six guides live in `modules/banking/guides` and the Help centre serves them through the banking plugin's `help.yaml`; the test walks the framework's `help.yaml` and `docs/` only. No figure and no page is affected; a reader following the link lands on the plugin's guide page by its new address. | Park (Fable i9e drill plan 5.2, "not core"): in i9f the kinds name the module's guide addresses and the walk reads the plugin's Help. |
