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
# Bank data: what a bank sends each day and how it is loaded (trade products, market data, source systems)

This guide is everything about the data a bank brings to Drishti and what the banking, trading and market-data modules do with it.
Every figure in it is made up; your files stay on your machine and are never committed. How a bank's own extracts are turned into
the contract kinds is the bank's own loader, not shipped here ([Bring your extract](BRING_YOUR_EXTRACT.md) says what it has to do); the kinds themselves are in [the banking data model](#the-banking-data-model)
and each kind's page under `modules/banking/docs/bring-your-data/`.

**Contents**

- **Trading**: [the trading pack](#trading-pack) (its commands, kinds and contracts are generated into its README),
  [the trading products](#trading-products) by asset class, [the trading module](#8-the-trading-module) and [source systems](#source-systems) (Endur, Calypso, Murex, WSS, SwapOne, ICI)
- **Market data**: [the market-data pack](#market-data-pack) and [the market-data catalogue](#market-data-catalogue)
- **Reference data**: [the core pack](#core-pack) and [the banking data model](#the-banking-data-model)

## Trading pack

The pack's commands, connectors, kinds, roles and data contracts are generated into [its README](../../trading_systems/packs/trading/README.md) and its [contract page](../../trading_systems/docs/contracts/packs/trading.md); nothing is copied here: [data contracts](../../trading_systems/packs/trading/README.md#data-contracts), [data retrieval](../../trading_systems/packs/trading/README.md#data-retrieval). The next section lists its products.

## Trading products

<!-- trading-products:begin -->

The trading pack covers **125 products** in ten asset classes. Each has its own Sutra, matched on the trade's `PRODUCT_TYPE`, laid out as a deal screen (ticket, legs side by side with their flows and resets, events, payments); Calypso and Murex book them. The table says what each product is in the model the samples were generated from: its terms, schedule, the market data it is valued with and its risk measures (the valuation is market-risk's trade valuation, `TVAL`). `TRD PRODUCT_TYPE=<product type> <GO>` lists the trades in one product.

| Asset class | Products |
|---|---|
| Rates | 26 |
| FX | 14 |
| Credit | 12 |
| Equity | 22 |
| Commodity | 15 |
| Inflation | 6 |
| Fixed income | 13 |
| Money market | 5 |
| Securities financing | 7 |
| Structured | 5 |

### Rates

| Product | PRODUCT_TYPE | Family | Schedule | Market data | Risk |
|---|---|---|---|---|---|
| Interest rate swap (fixed/float) | `IRS_FIXFLOAT` | swap | cashflows | `ir-curve` (contract), `ir-curve`, `rate-fixing` (contract) | DV01 |
| Overnight index swap | `OIS` | swap | cashflows | `ir-curve`, `rate-fixing` | DV01 |
| Basis swap (float/float) | `BASIS_SWAP` | swap | cashflows | `ir-curve`, `ir-curve`, `ir-curve` | DV01 |
| Cross-currency swap (non-MtM) | `XCCY_SWAP` | swap | cashflows | `ir-curve`, `ir-curve`, `ir-curve`, `fx-spot` (contract) | DV01, FX delta |
| Cross-currency swap (MtM resetting) | `XCCY_SWAP_MTM` | swap | cashflows | `ir-curve`, `ir-curve`, `ir-curve`, `fx-spot` | DV01, FX delta |
| Zero-coupon swap | `ZC_SWAP` | swap | cashflows | `ir-curve`, `ir-curve` | DV01 |
| Amortising swap | `AMORT_SWAP` | swap | amortization | `ir-curve`, `ir-curve` | DV01 |
| Accreting swap | `ACCRETING_SWAP` | swap | amortization | `ir-curve`, `ir-curve` | DV01 |
| Forward-starting swap | `FWD_START_SWAP` | swap | cashflows | `ir-curve`, `ir-curve` | DV01 |
| Constant maturity swap | `CMS_SWAP` | swap | cashflows | `ir-curve`, `ir-curve`, `ir-vol-cube` (contract) | DV01, Vega |
| Forward rate agreement | `FRA` | linear | fixings | `ir-curve`, `ir-curve` | DV01 |
| Short-term interest rate future | `STIR_FUTURE` | future | — | `ir-curve` | DV01 |
| Government bond future | `BOND_FUTURE` | future | — | `ir-curve`, `bond` (contract), `repo-curve` (contract) | DV01 |
| Interest rate cap | `CAP` | option | fixings | `ir-curve`, `ir-curve`, `cap-vol-surface` (contract) | DV01, Vega |
| Interest rate floor | `FLOOR` | option | fixings | `ir-curve`, `ir-curve`, `cap-vol-surface` | DV01, Vega |
| Interest rate collar | `COLLAR` | option | fixings | `ir-curve`, `ir-curve`, `cap-vol-surface` | DV01, Vega |
| European swaption | `SWAPTION_EUR` | option | — | `ir-curve`, `ir-curve`, `ir-vol-cube` | DV01, Vega |
| Bermudan swaption | `SWAPTION_BERM` | option | exercise | `ir-curve`, `ir-curve`, `ir-vol-cube` | DV01, Vega |
| American swaption | `SWAPTION_AMER` | option | — | `ir-curve`, `ir-curve`, `ir-vol-cube` | DV01, Vega |
| CMS cap / floor | `CMS_CAP` | option | fixings | `ir-curve`, `ir-curve`, `ir-vol-cube` | DV01, Vega |
| CMS spread option | `CMS_SPREAD_OPT` | option | fixings | `ir-curve`, `ir-curve`, `ir-vol-cube`, `correlation-matrix` (contract) | DV01, Vega |
| STIR future option | `STIR_FUT_OPT` | option | — | `ir-curve`, `cap-vol-surface` | DV01, Vega |
| Callable swap | `CALLABLE_SWAP` | exotic | exercise | `ir-curve`, `ir-curve`, `ir-vol-cube` | DV01, Vega |
| Range accrual swap | `RANGE_ACCRUAL_SWAP` | exotic | observations | `ir-curve`, `ir-curve`, `ir-vol-cube` | DV01, Vega |
| Snowball swap | `SNOWBALL_SWAP` | exotic | observations | `ir-curve`, `ir-curve`, `ir-vol-cube` | DV01, Vega |
| Target redemption note (rates) | `TARN_RATES` | exotic | observations | `ir-curve`, `ir-curve`, `ir-vol-cube` | DV01, Vega |

**Interest rate swap (fixed/float)** (`IRS_FIXFLOAT`): Exchanges fixed for floating RFR-compounded payments. Terms: `fixedRate` (Fixed rate), `payFrequency` (Pay frequency), `dayCount` (Day count), `businessDay` (Business day).

**Overnight index swap** (`OIS`): Fixed against compounded overnight RFR. Terms: `fixedRate` (Fixed rate), `payFrequency` (Pay frequency), `dayCount` (Day count), `businessDay` (Business day).

**Basis swap (float/float)** (`BASIS_SWAP`): Two floating legs on different indices plus a spread. Terms: `spread` (Spread), `index1` (Leg 1 index), `index2` (Leg 2 index).

**Cross-currency swap (non-MtM)** (`XCCY_SWAP`): Exchanges principal and interest in two currencies. Terms: `otherCurrency` (Other currency), `fxRateAtStart` (FX at start), `xccyBasis` (Cross-currency basis).

**Cross-currency swap (MtM resetting)** (`XCCY_SWAP_MTM`): Notional on one leg resets to the prevailing FX rate each period. Terms: `otherCurrency` (Other currency), `resetFrequency` (Notional reset), `xccyBasis` (Cross-currency basis).

**Zero-coupon swap** (`ZC_SWAP`): Single fixed payment at maturity against compounded floating. Terms: `zeroRate` (Zero rate), `compounding` (Compounding).

**Amortising swap** (`AMORT_SWAP`): Notional amortises on a schedule, typically matching a loan. Terms: `fixedRate` (Fixed rate), `payFrequency` (Pay frequency), `dayCount` (Day count), `businessDay` (Business day), `amortisation` (Amortisation).

**Accreting swap** (`ACCRETING_SWAP`): Notional grows over time, e.g. for construction finance. Terms: `fixedRate` (Fixed rate), `payFrequency` (Pay frequency), `dayCount` (Day count), `businessDay` (Business day), `accretionRate` (Accretion).

**Forward-starting swap** (`FWD_START_SWAP`): Swap whose accrual starts at a future date. Terms: `fixedRate` (Fixed rate), `payFrequency` (Pay frequency), `dayCount` (Day count), `businessDay` (Business day), `forwardStart` (Forward start).

**Constant maturity swap** (`CMS_SWAP`): Floating leg pays a swap rate of fixed tenor, needing convexity adjustment. Terms: `cmsTenor` (CMS tenor), `spread` (Spread).

**Forward rate agreement** (`FRA`): Cash-settled agreement on a future period's rate. Terms: `fraRate` (FRA rate), `startPeriod` (Period), `fixingDate` (Fixing date).

**Short-term interest rate future** (`STIR_FUTURE`): Exchange-traded future on a 3-month RFR period (e.g. SR3). Terms: `contract` (Contract), `lots` (Lots), `tradePrice` (Trade price).

**Government bond future** (`BOND_FUTURE`): Future on a basket of deliverable government bonds. Terms: `contract` (Contract), `lots` (Lots), `ctd` (Cheapest to deliver), `conversionFactor` (Conversion factor).

**Interest rate cap** (`CAP`): Series of caplets paying when the floating rate exceeds the strike. Terms: `strike` (Strike), `capFrequency` (Caplet frequency), `premium` (Premium).

**Interest rate floor** (`FLOOR`): Series of floorlets paying when the floating rate is below the strike. Terms: `strike` (Strike), `floorFrequency` (Floorlet frequency), `premium` (Premium).

**Interest rate collar** (`COLLAR`): Long cap and short floor, usually zero-cost. Terms: `capStrike` (Cap strike), `floorStrike` (Floor strike).

**European swaption** (`SWAPTION_EUR`): Option to enter a swap at a fixed rate on one date. Terms: `payerReceiver` (Payer / receiver), `strike` (Strike), `expiryDate` (Expiry), `underlyingTenor` (Swap tenor), `settlement` (Settlement), `premium` (Premium).

**Bermudan swaption** (`SWAPTION_BERM`): Swaption exercisable on several dates. Terms: `payerReceiver` (Payer / receiver), `strike` (Strike), `firstExercise` (First exercise), `exerciseFrequency` (Exercise frequency).

**American swaption** (`SWAPTION_AMER`): Swaption exercisable at any time before expiry. Terms: `payerReceiver` (Payer / receiver), `strike` (Strike), `expiryDate` (Expiry).

**CMS cap / floor** (`CMS_CAP`): Caps or floors on a constant-maturity swap rate. Terms: `cmsTenor` (CMS tenor), `strike` (Strike), `capFloor` (Cap / floor).

**CMS spread option** (`CMS_SPREAD_OPT`): Option on the spread between two CMS rates (e.g. 10Y–2Y). Terms: `longTenor` (Long tenor), `shortTenor` (Short tenor), `strike` (Strike).

**STIR future option** (`STIR_FUT_OPT`): Listed option on a short-term interest rate future. Terms: `contract` (Contract), `lots` (Lots), `premiumTicks` (Premium (ticks)).

**Callable swap** (`CALLABLE_SWAP`): Swap one party may cancel on call dates. Terms: `fixedRate` (Fixed rate), `payFrequency` (Pay frequency), `dayCount` (Day count), `businessDay` (Business day), `callable` (Callable by), `firstCall` (First call).

**Range accrual swap** (`RANGE_ACCRUAL_SWAP`): Coupon accrues only on days the index is inside a range. Terms: `lowerBound` (Lower bound), `upperBound` (Upper bound), `accrualRate` (Accrual rate).

**Snowball swap** (`SNOWBALL_SWAP`): Each coupon depends on the previous one plus a spread minus the index. Terms: `initialCoupon` (Initial coupon), `snowballSpread` (Spread).

**Target redemption note (rates)** (`TARN_RATES`): Terminates once cumulative coupons reach a target. Terms: `target` (Target coupon), `couponFormula` (Coupon).

### FX

| Product | PRODUCT_TYPE | Family | Schedule | Market data | Risk |
|---|---|---|---|---|---|
| FX spot | `FX_SPOT` | linear | — | `fx-spot` | FX delta |
| FX forward | `FX_FORWARD` | linear | — | `fx-spot`, `fx-forward-curve` (contract), `ir-curve` | FX delta, DV01 |
| Non-deliverable forward | `FX_NDF` | linear | — | `fx-spot`, `fx-forward-curve`, `ir-curve` | FX delta |
| FX swap | `FX_SWAP` | swap | cashflows | `fx-spot`, `fx-forward-curve`, `ir-curve` | FX delta, DV01 |
| FX vanilla option | `FX_OPTION` | option | — | `fx-spot`, `fx-forward-curve`, `fx-vol-surface` (contract) | FX delta, Vega, Gamma |
| FX digital option | `FX_DIGITAL` | option | — | `fx-spot`, `fx-vol-surface` | FX delta, Vega |
| FX barrier option | `FX_BARRIER` | exotic | observations | `fx-spot`, `fx-vol-surface` | FX delta, Vega, Gamma |
| FX double-barrier option | `FX_DOUBLE_BARRIER` | exotic | observations | `fx-spot`, `fx-vol-surface` | FX delta, Vega |
| FX one-touch / no-touch | `FX_TOUCH` | exotic | observations | `fx-spot`, `fx-vol-surface` | FX delta, Vega |
| FX average-rate option | `FX_ASIAN` | exotic | observations | `fx-spot`, `fx-vol-surface` | FX delta, Vega |
| FX target redemption forward | `FX_TARF` | exotic | observations | `fx-spot`, `fx-vol-surface` | FX delta, Vega |
| FX accumulator | `FX_ACCUMULATOR` | exotic | observations | `fx-spot`, `fx-vol-surface` | FX delta, Vega |
| FX variance swap | `FX_VARIANCE_SWAP` | exotic | observations | `fx-spot`, `fx-vol-surface` | Vega |
| Quanto option | `FX_QUANTO` | exotic | — | `fx-spot`, `fx-vol-surface`, `correlation-matrix` | FX delta, Vega |

**FX spot** (`FX_SPOT`): Exchange of two currencies at T+2. Terms: `rate` (Rate), `valueDate` (Value date).

**FX forward** (`FX_FORWARD`): Exchange at an agreed rate on a future date. Terms: `rate` (Forward rate), `valueDate` (Value date), `forwardPoints` (Forward points).

**Non-deliverable forward** (`FX_NDF`): Cash-settled forward in USD on a restricted currency. Terms: `rate` (Forward rate), `fixingDate` (Fixing date), `fixingSource` (Fixing source).

**FX swap** (`FX_SWAP`): Spot or near leg reversed on a far date. Terms: `nearRate` (Near rate), `farRate` (Far rate), `swapPoints` (Swap points).

**FX vanilla option** (`FX_OPTION`): Right to exchange at a strike on expiry. Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `premium` (Premium), `strike` (Strike), `deltaAtTrade` (Delta at trade).

**FX digital option** (`FX_DIGITAL`): Fixed payout if the rate is beyond the strike at expiry. Terms: `optionType` (Type), `strike` (Strike), `payout` (Payout), `expiryDate` (Expiry).

**FX barrier option** (`FX_BARRIER`): Vanilla option knocked in or out when a barrier trades. Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `premium` (Premium), `strike` (Strike), `barrierType` (Barrier), `barrier` (Barrier level), `rebate` (Rebate).

**FX double-barrier option** (`FX_DOUBLE_BARRIER`): Knocked out if either of two barriers trades. Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `premium` (Premium), `strike` (Strike), `lowerBarrier` (Lower barrier), `upperBarrier` (Upper barrier).

**FX one-touch / no-touch** (`FX_TOUCH`): Pays if the barrier is (or is not) touched before expiry. Terms: `touchType` (Type), `barrier` (Barrier), `payout` (Payout), `expiryDate` (Expiry).

**FX average-rate option** (`FX_ASIAN`): Payoff on the average rate over fixings. Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `premium` (Premium), `strike` (Strike), `averaging` (Averaging).

**FX target redemption forward** (`FX_TARF`): Series of leveraged forwards ending when a profit target is hit. Terms: `strike` (Strike), `target` (Target (pips)), `leverage` (Leverage).

**FX accumulator** (`FX_ACCUMULATOR`): Buys (or sells) daily at a discount until knock-out. Terms: `strike` (Strike), `knockOut` (Knock-out), `dailyAmount` (Daily amount).

**FX variance swap** (`FX_VARIANCE_SWAP`): Exchanges realised against strike variance of an FX rate. Terms: `varianceStrike` (Variance strike (vol pts)), `vegaNotional` (Vega notional).

**Quanto option** (`FX_QUANTO`): Option on a foreign underlying paid in domestic currency at a fixed rate. Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `premium` (Premium), `strike` (Strike), `quantoRate` (Quanto rate).

### Credit

| Product | PRODUCT_TYPE | Family | Schedule | Market data | Risk |
|---|---|---|---|---|---|
| Single-name CDS | `CDS_SINGLE` | cds | cashflows | `credit-curve` (contract), `ir-curve` | CS01, Jump to default |
| CDS index (CDX / iTraxx) | `CDS_INDEX` | cds | cashflows | `credit-curve`, `ir-curve` | CS01, Jump to default |
| Index tranche | `CDS_TRANCHE` | cds | cashflows | `credit-curve`, `ir-curve`, `correlation-matrix` | CS01, Jump to default |
| CDS index option | `CDS_SWAPTION` | option | — | `credit-curve`, `ir-curve` | CS01, Vega |
| First-to-default basket | `FIRST_TO_DEFAULT` | cds | constituents | `credit-curve`, `ir-curve`, `correlation-matrix` | CS01, Jump to default |
| Total return swap on a bond | `TRS_BOND` | swap | cashflows | `bond`, `ir-curve`, `repo-curve` | CS01, DV01 |
| Total return swap on a loan index | `TRS_LOAN_INDEX` | swap | cashflows | `ir-curve`, `ir-curve` | CS01 |
| Credit-linked note | `CLN` | note | coupons | `credit-curve`, `ir-curve` | CS01, Jump to default, DV01 |
| Term loan | `TERM_LOAN` | loan | amortization | `ir-curve`, `ir-curve`, `credit-curve` | CS01, DV01 |
| Revolving credit facility | `REVOLVER` | loan | — | `ir-curve`, `ir-curve`, `credit-curve` | CS01 |
| Credit spread option | `CREDIT_SPREAD_OPT` | option | — | `bond`, `credit-curve`, `ir-curve` | CS01, Vega |
| Unfunded risk participation | `RISK_PARTICIPATION` | cds | — | `credit-curve`, `ir-curve` | CS01, Jump to default |

**Single-name CDS** (`CDS_SINGLE`): Protection on one reference entity against a running coupon. Terms: `protection` (Protection), `coupon` (Coupon), `seniority` (Seniority), `docClause` (Doc clause), `upfront` (Upfront).

**CDS index (CDX / iTraxx)** (`CDS_INDEX`): Protection on a standard index of names. Terms: `protection` (Protection), `index` (Index), `coupon` (Coupon), `version` (Version).

**Index tranche** (`CDS_TRANCHE`): Protection on a slice of index losses between attachment points. Terms: `index` (Index), `attachment` (Attachment), `detachment` (Detachment), `protection` (Protection).

**CDS index option** (`CDS_SWAPTION`): Option to buy (payer) or sell (receiver) index protection. Terms: `payerReceiver` (Payer / receiver), `strikeSpread` (Strike spread), `expiryDate` (Expiry).

**First-to-default basket** (`FIRST_TO_DEFAULT`): Pays on the first default among a small basket of names. Terms: `basketSize` (Names), `spread` (Spread).

**Total return swap on a bond** (`TRS_BOND`): Pays the bond's total return against funding. Terms: `fundingSpread` (Funding spread), `resetFrequency` (Reset).

**Total return swap on a loan index** (`TRS_LOAN_INDEX`): Total return of a leveraged-loan index against SOFR. Terms: `index` (Index), `fundingSpread` (Funding spread).

**Credit-linked note** (`CLN`): Note whose principal is reduced by a credit event on a reference entity. Terms: `coupon` (Coupon), `issuePrice` (Issue price).

**Term loan** (`TERM_LOAN`): Drawn loan amortising or bullet, floating over SOFR. Terms: `margin` (Margin), `facilityType` (Facility), `amortisation` (Amortisation).

**Revolving credit facility** (`REVOLVER`): Committed facility drawn and repaid at will. Terms: `commitment` (Commitment), `drawn` (Drawn), `commitmentFee` (Commitment fee), `margin` (Margin).

**Credit spread option** (`CREDIT_SPREAD_OPT`): Option on a bond's spread over its benchmark. Terms: `strikeSpread` (Strike spread), `optionType` (Type), `expiryDate` (Expiry).

**Unfunded risk participation** (`RISK_PARTICIPATION`): Takes a share of the default risk on a loan for a fee. Terms: `participation` (Participation), `fee` (Fee).

### Equity

| Product | PRODUCT_TYPE | Family | Schedule | Market data | Risk |
|---|---|---|---|---|---|
| Equity position | `EQ_CASH` | position | — | `equity` (contract), `dividend-curve` (contract) | Delta |
| Equity forward | `EQ_FORWARD` | linear | — | `equity`, `dividend-curve`, `ir-curve` | Delta |
| Single-stock future | `EQ_FUTURE_SINGLE` | future | — | `equity`, `dividend-curve` | Delta |
| Equity index future | `EQ_INDEX_FUTURE` | future | — | `equity-index` (contract), `dividend-curve` | Delta |
| Listed equity option | `EQ_OPTION_LISTED` | option | — | `equity`, `equity-vol-surface` (contract), `dividend-curve` | Delta, Gamma, Vega, Theta |
| OTC equity option | `EQ_OPTION_OTC` | option | — | `equity`, `equity-vol-surface`, `dividend-curve`, `ir-curve` | Delta, Gamma, Vega, Theta |
| Index option | `EQ_INDEX_OPTION` | option | — | `equity-index`, `equity-vol-surface` | Delta, Gamma, Vega, Theta |
| Equity barrier option | `EQ_BARRIER` | exotic | observations | `equity`, `equity-vol-surface`, `dividend-curve` | Delta, Gamma, Vega |
| Equity Asian option | `EQ_ASIAN` | exotic | observations | `equity`, `equity-vol-surface`, `dividend-curve` | Delta, Vega |
| Equity digital option | `EQ_DIGITAL` | option | — | `equity`, `equity-vol-surface`, `dividend-curve` | Delta, Vega |
| Cliquet (ratchet) | `EQ_CLIQUET` | exotic | observations | `equity-index`, `equity-vol-surface` | Delta, Vega |
| Autocallable note | `AUTOCALLABLE` | exotic | observations | `equity-index`, `equity-vol-surface`, `correlation-matrix` | Delta, Vega, Gamma |
| Reverse convertible | `REVERSE_CONVERTIBLE` | note | coupons | `equity`, `equity-vol-surface`, `dividend-curve` | Delta, Vega |
| Variance swap | `EQ_VARIANCE_SWAP` | exotic | observations | `equity-index`, `equity-vol-surface` | Vega |
| Volatility swap | `EQ_VOL_SWAP` | exotic | observations | `equity-index`, `equity-vol-surface` | Vega |
| Dividend swap | `DIVIDEND_SWAP` | swap | — | `equity-index`, `dividend-curve` | Delta |
| Equity total return swap | `EQ_TRS` | swap | cashflows | `equity`, `dividend-curve`, `ir-curve` | Delta, DV01 |
| Portfolio (basket) swap | `PORTFOLIO_SWAP` | swap | constituents | `equity-index`, `dividend-curve`, `ir-curve` | Delta, DV01 |
| Contract for difference | `CFD` | linear | — | `equity`, `dividend-curve` | Delta |
| Equity warrant | `WARRANT` | option | — | `equity`, `equity-vol-surface` | Delta, Vega |
| Convertible bond | `CONVERTIBLE_BOND` | bond | coupons | `equity`, `equity-vol-surface`, `credit-curve`, `ir-curve` | Delta, CS01, Vega |
| Basket option | `EQ_BASKET_OPTION` | exotic | constituents | `equity-index`, `equity-vol-surface`, `correlation-matrix` | Delta, Vega |

**Equity position** (`EQ_CASH`): Long or short shares in a listed stock. Terms: `quantity` (Quantity), `averagePrice` (Average price).

**Equity forward** (`EQ_FORWARD`): Buy or sell shares at a fixed price on a future date. Terms: `forwardPrice` (Forward price), `quantity` (Quantity), `settlementDate` (Settlement).

**Single-stock future** (`EQ_FUTURE_SINGLE`): Exchange-traded future on one stock. Terms: `contract` (Contract), `lots` (Lots).

**Equity index future** (`EQ_INDEX_FUTURE`): Exchange-traded future on an equity index (ES, NQ, FESX…). Terms: `contract` (Contract), `lots` (Lots), `tradePrice` (Trade price).

**Listed equity option** (`EQ_OPTION_LISTED`): Exchange-traded option on a stock. Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `strike` (Strike), `lots` (Contracts).

**OTC equity option** (`EQ_OPTION_OTC`): Bilateral option on a stock. Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `strike` (Strike), `quantity` (Quantity).

**Index option** (`EQ_INDEX_OPTION`): Option on an equity index (SPX, SX5E, NKY…). Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `strike` (Strike), `contracts` (Contracts).

**Equity barrier option** (`EQ_BARRIER`): Option activated or extinguished at a barrier. Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `strike` (Strike), `barrierType` (Barrier), `barrier` (Barrier level).

**Equity Asian option** (`EQ_ASIAN`): Payoff on the average of observed prices. Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `strike` (Strike), `averaging` (Averaging).

**Equity digital option** (`EQ_DIGITAL`): Fixed payout if the stock finishes beyond the strike. Terms: `optionType` (Type), `strike` (Strike), `payout` (Payout), `expiryDate` (Expiry).

**Cliquet (ratchet)** (`EQ_CLIQUET`): Sum of capped and floored periodic returns. Terms: `localCap` (Local cap), `localFloor` (Local floor), `globalFloor` (Global floor).

**Autocallable note** (`AUTOCALLABLE`): Redeems early when the underlier is above a trigger on an observation date. Terms: `autocallTrigger` (Autocall trigger), `couponRate` (Coupon), `knockInBarrier` (Knock-in barrier), `memory` (Memory coupon).

**Reverse convertible** (`REVERSE_CONVERTIBLE`): High coupon; redeems in shares if the stock falls below a barrier. Terms: `coupon` (Coupon), `barrier` (Barrier).

**Variance swap** (`EQ_VARIANCE_SWAP`): Exchanges realised variance for a strike. Terms: `varianceStrike` (Variance strike (vol pts)), `vegaNotional` (Vega notional).

**Volatility swap** (`EQ_VOL_SWAP`): Exchanges realised volatility for a strike. Terms: `volStrike` (Vol strike), `vegaNotional` (Vega notional).

**Dividend swap** (`DIVIDEND_SWAP`): Pays realised index dividends against a fixed strike. Terms: `dividendStrike` (Dividend strike), `period` (Period).

**Equity total return swap** (`EQ_TRS`): Pays a stock's total return against funding. Terms: `fundingSpread` (Funding spread), `resetFrequency` (Reset), `quantity` (Quantity).

**Portfolio (basket) swap** (`PORTFOLIO_SWAP`): Total return on a custom basket of stocks. Terms: `constituents` (Constituents), `fundingSpread` (Funding spread).

**Contract for difference** (`CFD`): Cash-settled exposure to a stock's price move. Terms: `quantity` (Quantity), `openPrice` (Open price).

**Equity warrant** (`WARRANT`): Issuer-listed long-dated call or put. Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `strike` (Strike), `ratio` (Ratio).

**Convertible bond** (`CONVERTIBLE_BOND`): Bond convertible into the issuer's shares. Terms: `coupon` (Coupon), `conversionRatio` (Conversion ratio), `conversionPrice` (Conversion price).

**Basket option** (`EQ_BASKET_OPTION`): Option on a weighted basket of stocks. Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `strike` (Strike), `basketSize` (Stocks).

### Commodity

| Product | PRODUCT_TYPE | Family | Schedule | Market data | Risk |
|---|---|---|---|---|---|
| Commodity future | `CMD_FUTURE` | future | — | `commodity-curve` (contract) | Delta |
| Commodity forward | `CMD_FORWARD` | linear | — | `commodity-curve`, `ir-curve` | Delta |
| Commodity swap | `CMD_SWAP` | swap | cashflows | `commodity-curve`, `ir-curve` | Delta |
| Commodity basis swap | `CMD_BASIS_SWAP` | swap | fixings | `commodity-curve`, `ir-curve` | Delta |
| Option on commodity future | `CMD_FUT_OPTION` | option | — | `commodity-curve`, `commodity-vol-surface` (contract) | Delta, Gamma, Vega |
| Average price option (APO) | `CMD_APO` | exotic | fixings | `commodity-curve`, `commodity-vol-surface` | Delta, Vega |
| Commodity swaption | `CMD_SWAPTION` | option | — | `commodity-curve`, `commodity-vol-surface` | Delta, Vega |
| Commodity spread option | `CMD_SPREAD_OPT` | exotic | — | `commodity-curve`, `commodity-vol-surface`, `correlation-matrix` | Delta, Vega |
| Calendar spread | `CMD_CALENDAR_SPREAD` | linear | — | `commodity-curve` | Delta |
| Commodity index swap | `CMD_INDEX_SWAP` | swap | cashflows | `commodity-curve`, `ir-curve` | Delta |
| Power swap | `POWER_SWAP` | swap | fixings | `commodity-curve`, `ir-curve` | Delta |
| Gas swing option | `GAS_SWING` | exotic | exercise | `commodity-curve`, `commodity-vol-surface` | Delta, Vega |
| Emissions allowance future | `EMISSIONS_FUTURE` | future | — | `commodity-curve` | Delta |
| Weather derivative (HDD/CDD) | `WEATHER_HDD` | exotic | observations | `ir-curve` | Delta |
| Freight forward agreement | `FREIGHT_FFA` | linear | fixings | `commodity-curve` | Delta |

**Commodity future** (`CMD_FUTURE`): Exchange-traded future (CL, NG, GC, HG, C, W…). Terms: `contract` (Contract), `lots` (Lots), `tradePrice` (Trade price).

**Commodity forward** (`CMD_FORWARD`): OTC agreement to buy or sell at a fixed price. Terms: `forwardPrice` (Forward price), `quantity` (Quantity), `deliveryMonth` (Delivery).

**Commodity swap** (`CMD_SWAP`): Fixed price against the average of a floating index, with a fee and, on some trades, a location differential: three or four legs. Terms: `fixedPrice` (Fixed price), `quantityPerPeriod` (Quantity per period), `averaging` (Averaging).

**Commodity basis swap** (`CMD_BASIS_SWAP`): Floating against floating on two locations or grades. Terms: `spread` (Spread), `location` (Locations).

**Option on commodity future** (`CMD_FUT_OPTION`): Listed option on a commodity future. Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `strike` (Strike), `lots` (Lots).

**Average price option (APO)** (`CMD_APO`): Option on the monthly average price. Terms: `optionType` (Option type), `exerciseStyle` (Exercise), `expiryDate` (Expiry), `strike` (Strike), `averagingPeriod` (Averaging).

**Commodity swaption** (`CMD_SWAPTION`): Option to enter a commodity swap. Terms: `payerReceiver` (Payer / receiver), `strike` (Strike), `expiryDate` (Expiry).

**Commodity spread option** (`CMD_SPREAD_OPT`): Option on the spread between two commodities. Terms: `spreadType` (Spread), `strike` (Strike).

**Calendar spread** (`CMD_CALENDAR_SPREAD`): Long one delivery month, short another. Terms: `nearMonth` (Near month), `farMonth` (Far month), `lots` (Lots).

**Commodity index swap** (`CMD_INDEX_SWAP`): Total return on a commodity index (BCOM, S&P GSCI). Terms: `index` (Index), `fundingSpread` (Fee).

**Power swap** (`POWER_SWAP`): Fixed price against the hourly or daily power index. Terms: `hub` (Hub), `shape` (Shape), `mwh` (Volume (MWh)).

**Gas swing option** (`GAS_SWING`): Flexible daily volume within limits at a fixed price. Terms: `hub` (Hub), `minDaily` (Min daily (MMBtu)), `maxDaily` (Max daily (MMBtu)).

**Emissions allowance future** (`EMISSIONS_FUTURE`): Future on EU or UK carbon allowances. Terms: `contract` (Contract), `lots` (Lots).

**Weather derivative (HDD/CDD)** (`WEATHER_HDD`): Pays on heating or cooling degree days at a station. Terms: `station` (Station), `index` (Index), `strike` (Strike (degree days)), `tick` (Tick).

**Freight forward agreement** (`FREIGHT_FFA`): Cash-settled forward on a shipping route index. Terms: `route` (Route), `days` (Days), `fixedRate` (Rate ($/day)).

### Inflation

| Product | PRODUCT_TYPE | Family | Schedule | Market data | Risk |
|---|---|---|---|---|---|
| Zero-coupon inflation swap | `ZC_INFL_SWAP` | swap | cashflows | `ir-curve`, `inflation-curve` (contract), `inflation-index` (contract) | IE01, DV01 |
| Year-on-year inflation swap | `YOY_INFL_SWAP` | swap | cashflows | `ir-curve`, `inflation-curve`, `inflation-index` | IE01, DV01 |
| Inflation cap / floor | `INFL_CAP_FLOOR` | option | fixings | `ir-curve`, `inflation-curve`, `inflation-index` | IE01, Vega |
| Inflation-linked bond | `INFL_LINKED_BOND` | bond | coupons | `ir-curve`, `inflation-curve`, `inflation-index` | IE01, DV01 |
| Inflation asset swap | `INFL_ASSET_SWAP` | swap | cashflows | `ir-curve`, `inflation-curve`, `inflation-index` | IE01, DV01 |
| Limited price index swap | `LPI_SWAP` | swap | cashflows | `ir-curve`, `inflation-curve`, `inflation-index` | IE01, Vega |

**Zero-coupon inflation swap** (`ZC_INFL_SWAP`): Fixed compounded rate against CPI growth at maturity. Terms: `fixedRate` (Fixed (breakeven)), `indexLag` (Index lag), `baseIndex` (Base index).

**Year-on-year inflation swap** (`YOY_INFL_SWAP`): Annual CPI growth against a fixed rate. Terms: `fixedRate` (Fixed rate), `indexLag` (Index lag).

**Inflation cap / floor** (`INFL_CAP_FLOOR`): Caps or floors on year-on-year inflation. Terms: `capFloor` (Cap / floor), `strike` (Strike).

**Inflation-linked bond** (`INFL_LINKED_BOND`): Government bond with CPI-indexed principal (TIPS, linkers). Terms: `coupon` (Coupon), `couponFrequency` (Coupon frequency), `faceAmount` (Face amount), `cleanPrice` (Clean price), `yield` (Yield), `indexRatio` (Index ratio).

**Inflation asset swap** (`INFL_ASSET_SWAP`): Linker packaged with a swap to pay floating. Terms: `assetSwapSpread` (Asset swap spread).

**Limited price index swap** (`LPI_SWAP`): Inflation capped and floored each year (UK LPI 0–5%). Terms: `lpiFloor` (Floor), `lpiCap` (Cap).

### Fixed income

| Product | PRODUCT_TYPE | Family | Schedule | Market data | Risk |
|---|---|---|---|---|---|
| Government bond | `GOVT_BOND` | bond | coupons | `ir-curve`, `bond` | DV01 |
| Corporate bond | `CORP_BOND` | bond | coupons | `ir-curve`, `bond`, `credit-curve` | DV01, CS01, Jump to default |
| Floating rate note | `FRN` | bond | coupons | `ir-curve`, `bond`, `credit-curve` | CS01, DV01 |
| Zero-coupon bond | `ZERO_BOND` | bond | — | `ir-curve`, `bond` | DV01 |
| Callable bond | `CALLABLE_BOND` | bond | exercise | `ir-curve`, `bond`, `ir-vol-cube` | DV01, CS01, Vega |
| Puttable bond | `PUTTABLE_BOND` | bond | exercise | `ir-curve`, `bond`, `ir-vol-cube` | DV01, CS01, Vega |
| Amortising bond | `AMORT_BOND` | bond | amortization | `ir-curve`, `bond` | DV01, CS01 |
| Covered bond | `COVERED_BOND` | bond | coupons | `ir-curve`, `bond` | DV01, CS01 |
| Municipal bond | `MUNI_BOND` | bond | coupons | `ir-curve`, `bond` | DV01, CS01 |
| Agency MBS pass-through | `MBS_PASSTHROUGH` | securitized | amortization | `ir-curve`, `ir-curve`, `ir-vol-cube` | DV01, Vega |
| CMO tranche | `CMO_TRANCHE` | securitized | amortization | `ir-curve`, `ir-curve`, `ir-vol-cube` | DV01, Vega |
| Asset-backed security | `ABS` | securitized | amortization | `ir-curve`, `credit-curve` | DV01, CS01 |
| CLO tranche | `CLO_TRANCHE` | securitized | amortization | `ir-curve`, `credit-curve` | CS01, DV01 |

**Government bond** (`GOVT_BOND`): Fixed-coupon sovereign bond (UST, Bund, Gilt, JGB). Terms: `coupon` (Coupon), `couponFrequency` (Coupon frequency), `faceAmount` (Face amount), `cleanPrice` (Clean price), `yield` (Yield).

**Corporate bond** (`CORP_BOND`): Fixed-coupon bond of a corporate issuer. Terms: `coupon` (Coupon), `couponFrequency` (Coupon frequency), `faceAmount` (Face amount), `cleanPrice` (Clean price), `yield` (Yield), `zSpread` (Z-spread), `seniority` (Seniority).

**Floating rate note** (`FRN`): Coupon resets over an RFR or term rate. Terms: `quotedMargin` (Quoted margin), `faceAmount` (Face amount), `cleanPrice` (Clean price).

**Zero-coupon bond** (`ZERO_BOND`): Issued at a discount, redeemed at par. Terms: `faceAmount` (Face amount), `cleanPrice` (Price), `yield` (Yield).

**Callable bond** (`CALLABLE_BOND`): Issuer may redeem early on call dates. Terms: `coupon` (Coupon), `couponFrequency` (Coupon frequency), `faceAmount` (Face amount), `cleanPrice` (Clean price), `yield` (Yield), `firstCall` (First call), `callPrice` (Call price), `oas` (OAS).

**Puttable bond** (`PUTTABLE_BOND`): Holder may sell back to the issuer on put dates. Terms: `coupon` (Coupon), `couponFrequency` (Coupon frequency), `faceAmount` (Face amount), `cleanPrice` (Clean price), `yield` (Yield), `firstPut` (First put), `putPrice` (Put price).

**Amortising bond** (`AMORT_BOND`): Principal repaid on a schedule. Terms: `coupon` (Coupon), `couponFrequency` (Coupon frequency), `faceAmount` (Face amount), `cleanPrice` (Clean price), `yield` (Yield), `averageLife` (Average life (years)).

**Covered bond** (`COVERED_BOND`): Bank bond backed by a cover pool of mortgages. Terms: `coupon` (Coupon), `couponFrequency` (Coupon frequency), `faceAmount` (Face amount), `cleanPrice` (Clean price), `yield` (Yield), `coverPool` (Cover pool).

**Municipal bond** (`MUNI_BOND`): US state or local government bond, often tax-exempt. Terms: `coupon` (Coupon), `couponFrequency` (Coupon frequency), `faceAmount` (Face amount), `cleanPrice` (Clean price), `yield` (Yield), `taxStatus` (Tax status), `sector` (Sector).

**Agency MBS pass-through** (`MBS_PASSTHROUGH`): Pool of mortgages passing through principal and interest (TBA, specified pools). Terms: `agency` (Agency), `couponRate` (Coupon), `wac` (WAC), `cpr` (CPR), `factor` (Pool factor).

**CMO tranche** (`CMO_TRANCHE`): Tranche of a collateralised mortgage obligation (PAC, IO, PO…). Terms: `trancheType` (Tranche), `wal` (WAL (years)).

**Asset-backed security** (`ABS`): Securitised auto loans, credit cards or student loans. Terms: `collateral` (Collateral), `tranche` (Tranche), `wal` (WAL (years)).

**CLO tranche** (`CLO_TRANCHE`): Tranche of a collateralised loan obligation. Terms: `tranche` (Tranche), `discountMargin` (Discount margin).

### Money market

| Product | PRODUCT_TYPE | Family | Schedule | Market data | Risk |
|---|---|---|---|---|---|
| Treasury bill | `T_BILL` | money | — | `ir-curve` | DV01 |
| Commercial paper | `COMMERCIAL_PAPER` | money | — | `ir-curve`, `credit-curve` | DV01, CS01 |
| Certificate of deposit | `CERT_DEPOSIT` | money | — | `ir-curve` | DV01 |
| Term deposit / placement | `DEPOSIT` | money | — | `ir-curve` | DV01 |
| Call account | `CALL_ACCOUNT` | money | — | `ir-curve`, `rate-fixing` | DV01 |

**Treasury bill** (`T_BILL`): Short-term discount sovereign paper. Terms: `discountRate` (Discount rate), `faceAmount` (Face amount).

**Commercial paper** (`COMMERCIAL_PAPER`): Short-term unsecured corporate promissory note. Terms: `discountRate` (Discount rate), `rating` (Short-term rating).

**Certificate of deposit** (`CERT_DEPOSIT`): Bank time deposit in negotiable form. Terms: `rate` (Rate).

**Term deposit / placement** (`DEPOSIT`): Interbank deposit or placement. Terms: `rate` (Rate), `placedTaken` (Placed / taken).

**Call account** (`CALL_ACCOUNT`): Overnight or call balance at an RFR-linked rate. Terms: `rate` (Rate), `noticeDays` (Notice (days)).

### Securities financing

| Product | PRODUCT_TYPE | Family | Schedule | Market data | Risk |
|---|---|---|---|---|---|
| Repurchase agreement | `REPO` | sft | collateral | `repo-curve`, `bond` | DV01, Exposure |
| Reverse repo | `REVERSE_REPO` | sft | collateral | `repo-curve`, `bond` | DV01, Exposure |
| Tri-party repo | `TRIPARTY_REPO` | sft | collateral | `repo-curve` | Exposure |
| Buy / sell-back | `BUY_SELL_BACK` | sft | collateral | `repo-curve`, `bond` | DV01, Exposure |
| Securities lending | `SEC_LENDING` | sft | collateral | `equity`, `repo-curve` | Exposure, Delta |
| Securities borrowing | `SEC_BORROWING` | sft | collateral | `equity`, `repo-curve` | Exposure, Delta |
| Margin loan | `MARGIN_LOAN` | sft | collateral | `ir-curve`, `equity-index` | Exposure |

**Repurchase agreement** (`REPO`): Cash borrowed against collateral, repurchased at a later date. Terms: `repoRate` (Repo rate), `haircut` (Haircut), `term` (Term).

**Reverse repo** (`REVERSE_REPO`): Cash lent against collateral. Terms: `repoRate` (Repo rate), `haircut` (Haircut), `term` (Term).

**Tri-party repo** (`TRIPARTY_REPO`): Repo with collateral managed by a tri-party agent. Terms: `repoRate` (Repo rate), `agent` (Agent), `basket` (Collateral basket).

**Buy / sell-back** (`BUY_SELL_BACK`): Economically a repo, documented as two cash trades. Terms: `repoRate` (Implied repo), `haircut` (Haircut).

**Securities lending** (`SEC_LENDING`): Lend securities against collateral for a fee. Terms: `fee` (Lending fee), `collateralType` (Collateral), `rebateRate` (Rebate).

**Securities borrowing** (`SEC_BORROWING`): Borrow securities (e.g. to cover shorts) against collateral. Terms: `fee` (Borrow fee), `collateralType` (Collateral).

**Margin loan** (`MARGIN_LOAN`): Loan against a portfolio of securities with maintenance margin. Terms: `rate` (Rate), `ltv` (Loan to value), `maintenanceMargin` (Maintenance margin).

### Structured

| Product | PRODUCT_TYPE | Family | Schedule | Market data | Risk |
|---|---|---|---|---|---|
| Range accrual note | `RANGE_ACCRUAL_NOTE` | note | observations | `ir-curve`, `ir-curve`, `ir-vol-cube` | DV01, Vega |
| Capital-protected note | `CAPITAL_PROTECTED_NOTE` | note | observations | `equity-index`, `equity-vol-surface`, `ir-curve` | Delta, Vega, DV01 |
| FX-rates hybrid (PRDC) | `HYBRID_FX_RATES` | exotic | observations | `fx-spot`, `fx-vol-surface`, `ir-curve`, `correlation-matrix` | FX delta, DV01, Vega |
| Worst-of note | `WORST_OF_NOTE` | note | observations | `equity-index`, `equity-vol-surface`, `correlation-matrix` | Delta, Vega |
| Credit basket note | `CREDIT_BASKET_NOTE` | note | constituents | `credit-curve`, `ir-curve`, `correlation-matrix` | CS01, Jump to default |

**Range accrual note** (`RANGE_ACCRUAL_NOTE`): Coupon accrues on days an index stays in range. Terms: `coupon` (Max coupon), `lowerBound` (Lower bound), `upperBound` (Upper bound).

**Capital-protected note** (`CAPITAL_PROTECTED_NOTE`): Zero plus a call option on an index. Terms: `protection` (Capital protection), `participation` (Participation), `cap` (Cap).

**FX-rates hybrid (PRDC)** (`HYBRID_FX_RATES`): Power reverse dual-currency coupon linked to an FX rate. Terms: `couponFormula` (Coupon), `callable` (Callable).

**Worst-of note** (`WORST_OF_NOTE`): Coupon and redemption depend on the worst of several stocks. Terms: `coupon` (Coupon), `basketSize` (Stocks), `barrier` (Barrier).

**Credit basket note** (`CREDIT_BASKET_NOTE`): Nth-to-default note on a small basket. Terms: `coupon` (Coupon), `nth` (Nth default), `basketSize` (Names).
<!-- trading-products:end -->

## 8. The trading module

The module ships the trade blotter (`/live/trade`) and its binding; the steps below are specific to trades. The engine behind the blotter, the page,
editing, the declaration, the API and the settings are the platform's: the *Live results and blotters* guide (Help → Guides; `docs/guides/USER_GUIDE.md`, *Live results and blotters*).

### 8.1 Switch it on (tutorial)

Run these from the Drishti folder (the repository root, or the install folder of a release).

```bash
# 1. the module is on (Admin -> Modules, or the distribution lists it)
drishti.py module list | grep trading
# trading  1.0.0  first-party  content  on

# 2. the trade kind is bound with a live source (section 8.2), then the blotter answers
curl -s -H "Authorization: Bearer $DRISHTI_TOKEN" $B/live | jq '.sets[].id'
# "trade"
curl -s -H "Authorization: Bearer $DRISHTI_TOKEN" "$B/live/trade/rows?limit=3" | jq '{total, live, rows: [.rows[].id]}'
# {"total": 4120, "live": true, "rows": ["MX-20004324", "MX-20004261", "MX-20004205"]}
```

### 8.2 Bind the trades

The blotter reads the `trade` kind through `config/bindings.yaml`, like every module:

```yaml
bindings:
  trade:
    read: [trade-endur, trade-murex]   # the durable store: the snapshot
    union: true
    live: trade-kafka                  # the messaging connector: the changes, merged in by key and version
```

The Kafka connector reads its topic as the latest record per trade (`kind.<topic>: trade`, `id-field.<topic>: TRADE_ID`); RabbitMQ and
ActiveMQ work the same way through their own connectors. Every change of the kind reaches the blotter as it is consumed.

To land the day's live trades in the **in-memory lake** as well (for BI and the engines that read tables), a memory table reads the Kafka
connector's state in one pass and keeps a day of it:

```yaml
# config/engines/memory-lake.yaml (excerpt; DATA_LAKE_GUIDE.md, the in-memory lake)
drishti.engines.memory-lake.tables:
  - name: trades-live
    store: livelake                       # config/lakes/livelake.yaml, root: mem://livelake
    source: { connector: trade-kafka, kind: trade }
    mode: merge
    key: [TRADE_ID]
    columns: [PORTFOLIO, TRADER_ID, TRADE_STATUS]
    signal: true                          # refilled when the connector's last update moves
    retention: { ttl: 1d, on: SOURCE_UPDATE_TIME }   # rows older than a day are dropped by the compaction
```

### 8.3 Edit a trade (tutorial)

1. Select the trade; its panel opens with the fields you may change (Book, Price, Quantity; Status for middle office).
2. Change the book, give a reason, **Submit**. The change goes to the write-back with the version you saw.
3. Where the site asks for four eyes (`config/edit/policy.yaml`, `source: one`), it waits in **Approvals** for another person; otherwise it
   goes to its lane at once.
4. The outbox sends it to the source once; the source's new version comes back through the live binding and the row ticks.

From the command line, the same request:

```bash
curl -s -X POST -H "Authorization: Bearer $DRISHTI_TOKEN" -H 'Content-Type: application/json' $B/live/trade/edit -d '{
  "entity": "MX-20004163", "basedOn": 7, "reason": "booked in the wrong book: ticket 4411",
  "items": [{"field": "PORTFOLIO", "from": "BOOK-IRS-1", "to": "BOOK-IRS-2"}]}'
# {"changes": [{"id": "chg-01M5V8...", "kind": "trade", "entity": "MX-20004163", "target": "source", "state": "awaiting", "needed": 1}]}
```

**A stale edit is refused.** When the trade moved since you saw it, the answer is `409 DRS-9303`:
*trade MX-20004163 is at version 8, changed by R.DIAZ at 10:02:11; you edited version 7: open it again and edit from what is there*.
The same guard runs again when the change is applied at the source (the *Live results and blotters* guide, section 8), so a change that raced another one is refused there too.

### 8.4 Source systems

The `trade` kind is one canonical kind (the trading pack's `trade` contract; every row carries `SOURCE_SYSTEM`). Each trading system that
feeds it is a **pack of its own** in the module `trading_systems` (`modules/trading_systems/packs/<system>/`), which extends the `trading` pack
and is switched on and off alone (Admin → Artifacts, the pack is the switch; off, the system's trades leave the kind and nothing else changes).
Six ship, all off until the site switches one on (the demo profile has the first three on): `endur`, `calypso`, `murex` (their data is already in
the canonical schema) and `wss` (treasury, FX and money markets), `swapone` (OTC swaps) and `ici` (a generic cross-asset booking system; its
data is mocked). Who sees which system's trades is a row rule on `SOURCE_SYSTEM`: each pack ships an example
role, `trader-<system>` (`rows: trade: "SOURCE_SYSTEM = 'MUREX'"`, `edit-systems: [MUREX]`). The data of the last three is **mocked** (`tools/samplegen/src_*.py`; each in its own native field style; no
positions and no scenario P&L, so the VaR does not move).

A module's manifest names its parts with one set of keys: `connectors` (the folder of connector templates), `mappings` (kind to map file),
`dataload` (the inbox rules file) and `sections` (what it adds to the kind's page). These templates are the one home of the system's
connectors: the trading pack declares none of them. A file dropped in the inbox (`swapone-2026-11-03.jsonl.gz`; no `.ready` is needed, the
rule's `date-pattern` reads the date from the name) goes by the module's rule to its own table `trading.trade_swapone`, its connector's `set:` stamps `SOURCE_SYSTEM = SWAPONE` into each stored row, and `TRD` lists
it; switch `source_swapone` off and it is gone, on and it is back.

A module ships: `connectors/` (read from Delta, Iceberg and files; a Kafka live stream whose `writes:` is the write-back of
the *Live results and blotters* guide, section 8), `mappings/<system>-trade.yaml` (the native fields to the canonical ones), `dataload.yaml` (the inbox routing rules, in the
format of `config/dataload.yaml`; the inbox reads the site's rules first) and a short guide. A connector's source options:

| Option | Meaning |
|---|---|
| `lake-tables` | the table read: a table of the system's own, or one several systems share |
| `where` | a predicate that selects this system's rows of a shared table |
| `set` | constants stamped into the rows this connector reads and into the rows the inbox stores (`SOURCE_SYSTEM`) |
| `map` | the native-to-canonical field map (the module's `mappings/` file) |

**The map file** (`mappings/<system>-trade.yaml`, `format: 1`): under `map:` each line is a canonical field and where its value comes from.
Real feeds nest and rename, so one line can be:

| Form | Meaning |
|---|---|
| `TRADE_ID: SWAP_ID` | the native field `SWAP_ID` |
| `QUANTITY: PAY_LEG.NOTIONAL` | a dotted path into a nested native document |
| `from: [a, b]` or `first-of: [a, b]` | the first of the paths that is present and not blank |
| `scale: 0.01` | multiply the number (a rate in percent to a fraction) |
| `cast: text \| number \| integer \| boolean \| date` | the type |
| `as: yyyymmdd \| yyyymmddhhmmss \| epoch-millis \| epoch-seconds \| iso` | a date or time written another way (a date becomes `YYYY-MM-DD`, a time an ISO UTC instant) |
| `values: {LIVE: NEW}` | a code translated (a code not listed stays as read) |
| `value: X` | a constant |

```yaml
map:
  TRADE_ID: SWAP_ID
  QUANTITY: PAY_LEG.NOTIONAL
  PRICE: { first-of: [PAY_LEG.FIXED_RATE_PCT, REC_LEG.FIXED_RATE_PCT], scale: 0.01 }
  TRADE_DATE: { from: TRADE_DT, as: yyyymmdd }
```

A map may also use `fields:` (native field to canonical field). A map that cannot be used refuses the connector (`DRS-5034`, shown
on Admin -> Connectors). A field built from a nested path, alternatives, a scale or a reading is served from the documents, not from
columns. `drishti.py pack new --source-for KIND` proposes dotted paths for nested native fields.

**The date of a file in the inbox.** The module's rule names it from the file name: `date-from: name` with `date-pattern`, a regular
expression with one capture group around the date, `-(\d{4}-\d{2}-\d{2})\.` for `swapone-2026-11-03.jsonl.gz`. A date written
`20261103` takes `date-format: YYYYMMDD`. A `.ready` file's `business-date:` still wins; a name the pattern does not match is refused.

**One table a trading system, always** (Endur, Calypso, Murex, WSS, SwapOne and ICI: `trading.trade_<system>`): the connector reads
its own table, no `where` is needed, and a day's file of one system replaces that system's date and nothing else.

```yaml
# config/connectors/trade-endur.yaml
plugin: delta
settings:
  lake: main
  lake-tables: trading.trade_endur
  set: { SOURCE_SYSTEM: ENDUR }
  map: mappings/endur-trade.yaml
```

The `trade` kind reads the connectors of every trading-system module that is on as a union; `drishti.py lake demo` writes no bindings file for it (to add a connector by hand, see section 8.2).

## Market data pack

The pack's commands, connectors and public data feeds, kinds, roles and data contracts are generated into its README and its contract page; nothing is copied here: data contracts, data retrieval.

## Market-data catalogue

Every market-data kind (its mnemonic, identifiers, fields and example) is in the market-data pack's README and its contract page. Trades link to market data through their market-data fields (`discountCurve`, `fxVolSurface`, ...), which is how F8 impact on a curve finds every trade valued with it.

## Core pack

The pack's kinds, commands, sources, roles and data contracts are generated into the core pack's README and its contract page; nothing is copied here: data contracts, data retrieval.

## The banking data model

How the five banking packs' entities refer to each other. Every arrow is a reference field in a document, so each is a link in the view, a hop for F7, and a path for F8 impact.

```text
legal entity ─► desk ─► book ─► trade ◄─ trader
                                 │
counterparty ─► agreement ─► CSA  ├─► netting set ─► exposure (computed), CVA, SA-CCR, collateral, margin calls
      │                          │        └─► credit limit (per counterparty), SIMM
      └─► group, credit curve    └─► market data: curves, surfaces, spots, equities, credit, inflation, commodities
desk ─► VaR ─► stress results ◄─ stress scenario        book ─► FRTB sensitivities, P&L explain
```

### Every reference field

| Field | Label | Opens kind | Pack | Data domain |
|---|---|---|---|---|
| `AGREEMENT` | Agreement | `agreement` | `counterparty-risk` | `legal` |
| `BASIS_CURVE` | Basis curve | `ir-curve` (contract) | `market_data` | `market` |
| `BENCHMARK_CURVE` | Benchmark curve | `ir-curve` | `market_data` | `market` |
| `BOOK` | Book | `book` | `core` | `reference` |
| `CALENDAR` | Calendar | `calendar` | `core` | `reference` |
| `CAP_VOL_SURFACE` | Cap vol surface | `cap-vol-surface` (contract) | `market_data` | `market` |
| `CCP` | CCP | `ccp` | `core` | `reference` |
| `CLEARING_ACCOUNT` | Clearing account | `clearing-account` (contract) | `core` | `reference` |
| `COLLATERAL_BALANCE` | Collateral | [`collateral-balance`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#coll-collateral-balance-collateral-balance)) | `counterparty-risk` | `collateral` |
| `COLLATERAL_BALANCES` | Collateral | `collateral-balance` | `counterparty-risk` | `collateral` |
| `COMMODITY_CURVE` | Commodity curve | `commodity-curve` (contract) | `market_data` | `market` |
| `COMMODITY_REF` | Commodity | `commodity` | `market_data` | `market` |
| `COMMODITY_VOL_SURFACE` | Commodity vol surface | `commodity-vol-surface` (contract) | `market_data` | `market` |
| `CORRELATION` | Correlation | `correlation-matrix` (contract) | `market_data` | `market` |
| `COUNTERPARTY` | Counterparty | `counterparty` | `core` | `reference` |
| `CREDIT_CURVE` | Credit curve | `credit-curve` (contract) | `market_data` | `market` |
| `CREDIT_LIMIT` | Credit limit | [`credit-limit`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#lim-credit-limit-credit-limit)) | `counterparty-risk` | `credit` |
| `CSA` | CSA | `csa` | `counterparty-risk` | `legal` |
| `CSAS` | CSA | `csa` | `counterparty-risk` | `legal` |
| `CVA_RESULT` | CVA | `cva` | `counterparty-risk` | `credit` |
| `DESK` | Desk | `desk` | `core` | `reference` |
| `DISCOUNT_CURVE` | Discount curve | `ir-curve` | `market_data` | `market` |
| `DIVIDEND_CURVE` | Dividend curve | `dividend-curve` (contract) | `market_data` | `market` |
| `EQUITY` | Equity | `equity` | `market_data` | `market` |
| `EQUITY_IDS` | Equity | `equity` | `market_data` | `market` |
| `EQUITY_INDEX` | Index | `equity-index` (contract) | `market_data` | `market` |
| `EQUITY_VOL_SURFACE` | Equity vol surface | `equity-vol-surface` (contract) | `market_data` | `market` |
| `FIXING_INDEX` | Fixing index | `rate-fixing` (contract) | `market_data` | `market` |
| `FORWARD_CURVE` | Forward curve | `ir-curve` | `market_data` | `market` |
| `FX_FORWARD_CURVE` | Fx forward curve | `fx-forward-curve` (contract) | `market_data` | `market` |
| `FX_IDS` | FX spot | `fx-spot` (contract) | `market_data` | `market` |
| `FX_SPOT` | Fx spot | `fx-spot` | `market_data` | `market` |
| `FX_VOL_SURFACE` | Fx vol surface | `fx-vol-surface` (contract) | `market_data` | `market` |
| `GROUP` | Group | `counterparty-group` (contract) | `core` | `reference` |
| `INFLATION_CURVE` | Inflation curve | `inflation-curve` (contract) | `market_data` | `market` |
| `INFLATION_INDEX` | Inflation index | `inflation-index` (contract) | `market_data` | `market` |
| `ISSUER` | Reference entity | `issuer` | `core` | `reference` |
| `LEGAL_ENTITY` | Legal entity | `legal-entity` (contract) | `core` | `reference` |
| `NETTING_SET` | Netting set | [`netting-set`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#nset-netting-set-netting-set)) | `counterparty-risk` | `credit` |
| `NETTING_SETS` | Netting set | `netting-set` | `counterparty-risk` | `credit` |
| `ORIGINAL_COUNTERPARTY` | Original counterparty | `counterparty` | `core` | `reference` |
| `PORTFOLIO` | Portfolio | `book` | `core` | `reference` |
| `REPO_CURVE` | Repo curve | `repo-curve` (contract) | `market_data` | `market` |
| `SACCR` | SA-CCR | [`sa-ccr`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#saccr-sa-ccr-exposure-sa-ccr)) | `counterparty-risk` | `credit` |
| `SCENARIO` | Scenario | [`stress-scenario`](../docs/contracts/packs/market-risk.md) ([contract](../docs/contracts/packs/market-risk.md#scn-stress-scenario-stress-scenario)) | `market-risk` | `risk` |
| `SIMM` | SIMM | `simm` | `counterparty-risk` | `collateral` |
| `SWAPTION_VOL_CUBE` | Swaption vol cube | `ir-vol-cube` (contract) | `market_data` | `market` |
| `TRADER` | Trader | `trader` | `core` | `reference` |
| `TRADER_ID` | Trader | `trader` | `core` | `reference` |
| `TRADE_ID` | Trade | `trade` | `trading` | `trading` |
| `TT_BOOK` | Book | `book` | `core` | `reference` |
| `TT_GROUP` | Desk | `desk` | `core` | `reference` |
| `UNDERLYING_BOND` | Underlying bond | `bond` | `market_data` | `market` |
| `UNDERLYING_EQUITY` | Underlying equity | `equity` | `market_data` | `market` |
| `UNDERLYING_INDEX` | Underlying index | `equity-index` | `market_data` | `market` |

### Packs and data domains

| Pack | Extends | Reads domains |
|---|---|---|
| `core` | — | `reference` |
| `market_data` | `core` | `market` |
| `trading` | `core`, `market_data` | `trading` |
| `market-risk` | `market_data`, `trading` | `risk` |
| `counterparty-risk` | `trading` | `legal`, `credit`, `collateral` |

## Source systems

One module per trading system keeps its trades in one table of their own and maps them to the one trade kind. Endur below is the full procedure; the other five modules follow it step for step and differ only in the table at the end of this section.

### Source Endur

Endur is the commodity and energy trading and risk system. Its trades arrive in the common UPPER_SNAKE trade schema, so the mapping is the identity.

#### What the module ships

| Folder | What |
|---|---|
| `connectors/` | cassandra, delta, delta-s3, files, iceberg, kafka, s3tables: copy one to `config/connectors/` under the name its first line gives |
| `mappings/endur-trade.yaml` | the native fields to the canonical trade fields |
| `dataload.yaml` | the inbox routing rules |

#### Bind it

```yaml
# config/connectors/trade-endur.yaml (from connectors/delta.yaml)
plugin: delta
settings:
  lake: main
  lake-tables: trading.trade_endur          # a table of its own: no where: needed
  set: { SOURCE_SYSTEM: ENDUR }
  map: mappings/endur-trade.yaml
```

and in `config/bindings.yaml` add `trade-endur` to the `trade` kind's `read:` list (with `union: true`); the Kafka template, bound as `live:`,
ticks the blotter and writes edits back.

#### Load a file

The inbox takes `endur-<date>.jsonl.gz` by this module's rule (the site's own rules are read first):

```bash
cp endur-2026-11-03.jsonl.gz data/dataload/inbox/
touch data/dataload/inbox/endur-2026-11-03.jsonl.gz.ready      # the marker goes in last: a file without it is never touched
```

The file is JSON Lines in Endur's own native style; the connector's `set:` stamps `SOURCE_SYSTEM = ENDUR` into each stored row.

### Source Calypso

Calypso is the capital markets trading and risk system. Its trades arrive in the common UPPER_SNAKE trade schema, so the mapping is the identity.

The module `source_calypso` binds as Endur does (`config/connectors/trade-calypso.yaml`, `set: { SOURCE_SYSTEM: CALYPSO }`, mapping `mappings/calypso-trade.yaml`) and takes `calypso-<date>.jsonl.gz` in the inbox.

### Source ICI

ICI is a generic cross-asset booking system. What it trades was not stated, so it is MOCKED as a generic cross-asset booking system (rates, FX, equity, credit and commodity tickets; PascalCase sections Header, Instrument, Parties, Dates; YYYYMMDD dates).

The module `source_ici` binds as Endur does (`config/connectors/trade-ici.yaml`, `set: { SOURCE_SYSTEM: ICI }`, mapping `mappings/ici-trade.yaml`) and takes `ici-<date>.jsonl.gz` in the inbox.

### Source Murex

Murex is the cross-asset trading and risk platform. Its trades arrive in the common UPPER_SNAKE trade schema, so the mapping is the identity.

The module `source_murex` binds as Endur does (`config/connectors/trade-murex.yaml`, `set: { SOURCE_SYSTEM: MUREX }`, mapping `mappings/murex-trade.yaml`) and takes `murex-<date>.jsonl.gz` in the inbox.

### Source SwapOne

SwapOne is an OTC swaps system (mocked here: a synthetic look-alike, snake_case, a swap as a pay leg and a receive leg, epoch-millisecond update times).

The module `source_swapone` binds as Endur does (`config/connectors/trade-swapone.yaml`, `set: { SOURCE_SYSTEM: SWAPONE }`, mapping `mappings/swapone-trade.yaml`) and takes `swapone-<date>.jsonl.gz` in the inbox.

### Source WSS

WSS is a treasury, FX and money-markets dealing system (mocked here: a synthetic look-alike, camelCase, one deal a document, buy and sell legs).

The module `source_wss` binds as Endur does (`config/connectors/trade-wss.yaml`, `set: { SOURCE_SYSTEM: WSS }`, mapping `mappings/wss-trade.yaml`) and takes `wss-<date>.jsonl.gz` in the inbox.

## 9. The demo data

> **For staging, small setups and proofs of concept.** The loaders here, `drishti.py lake demo`, `lake build`, `data ingest` (and
> `--watch`) and `pack make` are not a production ETL; Drishti does not ingest your data. Production data is loaded by your own ETL,
> which ends by telling Drishti the batch landed: DATA_GUIDE.md.

Drishti's demo data comes in three forms, all production-shaped (UPPER_SNAKE attributes, as the source systems name them), all
fictitious, all deterministic:

| Form | Where | What it is | Built by |
|---|---|---|---|
| **The test data** | `data/testdata/` (committed `.jsonl.gz` files; this repository's part is 31 datasets in 1,217 files, about 157 MB) | sixty business days of every dataset the seven packs read: up to 5,000 trades a day per source system (ENDUR, CALYPSO, MUREX), counterparties, market data, agreements, netting sets, risk results; a first-day snapshot and each later day's changes | `tools/testdata/make_testdata.py` (`--check` says whether the files are current) |
| **The demo lakes** | `data/delta/demo/` (generated, never committed) | the test data as Delta tables, one per dataset, sixty daily snapshots each: what the packs' connectors read | `drishti.py lake demo` (one command) |
| **The samples** | `modules/<module>/packs/<pack>/samples/<kind>.jsonl` (committed) | a few hundred documents a pack, the same shape, that the `demo` source serves live and ticking, with no store at all | `tools/packgen/banking/make_data.py` and each pack's generator |

The other stores (PostgreSQL, DuckDB, Iceberg, MongoDB, Redis, Aerospike, Cassandra, JSON-lines files) are loaded with the samples (ten business
days) and, for scale tests, a generated trade book: the scripts in [the other stores](#95-postgresql).

### 9.1 The test data and the demo lakes (the default)

```bash
python3 tools/drishti.py lake demo
```

(the IDE run configuration **Drishti: build demo lakes**). Sixty business days
ending on today's business date (the test data's 2026-07-08 to 2026-09-30, moved; `--as-of data` keeps them). The trades go to one
table per source system, `data/delta/demo/trading/trade_endur`, `trade_calypso` and `trade_murex`, partitioned by business date and
`PRODUCT_TYPE`, each read by its own connector (`trade-endur`, `trade-calypso`, `trade-murex`) and served together as one kind,
`trade`; every other dataset goes to `data/delta/demo/<domain>/<kind>/`, partitioned by business date. Datasets of static reference data
(world-economy, news-and-markets) are built from those packs' samples, the same on every day. The real output, the options
(`--lake`, `--only`, `--with-real`, `--server`, `--no-signal`) and what a running server is told are in
OPERATIONS_GUIDE.md, Step 5; the datasets, one row each (key, connector,
table, partitions, documents on day 1, changes a day, size), are in data/testdata/README.md. One record of
every data type, every field explained for the query that must produce it, is in the **data samples**.

| What | Value |
|---|---|
| Business days | 60 (USNY calendar; the test data's 2026-07-08 to 2026-09-30) |
| Trades | 5,000 per source system on the last day, 15,000 in all (4,407 ENDUR, 3,471 CALYPSO, 4,198 MUREX on the first); about 3–7% amended each day (`TRADE_VERSION` moves) |
| Source systems | `ENDUR` (ids `1000001` …), `CALYPSO` (`CLY-3000001` …), `MUREX` (`MX-20000001` …): ids unique across them |
| Tables | 3 trade tables, the test-data datasets of the banking packs (with [`var-limit`](../docs/contracts/packs/market-risk.md) ([contract](../docs/contracts/packs/market-risk.md#vlim-var-limit-of-a-hierarchy-node-var-limit))), the reference tables of world-economy and news-and-markets, the public-data snapshots of us-equities, gleif and funds |
| Disk | the committed test data holds the VaR data on three business dates; the demo lakes are several GB (`du` of `data/delta/demo`) |
| Counterparties | fictitious look-alikes (`CP-NORTHPLAINS`, `CP-VAULTGUARD`, …), with UEN, country of risk, legal entity, agreements and netting sets holding their trades |

Re-running `lake demo` rebuilds every table it writes (the folder is removed first) and is safe while a server runs: the server gets
the data-load signal for each table and date, or, when none is reachable, finds `data/bi-store/lake-rebuilt.json` at its next start
and clears its stored BI columns and rollups; a running server also sees each rebuilt Delta date by itself. The test data itself is
regenerated with `python3 tools/testdata/make_testdata.py` (deterministic, the same bytes on every Python version: `tools/testdata/test_testdata.py` and `test_deterministic.py` guard it).

**The test data's files are a generator's format, not feed files.** Each sixty-day dataset is one file a business date named by the
load rules (`trade_endur.2026-07-09.jsonl.gz`, DATA_LAKE_GUIDE.md section 5.2), but only the first
day's holds the whole table (the snapshot, `kind: snapshot` in `testdata.yaml`); each later day's holds only the documents new or
changed that day. `lake demo` replays them, the snapshot with every change up to the day applied by key, and loads each day's whole
table under its dated name. Loaded on its own (`lake build --from` one of them, or a folder of them), a later day's file is only that
day's changes, not the day's table: build the demo tables with `lake demo` (`--only <folder>` for one dataset). The VaR, exposure and
public-data folders are whole tables, a date each, and load as they are.

### 9.2 Mixed Delta and Iceberg storage

Each source system's trades can be stored in **Delta Lake or Apache Iceberg**,
chosen per system when the demo lakes are built, so one installation proves that the connectors, history, search, the grouped pages and
BI answer the same whatever the storage. Every other dataset stays in Delta.

| Command (`python3 tools/drishti.py lake demo-all …`; Windows `py -3.13 tools\drishti.py lake demo-all …`) | Result |
|---|---|
| (no `--store`) | everything in Delta |
| `--store calypso=iceberg` | CALYPSO in Iceberg, ENDUR and MUREX in Delta (the mixed case) |
| `--store endur=delta --store calypso=iceberg --store murex=iceberg` | any mix, one `--store` per system |
| `--store all=iceberg` | every system in Iceberg (`all=` first, then each system over it: `--store all=iceberg --store endur=delta`) |
| `--store all=delta` | every system back in Delta |
| `--only trades/calypso --store calypso=iceberg --as-of <date>` | one system rebuilt and moved; the others kept as they are |
| `--source-dir <folder> --system calypso --files-only --store calypso=iceberg` | your own CALYPSO files into Iceberg |
| any of these with `--dry-run` | every step said, nothing changed |

- **Where:** an Iceberg system's table is `<data>/iceberg/trading/trade_<system>`, beside the Delta lake (`data/iceberg` for the default
  `data/delta`; `--lake /srv/data/delta/demo` gives `/srv/data/iceberg`; `DRISHTI_ICEBERG_ROOT` moves it). Its Delta table is removed: each
  system is in one store.
- **How it is written:** the system is built as Delta first (by `lake demo`, or by `lake build` of your files into a staging folder,
  `<data>/build/iceberg-stage`, removed after), so its documents and promoted columns are exactly those of a Delta build; then
  `tools/lake/stores.py` writes the rows with Drishti Lake's loader (`DrishtiLakeCli load`, loader rows: no Hadoop, so it works on
  Windows), started from the server's exec jar (`lib/drishti-server-*-exec.jar`: `python tools/drishti.py build jar` makes it;
  heap `DRISHTI_LAKE_LOADER_HEAP`, default 4g). The usual 30-second heartbeat shows while it copies.
- **Connector files:** the build writes `trade-<system>.yaml` (in `config/connectors`, or `--connectors-dir`) as a partial site file over the trading pack's
  template with `plugin: iceberg` and `table: {trade: trade_<system>}` (the Iceberg connector's `table.<kind>` setting,
  as the Delta connector's), and removes the file it wrote when the system returns to Delta (a file of your own is left as it is). One connector serves each system, never two; the trading pack's union of the three systems is unchanged.
  A running server restarts a switched connector by itself (live reload); `lake demo` leaves an Iceberg file as it is.
- **What a run keeps:** a full build without `--store` puts every system in Delta. A partial build (`--only`, `--files-only`) keeps each
  system it does not name in the store it has; `--only` with a `--store` that moves another system rebuilds that system too (it says so);
  `--files-only` cannot move a system whose trades it does not load, and says to run `--only trades/<system> --store …` first.
- **The closing lines** list every system's store and table, and what was done to each connector file:

  ```text
    Stores (each source system's trades):
      ENDUR    delta    …/data/delta/demo/trading/trade_endur
      CALYPSO  iceberg  …/data/iceberg/trading/trade_calypso
      MUREX    delta    …/data/delta/demo/trading/trade_murex
    Connector files:
      trade-endur: reads delta already (…/config/connectors/trade-endur.yaml)
      trade-calypso: now reads iceberg, was delta (…/config/connectors/trade-calypso.yaml; a running server restarts this connector by itself)
      trade-murex: reads delta already (…/config/connectors/trade-murex.yaml)
  ```

- **With a server:** `--server URL` tells it once at the end (pack trading, kind `trade`, the newest date), as for your files.
- **Proof:** `tools/lake/stores_equality.py --work <an empty folder> --port <a free port>` builds the same five synthetic business days
  (1,000 trades a system a day from the committed test data) all-Delta and mixed (ENDUR Delta, CALYPSO and MUREX Iceberg) and asks a server
  over each, one after the other: six trade pages, `TRD <id> 10` for each, two counterparty-trades pages, three searches and a BI model query
  (sum of `QUANTITY` by source system, currency and product type). The result: **18 answers, the same** (only timings, the
  data-version stamps and the table generation in the provenance panel differ, as they name the storage).
- **Maintenance:** `lake maintain` for the Delta and the Iceberg tables (`--format iceberg`; today and N business days; a Glue/REST-catalog lake is refused with a clear message: maintain it in its catalog's own tools), see
  ICEBERG_CONNECTOR.md, section 9.
- **Default:** an option; the demo default is Delta.

### 9.3 The sizes

| Size | Command | What you get | When to use it |
|---|---|---|---|
| **samples** | none: the `demo` source serves them | the packs' samples (765 trades, 2,571 documents in the five banking packs), today only, ticking | a first look with no store, writing a pack |
| **the demo lakes** | `drishti.py lake demo` | 15,000 trades a day and every other dataset, sixty business days | demos, QA, the tutorials |
| **a store of your choice, small** | `drishti.py data load --store <store>` | the samples as ten business days ending 2026-09-30 | trying PostgreSQL, DuckDB, … with the same data |
| **large** | `tools/samplegen/bulk_trades.py` (up to a million trades a day, one source system) | a million trades a day for 3 days | scale tests, performance measurements |

`--trades N` (`drishti.py data load`) adds a book of N trades for `--days D` business days (default 10), written by the module's own
generator, `modules/banking/data/demo/rows.py` (it ships in the Banking module, so a Banking-only install has it; with no module that brings a
generator `--trades` is refused in words). The book is N ENDUR trades in the trade contract's UPPER_SNAKE shape (TRD: header, LEGS with cash
flows, EVENTS), each with a product, portfolio, trader, counterparty and legal entity of the samples' (so every link opens). A day lists the
trades booked by then, a trade has the same id on every day, and the same command writes the same data. The book is at most 10,000 trades
unless `DRISHTI_DEMO_MAX_TRADES` names a higher limit; a million trades a day is for `tools/samplegen/bulk_trades.py` on a server.

### 9.4 Delta Lake

The demo lakes above are the normal way. `data load --store delta` writes the samples as ten days of history, with an optional book:

```bash
python tools/drishti.py data load --store delta                              # the samples as 10 business days: data/delta/demo
python tools/drishti.py data load --store delta --trades 10000               # and a book of 10,000 trades over 10 days
python tools/drishti.py data load --store delta /tmp/lake --trades 20000     # somewhere else
```

It generates, then loads, in separate steps (DATA_GUIDE.md): `tools/samplegen/demo_rows.py` writes the
history as one tar of JSON Lines loader rows (`<data>/build/loader-rows`), `tools/samplegen/load_rows.py`
loads them (rewriting the whole lake the packs read, in the layout each declares; the restatement as a second commit); with
`--trades`, the book's rows are in the same tar. `tools/samplegen/bulk_trades.py` is the separate tool for large books: it writes one JSONL file a day
(`<data>/build/bulk/murex/trade_murex.<date>.jsonl.gz`, the load rules' name) and loads each
with `lake build`, replacing **one source system's** trade table (`trade_murex`, or `--system CALYPSO`) and leaving every other table as
it is (`--no-lake` stops after the JSONL). Neither step rewrites the packs' samples, the Sutra tests or the feed. The server reads the demo lake, `data/delta/demo` (or `DRISHTI_DELTA_ROOT`), and
picks a new load up within a minute; no restart is needed. The layout: DELTA_CONNECTOR.md.

For your own export (a large JSON array or JSON Lines of real trades), `drishti.py lake build` streams it into a Delta table with flat
memory, partitions and promoted columns (CLI_REFERENCE.md).

### 9.5 PostgreSQL

A PostgreSQL lake is one schema of a database: Drishti Lake's tables (`<domain>__<table>`, partitioned by business date), written by the one loader like Delta and Iceberg.

```bash
docker compose -f deploy/docker/compose.data.yaml up -d postgres                                       # or your own server
export DRISHTI_PG_PASSWORD=...                                                                         # only its NAME goes on the command line
python tools/drishti.py data load --store postgres postgresql://localhost:5432/drishti/lake_drishti --user drishti --password-env DRISHTI_PG_PASSWORD
python tools/drishti.py data load --store postgres postgresql://localhost:5432/drishti/lake_drishti --user drishti --password-env DRISHTI_PG_PASSWORD --trades 10000   # and a book
cp config/lakes.examples/postgres/postgres.yaml config/lakes/                                          # the lake file: database, schema, tables
cp modules/banking/examples/lakes/bank-postgres.yaml config/lakes/                                     # the bank's risk, credit and collateral tables
DRISHTI_CONNECTORS_DIR=config/connectors.examples/postgres DRISHTI_PACKS=market-risk,counterparty-risk java -jar lib/drishti-server-*-exec.jar
```

The connectors are the files in `config/connectors.examples/postgres/` (the server reads them from there with `DRISHTI_CONNECTORS_DIR`,
or copy them to `config/connectors/`; see section 9.4), the market-risk pack's `risk-store.yaml` (risk) and the counterparty-risk pack's `credit-store.yaml` and `collateral-store.yaml`
(`packs/*/connectors/examples/postgres/`) read the bank's domains from the lake file `bank-postgres`; each names its lake and the tables it reads. The root is `postgresql://host:port/database/schema`; user and password are `--user` and the variable named by `--password-env`
(`--set tls.enabled=true` and the lake file's other `database:` keys follow the same form). Each business day of a table is replaced by its load; a running server
sees a new load within a minute. The tables and the commit rules: the lake guide, section 2.8.

### 9.6 Apache Iceberg

```bash
python tools/drishti.py data load --store iceberg ./data/iceberg                       # the samples
python tools/drishti.py data load --store iceberg ./data/iceberg --trades 10000        # and a book, for a laptop
DRISHTI_CONNECTORS_DIR=config/connectors.examples/iceberg DRISHTI_PACKS=market-risk,counterparty-risk java -jar lib/drishti-server-*-exec.jar
```

Design: ICEBERG_CONNECTOR.md. (The loader is the server jar's; or put the demo lakes' trades in Iceberg with `lake demo-all --store`: [above](#92-mixed-delta-and-iceberg-storage).)

### 9.7 DuckDB

```bash
python tools/drishti.py data load --store duckdb data/duckdb/drishti.duckdb                              # the samples
python tools/drishti.py data load --store duckdb data/duckdb/drishti.duckdb --trades 10000 --days 3      # and a book, for a laptop
DRISHTI_CONNECTORS_DIR=config/connectors.examples/duckdb DRISHTI_PACKS=market-risk,counterparty-risk java -jar lib/drishti-server-*-exec.jar
```

No server to run: one file holds every data domain, and the server reads it in-process. Each load writes a new file and renames it
over the old one, so it can run while the server answers; the server picks it up within 10 s. The database defaults to
`DRISHTI_DUCKDB_PATH`, else `data/duckdb/drishti.duckdb`. Design: DUCKDB_CONNECTOR.md.

### 9.8 MongoDB

```bash
docker run -d --name drishti-mongo -m 2g -p 27017:27017 mongo:7 --wiredTigerCacheSizeGB 0.5
python tools/drishti.py data load --store mongodb mongodb://localhost:27017 drishti                       # the samples
python tools/drishti.py data load --store mongodb mongodb://localhost:27017 drishti --trades 10000        # and a book, for a laptop
DRISHTI_CONNECTORS_DIR=config/connectors.examples/mongodb DRISHTI_PACKS=market-risk,counterparty-risk java -jar lib/drishti-server-*-exec.jar
```

Design: MONGODB_CONNECTOR.md.

### 9.9 Redis

```bash
docker run -d --name drishti-redis -m 2g -p 6380:6379 redis:8 --maxmemory 1gb
python tools/drishti.py data load --store redis redis://localhost:6380                       # the samples
python tools/drishti.py data load --store redis redis://localhost:6380 --trades 10000        # and a book, for a laptop
DRISHTI_REDIS_URI=redis://localhost:6380 DRISHTI_CONNECTORS_DIR=config/connectors.examples/redis DRISHTI_PACKS=market-risk,counterparty-risk \
  java -jar lib/drishti-server-*-exec.jar
```

(Port 6380 on the host leaves a Redis you already run on 6379 alone.) Redis holds everything in memory: about 1 GB per million trades
a day, so keep large books for a server. Each load replaces the business days it carries (`--merge` adds to them instead). Design:
REDIS_CONNECTOR.md.

### 9.10 Aerospike

An Aerospike lake is one namespace of an Aerospike server (Community Edition is enough): Drishti Lake's tables (the set `<domain>__<table>`, a record per row, partitioned by business date), written by the one loader like Delta and Iceberg.

```bash
docker compose -f deploy/docker/compose.data.yaml up -d aerospike
python tools/drishti.py data load --store aerospike aerospike://localhost:3000/test                      # the samples
python tools/drishti.py data load --store aerospike aerospike://localhost:3000/test --trades 10000       # and a book
cp config/lakes.examples/aerospike/aerospike.yaml config/lakes/                                          # the lake file: cluster, namespace, tables
cp modules/banking/examples/lakes/bank-aerospike.yaml config/lakes/                                      # the bank's risk, credit and collateral tables
DRISHTI_AEROSPIKE_HOSTS=localhost:3000 DRISHTI_CONNECTORS_DIR=config/connectors.examples/aerospike DRISHTI_PACKS=market-risk,counterparty-risk java -jar lib/drishti-server-*-exec.jar
```

The market-risk pack's `risk-store.yaml` and the counterparty-risk pack's `credit-store.yaml` and `collateral-store.yaml` (`packs/*/connectors/examples/aerospike/`) read the
bank's domains from the lake file `bank-aerospike`; each names its lake and the tables it reads, and the hosts come from `DRISHTI_AEROSPIKE_HOSTS`. The root is
`aerospike://host:port/namespace`; user and password are `--user` and the variable named by `--password-env` (`--set tls.enabled=true` and the lake file's other `database:` keys follow
the same form). No record expires: a day leaves a table through the lake's row retention. A cluster of several nodes in the default (AP) mode is refused unless the lake file
says `accept-ap-risk: true`. The default namespace of the Docker image keeps data in memory and is too small for a million-trade book. The tables and the commit
rules: the framework's lake guide, section 2.9.

### 9.11 Apache Cassandra

Cassandra (or ScyllaDB) is yours to run; a single development node is enough for the samples. Then:

```bash
python tools/drishti.py data load --store cassandra localhost:9042 datacenter1 --create --create-keyspace 1                   # the samples, a keyspace per domain
python tools/drishti.py data load --store cassandra localhost:9042 datacenter1 --create --create-keyspace 1 --trades 10000   # and a book of 10,000 trades
cp config/connectors.examples/cassandra/*.yaml config/connectors/                                  # read the domains from Cassandra
```

Each business day is written under a new generation and switched to at the end, so a reload never shows half a day. `--ttl-days N`
expires cells after N days; `--keep-days N` drops the older days. See CASSANDRA_CONNECTOR.md.

### 9.12 JSON-lines files (no store at all)

```bash
python tools/drishti.py data load --store files                              # the samples: data/files
python tools/drishti.py data load --store files --trades 10000               # and a book of 10,000 trades over 10 days
DRISHTI_CONNECTORS_DIR=config/connectors.examples/files DRISHTI_PACKS=market-risk,counterparty-risk java -jar lib/drishti-server-*-exec.jar
```

One file per kind per business day, `data/files/<domain>/<date>/<kind>.jsonl`: see FILE_CONNECTOR.md.

### 9.13 Your own JSONL

`drishti.py data ingest` (the module `tools/ingest_jsonl.py`) loads any JSON Lines (plain documents or loader envelopes; a folder or
single files) into a Delta lake or a files store, using the layout the connectors read. A pack made by `drishti.py pack make` (or
`tools/packgen/pack_from_jsonl.py`) carries the id and date fields it needs. For a large single export use `drishti.py lake build`
instead (streamed, flat memory).

```bash
# Delta lake (default): <root>/<domain>/<kind>/business_date=...; serve with DRISHTI_DELTA_ROOT
python3 tools/drishti.py data ingest --from data/trade.jsonl --pack config/packs/my-bank --lake /tmp/lake
DRISHTI_PACKS=my-bank DRISHTI_DELTA_ROOT=/tmp/lake java -jar lib/drishti-server-*-exec.jar
# JSON-lines files (stdlib + PyYAML only): <root>/<domain>/<date>/<kind>.jsonl; serve with DRISHTI_FILES_ROOT
python3 tools/drishti.py data ingest --from your-folder/ --domain my-bank --key trade=TRADE_ID \
    --store files --root /tmp/files --dry-run
```

`--mode overwrite-dates` (default) replaces only the business dates present, so a re-run is idempotent; `append`; `replace`. Without
`--pack`, give `--domain` and `--key` per kind. Each file goes under the date in its name (`trade.2026-11-03.jsonl`), or `--as-of`, else
the business today (DATA_LAKE_GUIDE.md); `--date FIELD` only names a field whose differing rows are
counted. See
Generating a pack from JSON Lines and
CLI_REFERENCE.md.

### 9.14 Your bank's names

The demo bank is *Drishti Bank*, and its legal entities are *Drishti Bank plc* (`LE-LDN`), *Drishti Bank Securities Inc.* (`LE-NY`),
*Drishti Bank Europe AG* (`LE-FRA`) and *Drishti Securities Japan K.K.* (`LE-TKY`), with branch forms such as *Drishti Bank plc,
Singapore Branch*. To demonstrate with other names, edit `config/demo/names.yaml`:

```yaml
bank: Example Bank                       # the bank as a whole (the top of the risk hierarchy)
short-name: EXAMPLE
legal-entities:
  LE-NY: Example Securities Inc.
  LE-LDN: Example Bank plc
  LE-FRA: Example Bank Europe AG
  LE-TKY: Example Securities Japan K.K.
# branches:                              # optional: a branch's own full name
#   "Drishti Bank plc, Singapore Branch": Example Bank plc, Singapore Branch
```

The defaults are the names above, so the file changes nothing until you edit it. The names are applied **as the demo lakes are
built**: `drishti.py lake demo` and `drishti.py lake demo-all` (both take `--names FILE`, default `config/demo/names.yaml`; with
`--dry-run` they print the mapping and build nothing) rename, in every kind as it is loaded, each value that **is** an old name, and
each value that **starts with** an old name followed by a comma (a branch keeps its suffix). The committed test data
(`data/testdata`) is never rewritten. **LEIs and BICs stay as they are**: they are identifiers. In the committed data the names are in:

| Where | Field | Names |
|---|---|---|
| `core/legal-entity` (test data, lake `reference/legal-entity`) | `NAME` | the four legal entities |
| `market-risk/pnl-history` (test data, lake `risk/pnl-history`) | `NAME` | the bank, at the top of both trees' histories |
| `modules/reference_data/packs/core/samples` | `legal-entity.jsonl` `NAME`, `catalog.jsonl` subtitles | the four legal entities |
| the example packs (`examples/packs/climate-risk`, `liquidity-risk`, `operational-risk`; `finance`) | `legalEntityName`, `legalEntity.name` | the legal entities |

So after an edit rebuild those two datasets (`--only core/legal-entity,market-risk/pnl-history`, or a full `lake demo`); the VaR trees
show each legal entity by its `legal-entity` record's `NAME` (contract, example), so they follow at once. The
packs' samples, served without a lake, follow the file when their generators are run again: `python3 tools/packgen/banking/make_data.py`
(the core samples; the catalogue's subtitles too) and an example pack's `make.py`. The VaR tree's top node is named by a server setting
of its own, the VaR root name (listed in CONFIGURATION.md under the VaR
engine): the VaR tree's top name is set there.

### 9.15 The samples

The packs' samples in `modules/<module>/packs/<pack>/samples/` are what the `demo` source serves live: one JSON Lines file per kind
(`<kind>.jsonl`, one document a line, split into `<kind>.part-001.jsonl` … only above about 50 MB) and a `catalog.jsonl` listing every
sample's kind, id, title and subtitle (the type-ahead's text). The five banking packs' samples are written by

```bash
python3 tools/packgen/banking/make_data.py          # add --check to verify instead of write
```

which prints (real output on a fresh clone):

```text
wrote 2571 documents into 5 packs' samples; 271 trading test files
feeds: …/data/feeds/fixing.jsonl
```

(world-economy and news-and-markets have their own generators under `tools/packgen/`.) The plain run also writes the sample feed file
`data/feeds/fixing.jsonl` (one fixing series a line, `FIX SOFR-HISTORY`; `lake demo` writes it too). `data load` (through
`samplegen/demo_rows.py`) and `make_data.py --jsonl` or `--lake` write rows only: they never rewrite the samples, the Sutra tests or an existing feed. The samples per pack:

| Pack | Samples | Kinds | Live | On disk |
|---|---|---|---|---|
| `core` | 129 | 10 | 30 (books) | 247 KB |
| `market_data` | 220 | 20 | 119 (curves, FX, equities, indices, commodities, bonds, credit curves) | 409 KB |
| `trading` | 765 | 1 | 0 (trades do not tick; their valuations do) | 8.0 MB |
| `counterparty-risk` | 534 | 10 | 66 (netting sets) | 643 KB |
| `market-risk` | 923 | 6 | 765 (one trade valuation per trade) | 736 KB |
| `world-economy` | 9,582 | 13 | 0 | 19.0 MB |
| `news-and-markets` | 35 | 2 | 0 | 16 KB |

#### Live walks by kind

A live sample ticks while someone watches it (the `demo` source, DEMO_CONNECTOR.md).
Its `_meta.walk` (the `_meta` block keeps its lower-case keys; the paths inside the walk are the document's UPPER_SNAKE names) moves a headline **and everything that must agree with it**, so a table, a chart and a headline never
disagree. The specs are built by `tools/packgen/common/walks.py` from the finished sample; `DemoPackWalksTest` ticks every sample of
every kind below 40 times and checks the identities in the second column. The kinds of the seven packs that walk:

| Kind (pack) | Moves together, and the identity that holds after any tick | Stays still, and why |
|---|---|---|
| `ir-curve` (contract) (market_data) | one shift for the curve (a small tilt and per-tenor blur): every `ZERO_RATE` (%), every `QUOTE`, every `FORWARDS[].RATE` (%); each `DF = exp(-ZERO_RATE/100 × tenor)`; `TEN_Y` is the 10Y zero rate; `SLOPE_2S_10S` is 10Y less 2Y in bp | `MATURITY`, instruments, conventions |
| `fx-spot` (contract) | `MID` with `BID` and `ASK` by the same amount (the spread is constant); `CHANGE_1D = MID / previous close - 1`; today's `HISTORY` point is `MID` | the earlier history |
| `equity` | `PRICE`; `MARKET_CAP`; `CHANGE_1D`; today's history point and today's bar (`OHLC`: close is the price, high and low stretch, volume builds) | the bars before today, identifiers, beta |
| `equity-index` (contract) | `LEVEL`; `CHANGE_1D`; today's history point | constituents and weights (a rebalance, not a tick) |
| `commodity` | `FRONT`; today's bar (close, high, low, volume) | contract specification |
| `commodity-curve` (contract) | `FRONT` with every month (parallel, a little blur); `FRONT` is the first month; `ROLL`; `SHAPE` flips between backwardation and contango when the first two months swap | open interest (end of day) |
| `credit-curve` (contract) | `SPREAD_5Y` with every tenor's spread; `HAZARD = SPREAD / 1e4 / (1 - recovery)`; `SURVIVAL = exp(-HAZARD × tenor)`; `PD_1Y = 1 - SURVIVAL(1Y)` | recovery, clause (terms) |
| `bond` | `PRICE`; `YIELD` from the price and modified duration; `Z_SPREAD` moves against the price; today's history point | the coupon schedule, the terms |
| [`trade-valuation`](../docs/contracts/packs/market-risk.md) ([contract](../docs/contracts/packs/market-risk.md#tval-trade-valuation-trade-valuation)) (market-risk) | `MTM`; `PNL_1D = MTM - opening MTM` | the trade's terms (in the `trade` kind, which does not tick) |
| [`netting-set`](../docs/contracts/packs/counterparty-risk.md) ([contract](../docs/contracts/packs/counterparty-risk.md#nset-netting-set-netting-set)) (counterparty-risk) | each listed trade's `MTM` walks; each asset class's total (`BY_ASSET`) is its trades (plus the unlisted ones, fixed) and `NET_MTM` is the sum; `UTILISATION` moves with it (exposure itself, EE and PFE, is not stored on the netting set: the exposure engine computes it) | collateral (moves on margin calls), the agreement |
| `book` (core) | each of the ten largest trades' `MTM` (`TOP_TRADES`) walks; `MTM` is those plus the rest (fixed) | trade count and DV01 (end of day) |

The example packs in `examples/packs/` keep their own walks (key risk indicators, card and deposit accounts, LCR, intraday
liquidity, containers, vessels) in camelCase. Samples that are not `live` keep the same walk, so switching one to live
needs no other change. To see it, open `/v/ir-curve/CRV-USD-BASIS` with the demo source on (`DRISHTI_DEMO_ENABLED=true`): the 10Y cell,
the other zero rates, the discount factors, the forwards and the curve in the chart all change at each tick.

### 9.16 JSON lines: one format for every loader

Every loader except Delta Lake's reads the same JSON lines, one per entity per business day. A real line written by
`make_data.py --jsonl` (the document shortened):

```json
{"domain": "trading", "kind": "trade", "id": "MX-20000001", "date": "2026-09-17",
 "doc": "{\"SOURCE_SYSTEM\": \"MUREX\", \"TRADE_ID\": \"MX-20000001\", \"TRADE_STATUS\": \"AMENDED\", …}",
 "columns": {"TRADE_ID": "MX-20000001", …}}
```

`columns` carries the fields the pack promotes (the trading pack's `layout.trade.columns`), taken from the same document. The trade's own fields are its [contract](../../trading_systems/docs/contracts/packs/trading.md#trd-trade-trade) and a whole record, every field explained, is its [example](../../trading_systems/docs/contracts/packs/trading.md). Two
generators write it, by the load rules (DATA_LAKE_GUIDE.md): rows of several kinds or days go
in a tar of `<kind>/<YYYY-MM-DD>/rows.jsonl` folders, each row in its own date's folder, and the loaders file each row under its
folder's date (never the row's `date`, which stays in the row as data):

```bash
python3 tools/packgen/banking/make_data.py --jsonl data/build/loader-rows/banking.tar   # the samples, 10 days
python3 tools/samplegen/bulk_trades.py --trades 10000 --days 3 --jsonl data/build/loader-rows/bulk-trades.tar
```

(`make_data.py --jsonl` writes 25,430 rows over the ten days 2026-09-17 to 2026-09-30, 7,650 of them trades: 450 folders,
45 kinds a day.) A plain file, or standard input (`-`), is one kind on one date: `--as-of`, else its `.ready` file's, else its
name's (`trade.2026-09-30.jsonl`), else the business today; `bulk_trades.py --jsonl -` writes one only with `--days 1`. So any store
a new connector adds can be loaded with the same demo data.

### 9.17 The scripts

| Command | What it does |
|---|---|
| `tools/drishti.py lake demo [--lake DIR] [--as-of today\|data\|DATE] [--only …] [--with-real FILE] [--server URL] [--no-signal]` | the demo lakes from `data/testdata` (`tools/lake/demo.py`) |
| `tools/drishti.py lake build --from FILE --pack DIR --kind K …` | one Delta table from a large JSON export, streamed (`tools/lake/build.py`) |
| `tools/testdata/make_testdata.py [--check]` | writes `data/testdata` |
| `python tools/drishti.py data load --store files [root] [--trades N] [--days D]` | `samplegen/demo_rows.py` (one tar of loader rows under `<data>/build/loader-rows`), then `JsonlLoader` into `<root>/<domain>/<date>/<kind>.jsonl` |
| `python tools/drishti.py data load --store delta [root] [--trades N] [--days D]` | `samplegen/demo_rows.py` (one tar of loader rows under `<data>/build/loader-rows`), then `samplegen/load_rows.py` into Delta (no Java) |
| `python tools/drishti.py data load --store postgres [postgresql://host:port/database/schema] [--trades N] [--days D] [--user U] [--password-env VAR] [--set k=v]` | `samplegen/demo_rows.py` (one tar of loader rows under `<data>/build/loader-rows`), then `samplegen/load_rows.py --format postgres` (Drishti Lake's one loader, each business day replaced) |
| `python tools/drishti.py data load --store iceberg [root] [--trades N] [--days D] [--catalog rest --uri U --warehouse W --credential C --token T --set K=V]` | `demo_rows.py`, then Drishti Lake's one loader (`samplegen/load_rows.py --format iceberg`), one load a table, each business day replaced |
| `python tools/drishti.py data load --store duckdb [database] [--trades N] [--days D] [--keep-days N] [--memory-limit M] [--parsers N] [--threads N]` | `samplegen/demo_rows.py` (one tar of loader rows under `<data>/build/loader-rows`), then `DuckDbLoader` (samples with `--recreate`); each load builds `<database>.loading` and renames it over the database |
| `python tools/drishti.py data load --store mongodb [uri] [db] [--trades N] [--days D] [--keep-days N \| --ttl-days N] [--doc-format string\|bson]` | `samplegen/demo_rows.py` (one tar of loader rows under `<data>/build/loader-rows`), then `MongoLoader` |
| `python tools/drishti.py data load --store redis [uri] [--trades N] [--days D] [--ttl-days N] [--merge] [--publish] [--cluster]` | `samplegen/demo_rows.py` (one tar of loader rows under `<data>/build/loader-rows`), then `RedisLoader` |
| `python tools/drishti.py data load --store aerospike [aerospike://host:port/namespace] [--trades N] [--days D] [--user U] [--password-env VAR] [--set k=v]` | `samplegen/demo_rows.py` (one tar of loader rows under `<data>/build/loader-rows`), then `samplegen/load_rows.py --format aerospike` (Drishti Lake's one loader, each business day replaced) |
| `python tools/drishti.py data load --store cassandra [contact-points] [datacenter] [--create] [--create-keyspace RF] [--trades N] [--days D] [--ttl-days N] [--keep-days N]` | `samplegen/demo_rows.py` (one tar of loader rows under `<data>/build/loader-rows`), then `CassandraLoader` |
| `tools/packgen/banking/make_data.py` | the samples, `--lake` (JSONL rows, then loaded; `--no-load`), `--jsonl FILE.tar` (loader rows), `--check` |
| `tools/samplegen/load_rows.py --rows F --restated F --root R` | loads dated loader rows (JSONL) into the lake |
| `tools/samplegen/bulk_trades.py` | a large trade book for one source system: JSONL a day, then `lake build` (`--no-lake`), or loader rows (`--jsonl FILE.tar`, a tar of `trade/<YYYY-MM-DD>/` folders) |

`lake demo` and `lake build` need only the Python you run Drishti with (PyYAML, deltalake and pyarrow among its libraries, installed by `setup`). The
`data load` needs the same Python and, for every store but Delta, Java 21 or newer (found as by every tool: `drishti.java.home`,
`DRISHTI_JAVA_HOME`, `JAVA_HOME`, the PATH) and the server jar in `<home>/lib` (`python tools/drishti.py build jar`), whose loaders it runs.
