<!--
  Project Drishti · Any data. Any domain. One grammar.

  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
  All rights reserved.

  PROPRIETARY AND CONFIDENTIAL.

  This file is the confidential and proprietary property of Ashutosh Sinha.
  Unauthorised copying, use, modification, distribution or disclosure of this
  file, via any medium, is strictly prohibited except with the express prior
  written permission of the copyright holder.

  See the LICENSE file in the root of this repository for the full terms.
-->
# Banking examples

Four small, working Sutras of the Banking module, each with a JSON document to run it against and a note (the section below its marker). The console
serves them beside the framework's examples: **Create → New → Examples** in the workbench, and **Help → Examples**. A name is served only with its
`<name>.sutra.yaml`, its `<name>.json` and its note here.

<!-- example: exposure-profile -->
## Exposure profile

An area chart of expected and potential future exposure over tenor, with the limit as a line.

**Panel kinds:** `area`.

**Open it:** in the workbench, **Create → New → Examples** and pick `exposure-profile`; or **File → Open** with `exposure-profile.sutra.yaml` and `exposure-profile.json`.

**What to look for:** the profile is read from `$.PROFILE` (one row per tenor, EE and PFE), the limit from `$.LIMIT`; the pill names the netting set.

**Lines to copy:** the `area` panel: its `rows`, the two series and the `limit` line.

<!-- example: risk-distribution -->
## Risk distribution

How risk is spread: a histogram of scenario P&L with the VaR 99% and ES 97.5% markers, a scatter of the books and a gauge of the limit used.

**Panel kinds:** `histogram`, `scatter`, `gauge`.

**Open it:** in the workbench, **Create → New → Examples** and pick `risk-distribution`; or **File → Open** with `risk-distribution.sutra.yaml` and `risk-distribution.json`.

**What to look for:** the markers sit on the two tail measures of the histogram; the scatter draws each book as MTM against trade count; the gauge reads `$.USAGE` against `$.LIMIT`.

**Lines to copy:** the `histogram` panel with its marker list, and the `gauge` with `max:` bound to the limit.

<!-- example: pnl-explain -->
## P&L explain

Where a trade's P&L came from: a waterfall from the opening MTM through each risk factor to the closing MTM, bars of DV01 by bucket and the figures in a key-value panel.

**Panel kinds:** `waterfall`, `kv`, `hbar`.

**Open it:** in the workbench, **Create → New → Examples** and pick `pnl-explain`; or **File → Open** with `pnl-explain.sutra.yaml` and `pnl-explain.json`.

**What to look for:** the steps are the rows of `$.PNL_EXPLAIN` (`STEP`, `PNL`); the first is the opening figure and `sum: Closing MTM` draws the closing bar from the running total.

**Lines to copy:** the `waterfall` panel (`rows`, `label`, `value`, `sum`) and the signed formats (`fmt: signed0`, `tone: sign`).

<!-- example: linked-sources -->
## Linked sources

Panels that read other entities with `source`: the counterparty's groupings, a grouping's MTM by asset and the desk's figures. These need the live demo packs (counterparty, grouping, desk), so unlike the other examples this one is not self-contained.

**Panel kinds:** `tabs`, `kv`, `pivot`, `hbar`.

**Open it:** in the workbench, **Create → New → Examples** and pick `linked-sources`; or **File → Open** with `linked-sources.sutra.yaml` and `linked-sources.json`. The linked panels fill only on a server whose packs hold those entities.

**What to look for:** each panel names its `source`, a `link(id, kind)` of an id in the document; with no match the panel says so instead of drawing.

**Lines to copy:** a `source: "link($.ID, 'kind')"` line, to read one entity from another kind.
