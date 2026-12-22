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
# Exposure in Drishti: the complete guide

This is the one reference for Drishti's counterparty exposure: what every number means and how it is computed (EE, ENE,
EEE, PFE, EPE, EEPE, EAD), the explorer screen by screen, scopes from the bank to a trade, collateral and netting, captures and compare,
the pre-deal what-if, exposure as a kind, who sees what, the command line, the API and the settings (Part I); the data contract: every
input column, formula, answer, error code, the official results, retention, the computed figures, the design decisions and the known limits
(Part II); how the engine holds a date's netting-set path matrices in memory and on local disk and its sizes (Part
III). The hands-on walk-through is [the exposure tutorial](EXPOSURE_GUIDE.md) (the test data, from the bank to a
trade). In the console, **F1** on the explorer (or its **?**) opens this guide.

Each measure has exactly two documents, the guide and one tutorial, and two help entries: the exposure data contract is Part II of this
guide. Sections marked **Implementation** state what the code does.
VaR follows the same rule: [VAR_GUIDE.md](VAR_GUIDE.md) and the VaR tutorial, Part A.

The counterparty credit risk cube on this engine (allocated exposure, the GLEIF group roll-up, limits by tenor with headroom, CVA,
wrong-way risk, pre-deal pricing on paths) is listed in [UNDER_CONSTRUCTION.md](../../../docs/UNDER_CONSTRUCTION.md).

Every number below that is not a hand-made example is the engine's on the demo lake that `drishti.py lake demo` builds by default
(`--exposure demo`): the run `XR-2026-09-30-01` (business date 2026-09-30, 200 paths, 24 grid dates of which 13 primary) generated for
every netting set of 23 of the 24 counterparties (74 netting sets, 8,022 live trades), on the data's own dates (`--as-of data`).
The committed run of eight netting sets (523 trades) is a subset with the same figures; the netting-set and CP-ALDERSHOT figures are also those of
`modules/banking/java/banking-compute/src/test/resources/ccr/reference.json`, which `ExposureParityTest` checks the Java engine against (to 1e-6 USD on the
heap). [Section 23](#23-test-data-and-generators) says how the data is made.

## Contents

**Part I · Using exposure**

1. [The question exposure answers](#1-the-question-exposure-answers)
2. [The measures, with worked numbers](#2-the-measures-with-worked-numbers)
3. [The explorer, screen by screen](#3-the-explorer-screen-by-screen)
4. [Scopes](#4-scopes)
5. [Collateral and netting](#5-collateral-and-netting)
6. [Captures and compare](#6-captures-and-compare)
7. [Pre-deal what-if](#7-pre-deal-what-if)
8. [Exposure as a kind](#8-exposure-as-a-kind)
9. [Who sees what: entitlements and audit](#9-who-sees-what-entitlements-and-audit)
10. [The command line](#10-the-command-line)
11. [The API](#11-the-api)
12. [Settings](#12-settings)
13. [Troubleshooting](#13-troubleshooting)

**Part II · The data contract**

14. [The contract at a glance](#14-the-contract-at-a-glance)
15. [Inputs from upstream engines](#15-inputs-from-upstream-engines)
16. [Reference and master data read](#16-reference-and-master-data-read)
17. [Conventions specific to exposure](#17-conventions-specific-to-exposure)
18. [The computation](#18-the-computation)
19. [What Drishti answers](#19-what-drishti-answers)
20. [Official end-of-day results](#20-official-end-of-day-results)
21. [Validation, errors and data quality](#21-validation-errors-and-data-quality)
22. [Retiring the stored version](#22-exposure-is-computed-not-stored)
23. [Test data and generators](#23-test-data-and-generators)
24. [Design decisions](#24-design-decisions)

**Part III · How the engine works and stores data**

25. [Where the engine lives](#25-where-the-engine-lives)
26. [One date in memory and the hot file](#26-one-date-in-memory-and-the-hot-file)
27. [Sizes, performance and retention](#27-sizes-performance-and-retention)
28. [Known limits](#28-known-limits)
29. [Exposure data: every dataset the engine reads](#29-exposure-data-every-dataset-the-engine-reads)

## Part I · Using exposure

## 1. The question exposure answers

*How much could this counterparty owe us if it defaulted at some future date, on average and in a bad case, after netting and the
collateral we would hold?* Credit officers set limits on the bad case (PFE); the CVA desk prices the average (EE); regulatory capital
under an internal model uses the effective average (EEPE); a trader asks what a new trade does to a counterparty's PFE before dealing.

Drishti does not simulate markets or price trades. An upstream exposure simulator writes, every night, every live trade's value on every
Monte Carlo path at every date of a time grid (the table `exposure-path`, with the run's identity and grid in `simulation-run`). Every
trade uses the same paths, so values add path by path. Drishti then, for **any scope** (a netting set, a counterparty, a connected group,
a legal entity, a desk, a book, a list of trades, a rule over trades, the whole bank, or any combination with `+ - &`):

1. sums each netting set's trades on each path and date (the netting-set value V);
2. computes on each path the collateral the CSA would hold, called at the look-back date a margin period of risk earlier;
3. floors the collateralised value at zero (the exposure E), adds exposures of different netting sets path by path;
4. takes the mean over paths (EE), the quantile (PFE), the running maximum (EEE) and the first-year time averages (EPE, EEPE).

Exposure here is the simulated future exposure of a scope. The regulatory concentration measure, each counterparty and group of connected
counterparties after credit risk mitigation as a share of Tier 1 under OSFI Guideline B-2, is the Large exposures module (`large_exposures_py`,
engine `large-exposures`); its guide is `docs/GUIDE.md` in that module. It takes derivatives at the SA-CCR module's EAD when that module is
installed, else at the EAD supplied, and says which.

SA-CCR itself is the SA-CCR module's (`sa_ccr_py`): the word `SACCR` opens its page of a netting set, which computes the EAD under OSFI CAR
Chapter 7 and, where the bank supplies its own SA-CCR figure for that netting set, shows the supplied figure and the difference. The bank's
supplied figures (the kind `sa-ccr`, with its contract) moved to that module from this one; their table did not move (`credit.sa-ccr` of the
lake `demo`), so they load the same way as before and read the same. The netting set's field `SACCR` still names its supplied figure and
links to it when the module is installed.

There are no stored `exposure-profile` records ([section 22](#22-exposure-is-computed-not-stored)):
`EXP` is computed when asked, like `VAR`.

## 2. The measures, with worked numbers

| Measure | What it is | Formula (per primary date t, P paths) | Adds up across netting sets? |
|---|---|---|---|
| **E** (exposure on a path) | what the counterparty owes after netting and collateral, never negative | `E = max(V − C − IM, 0)` | yes, path by path |
| **EE** (expected exposure) | the average exposure at t | mean of E over the paths | yes |
| **ENE** (expected negative exposure) | the average of what *we* owe them (reported negative) | mean of `min(V − C, 0)` | yes |
| **EEE** (effective EE) | EE that never falls: the running maximum | `EEE(t) = max(EEE(t−1), EE(t))` | no |
| **PFE_q** (potential future exposure) | the bad case at confidence q (95%, 99%) | the ⌈P·q⌉-th smallest E | no (a quantile) |
| **Peak PFE** (MPFE) | the largest PFE over the primary dates, and its date | `max_t PFE_q(t)` | no |
| **EPE** (expected positive exposure) | EE averaged over the first year (or the last maturity, if sooner) | `Σ EE(t) Δt / T` | yes when the horizons agree |
| **EEPE** (effective EPE) | EEE averaged over the same horizon: the regulatory figure | `Σ EEE(t) Δt / T` | no |
| **EAD (IMM)** | alpha × EEPE, alpha 1.4 (Basel CRE53); informational only | `1.4 × EEPE` | no |
| **CE** (current exposure) | today's exposure, from today's MtM and collateral | `Σ max(MtM − C − IM, 0)` | yes |

The formulas, with the horizon rule, the collateral and the quantile rule, are in [section 18](#18-the-computation).

### 2.1 By hand: the contract's worked example

**One netting set** of two trades A and B, **4 paths**, **3 primary dates** t₁ = 0.25, t₂ = 0.5, t₃ = 1.0 years. Amounts in USD millions.
The CSA has thresholds TH_them = TH_us = 1, MTA 0, IA 0, no rounding. The look-back values L are the set's value at t − MPOR on the same
path (given; in a real run they are the look-back grid dates).

| Path | A (t₁, t₂, t₃) | B (t₁, t₂, t₃) | V = A + B | L (look-back) |
|---|---|---|---|---|
| 1 | 3, 5, 2 | −1, −1, 1 | **2, 4, 3** | 1, 2, 3 |
| 2 | −2, −1, −3 | 1, 2, 1 | **−1, 1, −2** | −1, 0, −1 |
| 3 | 3, 4, 6 | −2, 0, −1 | **1, 4, 5** | 0, 3, 4 |
| 4 | 0, −2, −1 | 1, 0, −2 | **1, −2, −3** | 1, −1, −3 |

**Collateral** C = max(L − 1, 0) − max(−L − 1, 0): path 1: 0, 1, 2; path 2: 0, 0, 0; path 3: 0, 2, 3; path 4: 0, 0, −2 (we posted 2 at t₃).
**Exposure** E = max(V − C, 0) and negative exposure N = min(V − C, 0):

| Path | E (t₁, t₂, t₃) | N (t₁, t₂, t₃) |
|---|---|---|
| 1 | 2, 3, 1 | 0, 0, 0 |
| 2 | 0, 1, 0 | −1, 0, −2 |
| 3 | 1, 2, 2 | 0, 0, 0 |
| 4 | 1, 0, 0 | 0, −2, −1 (V − C = −3 + 2 = −1) |

| Figure | t₁ = 0.25 | t₂ = 0.5 | t₃ = 1.0 |
|---|---|---|---|
| EE = mean E | (2+0+1+1)/4 = **1.0** | (3+1+2+0)/4 = **1.5** | (1+0+2+0)/4 = **0.75** |
| ENE = mean N | −0.25 | −0.5 | −0.75 |
| PFE 75% = 3rd smallest of 4 (⌈4 × 0.75⌉ = 3) | sorted 0,1,1,2 → **1** | 0,1,2,3 → **2** | 0,0,1,2 → **1** |
| PFE 95% (⌈3.8⌉ = 4th: the largest) | 2 | 3 | 2 |
| EEE (running max of EE) | 1.0 | 1.5 | 1.5 |
| EE without collateral = mean max(V, 0) | 1.0 | 2.25 | 2.0 |

With Δt = 0.25, 0.25, 0.5 and T = 1 year (t₀ ignored here, CE = 0):
- **EPE** = (1.0 × 0.25 + 1.5 × 0.25 + 0.75 × 0.5) / 1 = **1.0**
- **EEPE** = (1.0 × 0.25 + 1.5 × 0.25 + 1.5 × 0.5) / 1 = **1.375** (the running max keeps 1.5 after t₂: EEPE > EPE)
- **PEAK_PFE (75%)** = 2 at t₂; without collateral it would be 4 (sorted 0, 1, 4, 4 at t₂): collateral halves the peak.
- **EAD_IMM** (informational) = 1.4 × 1.375 = **1.925**.
- **EE contribution** at t₂ without collateral: paths with V > 0 are 1, 2, 3 (V = 4, 1, 4); A contributes (5 − 1 + 4)/4 = 2.0, B (−1 + 2 + 0)/4 =
  0.25; 2.0 + 0.25 = 2.25 = the uncollateralised EE at t₂.

CVA and wrong-way risk read the same paths; they are listed in the under-construction list.

### 2.2 On the test data

**One netting set: NS-ALDERSHOT-LDN** (159 live trades, CSA thresholds 10m each way, MPOR 10 business days). Its net MtM today is
**−139.1m** (the bank owes Aldershot) and the bank has **posted 111.1m** of collateral (after haircut,: 112.2m at market
value), so today's exposure CE is 0. The engine's profile
(USD, collateral lagged, PFE at 95%):

| Tenor | Date | EE | ENE | EEE | PFE 95% | PFE 99% | EE uncollateralised |
|---|---|---|---|---|---|---|---|
| 1W | 2026-10-07 | 2,042,786 | −38,521,266 | 2,042,786 | 14,675,361 | 34,375,274 | 0 |
| 1M | 2026-10-30 | 15,744,605 | −22,167,433 | 15,744,605 | 63,596,710 | 91,457,505 | 343,409 |
| **2M** | 2026-11-30 | **19,520,460** | −23,735,800 | 19,520,460 | **85,063,192** | 125,420,947 | 3,535,713 |
| 6M | 2027-03-30 | 13,768,983 | −20,755,320 | 19,520,460 | 58,918,700 | 84,676,236 | 23,106,636 |
| 1Y | 2027-09-30 | 16,654,426 | −12,896,602 | 19,520,460 | 58,929,323 | 90,130,996 | 59,294,083 |
| 5Y | 2031-09-30 | 6,792,488 | −8,632,088 | 19,520,460 | 29,290,737 | 43,976,231 | 86,723,737 |
| 10Y | 2036-09-30 | 4,245,352 | −2,766,622 | 19,520,460 | 10,193,935 | 11,079,915 | 7,080,517 |

Figures: EPE **14,729,920**, EEPE **18,756,782**, peak EE 19,520,460, **peak PFE 95% 85,063,192 at 2M**, PFE 99% 125,420,947, EAD
(IMM, informational) 1.4 × 18,756,782 = 26,259,495.

How to read it:
- **Collateral can raise exposure.** In the first months EE *with* collateral is above EE without: the bank has posted 111.1m that it
  would get back only a margin period later, so on paths where the swaps move in the bank's favour the posted collateral is at risk too.
  After a year the lagged collateral works the other way: at 5Y the uncollateralised EE is 86.7m, the collateralised 6.8m.
- **EEPE ≥ EPE.** EE peaks at 2M and falls; EEE keeps the peak, so EEPE (18.8m) is above EPE (14.7m).
- **PFE is the tail.** At 2M the 95% path is four times the mean, the 99% path six times.

**A counterparty: CP-ALDERSHOT** (its four netting sets: FRA, LDN, NY, TKY):

| Scope | CE | EPE | EEPE | Peak EE | Peak PFE 95% | at | PFE 99% |
|---|---|---|---|---|---|---|---|
| NS-ALDERSHOT-FRA (35 trades, horizon 0.44 years) | 0 | 1,832,126 | 18,357,151 | 19,075,328 | 30,534,120 | 2W | 35,167,227 |
| NS-ALDERSHOT-LDN (159) | 0 | 14,729,920 | 18,756,782 | 19,520,460 | 85,063,192 | 2M | 125,420,947 |
| NS-ALDERSHOT-NY (254) | 214,706,654 | 37,446,771 | 228,612,541 | 228,612,541 | 357,381,438 | 2W | 387,585,327 |
| NS-ALDERSHOT-TKY (21) | 5,543,509 | 12,002,758 | 17,667,508 | 17,987,495 | 61,396,882 | 2M | 72,781,990 |
| **CPTY:CP-ALDERSHOT** | **220,250,163** | **64,977,553** | **263,701,831** | 264,093,896 | **401,456,820** | 2W | 425,829,236 |

- **CE and EE add up**: 0 + 0 + 214.71 + 5.54 = 220.25m is the counterparty's CE.
- **EPE adds up only over one horizon.** The FRA set's EPE is over its own 0.44 years (its last repo matures then); the counterparty's
  horizon is a year, so the four EPEs (66.0m) do not sum to 65.0m. EE, path by path and date by date, always adds.
- **PFE does not add up.** The four peaks sum to 534.4m; the counterparty's peak is 401.5m. Exposures of separate netting sets add path
  by path (they do not net against each other), but their bad cases fall on different paths and dates, so the quantile of the sum is
  below the sum of the quantiles. That is why Drishti sums path matrices, never stored PFEs.

**The bank and its legal entities** (the demo lake on the data's own date, `--as-of data`: 74 netting sets with paths of 76, 8,022
live trades; `drishti.py exposure show BANK`, `tree`; the exposure tutorial, steps 1 and 2):

| Scope | Peak PFE 95% | EPE | Note |
|---|---|---|---|
| **BANK** | **2,897,620,439** at 2W (PFE 99% 3,146,370,255) | 947,202,991 | EEPE 2,270,175,837, peak EE 2,275,263,996, CE 1,586,811,699, EAD (info) 3,178,246,172 |
| LE:LE-NY | 2,192,334,926 | 489,560,704 | |
| LE:LE-LDN | 558,766,819 at 2M | 275,188,101 | EEPE 326,351,289; 17 netting sets, 2,403 trades |
| LE:LE-TKY | 344,315,638 | 173,614,005 | |
| LE:LE-FRA | 126,314,351 | 20,293,496 | |

The legal entities' peaks sum to 3.22 bn against the bank's 2.90 bn: the same diversification as above. Collateral matters most at the
bank: at 2W the bank's EE is 2.28 bn collateralised against 6.30 bn uncollateralised. In the explorer the figures come from the hot
file, float32 matrices summed in float64, so a counterparty's or netting set's figures can differ from the float64 ones above in the
last dollars (CP-ALDERSHOT's peak PFE reads 401,456,810 there against 401,456,820 on the heap; [section 26](#26-one-date-in-memory-and-the-hot-file)).

At CP-ALDERSHOT the **PFE contributions** (the shares that add up to its peak) are NS-ALDERSHOT-NY 349,983,112 (87.2%), TKY 22,890,610,
FRA 20,237,212 and LDN 8,345,877: LDN's peak alone is 85.1m but it peaks at 2M, while the counterparty peaks at 2W, when LDN's exposure
is small. Its stored credit limit LIM-ALDERSHOT is 7,980,000,000, so the limit used reads 5.0% ([section 28](#28-known-limits)).

## 3. The explorer, screen by screen

### 3.1 Open it

| Way in | Opens |
|---|---|
| `EXP <GO>` | the bank |
| `EXP NSET:NS-ALDERSHOT-FRA <GO>`, or spaced: `EXP NSET NS-ALDERSHOT-FRA <GO>` | a netting set (`EXP CPTY CP-ALDERSHOT`, `EXP GROUP GRP-ALDERSHOT`, `EXP LE LE-NY`, `EXP TRD <trade>` the same way) |
| `EXP CPTY:CP-ALDERSHOT - NSET:NS-ALDERSHOT-FRA <GO>` | any scope text ([section 4](#4-scopes)) |
| `/exposure?scope=<scope>` (optional `q`, `collateral`, `asOf`) | the same, as a link |
| the netting-set and counterparty pages | their figures under `EXPOSURE_ENGINE` link here |
| `EXP EXP-ALDERSHOT-FRA <GO>`, `/v/exposure-profile/EXP-ALDERSHOT-FRA` | a stored-profile id: the same netting set, with a notice |

The page is `drishti-console/plugins/banking/templates/terminal/exposure.html`, filled by `drishti-console/plugins/banking/static/js/drishti_exposure-explorer.js` from the console's
same-origin `/m/banking/api/exposure/...`, which asks the server's `/api/v1/risk/exposure` as you (so your entitlements apply as on every screen). The
computed kind `exposure-result` stays an ordinary kind too (`/v/exposure-result/<scope>`, [section 8](#8-exposure-as-a-kind)).

### 3.2 The screen

From top to bottom:

- **The command line**: `EXP <scope>` as asked; the switches **q 95% / q 99%** (the PFE confidence) and **collateralised /
  uncollateralised** (`collateral=lagged` or `none`); the **official** chip (whether the business date's official end-of-day capture
  exists, [section 20](#20-official-end-of-day-results)); the run (`run XR-2026-09-30-01 · 200 paths · 13 tenors · 2026-09-30`); the time
  from the click to the painted headline and the server's compute time and cache state; **?** (help: this guide).
- **What is left out**: when trades of the business date failed in pricing, or rows could not be used, one line above the figures says how
  many (*12 trades of the date left out: failed in pricing*). The count is for the whole date, not only for the scope on the page. **How this
  number was built ›** opens Explain at Inputs & lineage, where a count the server did not read is shown as *not read*.
- **The breadcrumb** with **Back**: Bank › legal entity › counterparty › netting set › trade. Every click on the tree, the board, a
  netting set or a trade moves the whole screen to the new scope in place, with no page load; Back returns to the scope before.
- **The tree** (left): the bank, the legal entities, their counterparties (largest peak PFE first), the netting sets and, under the
  open netting set, its trades with the largest EE contribution (asked when the set opens); each row shows its peak PFE, the server's
  figure for that node (peak PFE does not add up: a parent's is never its children's sum). A netting set the run has no paths for is
  marked and opens the no-paths state ([section 13](#13-troubleshooting)). On a touch screen the + and − are a finger's size.
- **The tiles** (the headline): **Peak PFE** at the chosen q (with its tenor and date), **EPE** (first year, time-weighted), **EEPE**
  (running max of EE), **EAD (IMM, info)** (α 1.4 × EEPE), and either **Limit used** (a counterparty with a stored credit limit: peak PFE
  at the limit's confidence over the limit, in the tone of the limit's status as the server says it: within, near from
  `drishti.risk.limit-near`, breach over 100%) or **Collateral effect** (EE at the peak tenor against the
  uncollateralised EE: "−65%" when collateral lowers it by 65%, "+452%" when posted collateral raises it, as on NS-ALDERSHOT-LDN, where
  the bank has posted 111.1m after haircut). A trade's tiles are different: **Peak PFE alone** (the trade as if it had no netting set), **EE contribution**
  (its share of its netting set's EE at the set's peak date), **Netting benefit** (alone minus contribution) and **Desk**.
- **The profile chart**: EE, PFE at q and EE uncollateralised over the primary dates, the peak marked; at a netting set the **path fan**
  (the 5–95% and 25–75% bands of the paths' exposures at every primary date, from `distribution?bands=true`).
- **The tabs**, by the scope's level (Captures is on every level):

| Level | Tabs |
|---|---|
| Bank | **Counterparties** (the board), **Legal entities**, By tenor, Captures |
| Legal entity, group | **Counterparties** (the board), By tenor, Captures |
| Counterparty | **Netting sets**, By tenor, Captures |
| Ad-hoc scope | **Netting sets**, By tenor, Captures |
| Netting set | **Collateral**, **Trades**, By tenor, Captures |
| Trade | **In its netting set**, **By tenor (alone)**, Captures |

- **Explain**: every figure tile (peak PFE, EPE, EEPE, EAD) is explained by the one Explain
  (USER_GUIDE.md, "Explain: one for every number"): hover for the preview, click (or
  **Explain ›**, key **E**) for the drawer: **Formula** (the definition with the scope's figures: the quantile and paths, the averaging
  horizon, α × EEPE), **Inputs & lineage** (the run, the model and seed, the calibration, the grid, the method, the contributions, the
  flags and warnings, the tier, the view and the inputs' versions), the checks; **Why it moved** and **Workbook** are marked *Under
  construction* for exposure. Beside it, **Download the profile (CSV)**, **JSONL** and **Capture exposure**.

![EXP BANK: the command line, the scope tree, the bank's tiles and profile, the counterparty board](../../../docs/guides/img/exp/01-bank-board.jpg)

![A netting set's profile with the path fan (5–95% and 25–75% of the 200 paths)](../../../docs/guides/img/exp/02-netting-set-fan.jpg)

On a phone the panels stack: the command line, the tree, then the tiles and the chart:

![The explorer on a phone (390 px): the bank](../../../docs/guides/img/exp/08-phone.jpg)

### 3.3 The tabs

- **Counterparties** (the board): one row per counterparty: a small EE profile, peak PFE, EPE, the stored **limit** and **used**
  (the computed peak PFE at the limit's confidence over the limit, its bar and chip in the tone of the server's status), the number of
  netting sets; 25 rows at a time, largest first; a row
  opens the counterparty. The limit is the [`credit-limit`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#lim-credit-limit-credit-limit)) record read as stored (`drishti.ccr.exposure.kinds.limit`); LIM stays parked,
  see [section 28](#28-known-limits) on its low utilisation.
- **Legal entities** (bank): per legal entity its EE profile, peak PFE, EPE, netting sets and share of the bank's peak.
- **Netting sets** (counterparty or ad-hoc): per set its CSA, EE profile, EPE, **peak PFE alone** and **PFE contribution** (the shares
  that add up to the scope's peak, [section 18](#18-the-computation), 18.6) and share; a total row.
- **Collateral** (netting set): the CSA (thresholds them / us, minimum transfers, independent amount, rounding, MPOR and remargin
  frequency), at the peak tenor EE without collateral, the mean collateral on the paths, EE with collateral and the *Effect of collateral* (signed: −65% lower, +452% higher); today's net
  MtM, collateral held (net), initial margin held, the trades, the collateral model, the look-back used, the `MPOR_MISMATCH` flag and
  the dates that keep today's collateral (no look-back point after today).
- **Trades** (netting set): every trade, 25 a page, by EE contribution at the set's peak date (read from the lake on request): product,
  desk, EE contribution, share, **peak PFE alone**; a row opens the trade's exposure, its id opens `TRD`.
- **Pre-deal check ›** (a button under the tabs, at a counterparty and at a netting set): opens **Counterparties → Pre-deal check** at
  that counterparty or netting set, [section 7](#7-pre-deal-what-if). The explorer has no pre-deal form of its own: the check is one
  screen, and an old link to the explorer's Pre-deal tab (`/exposure?scope=…&tab=predeal`) opens it.
- **By tenor**: the profile as a table (EE, ENE, EEE, PFE at q, PFE 99%, EE uncollateralised per tenor), with the CSV link and the CLI and
  API equivalents.
- **Captures**: capture now with a note, the scope's captures (id, date, captured, by, peak PFE, EPE, note), **Compare with now**,
  **Compare the two newest**, each capture's CSV; [section 6](#6-captures-and-compare).

![NS-ALDERSHOT-LDN's Collateral tab: the CSA's terms, posted collateral and its effect at the peak tenor](../../../docs/guides/img/exp/03-collateral.jpg)

![Counterparties → Pre-deal check: the unwind of a booked trade into NS-ALDERSHOT-LDN by the exact paths method, the verdict, the limit and its buckets, the overlay and the incremental PFE by tenor](../../../docs/guides/img/exp/05-predeal.jpg)

![A capture of CP-ALDERSHOT compared with now](../../../docs/guides/img/exp/06-capture-compare.jpg)

### 3.4 A trade: alone, in its set, the netting benefit

`EXP TRD:<id>` (or a click on a trade) shows the trade **alone**: as its own netting set, uncollateralised, its own profile and peak
PFE. The tab **In its netting set** shows, per tenor, its **EE contribution** to its netting set after netting and collateral, the set's
EE and the share (the shares of a set's trades add up to the set's EE at every date). The tile **Netting benefit** is the peak PFE alone
less the contribution: a trade that offsets its set has a large benefit, often a negative contribution. Buttons open `TRD <id>` and go
back to the set.

![A trade of NS-ALDERSHOT-LDN: alone, its EE contribution in its set and the netting benefit](../../../docs/guides/img/exp/04-trade-in-set.jpg)

### 3.5 The no-paths state

A netting set or counterparty the reference data knows but the run does not cover shows only "no exposure paths for the netting set NS-…
on <date>" and a note: the engine computes from the day's simulated paths; nothing is shown, never an old figure. In the default demo lake the
two netting sets of CP-SUMMIT have no paths; with `lake demo --exposure committed` 68 of the 76 have none
([section 23](#23-test-data-and-generators)).

## 4. Scopes

A scope is text: one word or several joined with `+` (union), `-` (difference) and `&` (intersection), the grammar of VaR's scopes
([VAR_GUIDE.md section 5](VAR_GUIDE.md#5-scopes-system-baskets-and-baskets)) with the counterparty words added.

| Word | Means | Example on the test data |
|---|---|---|
| `BANK` | everything with paths | `EXP BANK` |
| `NSET:<id>` | a netting set (with or without `NS-`) | `NSET:NS-ALDERSHOT-LDN` |
| `CPTY:<id>` | a counterparty's netting sets (with or without `CP-`) | `CPTY:CP-ALDERSHOT` |
| `GROUP:<id>` | a connected group's counterparties (`counterparty-group`) | `GROUP:GRP-ALDERSHOT` |
| `LE:<id>` | the trades booked by a legal entity (`LE:NY` is `LE-NY`) | `LE:LE-LDN` |
| `DESK:<desk>`, `BOOK:<book>` | the trades' `DESK`, `TT_BOOK` (cut netting sets: `partial`) | `DESK:RATES & CPTY:CP-ALDERSHOT` |
| `TRD:<ids>` | trades only, uncollateralised (`standalone`) | `TRD:CLY-4003028` |
| `WHERE:<rule>` | a rule over the trades' columns | `WHERE:ASSET_CLASS = 'Rates' & CPTY:CP-ALDERSHOT` |

Examples: `CPTY:CP-ALDERSHOT - NSET:NS-ALDERSHOT-NY` (Aldershot without New York), `NSET:NS-ALDERSHOT-LDN + NSET:NS-AURORA-TKY` (two sets
together: their exposures add path by path), `LE:LE-TKY & CPTY:CP-ALDERSHOT`.

The counterparty words resolve as above. `LE:` is the trade's booking legal entity (the trade's own `LEGAL_ENTITY` is the source of truth). A
group resolves to `CPTY:` of every connected member (`counterparty-group`); a legal entity's share of a group is `GROUP:<id> & LE:<le>`.

| Scope | How the exposure matrix is formed | Cost |
|---|---|---|
| `NSET:<id>` | the set's `EMAT` (statistics precomputed) | microseconds |
| `CPTY:<id>` | Σ of its sets' `EMAT` (statistics precomputed at load) | microseconds; a few ms for contributions |
| `GROUP:<id>` | Σ of its counterparties' sets | ms |
| `LE:<id>` | EE, ENE, EPE: sums of set statistics; PFE: a batch job | ms / job |
| a scope that cuts sets (`DESK:RATES & CPTY:CP-X`) | per touched set, V recomputed from the scope's trades (lake read), then collateral and E as if those trades were the set (`partial`) | seconds |
| `TRD:<ids>` (a trade alone) | the trade as its own set, uncollateralised | ms (lake read) |

**Additive:** V per path across trades; E per path across netting sets; EE, ENE, EPE across netting sets. **Not additive:** PFE, peaks,
EEE, EEPE, contributions to them. `CE` adds per netting set, never per trade (a trade's own `CE` is its set's share).

**Default parts** (the drill, and `parts` without `--by`): a group shows its counterparties; a legal entity its counterparties; a counterparty
its netting sets; a netting set or a list of trades their trades; any other scope the netting sets it touches.

**Implementation:** the words `BANK`, `NSET:` (ids, with or without `NS-`), `CPTY:` (with or without `CP-`), `GROUP:` (the
`counterparty-group` members), `LE:` (the trade's legal entity; `LE:NY` is `LE-NY`), `DESK:`, `BOOK:` (the trades' `DESK` and `TT_BOOK`),
`TRD:` (ids in any case; a scope of trades only is `standalone`: uncollateralised) and `WHERE:` (a rule over the trades' `NETTING_SET`,
`COUNTERPARTY`, `LEGAL_ENTITY`, `DESK`, `TT_BOOK`, `ASSET_CLASS`, `PRODUCT`, `SOURCE_SYSTEM`, `MATURITY_DATE`, `NOTIONAL`, `MTM`), joined with
`+ - &` (VaR's parser, `ScopeExpr`, with `NSET` and `GROUP` added). `DIV:`, `NODE:`, `POS:`, `PORT:`, `BASKET:`, `CAPTURE:` are VaR's:
`400 DRS-5440`. A scope sums every netting set it touches interactively up to `max-scope-netting-sets`; the official capture has no limit.
A netting set or counterparty the reference data knows that the run does not cover answers `404 DRS-1001` "no exposure paths for the
netting set NS-… on <date>" (the computed kind: `STATUS: no-paths`), never stale numbers.

## 5. Collateral and netting

**Netting** happens inside a netting set only: its trades' values add path by path (V), so a payer and a receiver swap offset. Across
netting sets nothing nets: their *exposures* (already floored at zero) add path by path.

**Collateral** is per netting set, from its CSA (the terms below) and today's holdings (`collateral-balance`):

- **lagged** (the default): on each path the collateral at date t is what the CSA called at the look-back date t − MPOR (thresholds,
  minimum transfer amounts, independent amount, rounding applied to the change from today's collateral). A date whose look-back would
  fall on or before today (1W and 2W on a 10-day MPOR) keeps today's collateral: nothing called later settles in time.
- **current**: today's collateral held constant on every path.
- **none**: no collateral and no initial margin (the explorer's **uncollateralised** switch; `TRD:` scopes are always uncollateralised).
- **initial margin** held today is kept on every path (`im-model: current`); IM the bank posts, segregated, adds nothing.

The **Collateral** tab shows the CSA and its effect at the peak tenor; the profile chart's dashed line is EE uncollateralised. Collateral
reduces exposure when the bank holds it and can raise it when the bank has posted it (NS-ALDERSHOT-LDN, [section 2](#2-the-measures-with-worked-numbers)).
When a CSA's MPOR (plus remargin frequency − 1) differs from the run's look-back, the run's look-back is used and the answer is flagged
`MPOR_MISMATCH`. The formulas are [section 18](#18-the-computation), 18.3.

A scope that cuts a netting set (a desk inside a counterparty) recomputes the set's value from the scope's trades, read from the lake,
and applies the set's CSA to them as if they were the set (flag `partial`).

**The CSA terms the engine reads** (kind `csa`, one row per CSA and business date, key `CSA_ID`; amounts in the CSA's currency, converted
to USD at today's FX; the field list is the generated [csa contract](../docs/contracts/packs/counterparty-risk.md#csa-credit-support-annex-csa)):

| Term | Field | Effect |
|---|---|---|
| Threshold, theirs and ours | `THRESHOLD_THEM`, `THRESHOLD_US` (>= 0) | exposure we may have to them before they post; the exposure they may have to us before we post |
| Minimum transfer amount | `MTA_THEM`, `MTA_US` (`MTA` when one value serves both) | the held side is shortened by theirs |
| Independent amount | `INDEPENDENT_AMOUNT` (held +, posted -) | added to the call; an unmargined set holds it alone |
| Rounding | `ROUNDING` (0: none) | deliveries round up, returns down, applied to the change from today's collateral |
| Margin period of risk | `MPOR_DAYS`, `MARGIN_FREQUENCY_DAYS` (business days; `FREQUENCY: Daily` reads as 1) | the effective MPOR is `MPOR_DAYS + frequency - 1`; a difference from the run's look-back is flagged `MPOR_MISMATCH` |
| Margin type | `MARGIN_TYPE` (`VM`, `VM + IM`) | a CSA without variation margin is unmargined |
| Links | `AGREEMENT`, `COUNTERPARTY`, `NETTING_SETS`, `COLLATERAL_BALANCES` | navigation |

The engine does not read the eligibility schedule (`ELIGIBLE[]`, a haircut per asset), initial margin models, segregation or disputes: it
values today's holdings after haircut as the balance gives them and takes initial margin held from the balance (the rest is in
the under-construction list).

## 6. Captures and compare

A **capture** freezes a scope's answer: the figures, the profile, the netting sets, the flags, the member trade ids (for a viewer who sees
them) and the provenance; never paths. Ids are `XCAP-<yyyymmdd>-<n>`, kept per owner in the content store (`exposure/captures/`).

| Where | How |
|---|---|
| Explorer | the **Captures** tab: a note, **Capture exposure**; or **Capture exposure** beside **Explain ›** |
| CLI | `drishti.py exposure capture CPTY:CP-ALDERSHOT --note 'before the unwind'`; `captures [--scope]`; `compare XCAP-20260930-1 now` |
| API | `POST /api/v1/risk/exposure/captures {scope, note, q, collateral}` (a token needs `risk:write`); `GET /captures?scope=`, `GET /captures/{id}`, `GET /captures/{id}/csv`, `GET /captures/{id}/jsonl` |

**Compare** two captures, or a capture with **now** (the scope computed again): peak PFE, EPE, EEPE, peak EE and CE side by side with
the change, PFE per tenor, and the trades added and removed. `GET /api/v1/risk/exposure/compare?a=<id>&b=<id|now>`. A capture's CSV is the `#
field: value` lines and then the profile.

## 7. Pre-deal what-if

*What does this trade do to the counterparty's PFE before I deal?* Two methods:

| Method | How | Where it runs | Flag |
|---|---|---|---|
| **`paths`** (exact) | the candidate's values on every path of **the same run** are added to its netting set's V; the set's collateral and exposure are computed again, then the scope's figures; incremental = with − without, per figure and per primary date | the Java engine (`ExposureWhatIfMath` with `ExposureMath`, the same code as every exposure figure) | none (`exact`) |
| **`addon`** (conservative proxy) | the candidate as a netting set of its own, no netting, no collateral: PFE add-on `max(MTM, 0) + z_q · SF · d · |δ| · sqrt(min(t, M))`, EE add-on with `1/sqrt(2π)` in place of z_q; the scale `SF · d · |δ|` is the SA-CCR module's answer | the Java engine, with the SA-CCR module | `proxy` |

**Both methods run in the server's exposure engine**, wherever exposure runs: no compute pool, no worker, no setting of their own.

**The candidate.** A candidate's paths are one of:
- `{copyOf: <trade>, factor}`: a booked trade's paths on the run, scaled (`factor: -1` is its unwind) — what the pre-deal check (`LIKE`) and
  `--like` use;
- `{runId, mtm}`: G lists of P numbers (or one list of G × P, grid-date-major);
- `{runId, arrow}`: base64 Arrow IPC with `GRID_INDEX` and `MTM` as a fixed-size list of P.

Paths of another run or another length are refused (`400 DRS-5442`). A candidate with `nettingSet` joins that set (netting and
collateral with it); without, it is a netting set of its own, uncollateralised. For `addon` give `assetClass`, `notional`,
`maturityDate`, `mtm` and `delta`.

**The proxy needs the SA-CCR module.** The supervisory factor, the supervisory duration and the reading of the asset class belong to the
SA-CCR module (`sa_ccr_py`, its parameter file cites OSFI CAR Chapter 7 by paragraph); exposure asks its engine `sa-ccr` for each candidate's
scale `SF · d · |δ|` by engine id, and Banking holds no SA-CCR number of its own. The asset class is read from its words: `fx` or `foreign`
is FX (4%), `credit` is credit at a BBB single name (0.54%), `equity` or `structured` is equity (32%), `commodity` is commodity (18%),
anything else interest rate (0.5%, with d the notional times the supervisory duration `(1 − e^(−0.05 M)) / 0.05`). When the module is not
installed or is off, the `addon` what-if and the pre-deal check without a template answer `503 DRS-1022` in words:

> the proxy what-if (method addon) and the pre-deal check without a template take each trade's SA-CCR supervisory factor from the SA-CCR
> module (sa_ccr_py, engine sa-ccr), which is not installed or is off on this server: install or switch on the module, or use the exact
> method (paths, or a pre-deal check LIKE a booked trade), which does not need it

The exact method, the pre-deal check `LIKE` a booked trade and every other exposure figure do not need the module. Install it as any module
(`.dmod`; see the module's README); the figures are the same as before, to the bit.

**On the screen: Counterparties → Pre-deal check** (`PREDEAL <GO>`, the menu Counterparties, or **Pre-deal check ›** in the explorer
at a counterparty or a netting set; `/predeal`). One screen for the question, built on the Drishti Elements libraries; every number on it
is the server's pre-deal check ([section 18.9](#189-the-pre-deal-check)), the page only places them.

- **The trade** (a form, on the right): *Counterparty* (those you see, the largest peak PFE first, each with its limit use), *Into the
  netting set* (the counterparty's; left empty, the server takes the template's or the only one), *The trade is* **like a booked trade
  (exact)** or **described (proxy, only refers)**; like a trade: *Like the trade* (the netting set's trades, the largest EE contribution
  first), the *Side* (the template's, or the other side: reverse); described: *Asset class* and *Maturity*; then the *Notional* (money:
  `250m`, `1.5bn`, `400k`; blank copies the template as it is) and the *MtM today*. **Check** asks the server.
- **The verdict**: the decision (**approve**, **refer**, **decline**) with its lamp, the limit's status (**within**, **near the limit**
  from `drishti.risk.limit-near` of it, 80% by default, or **over the limit**), the reason and every other reason; the tiles: the new trade, the limit
  use before → after with its status, the headroom after (and before), the incremental figure the limit is set on, EPE before → after,
  the EAD (IMM, α × EEPE) before → after (the exact method only), SA-CCR's incremental EAD (under construction); the table of
  the limit and each tenor bucket: limit, before, with the trade, increment, use before and after, headroom and status.
- **Explain ›** (or a tile, or **E**): the one Explain of the check (kind `predeal`): the formula with its values (use = with ÷ limit,
  headroom = limit − with, each bucket, the near rule, EAD = α × EEPE, the decision rule), the inputs (the command, the netting set and how
  it was chosen, the method, the template) and the checks (the reasons). A figure of a table explains itself in the table's own pane.
- **The what-if**: the profile overlay (PFE with the trade over PFE before, EE with and before, EEPE, the limit line when the limit is on
  PFE), the incremental PFE per tenor as bars, the figures current and with the trade (peak PFE, EPE, EEPE, peak EE, CE, EAD) and the
  table by tenor. Under the verdict the same check as a command line: `drishti.py exposure predeal "PREDEAL …"`.

A typed command checks at once: `PREDEAL CP-ALDERSHOT LIKE MX-30001587 REVERSE IN NS-ALDERSHOT-LDN <GO>` opens the screen with that check
made and the form filled from it. On a phone the screen stacks: the verdict first, then the trade, the charts and the tables (a wide
table scrolls inside its card). With the banking module off the screen, its word and its script are gone.

![Pre-deal check opened from CP-ALDERSHOT in the explorer: the form at the counterparty, its netting sets and the trades to copy](../../../docs/guides/img/exp/09-predeal-counterparty.jpg)

The what-if alone, without a limit or a decision, is the API's and the command line's (`drishti.py exposure whatif --like <trade>
--factor -1 --set <netting set>`, `--method addon`, or `--candidates new-swap.json`). **API**: `POST /api/v1/risk/exposure/what-if`, [section 11](#11-the-api).

**How the exact method computes**: the engine reads the scope and each netting set a candidate joins as the asking person (their
entitlements apply; a set must be one the scope covers whole), adds each candidate's paths to its set's value V path by path, computes
the set's collateral and exposure again with `ExposureMath` (the CSA's terms, today's holdings, the look-back points, the asked
collateral model), and replaces the set's E and N in the scope's: `E_scope − E_set + E'_set` on every path. A candidate of its own adds
`max(M, 0)`. The current exposure moves the same way, and the horizon is the longest remaining life, at most a year. Deterministic (no
random numbers), nothing stored. Each candidate is also measured alone (`peakPfeAlone`, uncollateralised) and added alone
(`incrementalPeakPfe`). Details: [section 19](#19-what-drishti-answers), 19.5.

**The pre-deal check** (`PREDEAL <counterparty> LIKE <trade> <notional>`) puts the what-if to the counterparty's credit limit and
answers **approve**, **refer** or **decline**, with the method and the template shown; a proxy only refers, never approves:
[section 18.9](#189-the-pre-deal-check).

## 8. Exposure as a kind

| Kind | Command | Class | What |
|---|---|---|---|
| `exposure-result` | `EXP <scope>` | computed (reactive connector `exposure-engine`, Java `ExposureResultEngine`) | a scope's figures, profile, netting sets, flags, provenance |
| [`simulation-run`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#xrun-exposure-simulation-run-simulation-run)) | `XRUN` | input | the run's identity and grid |
| [`exposure-path`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#xpath-exposure-path-a-trades-mtm-on-every-path-at-a-grid-date-exposure-path)) | `XPATH` | input (Delta connector `exposure-store`) | every trade's MtM on every path at every grid date |

The id of a computed answer is the scope text with parameters after `~`: `CPTY:CP-ALDERSHOT~q=0.99`. `exposure-result` takes `q`,
`collateral` (`lagged`, `current`, `none`) and `run` (empty: the newest complete run). Its contract is a generated page in
`docs/contracts/` (`exposure-result.contract.yaml` in the pack). The pre-deal what-if is not a kind: it is the engine's
`POST /api/v1/risk/exposure/what-if` ([section 7](#7-pre-deal-what-if)).

Because they are kinds, the usual tools work: `/v/exposure-result/NSET:NS-ALDERSHOT-FRA`, Sutra pages (the netting-set and counterparty
pages read the engine's figures under `EXPOSURE_ENGINE`: EPE and peak PFE 95% in the strip, the profile panel, a "how it was computed"
panel), Calc (`exposure_profile_stats.py`, `cva_from_ee.py`, `collateral_mpor_mc.py`, `concentration_hhi.py`, the core pack's
`group_exposure.py`), BI over the published official results.

## 9. Who sees what: entitlements and audit

Counterparty data is sensitive (names, exposures, collateral, ratings; often under information barriers), so the exposure engine adds
a coverage rule to the usual role and field rules:

| Rule | How it works |
|---|---|
| Who may use exposure | a caller who may open `exposure-path` (and `netting-set`) |
| Coverage by counterparty | `drishti.ccr.exposure.access.<role>` lists counterparties, connected groups or legal entities, each `trades` (figures, netting sets and trades), `aggregate` (figures only) or `none`; a role with no entry sees everything at `trades`; a role with entries sees nothing else |
| Groups | a group's figure covers the members the viewer sees; the others are left out and counted (`hiddenSets`, `hiddenTrades`), and the answer says it is restricted |
| Field masks | the `counterparty` kind's masks (`NAME`) apply in every answer and export: a masked name shows the id |
| Aggregate-only | a role at `aggregate` for a counterparty sees its figures inside a legal-entity or bank answer but never its row in `BY_NETTING_SET`, the drill or a trade contribution |
| What is not seen | is answered as what the date does not hold: the same status and words for a counterparty, netting set or trade outside the levels as for an id that does not exist. Names, limits, group members, notes and the lines of the load's intake are shown only for what the viewer sees; the counts stay, and each list ends with "further lines are not shown" |
| Captures | are filtered for who reads them now, not for who made them: one whose figures cover more than the reader sees is not found. A capture that does not say which levels its maker had is shown to a reader with levels only when it is of a netting set they see, or of a counterparty whose every netting set they see |
| Refusals | when a date cannot be used, a viewer with levels is told the code and the date, not the row, trade or file that stops it; who sees everything is told which |
| Row rules on single trades | a role with a row rule (`drishti.security.roles.<role>.rows`) on `trade` or `position` sees figures only: what its levels show at `trades`, or everything when it has no levels, is at `aggregate`. No netting set, no trade, no copy of a trade, for the trades the rule shows as for those it hides |
| Row rules on what the figures are computed from | a role with a row rule on `simulation-run`, `exposure-path`, `netting-set`, `csa`, `collateral-balance`, `trade-valuation` or `credit-limit` gets no exposure: `403` with the cause, on every route, and empty tiles on the Homes. The figures are computed from every record of these kinds. Limit the role with `drishti.ccr.exposure.access` instead |
| Row rules on counterparties | a row rule on `counterparty` or `counterparty-group` limits the records; which counterparties and names exposure shows is decided by `drishti.ccr.exposure.access` |
| Audit | `ccr-view` for every scope answer (user, scope, date, counts, hidden), `ccr-export`, `ccr-capture`, `ccr-whatif`, `ccr-official`, `ccr-reload` |

In addition: captures never store trade paths;
the what-if sandbox is private (REACTIVE_CONNECTOR.md); `ccr-view`, `ccr-whatif` and `ccr-capture` are audited with scope, run and
counts.

**Implementation:** `drishti.ccr.exposure.access.<role>[<counterparty, group or legal entity>]` is `trades`, `aggregate` or `none`; a
netting set takes the widest level of its counterparty, the counterparty's group and its legal entity; a role with no entry sees all at
`trades` when it may open `exposure-path`. A scope naming trades (`TRD:`, `DESK:`, `BOOK:`, `WHERE:`) needs `trades` on every set it
touches (`403`). On the engine path (`exposure.route: engine` or `path=engine`) the levels are the person's row rules on the `exposure-path` kind: the engine counts only the rows the viewer may see, so a role's figures are those of its own sets. A role with a level `aggregate` is always answered by the server's own route, `path=engine` included, and the answer's `path` says so: the engine knows the rows a viewer may see and no level between. For such a role the server opens the date's exposure paths in its own memory (`drishti.ccr.exposure.memory-budget-gb`), as with `exposure.route: in-tree`. A pre-deal check for a role that sees only some of a counterparty's netting sets is also made by the server's own route, which then refers to credit. The module hands the levels to the kernel as that row rule (`NETTING_SET in (the sets the levels show)`) with every engine ask, so nothing is written on the role. The headline, tree, contributions, captures and what-if of a level-limited viewer are the figures of the visible rows only, as the in-tree route answers them. The `counterparty` kind's `NAME` mask shows the id in labels. The restricted (wall-crossed) list is not built.

**Lake kinds follow the kind's own rules, not these levels.** The levels apply to the exposure answers (`/api/v1/risk/exposure`, the explorer, Explain, the Homes). The records of the lake kinds
are read under the role's kinds. A role with levels should not open `exposure-result`: leave it out of `drishti.security.roles.<role>.kinds`
(name the kinds the role opens instead of `*`), and it is refused with `403` while exposure still answers. The kinds the figures are
computed from must stay in the list, or exposure is refused too: `exposure-path`, `simulation-run`, `netting-set`, `csa`, `collateral-balance`,
`trade-valuation`, `credit-limit`, `counterparty`, `counterparty-group`. So a role that uses exposure can open any of those records
one by one, the other counterparties' too: the levels do not hide them. An `exposure-result` keeps the counts of the load's intake
and none of its lines. Audited:
`ccr-view`, `ccr-export`, `ccr-capture`, `ccr-whatif`, `ccr-official`, `ccr-reload`.

| Action | Console (a person) | Token |
|---|---|---|
| read figures, profile, distribution, contributions, tree, captures, compare | any user who may open the scope | `read` |
| `POST /what-if` | any user who may open the scope (`trades` on the sets the candidates join for `paths`) | `read` |
| `POST /captures` | any user | `risk:write` |
| `POST /reload`, `POST /official` | administrators | never (an administrator in the console) |

## 10. The command line

`drishti.py exposure <command>` (`modules/banking/cli/expcli.py`) asks `/api/v1/risk/exposure` as the token's user (`--server`, `--token` or the
environment, as every `drishti.py` group). Exit codes: 0, 1 (the server said no), 2 (usage). Every scope command takes `--date
YYYY-MM-DD` (default the newest with paths), `--q Q` (default 0.95), `--collateral lagged|current|none` and `--json`.

| Command | What | Example |
|---|---|---|
| `show <scope>` | the figures in a few lines (peak PFE and its tenor, PFE 99%, EPE, EEPE, peak EE, CE, EAD, the limit and its use, the run, flags) and the profile as a table | `drishti.py exposure show NSET:NS-ALDERSHOT-NY` |
| `parts <scope>` | contributions: `--by child|netting-set|counterparty|legal-entity|trade|asset`, `--figure PFE|EE|EPE`, `--at TENOR|DATE` (EE), `--top N` (25) | `drishti.py exposure parts NSET:NS-ALDERSHOT-NY --by trade --figure EE --top 10` |
| `tree` | the bank, legal entities, counterparties and netting sets with peak PFE, EPE and limit use (`--date`, `--q`) | `drishti.py exposure tree` |
| `profile <scope>` | the profile; `--csv` writes the CSV, `--jsonl` JSON Lines (a grid date a line) | `drishti.py exposure profile NSET:NS-ALDERSHOT-NY --csv > ns-ny.csv` |
| `distribution <scope>` | the exposure distribution at a primary date (`--at 1Y`): histogram, quantiles, mean, share at zero, and the path fan | `drishti.py exposure distribution NSET:NS-ALDERSHOT-NY --at 1Y` |
| `status` | the engine's settings, hot files and loaded dates | `drishti.py exposure status` |
| `capture <scope>` | capture now (`--note`) | `drishti.py exposure capture CPTY:CP-ALDERSHOT --note 'before the unwind'` |
| `captures` | the captures you may read, newest first (`--scope`) | `drishti.py exposure captures` |
| `compare <a> [b]` | two captures, or a capture with `now` | `drishti.py exposure compare XCAP-20260930-1 now` |
| `official` | the date's official end-of-day record (`--date`); `--capture` takes it now (administrators) | `drishti.py exposure official` |
| `retention` | what the retention keeps of each date held, and the dates whose trade paths are beyond their window | `drishti.py exposure retention` |
| `reload` | drop the loaded dates (administrators): the next request maps the hot file again or reads the lake; `?date=` one date only | `drishti.py exposure reload [--date D]` |
| `whatif <scope>` | a pre-deal what-if: `--like TRADE` (`--factor`, default 1; −1 its unwind), `--set NETTING_SET` (default a set of its own), or `--candidates FILE.json`; `--method paths|addon` (default `paths`) | `drishti.py exposure whatif CPTY:CP-ALDERSHOT --like CLY-4003028 --factor -1 --set NS-ALDERSHOT-FRA` |

Real output of each on the test data: [the exposure tutorial](EXPOSURE_GUIDE.md). Tests: `modules/banking/tools/test_expcli.py`.

## 11. The API

All under `/api/v1/risk/exposure`. Every `GET` takes `asOf` (the business date; default the newest with paths), `q` (default
`limit-confidence`, 0.95), `collateral` (`lagged`, `current`, `none`) and `path` (`engine` or `in-tree`: which implementation answers, section 9); `/scope` also `run` and `strict`. Answers are camelCase (`epe`,
`peakPfe`, `profile[].pfe99`); the computed kind spells the same fields in UPPER_SNAKE.

| Method and path | Parameters | Answer |
|---|---|---|
| `GET /scope` | `scope`, `q`, `collateral`, `run` (the newest complete run), `strict` (`true`: a date whose run is not one run is refused instead of answered from the date before) | the figures, profile, netting sets, ancestors, limit, collateral, flags, provenance ([section 19](#19-what-drishti-answers)) |
| `GET /scopes/{scope}` | as above | the path form for a simple scope (`/scopes/NSET:NS-ALDERSHOT-FRA`) |
| `GET /scope/profile` | `scope`, `dates` (`primary` or `all`), `format=csv` or `format=jsonl` | the profile only, for charts; CSV `tenor,date,t,ee,ene,eee,pfe,pfe_99,ee_uncoll` |
| `GET /scope/distribution` | `scope`, `date` (a primary date or tenor; default the peak), `bins` (`histogram-bins`, 42), **`bands`** (`true`: also the path fan, the 5, 25, 50, 75 and 95% quantiles of the paths' exposure at every primary date) | `histogram {edges, counts}`, `quantiles`, `mean`, `zeroShare`, `bands` |
| `GET /scope/contributions` | `scope`, `by` (`child`, `netting-set`, `counterparty`, `legal-entity` (contract), `trade`, `asset`), `figure` (`EE`, `EPE`, `PFE`), `date` (EE), **`alone`** (`true`, by trade: each trade's peak PFE alone, uncollateralised, too), **`profile`** (`true`, by trade: each trade's EE contribution at every primary date) | rows `{key, scope, label, kind, value, pct, incremental}` (with `alone`: `peakPfeAlone`; with `profile`: `profile[]`), `total`, `date`, `parts`, `truncated` |
| `GET /tree` | `q` | the bank, legal entities, groups, counterparties (with their stored limit and use) and netting sets with EPE and peak PFE; sets without paths `noPaths` |
| `POST /what-if` | body `{scope, method: paths|addon, q, collateral, candidates: [{tradeId, label, nettingSet, paths: {copyOf, factor} | {runId, mtm} | {runId, arrow}, assetClass, notional, maturityDate, mtm, delta}]}` | `{base, with, incremental: {epe, peakPfe, profile[]}, method, flags, items, note}` ([section 7](#7-pre-deal-what-if)); a `copyOf` of a trade you do not see trade by trade `403` |
| `POST /predeal` | body `{command: "PREDEAL <counterparty> LIKE <trade> <notional> …"}` or the same as fields; `asOf` | `{checkId, command, decision: approve|refer|decline, reason, reasons, method, template, nettingSet, limit {…, buckets}, exposure {base, with, incremental}, saCcr, flags}` ([section 18.9](#189-the-pre-deal-check)) |
| `GET /predeal/grammar` | | the command's usage, words, asset classes, examples and decisions |
| `POST /captures` | `{scope, note, q, collateral}` | the capture |
| `GET /captures`, `GET /captures/{id}`, `GET /captures/{id}/csv`, `/jsonl` | `scope` | your captures, one, its CSV or JSON Lines (a grid date a line) |
| `GET /compare` | `a`, `b` (an id or `now`) | both, the change, PFE per tenor, trades added and removed |
| `GET /status` | | the settings, runs loaded, hot files, sizes |
| `GET /retention` | | each date held: what the retention keeps, the dates whose trade paths are beyond their window |
| `GET /official` | `asOf`, `trades` | the official record of a date; `trades=true` adds every trade's EE contribution the record kept (`tradeContributions`) |
| `POST /official` | `asOf` | take the official capture now (administrators) |
| `POST /reload` | | drop the loaded dates (administrators) |

Codes: [section 21](#21-validation-errors-and-data-quality). The full endpoint list of Drishti is API_REFERENCE.md.

## 12. Settings

Every setting is under `drishti.ccr.exposure` in the engine's own file, `config/engines/exposure.yaml` (its switch `drishti.engines.exposure.enabled`; OPERATIONS_GUIDE.md section 21) (and CONFIGURATION.md).

Every setting of this part, with its type, default, environment variable, meaning and whether a change needs a restart, is in the one configuration document: CONFIGURATION.md, `drishti.ccr.exposure` (also at Help → Configuration in the console).

Also the token rules: `POST /api/v1/risk/exposure/what-if` and `POST /api/v1/risk/exposure/predeal` are `read`, `POST /captures` `risk:write`, `POST
/reload` and `POST /official` never a token's.

## 13. Troubleshooting

| Symptom | Cause | What to do |
|---|---|---|
| "no exposure paths for the netting set NS-… on <date>" (`404 DRS-1001`; the kind's `STATUS: no-paths`) | the reference data knows the set or counterparty, the day's run does not cover it (CP-SUMMIT's two sets in the default demo lake; 68 of 76 with `--exposure committed`) | expected for those sets; in production, check the simulator's coverage: `drishti.py exposure status` counts `setsWithoutPaths` |
| `404 DRS-1001` "no run for the date" | no complete `simulation-run` on `asOf` | another date (`--date`), or load the run; the load signal reloads it |
| `400 DRS-5440` "the netting set NS-… is not one the scope … covers whole" on a what-if | a candidate's `nettingSet` is outside the scope, or only part of it is in the scope | ask on the counterparty or the netting set, or leave `nettingSet` out (a netting set of its own) |
| `400 DRS-5442` | candidate paths of another run, or another number of paths | candidates from the same `RUN_ID`, P paths each |
| `400 DRS-5440` | a bad scope word (VaR's `DIV:`, `NODE:`, `POS:`, `PORT:`, `BASKET:`, `CAPTURE:`) or parameter (`q`, `collateral`, `date` not a primary date, `by`, `figure`, `run`) | [section 4](#4-scopes) |
| `409 DRS-5441`, or the flag `stale-run` | the date's run is not one run (two batch ids, a duplicate row, a trade in two sets, a bad grid) | fix the upstream run; until then the date before answers with a warning (`strict=true` refuses) |
| `503 DRS-5443` | the scope sums more than `max-scope-netting-sets` | narrow the scope; the official capture computes it |
| `503 DRS-5445` | the date's matrices over `memory-budget-gb` | raise the budget or the heap |
| `422 DRS-5444` counted in the provenance | rows rejected at load (vector length, NaN, grid index) | fix the rows upstream; never padded |
| `403` on a `TRD:`, `DESK:`, `BOOK:`, `WHERE:` scope | your role sees a touched set only in aggregate | ask for `trades` access ([section 9](#9-who-sees-what-entitlements-and-audit)) |
| the board's *used* is tiny (0.1% to 5%) | the stored credit limits were sized on stored profiles, not on computed exposure | known, [section 28](#28-known-limits) |
| the first answer of a date is slow | the date is older than the hot window, or the warm-up has not reached it yet: its rows are read from the lake and the hot file written | the next answers map the hot file; `status` shows it. The dates of the window (`drishti.hot.window-dates`, or `drishti.hot.target.exposure.window-dates`) are built ahead, after the start and after each load |
| the flag `MPOR_MISMATCH` | a CSA's MPOR (+ frequency − 1) differs from the run's look-back | the run's look-back is used |
| a trade listed in the load's t₀ check | its paths' mean at the first grid date departs from today's MtM | expected for short trades on the test data's amortising model; in production an upstream trade-version or market-data mismatch |

## Part II · The data contract

*Version 1.2 · Built · Shared rules: contracts README.md · Model
contract: [VAR_GUIDE.md Part II](VAR_GUIDE.md#14-the-contract-at-a-glance) · Netting, the CSA terms and the counterparty scopes:
[sections 4, 5, 9 and 20](#4-scopes)*

This is the contract of Drishti's **exposure engine**: what an
upstream exposure simulator delivers (every trade's MtM on every Monte Carlo path at every date of a time grid), what Drishti builds from
it (netting-set path matrices, collateral on each path, tiered memory), and what it answers (EE, ENE, EPE, effective EE and EPE, PFE at
any confidence, peaks, contributions, incremental figures before dealing) for any scope. It defines the two **shared path tables**,
`simulation-run` and `exposure-path`, which CVA, limits, groups and wrong-way risk read too. Sections marked **Implementation** are checked against the code and the committed test data.

**Sources of truth checked (1.2):** `tools/packgen/ccr/` (`paths.py`, `ccrmath.py`, `make_ccr_data.py`); `drishti-compute`
(`com.ash.drishtiplatform.banking.compute.ccr`: `ExposureBook`, `ExposureHotFile`, `ExposureScopes`, `ExposureCalc`; the formulas `ExposureGrid`, `CsaTerms`, `ExposureMath` and `ExposureWhatIfMath` are Drishti Quant's, `com.ash.drishtiplatform.quant.exposure`); `drishti-banking` (`com.ash.drishtiplatform.banking.exposure`, `ExposureWhatIf`, `ExposureWhatIfPaths`);
`drishti.ccr.exposure` in `config/engines/exposure.yaml`; the counterparty-risk pack's `pack.yaml` (`exposure-store`, `exposure-engine`);
`data/testdata/counterparty-risk/{simulation-run,exposure-path}`.

## 14. The contract at a glance

### 14.1 Summary

**What it is.** Counterparty credit exposure over time: on each simulated path, the netting set's value after netting and after the
collateral it would hold, floored at zero; then across paths the expected exposure (EE), expected negative exposure (ENE), the time
averages EPE and effective EPE (EEPE), and potential future exposure (PFE) at a confidence such as 95% or 99%, with the peak. For a
netting set, a counterparty, a connected group, a legal entity or any ad-hoc scope, and for a scope plus candidate trades (pre-deal).

**Commands.** `EXP NSET:NS-ALDERSHOT-FRA <GO>` (as typed; the spaced `EXP NSET NS-ALDERSHOT-FRA <GO>` too), `EXP CPTY:CP-ALDERSHOT <GO>`,
`EXP GROUP:GRP-ALDERSHOT <GO>`, `EXP LE:LE-NY <GO>`, `EXP TRD:<trade> <GO>`; the API `/api/v1/risk/exposure`; the netting-set and counterparty
pages show the engine's figures as they open. **Implementation:** `EXP` is the computed kind `exposure-result`; its main screen is the
exposure explorer ([section 3](#3-the-explorer-screen-by-screen)); its **Pre-deal check ›** button opens the pre-deal screen, which asks the engine's what-if.

**Not stored:** the kind `exposure-profile` (`EXP-*` records with `EPE`, `EEPE`, `PFE_PEAK`, `BUCKETS[]`), and
the profile figures on `netting-set` (§22.1). Its ids open the computed page (§22).

| Part | Status |
|---|---|
| [`simulation-run`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#xrun-exposure-simulation-run-simulation-run)) (one row per simulation run and date: the grid, the paths, the seed, the model) | BUILT |
| [`exposure-path`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#xpath-exposure-path-a-trades-mtm-on-every-path-at-a-grid-date-exposure-path)) (one row per trade × grid date: a vector of MtM over the paths) | BUILT |
| Netting per path, collateral per path with the margin period of risk, EE, ENE, EPE, EEE, EEPE, PFE, peaks, contributions | BUILT |
| Tiered memory: netting-set path matrices in memory-mapped per-date files, trade paths read only for drills and what-ifs | BUILT (one node) |
| Incremental exposure before dealing: the conservative proxy (`addon`) | BUILT |
| Incremental exposure before dealing: exact with candidate paths of the same run (`paths`, the Java engine) | BUILT |
| Computed kind `exposure-result`, reactive connector `exposure-engine` (Java) | BUILT |
| The exposure explorer, the CLI's exposure commands (`drishti.py exposure`) | BUILT |
| The benchmark at a large bank's size | BUILT at a workstation's size, extrapolated ([section 27.4](#274-the-benchmark-measured-and-extrapolated)) |
| Official end-of-day results `exposure-official`, `exposure-official-cpty` | BUILT |
| No stored `exposure-profile`, and no exposure figures on the netting set and counterparty | BUILT (§22) |

### 14.2 The measure in one page

**What it answers:** *how much could this counterparty owe us if it defaulted at a future date, on average and in a bad case, after
netting and collateral?* For credit officers (limits are set on PFE), CVA desks (EE feeds CVA), regulatory capital (EEPE under an
internal model), and traders (what a new trade does to a counterparty's PFE before they deal).

**In words:**
1. The upstream simulator draws P market paths (2,000 to 5,000 in a bank) on a time grid of G dates (50 to 100, including *look-back*
   dates a margin period of risk before the main ones), revalues every live trade on every path and date, and writes one row per trade
   and grid date: a vector of P MtM values. **Every trade uses the same paths** (path *p* is the same market for all trades), so trade
   values add per path.
2. Drishti sums the trades of each netting set per path and date: the **netting-set value** V(p, t).
3. On a margined netting set Drishti computes the **collateral** each path would hold at t, from the CSA's thresholds, minimum transfer
   amount and independent amount applied to the set's value at the look-back date t − MPOR (the collateral lags by the margin period of
   risk).
4. The **exposure** on a path is E(p, t) = max(V − C, 0); across netting sets of one counterparty exposures **add per path**.
5. **EE(t)** is the mean of E over the paths; **PFE_q(t)** is its q-quantile; **EPE** and **EEPE** are time averages over the first year.

**Methodology.** Monte Carlo exposure simulation post-processing as in Basel CRE53 (internal models method: EE, effective EE, EEPE,
alpha 1.4) and the industry's PFE practice for limits. Drishti does **not** simulate markets or price trades: the paths are inputs
(the contracts' README.md section 3). 

## 15. Inputs from upstream engines

### 15.1 Where they live

```
${DRISHTI_DELTA_ROOT}/risk/
├── simulation-run/   business_date=YYYY-MM-DD/                   one row per simulation run and date: the grid and the run's identity
├── exposure-path/    business_date=YYYY-MM-DD/run_id=<RUN_ID>/   one row per trade × grid date: MTM over the P paths  (the large table)
└── netting-set/, csa/, collateral-balance/, trade-valuation/   the netting-set contract (section 29)
```

| Kind | Key | Grain | Read by | Cadence | Due |
|---|---|---|---|---|---|
| [`simulation-run`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#xrun-exposure-simulation-run-simulation-run)) | `RUN_ID` | run × date | EXP, CVA, LIM, GRP, WWR | daily | before the paths (to be agreed) |
| [`exposure-path`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#xpath-exposure-path-a-trades-mtm-on-every-path-at-a-grid-date-exposure-path)) | `PATH_ROW_ID` | trade × grid date × run | EXP, CVA, LIM, GRP, WWR | daily | agreed with the bank (§24); a large bank's run often lands overnight, 04:00–07:00 local |

Beside them the engine reads, for the date:
[`trade-valuation`](../docs/contracts/packs/market-risk.md) ([contract](../docs/contracts/packs/market-risk.md#tval-trade-valuation-trade-valuation)) (each netting set's members, a live status naming the set, and their MtM today: the market-risk pack's kind, which
VaR reads too), `netting-set` (the set's terms and links: counterparty, legal entity, CSA, collateral balance; no figure), `csa` (the
terms), `collateral-balance` (the holdings, after haircut), `credit-limit` (the counterparty's approved limit) and the counterparty and
group masters. Each of their data-load signals reloads the date (the connector's triggers; `drishti.ccr.exposure.kinds.*` names them).

### 15.2 `simulation-run`: the run's identity and grid (reference row)

**Grain:** one row per run and business date. **Row count:** 1 per date (a second, *stressed* calibration run: decision 4, §24).
The paths of `exposure-path` are ordered by this row exactly as the P&L vectors are ordered by the scenario set (VAR_GUIDE.md section 15.3).

**Fields and example.** Every field (its type, whether it is required, its unit, its meaning and the checks on it) is the kind's data contract, [`simulation-run.contract.yaml`](../packs/counterparty-risk/contracts/simulation-run.contract.yaml), published as [XRUN: `simulation-run`](../docs/contracts/packs/counterparty-risk.md#xrun-exposure-simulation-run-simulation-run); a real record of the test data with every field explained is its [example](../docs/contracts/packs/counterparty-risk.md).

**The grid.** Recommended (not required): daily to 2 weeks, weekly to 3 months, monthly to 1 year, quarterly to 5 years, semi-annual to
10 years, annual to 30 years (about 50 primary dates), each with one look-back date `LOOKBACK_DAYS` before it, shared where two coincide.
Drishti reports exposure at primary dates only; t₀ (the business date) comes from `trade-valuation` (the current MtM), not from the paths.

### 15.3 `exposure-path`: every trade's MtM on every path (the large input)

**Grain:** one row per trade, grid date and run. **Key:** `PATH_ROW_ID` = `<RUN_ID>~<TRADE_ID>~<GRID_INDEX>`; natural key
(`BUSINESS_DATE`, `RUN_ID`, `TRADE_ID`, `GRID_INDEX`). **Sparse by maturity:** a trade has rows only for grid dates up to its last
cash flow; **an absent row means the trade is worth 0 on every path at that date** (allowed only after `MATURITY_DATE` + 10 business days,
otherwise the trade is incomplete, §21). **Row count:** Σ over trades of their live grid dates: about 40 million a date at 1,000,000 trades
and 50 primary + 50 look-back dates (average remaining maturity short of the grid's end).

**Why this grain:** one row per trade × grid date keeps a row to one vector of P floats (20 KB at P =
5,000 in float32, a good Parquet page), lets maturity drop rows instead of storing zeros, and lets Drishti read one grid date of a
netting set without the others. One row per trade with a P × G matrix would make 2 MB rows and store every zero after maturity.

**Implementation:** the run's row also carries `GRID_TENORS` (optional: each primary date's label, `1W` .. `10Y`; absent, the engine
labels a date by the nearest standard tenor), `STATUS` (`complete`; a run of another status is not read) and `NETTING_SETS`. A row of
`exposure-path` also carries, denormalised for the scopes and checks, `DESK`, `TT_BOOK`, `ASSET_CLASS`, `PRODUCT`, `NOTIONAL` and
`MATURITY_DATE` (optional; `DESK:` and `BOOK:` scopes need the first two). Rows of another `RUN_ID` on the date are left out and counted
(several runs may share a date: the newest complete run, by `COMPUTED_AT`, answers; `run=<id>` of another run is refused, `DRS-5440`).
The lake is partitioned by `business_date` only (`RUN_ID` is a column); the demo lake keeps `MTM` as `list<double>` (the run says
`PRECISION: float64`); float32 vectors are accepted by the contract (§24) and the Delta reader
reads `list<float>` too (each value widened exactly to float64) and the lake writer writes float32 vector columns (`vector32`). In the lake the paths are served by the counterparty-risk pack's Delta connector `exposure-store` from the risk lake's domain
(`<root>/risk/simulation-run/`, `<root>/risk/exposure-path/`, layout `vectors: [MTM]`).

**Fields and example.** Every field (its type, whether it is required, its unit, its meaning and the checks on it) is the kind's data contract, [`exposure-path.contract.yaml`](../packs/counterparty-risk/contracts/exposure-path.contract.yaml), published as [XPATH: `exposure-path`](../docs/contracts/packs/counterparty-risk.md#xpath-exposure-path-a-trades-mtm-on-every-path-at-a-grid-date-exposure-path); a real record of the test data with every field explained is its [example](../docs/contracts/packs/counterparty-risk.md).

**The vector** (the contracts' README.md section 8, with one stated difference):

| Property | Contract |
|---|---|
| Type | `list<float>` (float32) **or** `list<double>`, as `PRECISION` of the run says. **Differs from the contracts' README.md section 8** (float64 only): exposure paths are about 4,000 times VaR's vectors (§27.2), float32 halves the lake and keeps about 7 significant digits (a 50m MtM to about ±3 USD); every sum in Drishti is float64 |
| Length | P = `PATHS` of the run, every row of the run |
| Order | element *p* is path *p* of the run, the same market path for every trade and every `credit-path` row |
| Currency, basis | USD; `VALUE_BASIS` of the run |
| Missing | no `null`, `NaN` or infinity inside a vector; a trade the simulator could not value has `STATUS: failed` and `MTM` null on every row |

**Partitioning, sort and files:** partitioned by `business_date` and `run_id`; within a date, **sorted by `NETTING_SET`,
`TRADE_ID`, `GRID_INDEX`** so a netting set is contiguous and Drishti can aggregate it in one streaming pass; files about 512 MB,
row groups about 128 MB; `MTM` with Parquet `BYTE_STREAM_SPLIT` and ZSTD (level 3). Statistics on `NETTING_SET` and `GRID_INDEX`
allow pruning. The demo lake (`lake build`) writes the same columns with the writers' defaults.

### 15.4 Cadence, delivery and retention

| Item | Contract |
|---|---|
| Cadence | once per business date (the overnight exposure run); an intraday re-run is a new `RUN_ID` on the same date (the newest complete run answers; §24) |
| Complete when | every live member trade of every netting set has rows for every grid date up to its maturity (`ok`, `proxied` or `failed`), and `ROWS` of the run equals the rows written |
| One run | one `RUN_ID` and one `BATCH_ID` per run; a vector of another length rejects the row |
| Load signal | `POST /api/v1/packs/counterparty-risk/loads {kind: exposure-path, businessDate, batchId, rows}` reloads the date in the exposure engine automatically |
| Restatement | a new `RUN_ID` (or the same `RUN_ID` rewritten whole); the old run stays readable by time travel |
| Retention | **7 years** for input vectors (as VaR's). For exposure paths that is about 3.5 PB at a large bank, so §27.3 sets what is kept at full resolution and what is summarised |

## 16. Reference and master data read

| Kind | Key | Read for |
|---|---|---|
| [`netting-set`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#nset-netting-set-netting-set)), `csa` (section 5) | `NETTING_SET`, `CSA` | membership (checks), margined or not, thresholds, MTA, IA, rounding, MPOR, IM |
| `collateral-balance` | `NETTING_SET` | today's collateral (the `current` collateral model, independent amounts, IM held) |
| `trade-valuation` | `TRADE_ID` | t₀ exposure (today's MtM) and the check that path means start near it |
| `counterparty`, `counterparty-group` | | `CPTY:` and `GROUP:` scopes (section 4) |
| `credit-limit` | `LIMIT_ID` | the counterparty's stored limit and its use (read as stored) |

## 17. Conventions specific to exposure

| Convention | Rule |
|---|---|
| Exposure sign | E ≥ 0, positive when the counterparty owes the bank; ENE ≤ 0 (what the bank owes them), reported negative |
| Paths | P equally weighted paths; antithetic pairs are just paths |
| Quantile | PFE_q(t) = the ⌈P·q − 10⁻⁹⌉-th smallest exposure at t (`rank-rule: kth`, as VaR's), or interpolated (`rank-rule: interpolated`); q in (0.5, 1) |
| Time | years as ACT/365 from the business date; Δt_k = t_k − t_{k−1} over primary dates, t₀ = the business date |
| First year | for EPE and EEPE the averaging horizon is T = min(1 year, the longest remaining maturity in the netting set) (CRE53) |
| Precision | inputs float32 or float64; every sum and statistic in float64; the hot matrices float32 (§26) |
| Currency | USD; `VALUE_BASIS: FUTURE` values are not discounted for EE and PFE (exposure at the date, as limits want) |

## 18. The computation

### 18.1 Parameters (the `drishti.ccr.exposure` settings)

| Setting | Default | Meaning |
|---|---|---|
| `confidence` | `[0.95, 0.99]` | PFE confidences computed (any q may be asked per request) |
| `limit-confidence` | `0.95` | the PFE that LIM uses by default, above 0.5 and at most 0.9999 |
| `rank-rule` | `kth` | §17 |
| `collateral-model` | `lagged` | `lagged` (§18.3), `current` (today's collateral held constant), `none` |
| `im-model` | `current` | initial margin held kept at today's amount on every path, `none` |
| `alpha` | `1.4` | IMM EAD = alpha × EEPE (informational: §18.5) |
| `contribution-window` | `21` | paths around the PFE quantile averaged for PFE contributions (§18.6) |
| `hot-dates` | `10` | dates kept open: the least recently used leaves first; the date just used, the newest and the pinned in memory stay (VAR_GUIDE section 26.8); when the site sets it, it is also the exposure target's hot window in the hot memory (not set: the server's `drishti.hot.window-dates`) |
| `refusal-ttl-seconds` | `300` | a date refused for room is answered at once with `Retry-After` this long, no lake read |
| `open-heap-mb` | `0` (automatic) | the byte safety net over the open dates' heap |
| `fiscal-year-end`, `pinned` | none, off | pinned dates, as VaR's (VAR_GUIDE section 26.8) |
| `memory-budget-gb` | `0` (a quarter of the heap for statistics; matrices are mapped, not on the heap) | |

The ccr engine's file names `limit-confidence`, `rank-rule` and `collateral-model` too, so a figure and its label follow one setting. Write them in
`config/engines/exposure.yaml`, never as `pfe-confidence`, `rule` or `model` in a `config/engines/ccr.yaml` of your own, and in just these words:
`rank-rule` is `kth` or `interpolated`, `collateral-model` is `lagged`, `current` or `none`. They are read when the server starts; in a cluster every
node has the same ones, as each node answers with its own engine. Where the engine would compute with another value than the labels say, its route answers
`503 DRS-1022` with the file, the key, the value and the value to write; the server's own route (`exposure.route: in-tree`) and VaR answer as usual.

The engine computes with the shipped values of `contribution-window`, `im-model`, `drishti.risk.limit-near` and the `kinds.*` it reads: a site that needs
another one sets `exposure.route: in-tree`, and until then the engine's route answers the same `503 DRS-1022`. On the engine's route the list of
trades that depart from their MtM today (`t0-tolerance`) is shown as "not read". `max-scope-netting-sets` limits the server's own route only: the engine's
route answers scopes of any size.

**Implementation:** besides the above, `enabled`, `tier` (`mapped`: the hot file; `heap`: float64 matrices on the heap), `max-scope-netting-sets` (20,000; more: `503 DRS-5443`), `max-parts` (5,000),
`histogram-bins` (42), `t0-tolerance` (0.10), `kinds.*`, `access.<role>[<counterparty, group or legal entity>]`, `official.*` and
`retention.*` (§27.3). `memory-budget-gb` 0 is a quarter of the heap and bounds the date's value matrices while it loads (float64,
G × P per netting set). `im-model: current` reads the initial margin held from the collateral holding's `IM_HELD` (the test data has
none: 0). Every setting is in CONFIGURATION.md.

### 18.2 Netting per path

For netting set *n*, path *p* and grid index *k* (primary or look-back):

```
V_n(p,k) = Σ_{i ∈ n} MTM_i(p,k)                (absent row: 0; float64 accumulation)
```

A standalone trade (no enforceable netting set) is its own set. Additive across trades: the per-path sum is exactly VaR's vector sum,
applied G times.

### 18.3 Collateral on each path (margined netting sets)

With the CSA's terms ([section 5](#5-collateral-and-netting)) converted to USD at today's FX (`TH_them`, `TH_us`, `MTA_them`, `MTA_us`, `IA`, rounding *r*),
and ℓ(k) the look-back point of primary point *k* (`LOOKBACK_OF`):

```
target(v)      = max(v − TH_them, 0) − max(−v − TH_us, 0) + IA          the collateral the CSA calls for at value v
lagged model   C_n(p,k) = R( target(V_n(p, ℓ(k))) )                     collateral at t_k = what was called at t_k − MPOR
               held side shortened by the counterparty's MTA:   if C > 0: C = max(C − MTA_them, 0)
R(x)           rounding of the CSA (deliveries up, returns down: applied to x as the change from today's collateral)
current model  C_n(p,k) = C_n(today)    (the collateral balance's VM held − posted, constant)
none           C_n(p,k) = 0
IM             IM_n = IM held today on every path (im-model: current); IM posted, segregated, adds nothing
E_n(p,k)       = max(V_n(p,k) − C_n(p,k) − IM_n, 0)
N_n(p,k)       = min(V_n(p,k) − C_n(p,k), 0)
```

When the CSA's `MPOR_DAYS` differs from the run's `LOOKBACK_DAYS`, Drishti uses the run's look-back points and flags the answer
(`MPOR_MISMATCH`, §24). With `MARGIN_FREQUENCY_DAYS` = F > 1 the effective MPOR is MPOR + F − 1 (CRE53): flagged the same way.
Unmargined sets: C = IA held (or 0).

**Implementation:**

- A primary date whose look-back date would fall on or before the business date (1W and 2W on a 10-day margin period) has no look-back
  point: its collateral is today's collateral held, as nothing called later settles within the margin period. Today's collateral is the balance's holdings **after haircut** (`POSITIONS[].VALUE`,
  held positive, posted negative; a balance without positions gives its `NET`, also after haircut in the test data).
- Rounding is applied to the change from today's collateral (`CsaTerms.called`); only the held side is shortened by the counterparty's
  MTA, as above (the posted side is not: conservative).
- The MPOR flag: `MPOR_MISMATCH` when MPOR + F − 1 differs from the run's `LOOKBACK_DAYS` (today's CSAs: `MPOR_DAYS: 10`, a number,
  `FREQUENCY: Daily`, so none is flagged). The run's look-back is used (§24).
- A set with no CSA, or a scope of trades only (`TRD:`), is uncollateralised (C = 0, no IM); a set without a VM CSA holds its IA.
- A scope that cuts a set (`DESK:` inside a counterparty) recomputes the set's value from the scope's trades (read from the lake) and
  applies the set's CSA as if those trades were the set, holding today what the CSA calls on their value (`partial`).
- `collateral=none` drops the initial margin too.

### 18.4 Statistics of a scope

A scope's **exposure matrix** is the sum over the netting sets it covers of their exposure matrices (exposures add per path across netting
sets; partial sets are first recomputed from the trades in the scope, [section 5](#5-collateral-and-netting)):

```
E_S(p,k) = Σ_{n ∈ S} E_n(p,k)            N_S(p,k) = Σ_{n ∈ S} N_n(p,k)          over primary k only

EE(k)    = (1/P) Σ_p E_S(p,k)                       expected exposure             additive across netting sets
ENE(k)   = (1/P) Σ_p N_S(p,k)                       expected negative exposure    additive across netting sets
PFE_q(k) = the ⌈P·q⌉-th smallest of E_S(·,k)         potential future exposure     NOT additive (a quantile)
EEE(k)   = max(EEE(k−1), EE(k)), EEE(0) = EE(0)     effective EE (non-decreasing) NOT additive (a running max)
EPE      = Σ_{t_k ≤ T} EE(k) Δt_k / T                expected positive exposure   additive across netting sets (linear in EE)
EEPE     = Σ_{t_k ≤ T} EEE(k) Δt_k / T               effective EPE                NOT additive
PEAK_PFE = max_k PFE_q(k), and its date             MPFE                          NOT additive
PEAK_EE  = max_k EE(k)                                                            NOT additive
CE       = E at t₀ = Σ_n max(MTM_n − C_n − IM_n, 0)  current exposure
```

EE(0), EEE(0) use the t₀ exposure (CE). For a counterparty or group with several netting sets, T for EPE and EEPE is the longest
remaining maturity in the scope, capped at 1 year. Sums and means in float64.

**Implementation:** the interval of primary dates that crosses T counts up to T (EPE = Σ EE(k) · (min(t_k, T) − t_{k−1}) / T); T is the
longest remaining maturity of the scope's trades (their `MATURITY_DATE`, else their last grid date), capped at 1 year; T = 0 gives EPE =
EEPE = 0. The peaks are over the primary dates only (t₀ is CE), the earliest date on a tie. CE uses each set's value today, the sum of its
live member trades' MtM, less today's collateral (after haircut) and IM. The members and their MtM are read from `trade-valuation` (a live
status, the set in `NETTING_SET`; a member past its maturity date is in no figure and flags the set `PAST_MATURITY`), not the set's
stored `TRADES[].MTM`; a date without trade valuations reads the stored members. Implemented in
`ExposureMath` (Java) and `ccrmath.py` (Python), compared on the test data by `ExposureParityTest`.

### 18.5 Regulatory figures (informational)

| Figure | Formula | Note |
|---|---|---|
| `EAD_IMM` | `alpha × EEPE` per netting set (alpha 1.4, CRE53) | only meaningful with supervisory approval of the bank's model; shown labelled *informational* |
| `EAD_IMM_STRESSED` | `alpha × max(EEPE, EEPE_stressed)` | needs a `STRESSED` run on the date (§24) |
| margined shortcut | EEPE of a margined set ≤ EEPE of the same set unmargined | checked and flagged |

### 18.6 Contributions (decomposition)

| Figure | Formula | Adds up to |
|---|---|---|
| EE contribution of trade *i* in set *n*, uncollateralised | `c_i(k) = (1/P) Σ_p MTM_i(p,k) · 1{V_n(p,k) > 0}` | EE_n(k) exactly (Euler, continuous marginal allocation) |
| EE contribution with collateral | `c_i(k) = (1/P) Σ_p (MTM_i(p,k) − w_i(p,k) C_n(p,k)) · 1{E_n(p,k) > 0}`, `w_i` = MTM_i / V_n on the path (0 when V_n = 0) | EE_n(k) |
| EPE contribution | Σ_k c_i(k) Δt_k / T | EPE |
| EE of a netting set in a counterparty | EE_n(k) | EE of the counterparty (additive) |
| PFE contribution of a part *j* | `−` mean of the part's E (sets) or MTM (trades) over the `contribution-window` paths ranked around the quantile at the peak date, scaled to add up to PEAK_PFE (as VaR's component VaR, VAR_GUIDE.md section 18.3) | PEAK_PFE |
| Incremental PFE of a part | PEAK_PFE(scope) − PEAK_PFE(scope without the part) | does not add up |

**Implementation:** a trade's share is `(MTM_i − w_i (C_n + IM_n)) · 1{E_n > 0}`, so with initial margin the shares still add up to the
set's E on every path. EE and EPE contributions are each part's mean (EPE over the scope's T); the PFE contribution averages the part's
share over the `contribution-window` paths ranked around the quantile (ranks k − h .. k + h of the scope's exposures) at the peak date and
is scaled to add up to the peak; incremental PFE removes the part's share path by path (exact for netting sets, counterparties and legal
entities; for a trade it is the Euler share removed, not the set recomputed without it). `by`: `child` (a group or legal entity: its
counterparties; a counterparty: its netting sets; a netting set: its trades; other scopes: the netting sets they touch), `netting-set`,
`counterparty`, `legal-entity`, `trade`, `asset` (the trades' `ASSET_CLASS`). Trades' paths are read from the lake for `trade` and `asset`.

### 18.7 Pre-deal: incremental exposure

| Method | When | Computation |
|---|---|---|
| `paths` (exact) | the candidate's paths on **the same run** (same `RUN_ID`, same P, same path order) come with the request | the candidate's `MTM_c(p,k)` is added to its netting set's V, collateral and E recomputed, then the scope's figures; incremental = with − without, per figure and per primary date |
| `addon` (conservative proxy) | no candidate paths | the candidate is treated as its own netting set (no netting benefit, no collateral): `E_c(k) = max(MTM_c,0) + z_q · SF · d · δ · sqrt(min(t_k, M))` added to the PFE profile, with SA-CCR's supervisory factor SF, adjusted notional d and delta δ, and z_0.95 = 1.645; flagged `proxy` |

The `paths` method runs in the Java engine (§19.5) on the netting sets the candidate touches (2 MB per set matrix), well inside
interactive time.

**Implementation:** `POST /api/v1/risk/exposure/what-if` with `method: addon` answers in Java (`ExposureWhatIf`): each candidate's PFE add-on
is `max(MTM, 0) + z_q · SF · d · |δ| · sqrt(min(t_k, M))` and its EE add-on `max(MTM, 0) + SF · d · |δ| · sqrt(min(t_k, M)) / sqrt(2π)` (the
mean positive part of a normal of that spread), added to the scope's profile; the scale `SF · d · |δ|` of each candidate is the SA-CCR
module's (engine `sa-ccr`, output `saccr-proxy`: SF by asset class, interest rate 0.5%, FX 4%, credit 0.54% (a BBB single name), equity 32%,
commodity 18%; d the notional, for interest rate times the supervisory duration), z the normal quantile; flagged `proxy`. On the engine route
the scales go to Drishti Risk's ccr engine as `SA_CCR_SCALE`. `method: paths` is
answered by the same engine (below); candidate paths of another run are refused with `400 DRS-5442`.

**Implementation:** `method: paths` (the default of the CLI and the explorer) is `ExposureWhatIfPaths` in the server, computed by
`ExposureWhatIfMath` in `drishti-compute` (§19.5): it reads the scope and each netting set a candidate joins as the person, so their
entitlements apply. A candidate's paths are `{copyOf, factor}` (a booked trade's paths on the run, scaled), `{runId, mtm}` (G × P
numbers, grid-date-major) or `{runId, arrow}` (base64 Arrow IPC); a candidate without `nettingSet` is a netting set of its own,
uncollateralised; a `nettingSet` the scope does not cover whole is `400 DRS-5440`. The answer: `base`, `with`,
`incremental {epe, eepe, peakPfe, peakEe, ce, profile[]}` (per primary date `eeBase`, `ee`, `pfeBase`, `pfe`, `incrementalEe`,
`incrementalPfe`), `items` (each candidate's peak PFE alone and its incremental peak PFE added alone), `method`, `flags` (`exact`),
`engine`.

### 18.8 Where it runs

| Work | Where | Why |
|---|---|---|
| Building V and E matrices per netting set at date load | Java (`drishti-compute-banking`, `ExposureBook` and `ExposureCalc`), one node | billions of float additions; SIMD loops; no copy to Python |
| Statistics of a scope (sum of matrices, means, quantiles) | Java | per request: sum of the scope's set matrices (P × G), then a sort of P values per date |
| What-if with candidate paths, other collateral models | Java, the same engine | the scope's and the joined sets' matrices are in memory already; one implementation of the maths |

**Implementation:** everything in Java on one node: the formulas in Drishti Quant (`com.ash.drishtiplatform.quant.exposure`: `ExposureMath`, `ExposureGrid`, `CsaTerms`, `ExposureWhatIfMath`) and the books in `drishti-compute-banking` (`com.ash.drishtiplatform.banking.compute.ccr`:
`ExposureBook`, `ExposureCalc`, `ExposureScopes`, `ExposureHotFile`), the service in `drishti-banking` (`com.ash.drishtiplatform.banking.exposure`).
Other collateral models (`collateral=current|none`) are computed in Java from the value matrices. The exact what-if runs in the same
engine (`ExposureWhatIfMath`, §19.5).

### 18.9 The pre-deal check

*Does this new trade fit the counterparty's credit limit?* The pre-deal check is the exposure engine's answer to that question: one
request, the what-if of section 18.7 computed with the trade added, the counterparty's stored credit limit applied, and a decision.
It is a service of the counterparty-risk domain (`ExposurePreDeal`, `ExposurePreDealCommand` and `ExposurePreDealController` in
`com.ash.drishtiplatform.banking.exposure`); every number in it is the server's.

**The command** (Drishti's grammar: upper-case words, any order after the counterparty):

```
PREDEAL <counterparty> LIKE <trade> [<notional>] [REVERSE] [IN <netting set>]
PREDEAL <counterparty> <RATES|FX|CREDIT|EQUITY|COMMODITY> <notional> <maturity> [MTM <amount>] [REVERSE] [IN <netting set>]
```

| Word | Meaning |
|---|---|
| `<counterparty>` | its id: `CP-ALDERSHOT`, `CPTY:CP-ALDERSHOT` or `CPTY CP-ALDERSHOT` |
| `LIKE <trade>` | the **template**: a booked trade you see trade by trade whose paths on the date's run are copied, scaled to the notional; the exact method `paths` |
| `<notional>` | `250M`, `1.5BN`, `400K`, `250,000,000`; with `LIKE` the copy's scale is notional ÷ the template's notional (left out: the template as it is) |
| `REVERSE` | the other side of the template (the copy's paths times −1 × the scale) |
| `IN <netting set>` | the netting set the trade goes into (one of the counterparty's that you see whole); left out: the template's own when it is the counterparty's, else the counterparty's only one |
| `<asset class> <notional> <maturity>` | without a template: the trade described (a maturity date or a tenor such as `5Y`, `18M`); the conservative proxy `addon` |
| `MTM <amount>` | the trade's MtM today (default: the copy's, or 0) |

The same request as fields: `{"command": "PREDEAL CP-ALDERSHOT LIKE 1000001 250M"}`, or `{"counterparty", "like"` (or `"template":
{"copyOf"}`), `"notional"`, `"side": "same"|"reverse"`, `"nettingSet"`, `"assetClass"` (also as the trades name it: *Interest Rate*,
*Foreign Exchange* …), `"maturity"`, `"mtm"}`. Words that are not the grammar's are refused in words (`400 DRS-5440`), with the usage.

**The limit.** The counterparty's `credit-limit` record of the date (`LIMIT`, `MEASURE`, `BUCKETS`). A measure on PFE (`PFE 95 peak`,
`peak PFE`) is held against the peak PFE at its confidence (95 from the text; else `limit-confidence`); `EEPE`, `EPE` and `EE peak`
against those figures. Each tenor bucket (`0-1Y`, `1-3Y`, `3-5Y`, `5-10Y`, `10Y+`; `3M-1Y` and the like) is held against its own limit:
the profile's peak among the primary dates in the bucket, before and after.

**Within, near or over.** The limit and each bucket say `within`, `near` (from `drishti.risk.limit-near` of its limit, 0.8 by default, the banking module's one limit rule shared with VaR limits and the
sensitivity ladder: still within,
said in amber, and the approve reason says which: *near the limit (80.0% or more of it: the 0-1Y bucket at 90.0% of its limit)*) or
`breach` (over 100%). Near never changes the decision; it is the warning before the limit.

**The decision** (in this order):

| Decision | When |
|---|---|
| `refer` | anything less than exact data, each reason said: the **proxy** (`addon`: *a proxy answer only refers, never approves*), no credit limit on record, a limit set on a measure the engine does not compute (or the method does not give), netting sets of the counterparty you do not see (credit, who sees them all, decides), the date's run stale (`stale-run`), the counterparty with several netting sets and none named or implied (the trade shown in one of its own), no exposure for the counterparty on the date (a new counterparty, or one the run does not cover) |
| `decline` | exact data, and the limit or a tenor bucket over its limit after the trade |
| `approve` | exact data, the limit and every bucket within their limits after the trade |

A proxy never approves and never declines: it refers. A counterparty you see none of is answered as one the date does not hold
(`refer`: no exposure to add the trade to). A template you see only in aggregate is `403`; one you do not see, or not on the date's run, is
`404 DRS-1001`; a netting set not the counterparty's `400 DRS-5440`.

**The answer**: `checkId` (`PDC-…`), `command` (as Drishti writes it back), `decision`, `reason` and `reasons`, `method` (`id`: `paths`
or `addon`, `exact`, `name`, `text`: how it was computed), `template` (the trade copied: id, product, asset class, notional, maturity,
counterparty, netting set, MtM, the `factor`, `side`, the candidate's notional and MtM; or the trade described), `nettingSet` (`id`,
`how`: named, the template's, the counterparty's only, its own; `sets`), `limit` (`id`, `measure`, `confidence`, `limit`, `before`,
`after`, `increment`, `useBefore`, `useAfter`, `headroomBefore`, `headroomAfter`, `near`, `status` (`within`, `near`, `breach`),
`buckets[]` with `bucket`, `limit`, `before`, `after`, `increment`, `useBefore`, `useAfter`, `headroomAfter`, `status`), `exposure`
(`base`, `with`, `incremental` with the profile, as section 18.7; with the exact method also `ead`, the IMM EAD α × EEPE, in each, and
`alpha`), `saCcr` (SA-CCR's incremental EAD:
**under construction**), `flags`, `businessDate`, `runId`, `confidence`, `engine`.

**Entitlements and audit.** The check is computed as the person asking: the counterparty's netting sets they see (others left out and
the answer refers), a template only of a trade they see trade by trade; nothing per person is kept between requests (two people asking
at the same time get their own answers). Every check is audited (`ccr-predeal`: the person, the counterparty scope, the check id, the
decision, the method, the command and the limit use), the what-if inside it is not audited twice.

**Explain.** The one Explain explains a check (kind `predeal`, measures `decision`, `headroom`, `increment`, `ead`; arguments the
`command` as the check wrote it back, or its fields, and `date`): it makes the same check again as the person asks, so the same numbers,
and does not audit it a second time (`ExposurePreDealExplainer`).

**Where**: the screen **Counterparties → Pre-deal check** (`PREDEAL <GO>`, `/predeal`, [section 7](#7-pre-deal-what-if));
`POST /api/v1/risk/exposure/predeal` and `GET /api/v1/risk/exposure/predeal/grammar` (section 11); `drishti.py exposure predeal
"PREDEAL CP-ALDERSHOT LIKE 1000001 250M"`; the Trading landing's new-trade check (its exposure half is this check). SA-CCR's incremental EAD and the other limits a trade touches (soft and hard
limits, warnings, the maximum size) are under construction (the under-construction list).

**Tests**: `ExposurePreDealApiTest` (the what-if equal to the full recompute with the trade booked, figure by figure and date by date;
approve, decline on the limit and on a bucket, refer on a proxy, no limit, a measure not computed and no exposure; two people at once
with their own entitlements; the grammar; the audit; the EAD and the Explain, not audited again), `ExposurePreDealLimitTest` (within,
near and breach on the limit and on a bucket, the headroom, the EAD), and the screen's `tests/console/test_predeal_browser.py` (each verdict,
a proxy, the form, Explain, a phone, the banking module off).

## 19. What Drishti answers

### 19.1 The computed kind `exposure-result`

**Id:** the canonical scope text, with parameters after `~` as reactive kinds do (`CPTY:CP-ALDERSHOT~q=0.99`).

| Field | Type | Unit | Meaning |
|---|---|---|---|
| `SCOPE`, `CANONICAL`, `SCOPE_KIND`, `LABEL`, `BUSINESS_DATE` | text, date | | the scope, its canonical text and the date |
| `RUN_ID`, `PATHS`, `CALIBRATION` | text, integer, text | | the run |
| `CONFIDENCE` | rate | | q of the PFE fields |
| `CE`, `EPE`, `EEPE`, `PEAK_EE`, `PEAK_PFE`, `PEAK_PFE_DATE` | amount, date | USD | §18.4 |
| `EAD_IMM` | amount | USD | informational (§18.5) |
| `MPOR_DAYS`, `COLLATERAL_MODEL` | integer, text | | what was applied |
| `PROFILE` | record list | | per primary date: `TENOR` (label, `1M`), `DATE`, `T` (years), `EE`, `ENE`, `EEE`, `PFE` (at `CONFIDENCE`), `PFE_99`, `EE_UNCOLL` |
| `BY_NETTING_SET` | record list | | for a counterparty or larger: `NETTING_SET`, `EPE`, `PEAK_EE`, `PEAK_PFE`, `PFE_CONTRIBUTION` |
| `FLAGS` | text list | | `partial`, `MPOR_MISMATCH`, `proxy`, `incomplete`, `stale-run` |
| `PROVENANCE` | record | | the intake and input versions, plus `RUN_ID`, `MODEL`, `MODEL_VERSION`, `SEED`, `FAILED_TRADES`, `PROXIED_TRADES`, `TIER` (`hot`, `lake`) |

Standard tenor labels in `PROFILE`: the primary grid dates, labelled by the nearest of `1W`, `2W`, `1M`, `2M`, `3M`, `6M`, `9M`, `1Y`, …,
`30Y` (a grid date between labels keeps its date).

**Implementation:** also `STATUS` (`ok` or `no-paths`, with `NOTE`), `PEAK_PFE_TENOR`, `PEAK_PFE_99`, `HORIZON_YEARS`, and in `PROFILE`
`PFE_95` beside `PFE`; `BY_NETTING_SET` rows carry `COUNTERPARTY`, `LABEL` and `PARTIAL` and are left out for a viewer who sees the scope
in aggregate only; `PROVENANCE` in UPPER_SNAKE (the run, the inputs' versions, the intake, `TIER`). An id of the stored-profile form
(`EXP-ALDERSHOT-FRA`) answers `NSET:NS-ALDERSHOT-FRA` with a `NOTE` saying so. The result's rule: `required: [SCOPE, STATUS, PROFILE]`.

### 19.2 The API (`/api/v1/risk/exposure`)

Every endpoint, with its parameters and answer, is in the table of [section 11](#11-the-api).

**Implementation:** answers are camelCase (`epe`, `peakPfe`, `profile[].pfe99` ...); the computed
kind spells the same fields in UPPER_SNAKE. The endpoints also take `distribution?bands=true` (the path fan: the 5, 25, 50, 75 and 95%
quantiles at every primary date), `contributions?alone=true` (by trade: each trade's peak PFE alone) and `&profile=true` (by trade: its EE
contribution at every primary date), the answer's `ancestors`, the counterparty's stored `limit` (`kinds.limit`; with `use`, its `status` within, near or breach and `near`, the setting
`drishti.risk.limit-near`), the netting set's
`collateral` (with `atPeak`), a trade's attributes, the tree's EE lines, tenors, bank and legal-entity nodes, and `POST /what-if` with
`method: paths`. The full table is [section 11](#11-the-api). `contributions` rows: `{key, scope, label, kind, value, pct, incremental}`, with `total`,
`date`, `parts`, `truncated`. Captures are ids `XCAP-<yyyymmdd>-<n>`, kept per owner in the content store (`exposure/captures/`); a
capture keeps the figures, profile, netting sets, flags, member trade ids (for a viewer who sees them) and provenance, never paths.
`POST /captures` and `POST /what-if` need a token's `risk:write` and `read` respectively; `POST /reload` and `POST /official` are never
a token's (an administrator in the console).

### 19.3 CSV

`GET /scope/profile?format=csv`: `tenor,date,t,ee,ene,eee,pfe,pfe_99,ee_uncoll`. Captures' CSV: the `# field: value` lines, then the
profile.

### 19.4 The reactive connector (Java engine)

```yaml
# the connector exposure-engine (the counterparty-risk pack's pack.yaml, written by tools/packgen/banking/ccr_kinds.py)
plugin: reactive
mode: reactive
enabled: ${DRISHTI_EXPOSURE_ENABLED:true}
description: Exposure profiles (EE, ENE, EEE, PFE 95 and 99, EPE, EEPE) of any counterparty scope, computed when asked
kinds:
  exposure-result:
    compute: exposure-result
    params:
      q:          { type: decimal, default: 0.95, min: 0.5, max: 0.9999 }
      collateral: { type: enum, options: [lagged, current, none], default: lagged }
      run:        { type: text, default: "" }                    # empty: the newest complete run of the date
    result: { required: [SCOPE, STATUS, PROFILE], types: { EPE: number, PEAK_PFE: number } }
engine:
  type: java
  class: com.ash.drishtiplatform.banking.exposure.ExposureResultEngine
  version: "1.0"
triggers:
  - on: data-version
    kinds: [simulation-run, exposure-path, netting-set, csa, collateral-balance, trade-valuation, credit-limit]
    affects: all
coalesce: { quiet: 1s, max-wait: 10s }
cache: { results: 1000, ttl: 1h }
limits: { timeout: 60s, wait: 5s, max-inflight-per-user: 4 }
```

The scope limit is the engine's setting `max-scope-netting-sets`. The connector has no `reads:`: the engine reads its store.

### 19.5 The exact what-if in the Java engine

The pre-deal what-if is not a kind: it is the engine's `POST /api/v1/risk/exposure/what-if` (section 11), both methods in the server's
exposure engine, the exact one (`paths`) by the same maths as every exposure figure:

```java
// drishti-compute: com.ash.drishtiplatform.banking.compute.ccr.ExposureWhatIfMath
ExposureWhatIfMath.Result r = ExposureWhatIfMath.of(
        new Scope(e, n, ce, lifeYears),        // the scope as booked: E and N (G_primary x P), CE, the longest remaining life
        sets,                                  // each netting set a candidate joins: V (G x P), its E and N in the scope, CSA, MtM today, CE
        candidates,                            // id, label, netting set ("" = its own), MTM (G x P), MtM today, life
        grid, paths, times, q, model, rule, scope);
// r.before(), r.after(): ExposureMath.Stats (EE, ENE, EEE, PFE, EPE, EEPE, the peaks, CE); r.items(): alone and added alone
```

For each netting set a candidate joins: `V' = V + Σ MTM_c` on every path at every grid date; the set's collateral and exposure again by
`ExposureMath.exposure` (section 18.3: the CSA's terms, today's holdings, the look-back points, the asked collateral model); the
scope's `E' = E − E_set + E'_set` and `N' = N − N_set + N'_set` path by path; its current exposure `CE − CE_set + CE'_set`, with the
set's MtM today plus the candidates'. A candidate without a netting set adds `max(MTM_c, 0)` and `min(MTM_c, 0)` (uncollateralised) and
`max(MTM0_c, 0)` to the current exposure. The horizon is `min(1 year, the longest remaining life)`, the candidates' included. Then
`ExposureMath.statistics` before and after; incremental = after − before for every figure and every primary date. Each candidate alone:
its peak PFE uncollateralised (`peakPfeAlone`) and the scope's peak PFE change with only it added (`incrementalPeakPfe`).

**Implementation:** `ExposureWhatIfPaths` (`drishti-banking`, `com.ash.drishtiplatform.banking.exposure`) turns the request's candidates into
paths (`copyOf` reads the booked trade's paths on the run from the lake; `mtm` or `arrow` as sent; another run or length `400
DRS-5442`), reads the scope and each joined netting set as the person (`NSET:<id>`: their entitlements apply; a set the scope does not
cover whole `400 DRS-5440`; at most 50 sets), computes with `ExposureWhatIfMath` and audits the ask (`ccr-whatif`). Deterministic, nothing
stored, no compute pool. Tests: `ExposureWhatIfMathTest` (the worked example of §2.1, and reference answers on a book of four netting
sets under the three collateral models and both rank rules, `modules/banking/java/banking-compute/src/test/resources/ccr/whatif-parity.json`, given to the
cent) and `ExposureApiTest` (an unwind of a whole netting set, a copy of its own, a set outside the scope).

## 20. Official end-of-day results

Official results go to the read-only results area of the lake, as VaR's ([VAR_GUIDE.md section 19](VAR_GUIDE.md#19-official-end-of-day-results)),
in **two tables**:

| Table | Rows per business date | Who may read the folder |
|---|---|---|
| `risk-results/exposure-official/` | one per node of each configured hierarchy: figures over the node's trades | as any measure's results: aggregate figures by node, no counterparty named |
| `risk-results/exposure-official-cpty/` | one per **netting set**, **counterparty** and **connected group** | **restricted**: the rows name counterparties and their exposures; grant the folder (in the storage's own access rules) to credit risk, regulatory reporting and the warehouse's restricted zone only |

The shared columns are `HIERARCHY` (`NSET`, `CPTY` or `GROUP` on the restricted table), `NODE_ID` (the scope text, `NSET:NS-ALDERSHOT-FRA`),
`NODE_NAME` (a masked name is published as the id), `PARENT_ID` (a netting set's counterparty, a counterparty's group), `LEVEL`
(`netting-set`, `counterparty`, `group`), `RESULT_VERSION`, `INPUT_VERSIONS`, `COMPUTED_AT` and `CONTRACT_VERSION`; the restricted table adds
`COUNTERPARTY` and `LEGAL_ENTITY` (netting-set rows). LEI and rating are not published. The figures are:

| Column | Type | Meaning |
|---|---|---|
| `RUN_ID`, `PATHS`, `CALIBRATION` | STRING, BIGINT, STRING | the run |
| `CE`, `EPE`, `EEPE`, `PEAK_EE`, `PEAK_PFE_95`, `PEAK_PFE_99`, `EAD_IMM` | DOUBLE | USD (§18.4, §18.5) |
| `PEAK_PFE_DATE` | DATE | |
| `PFE_95_1Y`, `PFE_95_5Y`, `EE_1Y`, `EE_5Y` | DOUBLE | the profile at standard tenors, for warehouse queries without arrays |
| `PROFILE` | STRING | the profile (`TENOR`, `DATE`, `EE`, `ENE`, `EEE`, `PFE_95`, `PFE_99`) as JSON text: the shared table has no vector columns |
| `NETTING_SETS` | BIGINT | |
| `FAILED_TRADES` | BIGINT | the run's trades left out because their simulator failed (whole run, not the node); empty: not read |

Node rows: EE, ENE and EPE are sums over the node's netting sets; PFE and EEPE of a node sum the paths of its netting sets (a batch step of
the official capture, §26.2), so a node's PFE is the PFE of everything it faces, not a sum of PFEs. No paths are published.

A record names one state of the data: the versions the engine computed the figures from are compared with the date's; when they differ the date is read again and
the capture tried once more, and when they still differ no record is written (`skipped`, with the tables that differ). In the background it is tried 12 times, 5
seconds apart; one given up is named in **Admin → Health** (*Exposure official not made*; `exposureOfficialNotMade` of `/api/v1/health`) until a capture of
the date succeeds, and in the audit log (`ccr-official-not-made`).

**Implementation:** `ExposureOfficial` captures every netting set, counterparty and group (`exposure-official-cpty`, `HIERARCHY`
`NSET`, `CPTY`, `GROUP`; `NODE_ID` the scope text; `COUNTERPARTY` and `LEGAL_ENTITY`; LEI and rating are not published) and every
node of every configured hierarchy (MGMT, LEGAL, LL in the demo, built from the paths' promoted columns: a node's trades are those
whose values start with its path, the sets it cuts recomputed; with no hierarchy configured, the bank and each legal entity) into
`exposure-official`, at `limit-confidence` under the default collateral model, with
`PARTIAL_SETS` and `TRADES` besides the columns above, contract version `1.1`. Idempotent per inputs; a restated date is captured again
with the next `RESULT_VERSION`; append-only, logs kept `official.retention-years`. The record (`exposure/official/<date>.json`) keeps
every scope's figures and profile; every trade's EE contribution per primary date is kept beside it
(`exposure/official/<date>-trades-v<n>.jsonl`: a header line, then one `{"row": "trade", trade, nettingSet, ee}` a trade; records written
as `.json` are read as they are). Each published date is also written as JSON Lines beside the tables
(`<root>/risk-results/jsonl/<table>/<date>/<table>-v<n>.jsonl`, one row a line, one file per commit; `official.jsonl`, on by default).
Captured after the data-load signal and once at start for the newest date.

**Delta or Iceberg, a folder or S3.** Both tables are written through the same `OfficialSink` as VaR's
([VAR_GUIDE.md section 19](VAR_GUIDE.md#19-official-end-of-day-results)): Delta by default, Iceberg with
`drishti.ccr.exposure.official.format: iceberg`, under a folder or an `s3://` root (`drishti.ccr.exposure.official.storage`). Either way
append-only and 7 years: Delta `delta.appendOnly` and its log retention, Iceberg append commits with
`history.expire.max-snapshot-age-ms` of 2,557 days; on S3 each Delta commit file is an exclusive create.
The JSON Lines go beside the tables on the same storage; `<n>` is the version of the commit (Delta's table version, Iceberg's sequence number). A failed publish
names the format and the table in `publishError`. A table keeps the format it was created in (another format needs another root), and
BI's `exposure-results` connector follows the format by itself (generated as `plugin: iceberg` over the official root; a file never
edited follows a change, an edited one is kept and listed; `lake demo` leaves the file to the server).
The root is two settings: `drishti.ccr.exposure.official.root` (the publisher) and `lake.ccr.official.root` (BI's reader); set both to the same value
(`DRISHTI_CCR_EXPOSURE_OFFICIAL_ROOT` and `LAKE_CCR_OFFICIAL_ROOT`), or the publisher and the reader part.

**Exposure from an Iceberg CCR lake.** `simulation-run` and `exposure-path` may live in Iceberg (`lake demo-all --store
risk=iceberg` switches `exposure-store.yaml` with the market-risk pack's `risk-store.yaml`): the same day on Delta and on Iceberg gives
EE, PFE, EPE, the profiles, the contributions and the official records equal to the cent (`ExposureFormatEqualityTest`). Exposure has
one reporting currency, so there is no second one to compare.

**Hierarchies.** The nodes are those of the hierarchies VaR builds, every one from the trades' promoted columns
(`drishti.var.hierarchies`, else the market-risk pack's `hierarchies:` block: MGMT `DIVISION > DESK > TT_BOOK`, LEGAL
`LEGAL_ENTITY > DESK > TT_BOOK`, LL `LIMIT_LETTER > DESK`; [VAR_GUIDE.md section 15.14](VAR_GUIDE.md#1514-hierarchies-from-promoted-columns)).
A hierarchy has the root `<id>~BANK` (scope `BANK`) and a node for every distinct path of its trades' values, its scope a rule over them
(`WHERE:LIMIT_LETTER == 'LL-0003' and DESK == 'DESK-RATES'`), so a node's EE, PFE and EPE are those of exactly its trades (the sets it
cuts recomputed). The level columns are read from the exposure paths' rows: the counterparty-risk pack's `layout.exposure-path.columns`
promotes `LEGAL_ENTITY`, `DIVISION`, `DESK`, `TT_BOOK` and `LIMIT_LETTER`, and the simulator sends them on every row. A path row that
leaves a level column empty, or a paths table that does not promote it, sits under the **(Blank)** node at that level, as in VaR: a path
id (`MGMT~DIV-MARKETS/~`), its scope the hierarchy's path with `~` for the empty value (`MGMT:DIV-MARKETS/~`), its name the
`empty-label` ((Blank) by default), never a skipped hierarchy; the columns the table does not promote are a `DRS-5211` warning in the
provenance and Admin → Health (*Hierarchy warnings*), with the fix (*promote LIMIT_LETTER in layout.exposure-path.columns*). The level
columns are kept per trade in the hot file; a rule may read them (`WHERE:LIMIT_LETTER == 'LL-0003'`), and a hierarchy's word names a node in any exposure scope
(`LL:LL-0003`, `LL:LL-0003/DESK-RATES`). `ExposureOfficialHierarchiesTest` checks a letter's figures against the same rule and the desk it
is alone on.

## 21. Validation, errors and data quality

| Check | Rule | Outcome |
|---|---|---|
| Vector length | `len(MTM) = PATHS` of the run | row rejected |
| Finiteness | no `null`, `NaN`, infinity | row rejected |
| Grid | `GRID_DATES` increasing, after the business date; every `LOOKBACK` maps to a `PRIMARY`; `LOOKBACK_OF` lengths agree | run not loaded |
| Index | `0 ≤ GRID_INDEX < G`; `GRID_DATE` = `GRID_DATES[GRID_INDEX]` | row rejected |
| Unique | one row per (`RUN_ID`, `TRADE_ID`, `GRID_INDEX`) | load fails |
| Sparse rows | no row after maturity is fine; a missing row **before** `MATURITY_DATE` + 10 business days | trade `incomplete`, its set flagged |
| Membership | `NETTING_SET` equals the set the trade valuation names | membership wins, flagged |
| Coverage | every live member trade has rows | missing trades counted, sets flagged `incomplete` |
| t₀ consistency | the mean of `MTM` at the first grid date within a tolerance of the trade's `trade-valuation` MTM (default 5% of notional-scaled vol, or 10% of |MTM| when larger) | warning listed per trade (an upstream mismatch of trade version or market data) |
| One run | one `BATCH_ID` per run; `RUN_ID` matches the run row | run not loaded; previous answers with a warning |

**DRS codes:** `DRS-5440` (400, a bad scope word or parameter: `q`, `collateral`, `date` not a primary grid date,
`by`, `figure`, `run` not the loaded run), `DRS-5441` (409, the date's run is not one run: its grid, two batch ids, a duplicate row, a
trade in two netting sets; the date before answers with a warning and the flag `stale-run`, or with `strict=true` the refusal),
`DRS-5442` (400, what-if candidate paths of another run), `DRS-5443` (503, the scope sums more netting sets than an interactive answer
may: the official capture computes it), `DRS-5444` (422, a row rejected at load: another vector length, NaN or infinity, a grid index or
date outside the grid; counted and listed in the provenance, never padded), `DRS-5445` (503, the date's matrices over the memory
budget), `DRS-1001` (404, no run for the date, or no paths
for the netting set or counterparty), `DRS-1003` (502, unreadable input). **Implementation checks:** sparse rows are checked to maturity plus 14
calendar days (the engine has no calendar; the generator writes rows to maturity plus 10 business days); the t₀ check lists trades whose
paths' mean at the first grid date departs from their MtM today by more than `t0-tolerance` of it or 5% of the notional (the test data's
model amortises to maturity, so short trades are listed); membership wins over a row's `NETTING_SET` (counted `membershipCorrected`); every
netting set the reference data knows without any path is counted (`setsWithoutPaths`).

## 22. Exposure is computed, not stored

### 22.1 Where each figure lives

| Figure | Where it is read |
|---|---|
| a netting set's profile (EE, PFE 95 and 99, EPE, EEPE, peaks) | `exposure-result` at `NSET:<id>` (`EXP NSET:<id>`) |
| a counterparty's peak PFE and profile | `exposure-result` at `CPTY:<id>` (`PEAK_PFE`) |
| the run, its paths, its model and confidence | `simulation-run` (`PATHS`, `MODEL`, `BUSINESS_DATE`) and the request's `q` |

No input or fundamental kind carries `EPE`, `EEPE`, `PFE_PEAK` or `EE_PEAK`; the framework's contract policy (`tools/contracts.policy.yaml`)
lists `engine-columns.exposure` (`EPE`, `EEPE`, `PFE_PEAK`, `EE_PEAK`, `PEAK_PFE`, `PEAK_EE`, `EAD_IMM`, `PFE_95`, `PFE_99`,
`EXPOSURE_ENGINE`, `EXPOSURE_PROFILE`) as columns only the engine writes.

**Implementation:**

- The netting-set and counterparty pages read the engine's figures under `EXPOSURE_ENGINE` as they open (`ExposureFigures`): the netting
  set's strip shows EPE and the peak PFE 95% (engine), its exposure panel the computed profile (EE, PFE 95, PFE 99) and a panel saying how it
  was computed (status, run, paths, CE, EEPE, the peak's date, a note); a set the run does not cover shows `STATUS no-paths` and "no exposure
  paths for the netting set NS-… on <date>". The badge of a netting set is its net MtM. The credit limit and the CVA are read as stored
  (no stored `UTILISATION`); the stored CVA, the SA-CCR figures, a credit limit's stored used amount and utilisation and the counterparty's
  stored net MtM show *Under construction* in their place ("""+UC+"""); the walks of the live demo do not move exposure figures.
- **Computed attributes** (DATA_ARCHITECTURE.md, computed attributes): beside the stored figures the netting-set page
  shows the totals derived from the trade valuations (derived kind `nset-mtm`: net MtM, live trades, gross positive and negative,
  netting benefit, net-to-gross, uncollateralised CE, MtM by product group, the live-status trades past their maturity date) with the
  difference to the stored net MtM; the counterparty page the same from `cpty-mtm` (its CE uncollateralised per set first). The engine's CE
  and the derived uncollateralised CE differ by the collateral (after haircut) and the IM held. The collateral balance and the credit
  limit have a **Checks** panel (held, posted and net after haircut from the positions; headroom and utilisation as used ÷ limit).

  ![NSET NS-MERIDIAN-RE-NY: the panel computed from the trade valuations beside the stored figures, and net MtM by product group](../../../docs/guides/img/computed/01-netting-set-computed.jpg)

  ![The netting-set page from the top: the strip without Utilisation, the exposure profile and the member trades](../../../docs/guides/img/computed/02-netting-set-page.jpg)

  ![CPTY CP-ALDERSHOT: the counterparty's MtM computed from the trade valuations beside the stored one](../../../docs/guides/img/computed/03-counterparty-computed.jpg)

  ![CPTY CP-ALDERSHOT: its netting sets with their live trades and net MtM, computed from the trade valuations](../../../docs/guides/img/computed/07-counterparty-sets.jpg)

  ![COLL COLL-ALDERSHOT-NY: the Checks panel, the balance after haircut from its positions](../../../docs/guides/img/computed/05-collateral-checks.jpg)

- Calc: `exposure_profile_stats.py` reads `exposure-result` (`EXP NSET:NS-ALDERSHOT-FRA`), recomputing EPE and EEPE beside the engine's;
  `cva_from_ee.py` reads the netting set's `exposure-result` profile (`T`, `EE`); `collateral_mpor_mc.py` its 1Y uncollateralised EE;
  `concentration_hhi.py` and the core pack's `group_exposure.py` each counterparty's `PEAK_PFE`. 
- The shipped BI samples (`config/rupaka`: the models `trading-risk`, `counterparty-exposure`,
  `live-exposure`, their datasets, the notebook and Python transform `pnl-vs-exposure`) declare the netting set's `EE_PEAK` and
  `PFE_PEAK`; those columns are empty in the demo lake.

### 22.2 Stored credit limits

The `credit-limit` records are read as stored (`kinds.limit`). They were sized on notional, not on computed exposure: 3 to 30 times the
computed peaks on the large sets (median computed / stored 0.08 over the 76 demo netting sets), so the board's *used* reads 0.1% to a
few percent. Limits and CVA are listed in the under-construction list.

## 23. Test data and generators

| Item | Design (deterministic, small: at most 10,000 trades locally) |
|---|---|
| Generator | `tools/packgen/ccr/paths.py`, called by `make_ccr_data.py` |
| Model | one standard-normal factor walk per asset class (rates, FX, credit, equity, commodity), correlated with a fixed matrix; for trade *i* in class *c*: `MTM_i(p,k) = A_i(t_k) · (MTM_i + s_c · N_i · (ρ X_c(p,k) + sqrt(1−ρ²) ε_i(p,k)))`, `A_i` the amortisation (1 − t/M_i, 0 after maturity), `s_c` a class volatility per unit notional, `N_i` the USD notional, ρ = 0.7; Python's `Random` seeded by text (`ccr|<RUN_ID>|<class>`, `ccr|<TRADE_ID>`) |
| Grid | 13 primary dates (`1W`, `2W`, `1M`, `2M`, `3M`, `6M`, `9M`, `1Y`, `2Y`, `3Y`, `5Y`, `7Y`, `10Y`) and a look-back date 10 business days before each that falls after the business date: **24 dates** (1W and 2W have none) |
| Committed | **8 netting sets** chosen to cover margined and unmargined, positive and negative MtM, one SFT set, one wrong-way set: about 600 trades × 200 paths × 26 dates = 3.1 million values, whole USD, about 8 MB compressed, in `data/testdata/counterparty-risk/exposure-path/exposure-path.tar` (`exposure-path/2026-09-30/cob.part-00N.jsonl.gz`) and `simulation-run/simulation-run.2026-09-30.jsonl.gz` |
| Local full set | `make_ccr_data.py --full` writes every live member trade (at most 10,000) × 500 paths × 26 dates into the data folder (about 0.5 GB, never committed), for benchmarks |
| Checks | `make_ccr_data.py --check` (as VaR's); `test_ccr_data.py`: vector lengths, sparse rows only after maturity, path 0 at the first grid date near t₀ MtM, the reference statistics in `ccrmath.py` equal the engine's (parity test in `drishti-compute`) |

**Implementation:** `tools/packgen/ccr/` (`paths.py`, `ccrmath.py`, `make_ccr_data.py`, `test_ccr_data.py`); `make_testdata.py` runs it.
The committed run `XR-2026-09-30-01` (batch `XB-2026-09-30-01`, `CALIBRATION: REAL_WORLD`, 200 paths, `PRECISION: float64`, whole USD)
covers **eight netting sets, 523 live trades, 7,540 rows, 6.0 MB** in 6 files: NS-ALDERSHOT-FRA (securities financing, positive),
NS-ALDERSHOT-LDN (negative), NS-ALDERSHOT-NY (large, positive), NS-ALDERSHOT-TKY (structured), NS-HARBOURLINE-LDN-NY and NS-KESTREL-FRA
(threshold-zero CSAs: fully margined; KESTREL-FRA a negative SFT set), NS-AURORA-TKY (the wrong-way set: every trade one way on one factor
at ρ = 0.95; its credit paths are not written) and NS-CASCADIA-TKY. Members, MtM, notional, maturity and asset class are the netting-set
records' (`TRADES[]`, equal to the trade valuations of the date), live on the date: status `NEW`, `VALIDATED` or `AMENDED` in its booking system (VaR's live statuses; a
netting set holds no cancelled or matured trade, and the generator also reads the trades' statuses) and maturity on or after it; desks from the core pack's desks. The volatilities per unit notional
and year: rates 1.2%, FX 4.5%, credit 2.5%, equity 9%, commodity 8%; the trade's direction a seeded coin. Every CSA of the test data
calls variation margin (no unmargined set: `collateral=none` and `TRD:` show a set unmargined). The other 68 netting sets have no paths
in the committed run; `--full --out <dir>` writes every set that fits in 10,000 trades (all 76: 9,572 live trades) at 500 paths.

**The demo lake.** `drishti.py lake demo` (`tools/lake/demo.py`) does not load the committed run by
default: with `--exposure demo` (the default) it generates the run for every netting set of the counterparties that fit in 9,500
trades, smallest first and always whole: **23 of the 24 counterparties, 74 netting sets, 8,022 live trades, 200 paths** on the data's own date
(all 24, 76 sets and 8,302 trades on 2026-10-26, when the trades matured since are out) (about a
minute and 100 MB in the lake's staging folder, nothing downloaded, never committed), by `make_ccr_data.py --demo` (`write_demo`) from the
committed netting sets and CSAs, on the committed run's grid and seeds. Each trade's paths are seeded by its id, so the eight committed
sets have exactly the committed figures on the data's own dates (`--as-of data`); moved to today (the default), a trade that matured
between the data's date and today has no paths (`write_demo`'s `live_on`), so a set with such trades reads lower there. CP-SUMMIT (1,550 live trades) stays without paths on the data's own date under the 9,500-trade demo
limit. `--exposure committed` loads the committed run of eight sets alone (the fast path, and what the Java tests read). `drishti-compute`'s
`src/test/resources/ccr/reference.json` holds `ccrmath.py`'s figures of every committed set and of CP-ALDERSHOT; `ExposureParityTest`
checks the Java engine against them on the heap (float64: to 1e-6 USD) and through the hot file (float32: within 2^-23 of the set's
largest value). `lake demo` moves the run id, the rows' ids and the grid dates with the business dates.

## 24. Design decisions

| # | Subject | Decision |
|---|---|---|
| 1 | Due time of the exposure run and of its paths | agreed with the bank; the load signal reloads the date whenever the run lands (§15.4) |
| 2 | Retention of exposure paths | the tiers of §27.3: full trade paths 20 days and month-ends for a year, netting-set matrices month-ends for 7 years, statistics and trade contributions every date for 7 years |
| 3 | A CSA's MPOR differs from the run's look-back | the run's look-back is used, flagged `MPOR_MISMATCH` (§18.3) |
| 4 | Several runs on one date | the newest complete run of a date answers every measure; `run=` names another; `EAD_IMM_STRESSED` needs a `STRESSED` run (§15.2, §18.5) |
| 5 | A per-set trade matrix in the hot file | no: trade paths are read from the lake when a drill or a what-if asks (§26.2) |
| 6 | Path cash flows (`CASHFLOW`) | optional; the engine does not read them |
| 7 | Float32 paths in the lake | accepted (the demo lake keeps float64; the Delta reader reads `list<float>` too) (§15.3) |
| 8 | Pre-deal paths | candidate paths come with the request (`copyOf`, `mtm` or Arrow) (§18.7) |

## Part III · How the engine works and stores data

## 25. Where the engine lives

| Piece | Where | What |
|---|---|---|
| the formulas | Drishti Quant (`risk-quant`), `com.ash.drishtiplatform.quant.exposure` | `ExposureGrid` (the grid, roles, look-back map, Δt), `CsaTerms` (thresholds, MTA, IA, rounding, called collateral), `ExposureMath` (E, N, EE, ENE, EEE, PFE, EPE, EEPE, contributions), `ExposureWhatIfMath` |
| the books | `drishti-compute-banking`, `com.ash.drishtiplatform.banking.compute.ccr` | `ExposureBook` (a date's netting sets and trades), `ExposureHotFile` (`DRSHEXP1`), `ExposureScopes` (the scope words), `ExposureCalc`; the benchmark `ExposureTierBenchmark` (`banking-service` tests, §27.4) |
| the service | `drishti-banking`, `com.ash.drishtiplatform.banking.exposure` | `ExposureLoader` and `ExposureIntake` (a date from the lake, checks), `ExposureTier` (the hot files, eviction), `ExposureService` (scopes as the viewer, answers, cache), `ExposureViews` and `ExposureExplorer` (profile, distribution and fan, contributions, tree, ancestors, collateral), `ExposureCaptures`, `ExposureWhatIf` (addon) and `ExposureWhatIfPaths` (the exact method, with `ExposureWhatIfMath`), `ExposureOfficial`, `ExposureOfficialStore`, `ExposurePublisher`, `ExposureRetention`, `ExposureAccess`, `ExposureResultEngine` (the kind), `ExposureFigures` (the netting-set and counterparty pages), `ExposureController` |
| the console | `drishti-console` | `drishti-console/plugins/banking/routes/exposure_routes.py` (`EXP` and `/exposure`, stored-profile ids), `drishti-console/plugins/banking/templates/terminal/exposure.html`, `drishti-console/plugins/banking/static/js/drishti_exposure-explorer.js`, drishti-risk's grid and chart presets (Drishti Elements, `static/elements/drishti-risk/`), `drishti-console/plugins/banking/static/css/drishti_exposure.css`; tests `tests/console/test_exposure_routes.py`, `tests/console/test_exposure_explorer_browser.py` (the explorer in a browser) |
| the CLI | `modules/banking/cli/expcli.py` (`drishti.py exposure`) | tests `modules/banking/tools/test_expcli.py` |
| test data | `tools/packgen/ccr/` | `paths.py`, `ccrmath.py` (the reference maths in Python), `make_ccr_data.py` (`--check`, `--full`, `--reconcile`), `test_ccr_data.py` |
| the pack | `modules/banking/packs/counterparty-risk/pack.yaml` (written by `tools/packgen/banking/ccr_kinds.py`) | kinds `simulation-run`, `exposure-path`, `exposure-result`; connectors `exposure-store` (Delta) and `exposure-engine` (reactive) |

Everything runs on one node ([section 26](#26-one-date-in-memory-and-the-hot-file); sharding across Drishti\*net is in the under-construction list).

## 26. One date in memory and the hot file

### 26.1 In memory (per date, `CcrBook` plus the exposure store)

| Structure | Content | Size, large bank (100,000 sets, P = 5,000, G = 100: 50 primary + 50 look-back) |
|---|---|---|
| grid | dates, roles, look-back map, Δt | bytes |
| per set statistics | EE, ENE, PFE at each configured q, EEE over primary dates (float64) | 100,000 × 50 × 5 × 8 = **200 MB** |
| per counterparty statistics | the same over its sets (EE, ENE additive; PFE, EEE from the summed matrix, computed at load) | 10,000 × 50 × 5 × 8 = 20 MB |
| set index | set → offset in the hot file, CSA terms, flags | 10 MB |
| answer cache | recent answers (profiles, 50 points each) | 50 MB |

### 26.2 On disk: the hot exposure file per date

`<drishti.hot.dir>/banking/exposure/<YYYY-MM-DD>/DRSHXPO1-<digest>.hot`, little-endian, written once after the first load of the date, memory-mapped, the layout
style of VaR's hot file (VAR_GUIDE.md section 26): a header (magic `DRSHEXP1`, version, business date, P, G, primary count, sets, run id,
data version of the date's `exposure-path` files, batch id), a section table with CRC-32C, and sections (the implementation below names them as written):

| Section | Content | Size (100,000 sets, P = 5,000, G = 100) | Size (P = 2,000, G = 50) |
|---|---|---|---|
| `GRID` | grid dates, roles, look-back map | bytes | bytes |
| `SETS` | per set: id, counterparty, legal entity, CSA terms, offsets | 20 MB | 20 MB |
| `VMAT` | per set, V as **float32 G × P** (one row of P paths per date), 64-byte aligned (needed for what-ifs and other collateral models) | 100,000 × 5,000 × 100 × 4 = **200 GB** | 100,000 × 2,000 × 50 × 4 = **40 GB** |
| `EMAT` | per set, E (default collateral model) float32 P × G_primary | **100 GB** | 20 GB |
| `STAT` | the per set statistics of §26.1, float64 | 0.2 GB | 0.04 GB |

**What must stay on disk:** the matrices (100 to 300 GB a date at full size) are never on the heap: mapped pages only, the OS keeps what
is used. A counterparty's answer touches its own sets' `EMAT` (2 MB a set at P = 5,000 and 50 primary dates), so an interactive answer
reads megabytes. A bank-wide PFE (all 100,000 sets summed per path) is a 100 GB scan: a batch job (BI run), not interactive.

**Trade paths** (1 to 4 TB a date) stay **in the lake only**. They are read for: contributions by trade (§18.6), a partial scope (a desk's
share of a set), and the removal of a trade in a what-if. One netting set's trades are contiguous in the lake's sort order, so such a read
is a range of row groups (a set of 1,000 trades at P = 5,000 and 100 dates: 2 GB float32, about 2 seconds from local NVMe; a
remote object store slower).

**Implementation (format 1):** `<drishti.hot.dir>/banking/exposure/<YYYY-MM-DD>/DRSHXPO1-<digest>.hot`, named by the digest of the inputs' data versions, the run,
the collateral and IM models and the format. Header: magic `DRSHEXP1`, version 1, business date, P, G, primary count, sets, run id,
digest, batch id; a section table with CRC-32C; sections `META` (JSON: the grid, the sets with their CSA terms and flags, the trades'
index, the run's record, the load's intake), `VMAT` (G × P per set), `EMAT` and `NMAT` (G_primary × P per set, the default collateral
model), float32, **one row of P paths per date** (date-major, not path-major: a date's quantile reads one row), 64-byte aligned. No
`STAT` section: a scope's statistics are computed from the matrices when asked and cached (1,000 answers). Kept as VaR's
(`ExposureTier`): reopened without the lake while their inputs are unchanged, also after a restart. The node's hot memory keeps and cleans them (`drishti.hot.window-dates`, `drishti.hot.cleanup.grace`, the disk cap
`drishti.hot.disk.max-gb`); a date the retention keeps (§27.3) is pinned. Trade paths are read from the lake (§24):
the date's rows streamed once and those of the wanted trades kept (a cache of 256 MB).

### 26.3 Load of a date

1. Read `simulation-run`; check P, G, roles.
2. Stream `exposure-path` in the lake's sort order (netting set, trade, grid index), one set at a time: accumulate V in float64 per set,
   write float32 to `VMAT`, compute C and E per §18.3, write `EMAT`, compute the set's statistics.
3. Sum each counterparty's set matrices for its statistics (and each group's: the sum of its members' set matrices).
4. Publish the date (the previous date stays until no request uses it). A load is one job; progress on Admin →
   Data loads.

**Implementation:** one node: the date's rows are accumulated per netting set in float64 on the heap (bounded by
`memory-budget-gb`; over it `503 DRS-5445`, never loaded in part), in any order (a set need not be contiguous); then each set's
collateral, E and N, the hot file written and mapped. The versions of every table the date reads are taken before and after the build: when one moved
meanwhile, the result is thrown away and built once more; when they move again the request is refused (`503 DRS-1024`, *changed while …, ask again*), so
figures of two loads are never mixed. A date opened from its file carries the versions the file was built from. The data-load signal of `simulation-run`, `exposure-path`, `netting-set`, `csa` or
`collateral-balance` reloads the date and runs the official capture (§20).

### 26.4 Caching

Answers cached by (canonical scope, date, run id, data versions, parameters, view signature), at most 1,000; the data-load signal of
`exposure-path`, `simulation-run`, `netting-set`, `csa`, `collateral-balance`, `trade-valuation` or `credit-limit` reloads the date and drops its answers.

## 27. Sizes, performance and retention

The figures below are the contract's targets and sizing formulas; [section 27.4](#274-the-benchmark-measured-and-extrapolated)
has the benchmark (as VaR's of [VAR_GUIDE.md section 27](VAR_GUIDE.md#27-sizes-performance-and-the-benchmark)):
measured at up to 100,000 trades in memory and extrapolated to a large bank. On the test data (eight sets, 523 trades, 200 paths,
24 dates) a date loads in about a second and every answer is warm in milliseconds.

### 27.1 Targets (p95, warm)

| Operation | Target |
|---|---|
| a netting set or counterparty profile (precomputed statistics) | 10 ms |
| a group of 20 counterparties (sum of their matrices, P = 5,000, 50 dates) | 150 ms |
| contributions by netting set of a counterparty | 100 ms |
| contributions by trade of a set of 1,000 trades (lake read) | 5 s |
| pre-deal, exact, one candidate on a set of 1,000 trades | 1 s |
| pre-deal, proxy | 50 ms |
| load a date, large bank (2 TB float32 of paths) | 30 minutes, shown as a job |

### 27.2 Sizes

| Item | Formula | P = 2,000, G = 50 | P = 5,000, G = 100 |
|---|---|---|---|
| trade paths (lake), dense, 1,000,000 trades | trades × P × G × 4 bytes (float32) | 400 GB | 2.0 TB |
| the same, float64 | × 2 | 800 GB | 4.0 TB |
| sparse by maturity (about 40% of grid dates live on average, an estimate) | × 0.4 | 160 GB | 0.8 TB |
| netting-set V matrices (hot), 100,000 sets | sets × P × G × 4 | 40 GB | 200 GB |
| netting-set E matrices (hot), primary dates | sets × P × G/2 × 4 | 20 GB | 100 GB |
| statistics per set | sets × G/2 × 5 × 8 | 0.1 GB | 0.2 GB |
| for comparison: VaR vectors, 1,000,000 trades | trades × 509 × 8 | 4.07 GB | |

### 27.3 Seven-year retention: cost and tiers

Input vectors are kept 7 years (VaR's too). 7 years is about 1,764 business dates:

| What | Per date (P = 5,000, G = 100) | 7 years | Kept |
|---|---|---|---|
| trade paths, float32, dense | 2.0 TB | **3.5 PB** | keep at full resolution for **20 business days** and **each month-end for 1 year** (about 32 dates, 64 TB); older dates: dropped, reproducible upstream from the run record (`MODEL_VERSION`, `SEED`, market data date, trade versions) |
| trade paths, sparse | 0.8 TB | 1.4 PB | as above (26 TB) |
| netting-set V matrices | 200 GB | 353 TB | kept **month-ends for 7 years** (84 × 200 GB = 17 TB) and every date for 1 year (50 TB) |
| statistics per set and counterparty (EE, ENE, EEE, PFE 95/99 per primary date), float64 | 0.22 GB | 0.4 TB | **every date, 7 years** |
| trade EE contributions per primary date, float32 | 1,000,000 × 50 × 4 = 0.2 GB | 0.35 TB | **every date, 7 years** (audit of who drove the exposure) |
| official end-of-day captures (counterparty profiles) | about 0.05 GB | 0.1 TB | 7 years |
| [`simulation-run`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#xrun-exposure-simulation-run-simulation-run)) rows | KB | MB | 7 years (reproducibility) |

At P = 2,000 and G = 50 every number above is a fifth. With these tiers the standing storage is about 130 TB at full size (64 + 50 + 17 TB of paths and matrices, under 1 TB of statistics,
contributions and captures) (instead of
3.5 PB).

**Implementation:** the settings `drishti.ccr.exposure.retention`
(`trade-paths-days` 20, `trade-paths-month-end-years` 1, `set-matrices-years` 1, `set-matrices-month-end-years` 7, `statistics-years` 7,
`trade-contributions-years` 7; a month-end is the last weekday of its month). Drishti applies them to what it keeps: a hot file within
its window is pinned in the hot memory; official records and trade contributions beyond theirs are removed after each capture. The
trade paths are the lake owner's: `GET /api/v1/risk/exposure/retention` lists each date held and whether its paths are beyond their window.

<a id="274-the-benchmark-measured-and-extrapolated-291"></a>
### 27.4 The benchmark: measured and extrapolated

`ExposureTierBenchmark` (opt-in) loads a date of synthetic netting sets as the server does and times the scopes, contributions and
what-ifs: measured at 10,000 and 100,000 trades (a set or a counterparty in under a millisecond, the bank of 9,901 sets in 61 ms), and
extrapolated to a bank of 1,000,000 trades at P = 2,000, G = 50 and P = 5,000, G = 100 against the targets of §27.1. The method, the
command, every figure and what limits a large bank: BENCHMARK.md section 6.

## 28. Known limits

| Item | State |
|---|---|
| **The benchmark at a large bank's size** | BUILT at a workstation's size (`ExposureTierBenchmark`, §27.4: up to 100,000 trades in memory, P up to 500), extrapolated to 1 M trades. Still to run on a server: the full size, the lake read of a real `exposure-path` table and a cold first touch of the hot file |
| **Loading a large bank on one node** | open (§27.4): the load keeps every set's value matrix in float64 on the heap until the date is built (80 GB at P = 2,000, G = 50; 400 GB at P = 5,000, G = 100), so a large bank needs sharding across nodes or a set-at-a-time load (the under-construction list); the memory budget refuses a date over it (`DRS-5445`) |
| **Contributions by trade at a large bank's size** | open (§27.4): the trade-path read streams the date's whole `exposure-path` table, minutes at 0.4 to 2 TB; pruning by `NETTING_SET` statistics (the under-construction list) would make it a set's 0.4 to 2 GB. Its trades' paths are held in float64 (4 GB for 1,000 trades at P = 5,000, G = 100) |
| **Scopes of many sets at P = 5,000** | open (§27.4): a scope's matrices are summed on one thread; a group of 200 sets is about 0.3 s at P = 5,000, G = 100 (target 150 ms). Summing in parallel, or a `STAT` section of per-set statistics, would meet it |
| **Stored credit limits read very low utilisation** | the `credit-limit` records (read as stored, `kinds.limit`) are sized on stored profiles, 3 to 30 times the computed peaks on the large sets (§22.2), so the board's *used* reads 0.1% to a few percent. Limits (LIM) are parked; resizing them on the computed PFE comes with the LIM engine |
| Capture privacy | comparing with, or opening, another user's capture answers 404 "no exposure capture … you may read", not 403: as VaR's captures, Drishti does not say whether a capture it will not show you exists |

## 29. Exposure data: every dataset the engine reads

Every dataset the exposure engine reads.

<!-- The block below is generated by tools/docs/guide_data.py from docs/guide_data.yaml of this module: edit the spec, not the block. -->
<!-- guide-data:begin exposure -->
Each dataset: what it is for, whether it is required and where its sample lives, linked to its data contract and its example (how to read these tables: the framework's data contracts guide). How files are named, dated and loaded: the framework's DATA_LAKE_GUIDE.md.

### 29.1 At a glance

| Dataset (kind) | What it is for | Required? | Sample files (`data/testdata/…`) | Guide |
|---|---|---|---|---|
| [`simulation-run`](#292-simulation-run-the-runs-identity-and-grid) | the run, its time grid, the number of paths and the seed | **yes** | `counterparty-risk/simulation-run/simulation-run.*.jsonl.gz` | [15.2](#152-simulation-run-the-runs-identity-and-grid-reference-row) |
| [`exposure-path`](#293-exposure-path-every-trades-mtm-on-every-path) | one row per trade and grid date, a vector of MtM over the paths | **yes** | `counterparty-risk/exposure-path/exposure-path.tar` | [15.3](#153-exposure-path-every-trades-mtm-on-every-path-the-large-input) |
| [`netting-set`](#294-netting-set-the-netting-sets-and-their-trades) | which trades net together, the counterparty and the CSA | **yes** | `counterparty-risk/netting-set/netting-set.*.jsonl.gz` | [16](#16-reference-and-master-data-read) |
| [`csa`](#295-csa-the-collateral-terms) | thresholds, minimum transfer, independent amount, margin period of risk | for margined netting sets | `counterparty-risk/csa/csa.*.jsonl.gz` | [16](#16-reference-and-master-data-read) |
| [`collateral-balance`](#296-collateral-balance-todays-collateral) | the collateral held and posted today per account | optional (the `current` collateral model) | `counterparty-risk/collateral-balance/collateral-balance.*.jsonl.gz` | [16](#16-reference-and-master-data-read) |
| [`counterparty`](#297-counterparty-the-counterparties) | names, ratings and groups of the counterparties | for `CPTY:` scopes | no sample in the demo data | — |
| [`counterparty-group`](#298-counterparty-group-connected-groups) | the connected groups of counterparties | for `GROUP:` scopes | no sample in the demo data | — |

**The minimum for an exposure profile:** a `simulation-run`, its `exposure-path` rows and the `netting-set` rows that group the trades.
The kinds are the engine's `drishti.ccr.exposure.kinds.*` settings (`config/engines/exposure.yaml`); a bank names its own there.

### 29.2 `simulation-run`: the run's identity and grid

One row per simulation run and business date: the grid dates (with their look-back dates), the number of paths, the model and the
seed. The paths of `exposure-path` are ordered by this row exactly as the P&L vectors are ordered by VaR's scenario set.

- **Data contract:** [`simulation-run`](../docs/contracts/packs/counterparty-risk.md#xrun-exposure-simulation-run-simulation-run) (XRUN), key `RUN_ID`; 24 fields, 24 required; the file [`simulation-run.contract.yaml`](../packs/counterparty-risk/contracts/simulation-run.contract.yaml).
- **Example:** [a real record of the test data](../docs/contracts/packs/counterparty-risk.md#example-counterparty-risk-simulation-run) (files `data/testdata/counterparty-risk/simulation-run/simulation-run.*.jsonl.gz`).

### 29.3 `exposure-path`: every trade's MtM on every path

The large input: one row per trade, grid date and run, `MTM` holding the trade's value on each path. Drishti sums a netting set's
trades per path and date; an absent row after maturity means the trade is worth 0 there.

- **Data contract:** [`exposure-path`](../docs/contracts/packs/counterparty-risk.md#xpath-exposure-path-a-trades-mtm-on-every-path-at-a-grid-date-exposure-path) (XPATH), key `PATH_ROW_ID`; 22 fields, 20 required; the file [`exposure-path.contract.yaml`](../packs/counterparty-risk/contracts/exposure-path.contract.yaml).
- **Example:** [a real record of the test data](../docs/contracts/packs/counterparty-risk.md#example-counterparty-risk-exposure-path) (files `data/testdata/counterparty-risk/exposure-path/exposure-path.tar`).

### 29.4 `netting-set`: the netting sets and their trades

Each netting set with its counterparty, legal entity, agreement and CSA, and its trades: the engine sums the trades' paths of one set
before flooring at zero.

- **Data contract:** [`netting-set`](../docs/contracts/packs/counterparty-risk.md#nset-netting-set-netting-set) (NSET), key `NETTING_SET_ID`; 19 fields, 5 required; the file [`netting-set.contract.yaml`](../packs/counterparty-risk/contracts/netting-set.contract.yaml).
- **Example:** [a real record of the test data](../docs/contracts/packs/counterparty-risk.md#example-counterparty-risk-netting-set) (files `data/testdata/counterparty-risk/netting-set/netting-set.*.jsonl.gz`).

### 29.5 `csa`: the collateral terms

A credit support annex's terms: thresholds, minimum transfer amount, independent amount, rounding and the margin period of risk the
collateral on each path is computed with. A netting set without a CSA is unmargined.

- **Data contract:** [`csa`](../docs/contracts/packs/counterparty-risk.md#csa-credit-support-annex-csa) (CSA), key `CSA_ID`; 18 fields, 15 required; the file [`csa.contract.yaml`](../packs/counterparty-risk/contracts/csa.contract.yaml).
- **Example:** [a real record of the test data](../docs/contracts/packs/counterparty-risk.md#example-counterparty-risk-csa) (files `data/testdata/counterparty-risk/csa/csa.*.jsonl.gz`).

### 29.6 `collateral-balance`: today's collateral

The collateral account of a netting set today: what is held and posted. Read by the `current` collateral model and for independent
amounts and initial margin held.

- **Data contract:** [`collateral-balance`](../docs/contracts/packs/counterparty-risk.md#coll-collateral-balance-collateral-balance) (COLL), key `BALANCE_ID`; 8 fields, 5 required; the file [`collateral-balance.contract.yaml`](../packs/counterparty-risk/contracts/collateral-balance.contract.yaml).
- **Example:** [a real record of the test data](../docs/contracts/packs/counterparty-risk.md#example-counterparty-risk-collateral-balance) (files `data/testdata/counterparty-risk/collateral-balance/collateral-balance.*.jsonl.gz`).

### 29.7 `counterparty`: the counterparties

The core pack's counterparties: the `CPTY:` scope adds the exposures of a counterparty's netting sets per path; the name and rating
label the explorer.

- **Data contract:** the `counterparty` contract is the reference_data module's
- **Example:** the sample is the reference_data module's (`data/testdata/core/counterparty/`).

### 29.8 `counterparty-group`: connected groups

A group of connected counterparties (a parent and its subsidiaries): the `GROUP:` scope.

- **Data contract:** the `counterparty-group` contract is the reference_data module's
- **Example:** the sample is the reference_data module's (`data/testdata/core/counterparty-group/`).
<!-- guide-data:end -->

---

*Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
Proprietary and confidential. Unauthorised copying, use or distribution is prohibited.*

## Tutorial: Exposure from the bank to a trade

Counterparty exposure answers *if this counterparty defaulted at some date in the future, how much would we lose, on an average path
and on a bad one?* In this tutorial you build the counterparty-risk pack's exposure run into a lake, open the bank's exposure profile,
read a legal entity's counterparty board, open CP-ALDERSHOT and its four netting sets, look at how collateral changes
NS-ALDERSHOT-LDN's exposure and which trades make it, compare a trade alone with the same trade inside its netting set, capture a
counterparty and compare it, ask what an unwind would do before dealing (the exact `paths` method and the `addon` proxy), and read the
official end-of-day record. Each step shows the UI, the command line (`drishti.py exposure …`) and the YAML behind it where a step reads or writes a file, with real output
from the demo lake. Everything else about exposure (every measure, column, setting, endpoint and error code, the data contract and how
the engine stores a date) is in the one reference, [EXPOSURE_GUIDE.md](EXPOSURE_GUIDE.md); each step ends with the guide's
sections that go further.

### Time to complete

About 35 minutes.

### Before you start

- Tutorial 1, Part A done: a server and console you can build, start and stop.
- The counterparty-risk and core packs loaded (they are in the quick-start packs).
- For the command-line steps: `DRISHTI_SERVER=http://localhost:18480` and `DRISHTI_TOKEN=...` (My account → API tokens), or `--user`
  with sign-in off. The outputs below were captured as the user `rita` with sign-in off.

The exposure paths are **synthetic** (one correlated factor per asset class and a walk of each trade's own, made by
`tools/packgen/ccr/`), not a bank's simulator.

### What you will learn

- where the exposure inputs live (every trade's MtM on 200 paths at 24 grid dates) and how a date is loaded into a hot file;
- what EE, ENE, EEE, PFE, EPE, EEPE and EAD mean on real numbers;
- how to walk from the bank to a legal entity, a counterparty, a netting set and a trade without a page load;
- why collateral can raise exposure (when the bank has posted it) and how the path fan shows the spread;
- the difference between a trade alone and its contribution inside its netting set (the netting benefit);
- scopes with `+`, `-` and `&`; captures and compare;
- the pre-deal check (Counterparties → Pre-deal check): approve, refer or decline, the limit within, near or over, by the exact `paths`
  method and by the conservative `addon` proxy;
- the official end-of-day record and where it is published.

### Step 1 · Build the exposure data and open the bank

**From the command line.** `lake demo` generates the exposure run of the demo (`--exposure demo`, the default: one run
`XR-2026-09-30-01` of 200 paths on a 24-date grid for 74 netting sets of 23 counterparties, 8,022 live trades). Build it with the reference
tables beside it, on the data's own date (2026-09-30), so your numbers are the ones below:

Run these from the Drishti folder (the repository root, or the install folder of a release).

```bash
python3 tools/drishti.py lake demo --as-of data \
  --only counterparty-risk/simulation-run,counterparty-risk/exposure-path,counterparty-risk/netting-set,counterparty-risk/csa,counterparty-risk/collateral-balance,counterparty-risk/credit-limit,market-risk/trade-valuation,core/counterparty,core/counterparty-group,core/legal-entity
```

(`--exposure committed` loads only the eight netting sets committed in `data/testdata/`; their figures are the same.) Start the server
and console (tutorial 1, Part A), then ask for the bank:

```text
$ drishti.py exposure show BANK
EXP BANK  ·  Bank  ·  bank  ·  2026-09-30
  peak PFE 95%   2,897,620,439 USD at 2W (2026-10-14)   PFE 99% 3,146,370,255
  EPE 947,202,991   EEPE 2,270,175,837   peak EE 2,275,263,996   CE 1,586,811,699   EAD (IMM, info) 3,178,246,172
  run XR-2026-09-30-01, 200 paths, collateral lagged, horizon 1.0 years, flags PAST_MATURITY
Tenor  Date        EE             ENE             EEE            PFE            PFE 99         EE uncoll
-----  ----------  -------------  --------------  -------------  -------------  -------------  -------------
1W     2026-10-07  2,009,952,855    -973,847,220  2,009,952,855  2,360,837,427  2,626,642,921  6,202,152,090
2W     2026-10-14  2,275,263,996  -1,138,249,392  2,275,263,996  2,897,620,439  3,146,370,255  6,304,130,477
1M     2026-10-30  1,220,520,495  -1,121,964,327  2,275,263,996  1,834,387,323  2,032,204,828  6,376,828,794
...
5Y     2031-09-30    285,855,833    -223,718,415  2,275,263,996    389,782,505    426,362,686  3,412,206,681
10Y    2036-09-30     88,977,137     -73,442,989  2,275,263,996    112,596,428    118,076,387    241,278,675
  74 netting sets, 8022 trades · hot file (float32 netting-set matrices, summed in float64) · 7 ms (miss)
```

(Thirteen primary dates are printed; a few rows are shown.) `drishti.py exposure status` shows how the date was loaded: 112,381 rows of
8,022 trades, 74 netting sets, none rejected, a 3.0 MB matrix in a 5.3 MB hot file, loaded in about 1.3 s; and the two netting sets the
run does not cover (`NS-SUMMIT-LDN`, `NS-SUMMIT-NY`). The trades are the live ones: a netting set holds no cancelled or
matured trade; only CP-SUMMIT stays without paths under the 9,500-trade demo limit.

**In the UI.** Type `EXP BANK` and press Enter (or open `/exposure`):

![EXP BANK: the scope tree, the headline tiles, the bank's profile and the counterparty board](../../../docs/tutorials/img/t26/01-bank.jpg)

The command line at the top carries the PFE confidence (q 95% or 99%), collateralised or uncollateralised, and the official-capture chip;
the tree on the left holds the bank, its legal entities, counterparties, netting sets and an open set's trades, each with its peak PFE.

**What it reads.** The counterparty-risk pack's connector `exposure-store` keeps the paths as a vector column of the [`exposure-path`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#xpath-exposure-path-a-trades-mtm-on-every-path-at-a-grid-date-exposure-path))
table (`modules/banking/packs/counterparty-risk/pack.yaml`):

```yaml
connectors:
  exposure-store:
    plugin: delta
    kinds:
    - simulation-run
    - exposure-path
    settings:
      lake: demo
      lake-tables: risk.simulation-run,risk.exposure-path
      layout:
        simulation-run:
          search: true
# in the pack's table layout, the columns of the path table that are promoted (the rest is the MTM vector):
    risk.exposure-path:
      promote: [TRADE_ID, NETTING_SET, COUNTERPARTY, LEGAL_ENTITY, DIVISION, DESK, TT_BOOK, LIMIT_LETTER, ASSET_CLASS,
                PRODUCT, SOURCE_SYSTEM, MATURITY_DATE, NOTIONAL, GRID_INDEX, GRID_DATE, RUN_ID, BATCH_ID, STATUS]
      vectors: [MTM]
```

**You should see** a peak PFE 95% of 2,897,620,439 at two weeks and an EPE of 947,202,991 (the collateral is counted after
haircut and the members are the trade valuations' live trades; the flag `PAST_MATURITY` says some sets hold a live-status trade past its
maturity date, left out). The bank's EE uncollateralised (6.3 billion at
2W) is almost three times its collateralised EE (2.2 billion): collateral removes most of the bank's exposure.

**Further in the guide:** [section 1](EXPOSURE_GUIDE.md#1-the-question-exposure-answers) (the question),
[section 2](EXPOSURE_GUIDE.md#2-the-measures-with-worked-numbers) (the measures with worked numbers),
[section 15](EXPOSURE_GUIDE.md#15-inputs-from-upstream-engines) (the inputs).

### Step 2 · A legal entity's counterparty board

**In the UI.** Click `LE-LDN` in the tree. The tabs follow the level: at a legal entity, **Counterparties** (the board: each
counterparty's EE sparkline, peak PFE, EPE, its stored credit limit and how much of it is used, its netting sets) and **By tenor**. At the
bank there is also **Legal entities**.

![LE:LE-LDN: the London entity's profile and its counterparty board with limit use](../../../docs/tutorials/img/t26/02-legal-entity-board.jpg)

**From the command line**, the whole tree with limit use, then the entity and its counterparties' contributions:

```text
$ drishti.py exposure tree
2026-09-30  run XR-2026-09-30-01  q 0.95  netting sets with paths 74 of 76
Node                                Peak PFE       EPE          Limit used
----------------------------------  -------------  -----------  ----------
Bank                                2,897,620,439  947,202,991
  LE-FRA                              126,314,351   20,293,496
  LE-LDN                              558,766,819  275,188,101
  LE-NY                             2,192,334,926  489,560,704
  LE-TKY                              344,315,638  173,614,005
    Aldershot Pension Trust           401,456,810   64,977,553        5.0%
      NS-ALDERSHOT-FRA                 30,534,120    1,832,126
      NS-ALDERSHOT-LDN                 85,063,192   14,729,920
      NS-ALDERSHOT-NY                 357,381,440   37,446,771
      NS-ALDERSHOT-TKY                 61,396,880   12,002,758
...
    Summit Clearing LLC                  no paths            —
      NS-SUMMIT-LDN                      no paths            —
      NS-SUMMIT-NY                       no paths            —
$ drishti.py exposure parts LE:LE-LDN --by counterparty --top 4
LE:LE-LDN  by counterparty  PFE 558,766,819 at 2026-11-30
Part                       Contribution  % of total  Incremental
-------------------------  ------------  ----------  -----------
Bramble Asset Management     63,698,479        11.4   45,048,531
Kestrel Global Macro Fund    58,241,106        10.4   23,247,331
Meridian Reinsurance Ltd     49,829,212         8.9   13,073,419
Solaris Energy Corp.         41,436,951         7.4   29,674,485
```

**What it means.** London's peak PFE (558.8 million at 2M) is far below the sum of its counterparties' own peaks: their bad paths are
not the same paths and their peaks fall on different dates. The contributions are the paths around London's 95% quantile at its peak
date, scaled to add up to it. The limit column reads the pack's stored [`credit-limit`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#lim-credit-limit-credit-limit)) rows as stored: they were sized on
stored profiles, so the use is low (5.0% for Aldershot).

**You should see** LE-LDN at 558,766,819 with 17 netting sets and 2,403 trades (`drishti.py exposure show LE:LE-LDN`), Bramble the
largest contributor, and one counterparty without paths (Summit Clearing) marked *no paths*.

**Further in the guide:** [section 3](EXPOSURE_GUIDE.md#3-the-explorer-screen-by-screen) (the explorer, the board),
[section 18](EXPOSURE_GUIDE.md#18-the-computation) (contributions), [section 13](EXPOSURE_GUIDE.md#13-troubleshooting) (*no paths*).

### Step 3 · CP-ALDERSHOT and its netting sets

**In the UI.** Click *Aldershot Pension Trust* on the board (or type `EXP CPTY:CP-ALDERSHOT`). The breadcrumb grows (Bank › legal
entity › counterparty), the browser's Back steps back up, and the **Netting sets** tab lists the four sets with their CSA, EE sparkline,
EPE, peak PFE alone and PFE contribution:

![CPTY:CP-ALDERSHOT: the counterparty's tiles with its limit use, its profile and its four netting sets](../../../docs/tutorials/img/t26/03-counterparty-sets.jpg)

**From the command line:**

```text
$ drishti.py exposure show CPTY:CP-ALDERSHOT
EXP CPTY:CP-ALDERSHOT  ·  Aldershot Pension Trust  ·  counterparty  ·  2026-09-30
  peak PFE 95%   401,456,810 USD at 2W (2026-10-14)   PFE 99% 425,829,244
  EPE 64,977,553   EEPE 263,701,831   peak EE 264,093,896   CE 220,250,163   EAD (IMM, info) 369,182,563
  limit 7,980,000,000 USD (LIM-ALDERSHOT, PFE 95 peak)   used 5.0%
  run XR-2026-09-30-01, 200 paths, collateral lagged, horizon 1.0 years, flags PAST_MATURITY
...
  4 netting sets, 469 trades · hot file (float32 netting-set matrices, summed in float64) · 0 ms (hit)
$ drishti.py exposure parts CPTY:CP-ALDERSHOT
CPTY:CP-ALDERSHOT  by netting-set  PFE 401,456,810 at 2026-10-14
Part                             Contribution  % of total  Incremental
-------------------------------  ------------  ----------  -----------
NS-ALDERSHOT-NY · CP-ALDERSHOT    349,983,112        87.2  282,704,741
NS-ALDERSHOT-TKY · CP-ALDERSHOT    22,890,610         5.7   25,249,520
NS-ALDERSHOT-FRA · CP-ALDERSHOT    20,237,212         5.0   28,749,801
NS-ALDERSHOT-LDN · CP-ALDERSHOT     8,345,877         2.1   12,441,316
```

A counterparty's netting sets never net against each other: its paths are the **sum of each set's exposure**, path by path. Scopes
combine with `+`, `-` and `&`:

```text
$ drishti.py exposure show 'CPTY:CP-ALDERSHOT - NSET:NS-ALDERSHOT-NY'
EXP CPTY:CP-ALDERSHOT - NSET:NS-ALDERSHOT-NY  ·  CPTY:CP-ALDERSHOT - NSET:NS-ALDERSHOT-NY  ·  adhoc  ·  2026-09-30
  peak PFE 95%   118,752,069 USD at 2M (2026-11-30)   PFE 99% 131,150,464
  ...
  3 netting sets, 215 trades · hot file (float32 netting-set matrices, summed in float64) · 1 ms (miss)
$ drishti.py exposure show 'LE:LE-LDN & CPTY:CP-ALDERSHOT'
EXP LE:LE-LDN & CPTY:CP-ALDERSHOT  ·  LE:LE-LDN & CPTY:CP-ALDERSHOT  ·  adhoc  ·  2026-09-30
  peak PFE 95%   85,063,192 USD at 2M (2026-11-30)   PFE 99% 125,420,944
  ...
  1 netting sets, 159 trades · hot file (float32 netting-set matrices, summed in float64) · 1 ms (miss)
```

The group `GROUP:GRP-ALDERSHOT` has one counterparty, so its figures are Aldershot's.

**You should see** a peak PFE of 401,456,810 at 2W, EEPE 263,701,831, EAD (α 1.4 × EEPE, informational) 369,182,563, and New York
making 87.2% of the peak. Without New York the peak falls to 118.8 million and moves to 2M; London and Aldershot intersect in one set,
NS-ALDERSHOT-LDN.

**Further in the guide:** [section 4](EXPOSURE_GUIDE.md#4-scopes) (scopes and the grammar),
[section 2](EXPOSURE_GUIDE.md#2-the-measures-with-worked-numbers) (EEPE and EAD).

### Step 4 · NS-ALDERSHOT-LDN: collateral and trades

**In the UI.** Click `NS-ALDERSHOT-LDN`. At a netting set the chart adds the **path fan** (the 5–95% and 25–75% bands of the 200 paths),
and the tabs are **Collateral**, **Trades**, **By tenor** and **Captures** (with **Pre-deal check ›** under them, step 7). The **Collateral** tab shows the CSA's terms
(variation margin, a 10-business-day margin period, thresholds of 10 million each way, minimum transfers of 500 thousand) beside what is
held today and its effect at the peak date:

![NS-ALDERSHOT-LDN: the profile with the path fan and the Collateral tab](../../../docs/tutorials/img/t26/04-collateral.jpg)

The **Trades** tab lists the set's 159 trades, paged, each with its EE contribution, share and peak PFE alone; click a trade to open it:

![NS-ALDERSHOT-LDN's trades with their EE contribution and peak PFE alone](../../../docs/tutorials/img/t26/05-trades.jpg)

**From the command line**, the set with and without collateral, and the distribution of its 200 paths at one year:

```text
$ drishti.py exposure show NSET:NS-ALDERSHOT-LDN
EXP NSET:NS-ALDERSHOT-LDN  ·  NS-ALDERSHOT-LDN · Aldershot Pension Trust  ·  netting-set  ·  2026-09-30
  peak PFE 95%   85,063,192 USD at 2M (2026-11-30)   PFE 99% 125,420,944
  EPE 14,729,920   EEPE 18,756,782   peak EE 19,520,460   CE 0   EAD (IMM, info) 26,259,495
  run XR-2026-09-30-01, 200 paths, collateral lagged, horizon 1.0 years
Tenor  Date        EE          ENE          EEE         PFE         PFE 99       EE uncoll
-----  ----------  ----------  -----------  ----------  ----------  -----------  -----------
1W     2026-10-07   2,042,786  -38,521,266   2,042,786  14,675,361   34,375,272            0
2W     2026-10-14   5,808,311  -41,832,018   5,808,311  35,021,500   68,056,464            0
1M     2026-10-30  15,744,605  -22,167,433  15,744,605  63,596,712   91,457,504      343,409
2M     2026-11-30  19,520,460  -23,735,800  19,520,460  85,063,192  125,420,944    3,535,713
...
  1 netting sets, 159 trades · hot file (float32 netting-set matrices, summed in float64) · 0 ms (hit)
$ drishti.py exposure show NSET:NS-ALDERSHOT-LDN --collateral none
EXP NSET:NS-ALDERSHOT-LDN  ·  NS-ALDERSHOT-LDN · Aldershot Pension Trust  ·  netting-set  ·  2026-09-30
  peak PFE 95%   478,546,912 USD at 3Y (2029-09-28)   PFE 99% 648,609,088
  EPE 32,022,633   EEPE 32,022,633   peak EE 101,189,118   CE 0   EAD (IMM, info) 44,831,686
  run XR-2026-09-30-01, 200 paths, collateral none, horizon 1.0 years
...
$ drishti.py exposure distribution NSET:NS-ALDERSHOT-LDN --at 1Y
NSET:NS-ALDERSHOT-LDN at 1Y (2027-09-30): mean 16,654,426, 46.0% of 200 paths without exposure
  quantiles  50% 2,448,596   90% 50,876,264   95% 58,929,324   97.5% 73,162,384   99% 90,130,992
...
$ drishti.py exposure parts NSET:NS-ALDERSHOT-LDN --by trade --top 3
NSET:NS-ALDERSHOT-LDN  by trade  PFE 85,063,192 at 2026-11-30
Part                                    Contribution  % of total  Incremental
--------------------------------------  ------------  ----------  -----------
MX-30004272 · Convertible bond           289,693,262       340.6  -21,010,330
MX-30001587 · Equity total return swap   151,896,279       178.6  -34,428,116
MX-30002479 · Portfolio (basket) swap   -149,124,302      -175.3   -9,886,077
```

`drishti.py exposure profile NSET:NS-ALDERSHOT-LDN --csv` writes the profile as CSV (the UI's *Download the profile (CSV)*).

**What it means.** The set's net MtM today is −139.1 million (the bank owes Aldershot) and the bank has **posted** 111.1 million (after haircut) of
collateral. Early on, the uncollateralised EE is zero (the set is far out of the money) but the collateralised EE is not: on the paths
where the MtM recovers within the margin period, the posted collateral is owed back. That is why the Collateral tab's *Effect of collateral* at 2M
is **+452%** (EE 19.5 million with collateral against 3.5 million without; the bank's *Collateral effect* tile, by contrast, reads **−65%**:
collateral cuts the bank's EE at 2W by 65%). Later, collateral works for the bank: without it the peak PFE is 478.5 million at 3Y, with it 85.1 million at 2M. Trades'
contributions inside a set can be large and of either sign; they add up to the set's figure.

**You should see** EE 19,520,460 with collateral and 3,535,713 without at 2M, the peak PFE 85,063,192 at 2M, and at 1Y 46.0% of the paths
without exposure.

**Further in the guide:** [section 5](EXPOSURE_GUIDE.md#5-collateral-and-netting) (collateral and netting),
[section 18](EXPOSURE_GUIDE.md#18-the-computation) (collateral on each path, the formulas).

### Step 5 · A trade alone and in its netting set

**In the UI.** On the **Trades** tab click `MX-30001587` (an equity total return swap). The trade's tiles are its **peak PFE alone** (as if
it had no netting set), its **EE contribution** to the set at the set's peak date, the **netting benefit** (alone minus contribution) and
its desk. The chart is the trade alone; the **In its netting set** tab shows its contribution to NS-ALDERSHOT-LDN tenor by tenor:

![TRD:MX-30001587: the trade alone, its EE contribution in its netting set and the netting benefit](../../../docs/tutorials/img/t26/06-trade-in-set.jpg)

**From the command line:**

```text
$ drishti.py exposure show TRD:MX-30001587
EXP TRD:MX-30001587  ·  MX-30001587 · Equity total return swap  ·  trade  ·  2026-09-30
  peak PFE 95%   126,221,133 USD at 2Y (2028-09-29)   PFE 99% 147,956,650
  EPE 22,960,827   EEPE 22,960,827   peak EE 31,360,953   CE 9,227,785   EAD (IMM, info) 32,145,157
  run XR-2026-09-30-01, 200 paths, collateral lagged, horizon 1.0 years, flags standalone
...
  1 netting sets, 1 trades · hot file (float32 netting-set matrices, summed in float64); trade paths from the lake · 4 ms (hit)
$ drishti.py exposure parts NSET:NS-ALDERSHOT-LDN --by trade --figure EE --at 2M --top 3
NSET:NS-ALDERSHOT-LDN  by trade  EE 19,520,460 at 2026-11-30
Part                                   Contribution  % of total  Incremental
-------------------------------------  ------------  ----------  -----------
MX-30004272 · Convertible bond           31,748,304       162.6            —
CLY-4002222 · Quanto option             -14,211,431       -72.8            —
MX-30002479 · Portfolio (basket) swap   -12,990,168       -66.5            —
```

A trade's figures alone are flagged `standalone`: the trade's paths are read from the lake (the hot file holds netting-set matrices),
which is why the first ask takes longer.

**You should see** the swap's peak PFE alone 126,221,133 at 2Y, and its EE contribution in the set **12,901,854** at 2M (66.1% of the
set's EE, the 7th largest; `--top 10` lists it): alone it would carry 126 million of potential exposure, inside its netting set the
other trades offset most of it. The largest contributions at 2M are a convertible bond's +31.7 million and two offsets, a quanto option
(−14.2 million) and a basket swap (−13.0 million).

**Further in the guide:** [section 5](EXPOSURE_GUIDE.md#5-collateral-and-netting) (netting, the benefit),
[section 18](EXPOSURE_GUIDE.md#18-the-computation) (Euler contributions).

### Step 6 · Capture and compare

**In the UI.** On `CPTY:CP-ALDERSHOT`, open **Captures**, type a note (*before the unwind*) and press **Capture exposure**. The capture is
listed with its peak PFE and EPE; **Compare with now** puts it beside the current figures, PFE tenor by tenor; **CSV** downloads it:

![A capture of CP-ALDERSHOT compared with now](../../../docs/tutorials/img/t26/07-capture-compare.jpg)

**From the command line:**

```text
$ drishti.py exposure capture CPTY:CP-ALDERSHOT --note 'before the unwind'
{
  "id": "XCAP-20260930-1",
  "capturedAt": "2026-10-26T13:06:48.857460484Z",
  "epe": 64977553,
  "peakPfe": 401456810,
  "memberCount": 469
}
$ drishti.py exposure captures
[
  {
    "id": "XCAP-20260930-1",
    "scope": "CPTY:CP-ALDERSHOT",
    "label": "Aldershot Pension Trust",
    "businessDate": "2026-09-30",
    "owner": "rita",
    "note": "before the unwind",
    "confidence": 0.95,
    "epe": 64977553,
    "peakPfe": 401456810,
    ...
  }
]
$ drishti.py exposure compare XCAP-20260930-1 now        (abridged)
{
  "a": {"id": "XCAP-20260930-1", "peakPfe": 401456810, "epe": 64977553, "memberCount": 469, "dataVersion": "exposure-store=16888440e052bf4f", ...},
  "b": {"id": "now", "peakPfe": 401456810, "epe": 64977553, ...},
  "change": {"ce": 0.0, "epe": 0.0, "eepe": 0.0, "peakEe": 0.0, "peakPfe": 0.0, "eadImm": 0.0},
  "membersAdded": [], "membersRemoved": [],
  "pfeProfile": [{"tenor": "1W", "a": 333466552, "b": 333466552, "change": 0.0}, ...]
}
```

A capture keeps the scope's members (469 trades), the figures and the data version; compare lists trades added and removed. Captures are
yours: another user's capture answers `404 DRS-1001 no exposure capture … you may read`.

**You should see** no change against now (the run has not changed); after tomorrow's run, or another lake, the change column fills in.

**Further in the guide:** [section 6](EXPOSURE_GUIDE.md#6-captures-and-compare) (captures and compare),
[section 9](EXPOSURE_GUIDE.md#9-who-sees-what-entitlements-and-audit) (whose captures you read).

### Step 7 · Before dealing: the pre-deal check, exact and by the proxy

**In the UI.** On `NSET:NS-ALDERSHOT-LDN` (or `CPTY:CP-ALDERSHOT`) press **Pre-deal check ›** under the tabs: **Counterparties → Pre-deal
check** opens at that netting set (the same as the menu Counterparties → Pre-deal check, or `PREDEAL <GO>`). In the form on the right
leave *The trade is* on **like a booked trade (exact)**, pick *Like the trade* `MX-30001587`, set *Side* to **the other side
(reverse)** (its unwind; the notional left blank copies it as it is) and press **Check**. Or type the same in one line:

```text
PREDEAL CP-ALDERSHOT LIKE MX-30001587 REVERSE IN NS-ALDERSHOT-LDN <GO>
```

The verdict comes back from the server: the decision with its lamp, the limit's status (**within**, **near the limit** or **over the
limit**), the reason, the tiles (limit use before → after, headroom after, the incremental peak PFE, EPE and EAD before → after), the
limit and each tenor bucket in a table, and under it the profile with the trade over the profile before, the limit line and the
incremental PFE per tenor:

![The pre-deal check of the unwind of MX-30001587 into NS-ALDERSHOT-LDN: exact, the verdict, the limit and its buckets, the overlay](../../../docs/tutorials/img/t26/08-predeal-paths.jpg)

**Explain ›** opens how the check was made (use = with ÷ limit, headroom = limit − with, each bucket, the rule for near and the decision).
The same trade described rather than copied (*described (proxy, only refers)*: asset class `EQUITY`, the maturity and the notional) is
the conservative proxy, and the answer **refers**, with the reason: a proxy never approves:

```text
PREDEAL CP-ALDERSHOT EQUITY 768495000 2031-10-20 MTM 9227785 <GO>
```

![The proxy: the same trade described, a netting set of its own, uncollateralised; refer](../../../docs/tutorials/img/t26/09-predeal-addon.jpg)

**From the command line**, the same check (it prints the decision, the reasons, the method and the template, the limit and each bucket
before and after with the headroom and the status, and the exposure before, with and incremental):

```bash
python3 tools/drishti.py exposure predeal "PREDEAL CP-ALDERSHOT LIKE MX-30001587 REVERSE IN NS-ALDERSHOT-LDN"
```

**In YAML.** From which share of a limit the check says *near* is the banking module's one limit rule, the same for VaR limits and
sensitivity limits, in `config/engines/var.yaml` (restart to apply):

```yaml
drishti:
  risk:
    limit-near: 0.8                  # near from 80% of a limit (here the credit limit and each tenor bucket's); over 100% a breach
```

The what-if alone, without the limit and the decision, is the command line's `exposure whatif` (and `POST /api/v1/risk/exposure/what-if`).
**From the command line**, the what-if alone by the exact method:

```text
$ drishti.py exposure whatif CPTY:CP-ALDERSHOT --like MX-30001587 --factor -1 --set NS-ALDERSHOT-LDN
what-if on CPTY:CP-ALDERSHOT  method paths  exact  run XR-2026-09-30-01
Figure    Before       After        Incremental
--------  -----------  -----------  -----------
Peak PFE  401,456,810  398,357,466   -3,099,344
EPE        64,977,553   64,362,265     -615,288
Peak EE   264,093,896  261,258,147   -2,835,749
  exact: each candidate's paths on the run XR-2026-09-30-01 added to its netting set path by path, collateral (lagged) and exposure computed again by the Java exposure engine
```

and the proxy (`--like` sends the trade's asset class, notional, maturity, MtM and delta, read from its netting set's contributions:
the addon is sized on them):

```text
$ drishti.py exposure whatif CPTY:CP-ALDERSHOT --like MX-30001587 --factor -1 --set NS-ALDERSHOT-LDN --method addon
what-if on CPTY:CP-ALDERSHOT  method addon  proxy  run XR-2026-09-30-01
Figure    Before       After        Incremental
--------  -----------  -----------  -----------
Peak PFE  401,456,810  957,232,427  555,775,617
EPE        64,977,553  137,421,691   72,444,139
Peak EE   264,093,896  283,307,935            —
  a conservative proxy: each candidate a netting set of its own, uncollateralised, with SA-CCR's supervisory factor; the exact method is paths (the candidates' paths on the run added to their netting sets)
```

A candidate that is not a copy of a booked trade comes from a candidates file with the same terms; this one gives the same answer:

```json
[{"tradeId": "CANDIDATE-1", "label": "the unwind of MX-30001587", "nettingSet": "NS-ALDERSHOT-LDN",
  "paths": {"copyOf": "MX-30001587", "factor": -1},
  "assetClass": "Equity", "notional": 768495000, "maturityDate": "2031-10-20", "mtm": -9227785}]
```

```text
$ drishti.py exposure whatif CPTY:CP-ALDERSHOT --candidates unwind.json --method addon
what-if on CPTY:CP-ALDERSHOT  method addon  proxy  run XR-2026-09-30-01
Figure    Before       After        Incremental
--------  -----------  -----------  -----------
Peak PFE  401,456,810  957,232,427  555,775,617
EPE        64,977,553  137,421,691   72,444,139
Peak EE   264,093,896  283,307,935            —
  a conservative proxy: each candidate a netting set of its own, uncollateralised, with SA-CCR's supervisory factor; the exact method is paths (the candidates' paths on the run added to their netting sets)
```

Both methods are the server's exposure engine's, wherever exposure runs: there is nothing to configure for them (the engine's own
settings are in `config/engines/exposure.yaml`).

**What it means.** Unwinding the swap barely moves Aldershot's peak (−3,099,344) and its EPE (−615,288): inside its netting set the
other trades already offset most of its exposure, so taking it out removes little. The proxy cannot see that: it puts the candidate in a
netting set of its own, uncollateralised, sized by SA-CCR's supervisory factor on its notional, so an unwind *adds* 557.3 million. Use `addon` as a
conservative first answer for a trade with no paths on the run yet; `paths` is the answer.

**You should see** `exact` with −3,099,344 by paths, `proxy` with +555,775,617 by the addon.

**Further in the guide:** [section 7](EXPOSURE_GUIDE.md#7-pre-deal-what-if) (pre-deal, the two methods),
[section 19.5](EXPOSURE_GUIDE.md#195-the-exact-what-if-in-the-java-engine) (how the exact method computes).

### Step 8 · The official end-of-day results

**In the UI.** The chip *official 13:06* on the command line says the business date has its official record, captured when the date's
run was complete (at start, `on-start: true`, once the lake's connectors are up). Every netting set, counterparty, group and hierarchy
node of the date is captured at q 95%, collateral lagged, as the system (not as a viewer).

**From the command line** (abridged):

```text
$ drishti.py exposure official
{
  "businessDate": "2026-09-30",
  "resultVersion": 1,
  "computedAt": "2026-10-26T13:06:17.539118436Z",
  "contractVersion": "1.1",
  "runId": "XR-2026-09-30-01",
  "confidence": 0.95,
  "collateralModel": "lagged",
  "trades": "exposure/official/2026-09-30-trades-v1.jsonl",
  "scopes": {
    "NSET:NS-ALDERSHOT-FRA": {"ce": 0, "epe": 1832126, "eepe": 18357151, "peakEe": 19075328, "peakPfe95": 30534120, ...},
    ...
    "CPTY:CP-ALDERSHOT": {"ce": 220250163, "epe": 64977553, "eepe": 263701831, "peakPfe95": 401456810, "peakPfe99": 425829244,
                          "peakPfeDate": "2026-10-14", "eadImm": 369182563, "pfe95At1Y": 130105296, "pfe95At5Y": 52495669, ...},
    ...
  }
}
$ drishti.py exposure official --capture
{
  "businessDate": "2026-09-30",
  "status": "unchanged",
  "resultVersion": 1
}
$ drishti.py exposure retention        (abridged)
{
  "tradePathsDays": 20, "tradePathsMonthEndYears": 1, "setMatricesYears": 1, "setMatricesMonthEndYears": 7,
  "statisticsYears": 7, "tradeContributionsYears": 7,
  "dates": [{"businessDate": "2026-09-30", "monthEnd": true, "tradePaths": "keep", "setMatrices": "keep", "statistics": "keep", "tradeContributions": "keep"}],
  "tradePathsBeyond": []
}
```

The record holds 250 scopes on the test data: 74 netting sets, 23 counterparties, 22 groups, and the nodes of the market-risk pack's
three hierarchies, every one built from the exposure paths' promoted columns: 43 of MGMT (`DIVISION > DESK > TT_BOOK`), 45 of LEGAL
(`LEGAL_ENTITY > DESK > TT_BOOK`) and 43 of the limit letters (`LIMIT_LETTER > DESK`, `LL:LL~LL-0011` among them). It is also appended to the tables `risk-results/exposure-official` and `risk-results/exposure-official-cpty`
of the lake: Delta by default (`"published": "… (Delta version 0)"`), Iceberg with `drishti.ccr.exposure.official.format: iceberg`
([EXPOSURE_GUIDE.md section 20](EXPOSURE_GUIDE.md); [tutorial 16, Part E](../../../docs/tutorials/23-the-risk-lake-on-iceberg.md) for VaR's). A
second capture of the same run is `unchanged`; a new run of the date makes `resultVersion` 2. `--capture` is for administrators.

The settings (`kernel/drishti-server/src/main/resources/application.yaml`):

```yaml
drishti:
  ccr:
    exposure:
      official:
        enabled: ${DRISHTI_EXPOSURE_OFFICIAL:true}
        publish: true                # append to <root>/risk-results/exposure-official and exposure-official-cpty
        retention-years: 7
        on-start: true
```

**You should see** `resultVersion` 1 for 2026-09-30, CP-ALDERSHOT's official peak PFE 401,456,810 equal to step 3's, and the two
published tables in the lake.

**Further in the guide:** [section 20](EXPOSURE_GUIDE.md#20-official-end-of-day-results) (the official results),
[section 27](EXPOSURE_GUIDE.md#27-sizes-performance-and-retention) (retention),
[section 10](EXPOSURE_GUIDE.md#10-the-command-line) (every `drishti.py exposure` command).

### Next steps

- Read [EXPOSURE_GUIDE.md](EXPOSURE_GUIDE.md): the measures by hand, the explorer screen by screen, the scope grammar, the
  API ([section 11](EXPOSURE_GUIDE.md#11-the-api)), the data contract (Part II) and how a date is held in memory and on disk
  ([section 26](EXPOSURE_GUIDE.md#26-one-date-in-memory-and-the-hot-file)).
- Load your own simulator's run: the columns are in [EXPOSURE_GUIDE.md section 15](EXPOSURE_GUIDE.md#15-inputs-from-upstream-engines);
  send the data-load signal (tutorial 12) and the date is reloaded and captured officially.
- Compare with VaR: [the VaR tutorial, Part A](VAR_GUIDE.md#part-a--historical-var-from-the-bank-to-a-trade) walks the same way from the bank to a trade for market risk.

### If something goes wrong

| You see | Do |
|---|---|
| *no exposure paths for this netting set* (or `404 DRS-1001 no exposure paths for the netting set …`) | the run does not cover it: in the demo, CP-SUMMIT and CP-NORTHPLAINS have no paths; the tree marks them *no paths* |
| other numbers than these | you built the lake with `--as-of today` or `--exposure committed`; rebuild with `--as-of data` and the default `--exposure demo` |
| the `paths` what-if answers `400 DRS-5440` "the netting set … is not one the scope … covers whole" | `--set` names a netting set of another counterparty, or one the scope cuts | one of the scope's netting sets (`EXP CPTY:<id>` lists them), or leave `--set` out (a netting set of its own) |
| the `addon` what-if adds nothing | a `--candidates` entry without `assetClass`, `notional` or `maturityDate` (the addon is sized on them; `--like` fills them from the booked trade) |
| no *official* chip | the date's record is not taken yet: it is taken at start once the connectors are up, or by an administrator with `drishti.py exposure official --capture` |

## Counterparty credit risk pack

ISDA master agreements and CSAs, netting sets, exposure and PFE, CVA/XVA, SA-CCR, credit limits, collateral and margin calls.

**Extends:** `trading` · **Extended by:** none · **Kinds:** 8

Enable it with `DRISHTI_PACKS=counterparty-risk` (the packs it extends come with it; where they differ, the more specific wins).

### Finding things

Every kind has a mnemonic (see *Kinds*). Type it with an identifier, the start of one, or a search, then `<GO>`. Shown here for master agreements; the same works for every mnemonic.

| Command | Does |
|---|---|
| `AGR <id> <GO>` | Opens that master agreement. A bare identifier works too: its prefix (`AGR-…`) tells Drishti the kind. |
| `AGR <start of an id> <GO>` | A pick list: one match opens, several give a table with the kind's key fields. `*` is a wildcard, and case never matters. |
| `AGR <field>=<value> <GO>` | Lists by field value. Compare with `<` and `>`, combine with `and`, sort with `order by <field> desc`. |
| `AGR <GO>` | Lists every master agreement. |
| `FORM counterparty-risk <GO>` | The pack's search form: boxes for the key fields of each kind instead of a written search. |
| `CCR <GO>` | The pack's overview: its kinds, their mnemonics and how many documents each holds. |

### Where the data comes from

Each kind is read from the Delta Lake folder of its **data domain** (`data/delta/demo/<domain>/<kind>/`, partitioned by business date). Pick a date in the top bar to see that day; **Live** reads the streaming source first.

| Connector | Folder | Domain | Tables | Kinds |
|---|---|---|---|---|
| `legal-store` | `data/delta/demo/legal/` | Legal agreements: ISDA masters and credit support annexes | effective (a row when an entity changes) | `agreement`, `csa` |
| `credit-store` | `data/delta/demo/credit/` | Counterparty-credit results: exposure, CVA, SA-CCR, limits | snapshot (every business date) | `netting-set`, `credit-limit`, `cva` (the table `sa-ccr` beside them is read by the SA-CCR module) |
| `collateral-store` | `data/delta/demo/collateral/` | Collateral and margin: balances, calls | snapshot (every business date) | `collateral-balance`, [`margin-call`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#mc-margin-call-margin-call)) |

#### Exposure: the exposure engine

The pack's exposure profiles are computed, never stored: the server nets every trade's mark to market on every path of the upstream simulation run (`exposure-path`, one row per trade and grid date, the run's grid in `simulation-run`) per netting set, applies each CSA's collateral path by path (thresholds, minimum transfer amounts, independent amount, rounding, lagged by the margin period of risk) and reads EE, ENE, effective EE, PFE at 95% and 99%, EPE and EEPE for any scope: `EXP NSET:NS-ALDERSHOT-FRA <GO>`, `EXP CPTY:CP-ALDERSHOT <GO>` (its netting sets summed path by path), `EXP GROUP:GRP-ALDERSHOT <GO>`, `EXP LE:LE-NY <GO>`, `EXP TRD:<trade> <GO>` (a trade alone). The netting-set and counterparty pages show the engine's figures computed as they open. Each loaded date lives in a memory-mapped hot file under the data folder (`drishti.ccr.exposure`); the official end-of-day figures are published to `risk-results/exposure-official` and `exposure-official-cpty`. The explorer opens with `EXP <scope> <GO>` (the bank, a legal entity's counterparty board, a counterparty's netting sets, a set's collateral and trades, a trade alone and in its set, captures and compare, the pre-deal what-if, exact by the `paths` method or the `addon` proxy, both in the same engine). The API is `/api/v1/risk/exposure`; from the command line: `drishti.py exposure show CPTY:CP-ALDERSHOT`.

The exposure guide (`modules/banking/guides/EXPOSURE_GUIDE.md`) explains every number with worked examples, the explorer, scopes, collateral, captures, the what-if, entitlements, the CLI, the API and the settings; the exposure tutorial (`modules/banking/guides/EXPOSURE_GUIDE.md`) walks through it on the test data; the data contract is its Part II.

Load real data into each domain's folder, or point a domain at a database instead by overriding its connector in the site configuration. For a demonstration lake built from the generated samples, with the Python you run Drishti with (Windows `py -3.13`), run `python3 tools/packgen/banking/make_data.py --lake data/delta/demo`: it writes the history as JSON Lines rows (`data/build/lake-rows`), then loads them (generating and loading are separate steps, Data formats).

### Kinds

| Kind | Name | Mnemonic | Identifiers | Id field | What it is |
|---|---|---|---|---|---|
| `agreement` | Master agreement | `AGR` | `AGR-…` | `AGREEMENT_ID` | ISDA, GMRA or GMSLA master agreement with its key elections. |
| `csa` | Credit support annex | `CSA` | `CSA-…` | `CSA_ID` | Collateral terms: thresholds, minimum transfer, eligible collateral and haircuts. |
| `netting-set` | Netting set | `NSET` | `NS-…` | `NETTING_SET_ID` | Trades that net on close-out under one agreement and CSA, with exposure and collateral. |
| `credit-limit` | Credit limit | `LIM` | `LIM-…` | `LIMIT_ID` | PFE limit by tenor bucket for a counterparty, with utilisation. |
| `cva` | CVA / XVA | `CVA` | `CVA-…` | `RESULT_ID` | Credit, debit and funding valuation adjustments with sensitivities. |
| `collateral-balance` | Collateral balance | `COLL` | `COLL-…` | `BALANCE_ID` | Collateral held and posted under a CSA, by asset, after haircuts. |
| `margin-call` | Margin call | `MC` | `MC-…` | `CALL_ID` | A variation or initial margin call and its settlement status. |

#### Master agreement (`agreement`)

ISDA, GMRA or GMSLA master agreement with its key elections.

**Fields its Sutra reads:** `TYPE`, `COUNTERPARTY_NAME`, `GOVERNING_LAW`, `SIGNED`, `CLOSE_OUT_NETTING`, `ELECTIONS`.

**Links:** `COUNTERPARTY` → Counterparty (`counterparty`), `CSAS` → CSA (`csa`).

#### Credit support annex (`csa`)

Collateral terms: thresholds, minimum transfer, eligible collateral and haircuts.

**Fields its Sutra reads:** `MARGIN_TYPE`, `THRESHOLD_US`, `THRESHOLD_THEM`, `MTA`, `INDEPENDENT_AMOUNT`, `CSA_CURRENCY`, `FREQUENCY`, `MPOR_DAYS`, `LEGAL_ENTITY`, `ELIGIBLE`.

**Links:** `AGREEMENT` → Agreement (`agreement`), `COUNTERPARTY` → Counterparty (`counterparty`), `COLLATERAL_BALANCES` → Collateral (`collateral-balance`), `NETTING_SETS` → Netting set (`netting-set`).

#### Netting set (`netting-set`)

Trades that net on close-out under one agreement and CSA, with exposure and collateral.

**Fields its Sutra reads:** `TRADE_COUNT`, `NET_MTM`, `COLLATERAL`, `EXPOSURE_ENGINE`, `LIMIT`, `CVA`, `TRADES`, `BY_ASSET`.

**Links:** `COUNTERPARTY` → Counterparty (`counterparty`), `AGREEMENT` → Agreement (`agreement`), `CSA` → CSA (`csa`), `CREDIT_LIMIT` → Credit limit (`credit-limit`), `CVA_RESULT` → CVA (`cva`), `SACCR` → SA-CCR (`sa-ccr`), `COLLATERAL_BALANCE` → Collateral (`collateral-balance`).

#### Credit limit (`credit-limit`)

PFE limit by tenor bucket for a counterparty, with utilisation.

**Fields its Sutra reads:** `COUNTERPARTY_NAME`, `MEASURE`, `LIMIT`, `USED`, `UTILISATION`, `STATUS`, `BUCKETS`.

**Links:** `COUNTERPARTY` → Counterparty (`counterparty`).

#### CVA / XVA (`cva`)

Credit, debit and funding valuation adjustments with sensitivities.

**Fields its Sutra reads:** `CVA`, `DVA`, `FVA`, `KVA`, `CS01`, `COMPONENTS`, `SENSITIVITIES`.

**Links:** `NETTING_SET` → Netting set (`netting-set`), `CREDIT_CURVE` → Counterparty curve (`credit-curve` (contract)).

#### SA-CCR exposure (`sa-ccr`)

Regulatory EAD: replacement cost, PFE add-ons by asset class, multiplier.

**Fields its Sutra reads:** `REPLACEMENT_COST`, `ADD_ON`, `MULTIPLIER`, `EAD`, `RWA`, `ADD_ONS`, `HEDGING_SETS`.

**Links:** `NETTING_SET` → Netting set (`netting-set`).

#### Collateral balance (`collateral-balance`)

Collateral held and posted under a CSA, by asset, after haircuts.

**Fields its Sutra reads:** `HELD`, `POSTED`, `NET`, `AS_OF`, `POSITIONS`.

**Links:** `CSA` → CSA (`csa`), `NETTING_SET` → Netting set (`netting-set`).

#### Margin call (`margin-call`)

A variation or initial margin call and its settlement status.

**Fields its Sutra reads:** `CALL_DATE`, `MARGIN_TYPE`, `DIRECTION`, `AMOUNT`, `STATUS`, `DISPUTE_AMOUNT`, `EVENTS`.

**Links:** `NETTING_SET` → Netting set (`netting-set`), `CSA` → CSA (`csa`).

### Who can see it

Role `credit-risk`: kinds `*`, raw JSON.

### F8 impact

Amounts at stake: `netting-set` by `$.NET_MTM`, `credit-limit` by `$.LIMIT`. Dependents roll up through `NETTING_SET`, `CREDIT_LIMIT`.

### Data retrieval

Every kind's data contract and example, where its data comes from (an external source and its feed, a generator, or a Drishti engine), how it reaches the lake and how to check it are generated into the pack's README: [*Data contracts*](../packs/counterparty-risk/README.md#data-contracts) and [*Data retrieval*](../packs/counterparty-risk/README.md#data-retrieval).
