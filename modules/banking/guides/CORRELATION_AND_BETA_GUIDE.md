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
# Correlations and beta: CORRC and EQB, computed from price history

> Commands: Linux and macOS `python3 tools/drishti.py X`; Windows `py -3.13 tools\drishti.py X` (same arguments).

Two analytics computed instead of stored, supplied by the Banking application: **CORRC** (the correlations of a factor set, `CORR` page) and **EQB**
(an equity's beta against its index). Neither is kept as a figure: each is worked out when asked, from the factors' and the equity's daily closes, so
it always describes the prices on the page. Their kinds (`correlation-result`, `equity-beta`), their Java engines (`CorrelationEngine`,
`BetaEngine`) and their pages live in this application's `market-risk` pack; the stock `market_data` module keeps the set definitions
(`correlation-matrix`) and the prices. The framework's groupings and analytics guide (`docs/guides/bi/GROUPINGS_AND_ANALYTICS.md` of the framework) covers
the groupings, the USEQ ratios and PXH.

| Command | What it answers | Computed from | Computed by |
|---|---|---|---|
| `CORR` (`correlation-matrix`, `correlation-result`) | a factor set's correlations | the factors' daily closes | the reactive `correlation-engine` (Java) |
| `EQB` (`equity-beta`; the `EQ` page's beta) | an equity's beta against its index | the equity's and the index's daily closes | the reactive `equity-analytics` (Java) |

The old stored fields are gone: `correlation-matrix` `AVERAGE`, `PAIRS`, `WINDOW`, `ESTIMATOR` are removed (`correlation-result` answers them) and the
`equity` `BETA` is removed (`EQB <ticker>` and the equity page's Beta panel compute it). `CORR CORR-<set>` and `/v/correlation-matrix/CORR-<set>` are the
same ids: the set's definition with its correlations computed (`CORRC CORR-<set>`).

## Contents

- [1. CORR: correlations from price history](#1-corr-correlations-from-price-history)
- [2. EQB: an equity's beta from price history](#2-eqb-an-equitys-beta-from-price-history)
- [3. The data contract: correlation-result](#3-the-data-contract-correlation-result)
- [4. The data contract: equity-beta](#4-the-data-contract-equity-beta)
- [5. The correlation engine](#5-the-correlation-engine)
- [6. Tutorial: correlations and beta](#6-tutorial-correlations-and-beta)

## 1. CORR: correlations from price history

```text
CORR CORR-EU-EQ <GO>
```

The correlation set keeps only its definition: *European equities*, four factors (EQ-ORBT, EQ-RHNB, EQ-GRNT, EQ-LUMN). The panels ask the
computed kind `correlation-result` for the window and estimator picked at the top of the page:

| Window | Estimator | Returns used | Average ρ | Lowest | Highest |
|---|---|---|---|---|---|
| All (0, the default) | Pearson (the default) | 29 (the test data's 2026-08-19 to 2026-09-30) | 0.096 | −0.156 (RHNB, GRNT) | 0.382 (RHNB, LUMN) |
| 20 | Pearson | 20 (from 2026-09-01) | 0.142 | −0.165 | 0.407 |
| All | Ledoit-Wolf | 29 | 0.000 | 0.000 | 0.000 (shrinkage 1.00) |

Ledoit-Wolf shrinks the sample correlations toward none by the intensity that minimises the expected error; on 29 returns of four
factors whose sample correlations are within noise, the optimal intensity is 1 and every pair is shrunk to zero. That is the estimator
saying *these 29 days do not show a correlation you can trust*; a longer history moves it below 1. The factors table gives each factor's
last close, its return over the window and its annualised volatility (EQ-ORBT 22.7%).

The computed kind opens on its own too: `CORRC CORR-G10FX` (G10 FX, Pearson over 29 returns: average −0.012, EURUSD and GBPUSD 0.222),
with parameters riding on the id: `CORRC CORR-G10FX~estimator=ledoit-wolf~window=20`.

## 2. EQB: an equity's beta from price history

```text
EQ EQ-NVTK <GO>          the equity page: its Beta panel
EQB EQ-NVTK <GO>         the computed kind itself
```

The security master's stored `BETA` (1.28 for Novatek) is gone. The equity page's **Beta** panel asks the computed kind `equity-beta`
for the equity's beta against its index (`EQUITY_INDEX`: EQX-NDX), the regression of the two daily log return series on the dates both
have: over the 29 returns to 2026-09-30, **−0.07** with a correlation of −0.03. The demo's prices are independent synthetic walks, so
their measured betas are near zero; the stored ones were set by hand. An equity whose record names no index (EQ-CSCA, EQ-LUMN) gets a
refusal in words instead of a number. `EQB EQ-NVTK~window=20` takes the last 20 returns. `EQB` has its own page
(`modules/banking/packs/market-risk/sutras/market-risk/equity-beta.v1.sutra.yaml`): the beta, correlation and R² in the strip to 2 decimals, and
the regression to 4 (beta −0.0725, alpha −0.0881% a day, correlation −0.0333, R² 0.0011, volatility 26.72% against the index's 12.27%),
where the inferred layout had rounded them to whole numbers ("0").

## 3. The data contract: correlation-result

The answer for one correlation set (`correlation-matrix`, which keeps `MATRIX_ID`, `NAME`, `FACTORS`, `EQUITY_IDS`, `FX_IDS`), one window
and one estimator.

**Parameters** (on a panel's `source: params`, on the id as `CORR-EU-EQ~window=20~estimator=ledoit-wolf`, or `--param` on the CLI):

| Parameter | Type | Default | Allowed |
|---|---|---|---|
| `window` | int | `0`: every return the history holds | 0 to 5,000 daily returns |
| `estimator` | enum | `pearson` | `pearson`, `ledoit-wolf` |

**The computation:**
1. Read the set, then each factor's document: an equity's `HISTORY[]` of `DATE`, `CLOSE`; an FX pair's of `DATE`, `MID` (as of the business
   date asked; the committed data holds the last 30 closes on each date).
2. Keep the dates **every** factor has; take the last `window + 1` closes (all when `window` is 0 or longer than the history).
3. Daily log returns `r_t = ln(P_t / P_{t-1})`; each factor's mean `μ` and standard deviation `σ` (divided by `n`).
4. **Pearson:** `ρ_ij = (1/n) Σ_t z_it z_jt` with `z = (r − μ)/σ`.
5. **Ledoit-Wolf** (2004, toward the scaled identity): `S` the matrix above, `m = tr(S)/p`, `d² = ‖S − mI‖²/p`,
   `b̄² = (1/n²) Σ_t ‖z_t z_tᵀ − S‖²/p`, `b² = min(b̄², d²)`, intensity `δ = b²/d²`; `Σ* = (1−δ)S + δmI`, read back as correlations.

| Field | Type | Meaning |
|---|---|---|
| `MATRIX_ID`, `NAME` | id, text | the set |
| `FACTORS` | id list | the factors, equities then FX |
| `ESTIMATOR`, `WINDOW`, `AVAILABLE` | text, integer, integer | the estimator, the returns used, the returns the common dates allow |
| `FROM`, `TO` | date | the window's first and last close |
| `AVERAGE`, `MIN_RHO`, `MAX_RHO` | rate | the mean, lowest and highest pairwise ρ (four decimals) |
| `SHRINKAGE` | rate | Ledoit-Wolf only: `δ` |
| `PAIRS[]` | record list | `A`, `B`, `RHO` for every pair, in factor order |
| `FACTOR_STATS[]` | record list | `FACTOR`, `LAST` (the window's last close), `RETURN` (simple, a fraction), `VOLATILITY` (`σ√252`, a fraction) |
| `STAMP` | record | how the answer was computed (pin, inputs, engine, where it ran), as every reactive answer |

**Errors** (the answer's state is *failed* and its message says which, as `drishti.py compute run` prints it; a parameter outside its
options is *refused* before any work: `estimator kendall is not allowed for correlation-result; allowed: pearson, ledoit-wolf`; a set
that does not exist opened as a page is `DRS-1001`): no such set; fewer than two factors; a factor without price history;
fewer than three common dates; a price of zero or less; a factor that did not move over the window (its correlation is undefined); an
estimator other than the two.

## 4. The data contract: equity-beta

`EQB` (and the equity page's Beta panel): the regression of the equity's daily log returns on its index's (`EQUITY_INDEX`), on the
dates both histories have, over the last `window` returns (parameter `window`, default 0: every return). Engine
`com.ash.drishtiplatform.banking.compute.analytics.BetaEngine` (`optional: true`, so the page is off without it), connector `equity-analytics` (reads `equity` `{id}` and `equity-index`
`{inputs.equity.EQUITY_INDEX}`).

| Field | Type | Formula |
|---|---|---|
| `EQUITY`, `INDEX` | id | the equity asked for, its index |
| `WINDOW`, `AVAILABLE`, `FROM`, `TO` | integer, date | as in `correlation-result` |
| `BETA` | rate | `cov(r, r_i) / var(r_i)` |
| `ALPHA` | rate | `mean(r) − BETA × mean(r_i)`, a daily log return |
| `CORRELATION`, `R_SQUARED` | rate | `ρ(r, r_i)` and its square |
| `VOLATILITY`, `INDEX_VOLATILITY` | rate | the sample standard deviations × √252 (fractions) |

**Errors** (the answer's state *failed*, its message in words: `EQ-CSCA names no index (EQUITY_INDEX): its beta has nothing to be measured
against`): no such equity; an equity that names no index; an index without price history; fewer than three
common dates; an index that did not move over the window.

## 5. The correlation engine

`CORR` is not a grouping: it needs statistics over aligned time series, which a derived page cannot do. It is a **reactive connector**
with a Java engine in the server's own process:

```yaml
# modules/banking/packs/market-risk/pack.yaml (connectors of the application)
correlation-engine:
  plugin: reactive
  kinds:
    correlation-result:
      compute: correlation
      params: { window: { type: int, default: 0, min: 0, max: 5000 }, estimator: { type: enum, options: [pearson, ledoit-wolf], default: pearson } }
  reads:
    - { kind: correlation-matrix, as: set, id: "{id}" }
    - { kind: equity, as: equities, ids: "{inputs.set.EQUITY_IDS}", limit: 200 }
    - { kind: fx-spot, as: fx, ids: "{inputs.set.FX_IDS}", limit: 200 }
  engine: { type: java, class: com.ash.drishtiplatform.banking.compute.analytics.CorrelationEngine, optional: true }
  triggers: [{ on: data-version, kinds: [correlation-matrix, equity, fx-spot], affects: all }]
```

Every input is read **as the person asking** (their entitlements and masks apply before a number reaches the engine); an answer is cached
per set, parameters, date and view signature, and recomputed when the inputs load. No compute pool is needed: the engine runs in the
server even with `DRISHTI_COMPUTE_ENABLED=false`. The declaration marks the engine `optional`, so without Banking the correlation kind is simply off and the pack's other kinds are unaffected.

## 6. Tutorial: correlations and beta

About 10 minutes, on the demo lake with the Banking application installed (the setup of [the deployment guide](../../../docs/DEPLOYMENT_GUIDE.md)). For the command-line steps set `DRISHTI_SERVER` and `DRISHTI_TOKEN` (My account → API tokens), or use `--user` with sign-in off. The market data behind the correlations is the demo's synthetic data; the figures were captured as the user `rita` on a lake built on 2026-10-26.

### Step 1 · Correlations from price history: window and estimator

**In the UI.** Type `CORR CORR-EU-EQ`. Set *Window* to 20, then back to 0, and *Estimator* to ledoit-wolf. The choice is kept in the
address (`?ctl.estimator=ledoit-wolf`), so a link opens the same answer.

**From the command line.**

```bash
python3 tools/drishti.py compute run correlation-engine correlation-result CORR-EU-EQ
python3 tools/drishti.py compute run correlation-engine correlation-result CORR-EU-EQ --param window=20
python3 tools/drishti.py compute run correlation-engine correlation-result CORR-EU-EQ --param estimator=ledoit-wolf
```

```text
$ drishti.py compute run correlation-engine correlation-result CORR-EU-EQ
correlation-engine CORR-EU-EQ  READY  (req-mvpm71zs-c7d061e7856f)
  MATRIX_ID    CORR-EU-EQ
  NAME         European equities
  ESTIMATOR    pearson
  WINDOW       29
  AVAILABLE    29
  FROM         2026-09-14
  TO           2026-10-26
  AVERAGE      0.0962
  MIN_RHO      -0.1564
  MAX_RHO      0.3818

$ drishti.py compute run correlation-engine correlation-result CORR-EU-EQ --param estimator=ledoit-wolf
correlation-engine CORR-EU-EQ~estimator=ledoit-wolf  READY  (req-mvpm729c-002dd111e08d)
  MATRIX_ID    CORR-EU-EQ
  NAME         European equities
  ESTIMATOR    ledoit-wolf
  WINDOW       29
  AVAILABLE    29
  FROM         2026-09-14
  TO           2026-10-26
  AVERAGE      0.0
  MIN_RHO      0.0
  MAX_RHO      0.0
  SHRINKAGE    1.0

$ drishti.py compute run correlation-engine correlation-result CORR-EU-EQ --param estimator=kendall
correlation-engine CORR-EU-EQ~estimator=kendall  REFUSED  (req-mvpm72cq-292c1a84f66f)
  estimator kendall is not allowed for correlation-result; allowed: pearson, ledoit-wolf
```

**In YAML.** The page's panels read the computed kind with the page's controls (`modules/banking/packs/market-risk/sutras/market-risk/correlation-matrix.v1.sutra.yaml`):

```yaml
controls:
  - { id: window, kind: segmented, label: Window (daily returns), options: ["0", "20", "10"], default: "0" }
  - { id: estimator, kind: segmented, label: Estimator, options: ["pearson", "ledoit-wolf"], default: "pearson" }
panels:
  - id: pairs
    kind: table
    source: { kind: correlation-result, id: "$.MATRIX_ID", params: { window: ctl.window, estimator: ctl.estimator } }
    rows: "$src.PAIRS"
```

You should see with the defaults (every return, Pearson) **Average ρ 0.10** over 29 daily returns (2026-09-14 to 2026-10-26 on a lake built on 2026-10-26:
`lake demo` moves the test data's 2026-08-19 to 2026-09-30 to end on the day you build it), the highest pair RHNB and LUMN at 0.38 and the
lowest RHNB and GRNT at −0.16; with window 20, **0.14**; with Ledoit-Wolf,
**0.00** with a shrinkage of 1: on 29 days of four factors the sample correlations are within noise, and the estimator shrinks them all
the way to none. The factors table gives each factor's volatility over the window (EQ-ORBT 22.7%).

![CORR CORR-EU-EQ with the defaults: Pearson over every return, the pairs and how the answer was computed](../../../docs/tutorials/img/t27/08-corr-pearson.jpg)

![The same set with Ledoit-Wolf: every pair shrunk to zero (the address carries ?ctl.estimator=ledoit-wolf)](../../../docs/tutorials/img/t27/09-corr-ledoit-wolf.jpg)

Further: [sections 1, 3 and 5](#3-the-data-contract-correlation-result).

### Step 2 · An equity's beta from price history

**In the UI.** Type `EQ EQ-NVTK` and look at the **Beta** panel on the right; then type `EQB EQ-NVTK`.

**From the command line.**

```bash
python3 tools/drishti.py compute run equity-analytics equity-beta EQ-NVTK
```

```text
$ drishti.py compute run equity-analytics equity-beta EQ-NVTK
equity-analytics EQ-NVTK  READY  (req-mvpm72g6-5abbc916b272)
  EQUITY       EQ-NVTK
  INDEX        EQX-NDX
  WINDOW       29
  AVAILABLE    29
  FROM         2026-09-14
  TO           2026-10-26
  BETA         -0.0725
  ALPHA        -0.000881
  CORRELATION  -0.0333
  R_SQUARED    0.0011
  VOLATILITY   0.2672
  INDEX_VOLATILITY 0.1227

$ drishti.py compute run equity-analytics equity-beta EQ-CSCA
equity-analytics EQ-CSCA  FAILED  (req-mvpm72j5-a7a17e82f69a)
  EQ-CSCA names no index (EQUITY_INDEX): its beta has nothing to be measured against
```

**In YAML.** The market_data pack's `equity-analytics` connector reads the equity and the index it names
(`modules/banking/packs/market-risk/pack.yaml`):

```yaml
    reads:
    - { kind: equity, as: equity, id: "{id}" }
    - { kind: equity-index, as: index, ids: "{inputs.equity.EQUITY_INDEX}", limit: 1 }
    engine: { type: java, class: com.ash.drishtiplatform.banking.compute.analytics.BetaEngine, optional: true }
```

You should see a beta of **−0.07** against EQX-NDX over 29 daily returns, with a correlation of −0.03. The
security master's stored beta (1.28) was set by hand; the demo's price walks are independent, so the measured beta is near zero. `EQ
EQ-CSCA` names no index: its Beta panel stays empty, and `EQB EQ-CSCA` says why in words.

![EQ EQ-NVTK: the Beta panel computed from the equity's and the Nasdaq-100's price histories](../../../docs/tutorials/img/t27/10-equity-beta.jpg)
