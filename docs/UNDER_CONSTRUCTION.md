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

# Under construction: what the Banking module does not do yet

One page for every function the guides describe as not built. Everything else the guides describe is built; a guide names an item here
only to say where the boundary is. Each line says what is missing and which guide holds the surrounding design.

## Exposure ([EXPOSURE_GUIDE.md](../modules/banking/guides/EXPOSURE_GUIDE.md))

- **Sharding across Drishti\*net**: the exposure engine runs on one node; counterparties in contiguous ranges aligned to groups, two replicas and a group summed by the coordinator are not built.
- **Fan-out of the date load across nodes** (the V and E matrices built per node over its range of netting sets).
- **Pruning of trade-path reads by `NETTING_SET` statistics**: the trade-path read streams the date's whole `exposure-path` table.
- **Stressed runs, custom quantile methods and path analytics**.
- **Several runs on one date** (a `STRESSED` calibration for `EAD_IMM_STRESSED`, a `REAL_WORLD` and a `RISK_NEUTRAL` run side by side): the newest complete run answers every measure.
- **Path cash flows** (`CASHFLOW`): not read.
- **`upstreamRef` candidates**: a what-if candidate cannot name paths held by an upstream service; its paths come with the request.
- **The restricted (wall-crossed) list**: access is by counterparty, group or legal entity at `trades`, `aggregate` or `none`.
- **Pre-deal limits other than the credit limit**: SA-CCR's incremental EAD, soft and hard limits, warnings and the maximum size.
- **Limit and CVA engines**: credit limits and CVA are read as stored; the exposure paths are the input they will read, with wrong-way risk.
- **Collateral detail**: the eligibility schedule (a haircut per asset), initial margin models, segregation and disputes are not read; today's holdings after haircut and the initial margin held come from the balance.
- **The counterparty credit risk cube**: allocated exposure, the GLEIF group roll-up, limits by tenor with headroom and pre-deal pricing on paths.

## FRTB standardised approach ([FRTB_SA_GUIDE.md](../modules/banking/guides/FRTB_SA_GUIDE.md))

- **The consistency check of sensitivities against VaR** (first-order P&L of each scenario against the position's scenario P&L, a correlation per desk on the data-trust card).
- **The bank's own limit grids** (a DV01 ladder per currency that sensitivity limits name).
- **Official FRTB-SA captures** per filer and date.
- **Other regimes** (OSFI CAR chapter 9, EU CRR3): no parameter files beyond the Basel MAR21 to MAR23 copy.

## SIMM ([SIMM_GUIDE.md](../modules/banking/guides/SIMM_GUIDE.md))

- **Contributions and incremental IM**: the marginal IM of each trade and of a candidate trade.
- **Regime eligibility per trade**: cleared and schedule-IM trades are not told apart on the trade master; a schedule-IM netting set is refused as a whole.
- **The CRIF export** of a netting set and the line-level comparison with the counterparty's CRIF (the comparison by risk class is built).
- **CSA SIMM terms in the `csa` contract**: they are read when the records carry them.
- **Equity repo, SIMM-only vertices (`2w`, `1m`) as their own factors and credit look-through of indices.**
- **The official SIMM capture** (a daily `simm-result` per netting set).

## Regulatory VaR reporting ([REGULATORY_VAR_REPORTING.md](../modules/banking/guides/REGULATORY_VAR_REPORTING.md))

- **Capital totals and RWA** for the US market-risk rule and FFIEC 102 (VaR and stressed VaR terms, specific risk add-ons, incremental risk, comprehensive risk, de minimis), needing the capital inputs (`capital-input`).
- **Report definitions** for Pillar 3 MR1 and MR2, BCAR 90.010 (A, B and C), FFIEC 102, FR Y-9C item 27 and the §217.212 disclosure, and the agencies' electronic formats.
- **FRTB internal models**: ES with liquidity horizons, stressed calibration, the P&L attribution test, RFET, NMRF and SES, and the IMA default risk charge.
- **Hypothetical P&L derived from base PVs**, with the trade cash flows (`trade-cash-flow`).
- **The finance P&L reconciliation** before a backtest is filed (`finance-pnl`).
- **VaR by risk type from a mapping** (`risk-type-map`) or from per-risk-class P&L vectors; today by hierarchy.
- **Volcker metrics** other than VaR and VaR limits: positions, P&L attribution, transaction volumes and desk information, needing `volcker-trade`, `regulatory-desk`, a limit catalogue and P&L explain per desk.
- **Full 10-day revaluation VaR**: the square-root-of-time scaling and the overlapping sum are built.
- **ES backtests** (Acerbi-Székely) and OSFI's rule that a day without P&L or VaR counts as an exception.

## VaR ([VAR_GUIDE.md](../modules/banking/guides/VAR_GUIDE.md))

- **Delta-gamma-vega VaR on request** (sensitivities times factor shocks beside full revaluation, by risk class and position).
- **Statistical factor VaR on request** (drivers estimated from scenario P&L, labelled a statistical estimation).
- **Age-weighted and filtered methods**, unsmoothed single-scenario components as a choice, and stressed VaR over an `SVAR-250` set.
- **What-if pricing** of amended or new trades over the scenarios (through QLRisk when its API is stable, or QuantLib-Java), and intraday recomputes from write-backs with per-event impacts; the intraday updates from files and Kafka are built.
- **Shapley attribution** in Why it moved (`method=shapley` answers 400).
- **Cube cells** on secondary dimensions, rule portfolio vectors, an intraday overlay of deltas and the overnight precomputation of every node.
- **The lake layout at bank scale**: the sort by hierarchy, the partition by scenario set, file and row-group sizes, `BYTE_STREAM_SPLIT` and ZSTD.
- **The batch's due time and completeness rule**, and the load checks of a `TRADE_ID` live in the trade master and a `TT_BOOK` in exactly one leaf of each hierarchy.
- **A float64 hot file** as a setting, for banks that want the rows in full precision.
- **Sharding of the stress set** and stressed VaR in other reporting currencies; the BI model of the official records does not read `SVAR` and `SES` yet.
- **A risk-position grouping for viewing**, the common risk lake for every risk pack, and the scope words `GROUP:` and `NSET:`.
- **The full 1 M x 50 benchmark on a real server**: the 2.3M-position figures are extrapolated.
- **Playgrounds for the remaining metrics**: exposure (EE, EPE, PFE), SA-CCR, FVA, CVA, BA-CVA and SA-CVA, FRTB IMA, MVA and KVA.
- **A hypothetical P&L per position and date** (a `pnl-hypothetical` kind); a node's backtest reads its official `HYPO_PNL`, any other scope replays its members.
- **A per-risk-class P&L split** (`PNL_BY_RISK_CLASS`: IR, FX, CR, EQ, CO vectors adding up to `PNL`).
- **Full revaluation at 10 days**: a third 10-day method (`full`) reading a 10-day P&L vector or 10-day scenario PVs priced by the source (`HORIZON: 10D`).
- **Accelerated sums**: memory-mapped access through `MemorySegment`, SIMD sums and BLAS for many scopes at once, each bit-exact or within a stated tolerance of the plain-Java path.
- **Carrying a position's standalone VaR across intraday snapshots** for positions a batch did not touch.
- **Partial standalone sums per shard owner**: each owner returning its shard's Σ standalone VaR over the scope's positions from its own cache.
- **The Oversight, CRO and CIO lenses and the market risk cube lens**: why VaR moved, breaches and escalation, the committee pack (OVERSIGHT_LENS.md).
