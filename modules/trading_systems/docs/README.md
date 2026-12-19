---
# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# PROPRIETARY AND CONFIDENTIAL. See the LICENSE file in the root of this repository for the full terms.
module: trading_systems
title: Trading systems
domain: trading
summary: The trade kind and the six systems that feed it (Endur, Calypso, Murex, WSS, SwapOne, ICI), one pack each; the live trade blotter and the Trading landings' figures
kinds: [trade]
---
# Trading systems
The `trading_systems` module is the trading data family: the pack `trading` (the one `trade` kind, its four derived kinds, the live blotter and the Trading landings' server part) and one pack for each source system, `endur`, `calypso`, `murex`, `wss`, `swapone` and `ici`. A source pack owns no kind: it extends `trading` and brings its own connector templates, its map of native fields to the canonical ones, its inbox rule and its deal screens; its rows carry `SOURCE_SYSTEM`. The pack is the switch (Admin -> Artifacts), off by default; who sees which system's trades is a row rule on `SOURCE_SYSTEM` (the example role `trader-<system>` of each source pack).


The live trade blotter: a live table (`blotters/trade.live.yaml`) of Rachana's engine, served at `/api/v1/rdp/tables/trade`. The trades from the
durable store, ticking from the `trade` kind's `live:` binding, editable where the site's configuration and the person's rights allow it,
each change written back through the binding's write path (a version per trade, the outbox, four eyes where the site asks, audit).

## Wiring a source system

Each system's connector (`packs/<system>/pack.yaml`, `connectors:`; a site file of the same name in `config/connectors/` is merged over it) reads
the one canonical `trade` kind through four options. The full text of the map file's forms is in the bank data guide, section 8.4.

| Option | Meaning |
|---|---|
| `lake-tables` | the table read |
| `where` | a predicate that selects this system's rows of a shared table |
| `set` | constants stamped into the rows the connector reads (and the inbox stores) |
| `map` | the native-to-canonical field map, `mappings/<system>-trade.yaml` |

**`lake-tables`.** Each shipped Delta connector reads a table of its own, so nothing is shared and no `where` is needed:

```yaml
settings:
  lake: demo
  lake-tables: trading.trade_endur      # trade_calypso, trade_murex, trade_wss, trade_swapone, trade_ici
```

The Iceberg and S3 Tables examples (`connectors/examples/iceberg.yaml`, `s3tables.yaml`) read one table, `trading.trade`, into which the loader puts every
system's trades. Then each connector must select its own rows with `where`, and the systems you do not use may be disabled.

**`where`.** A predicate over the table's columns, used when the table is shared (the ICI live connector and the file examples use it):

```yaml
settings:
  lake-tables: trading.trade            # shared by every system
  where: SOURCE_SYSTEM = 'ENDUR'        # this connector reads only Endur's rows
```

**`set`.** Constants stamped into each row, so every row names its system and the row rules and the off-switch can find it:

```yaml
settings:
  set:
    SOURCE_SYSTEM: ENDUR
```

**`map`.** The native fields to the canonical ones (`${pack.dir}` is the pack's folder):

```yaml
settings:
  map: ${pack.dir}/mappings/endur-trade.yaml
```

```yaml
# mappings/swapone-trade.yaml (excerpt)
format: 1
system: SWAPONE
kind: trade
map:
  TRADE_ID: SWAP_ID
  TRADE_STATUS: { from: LIFECYCLE, values: { LIVE: NEW, VOID: CANCELLED } }
```

**Order of work.** A row is read from the table, then selected by `where` on the stored columns, then renamed and converted by `map` from the native fields to the
canonical ones, then stamped by `set`. So `where` names the columns as the table holds them, and a rule on `SOURCE_SYSTEM` sees the value `set` wrote. When wiring a
new system, work in that order: the table and its `where`, then the map, then the `set` stamp.

### Row rules

Who sees which rows is a row rule on the role, not a connector option. Each pack ships an example role (`trader-endur`, `trader-murex`, and so on):

```yaml
roles:
  trader-murex:
    kinds: [trade]
    edit: true
    rows:
      trade: "SOURCE_SYSTEM = 'MUREX'"
    edit-systems: [MUREX]
```

A rule is a predicate over any field of the kind, so the same form restricts by desk or by product: the `trade` kind carries the desk in `TT_GROUP` and `TT_BOOK` and the product in
`PRODUCT_GROUP`, and the results and exposure kinds carry `DESK` and `ASSET_CLASS`. The kind's own column names are the ones to use:

```yaml
rows:
  trade: "SOURCE_SYSTEM = 'CALYPSO' AND TT_GROUP = 'DESK-FX'"
```

### Switching a source off

Each system is a pack, and the pack is the switch (Admin, Artifacts; the module's `source_<system>` entries say so). Off, the system's trades leave the `trade` kind and
nothing else changes: VaR is computed from the scenario PVs and is the same with every system on or off. Only at trade grain (a trade scope, `by=trade`, `by=attribute:<COLUMN>`) are
the trade details missing: the answer carries `excludes` (the systems off) and the banner `trade details from ENDUR unavailable (source switched off)`, and each affected trade is placed by the
attributes its PV records carry, else under "Unassigned". A link to a trade of a switched-off system opens a plain "Source ENDUR is switched off" page.

## Data structures

| Kind | Bound as | Fields the blotter uses |
|---|---|---|
| `trade` | `read:` the durable store; `live:` a messaging connector (Kafka, RabbitMQ, ActiveMQ) | `TRADE_ID` (key), `TRADE_VERSION` (version), `TRADE_STATUS`, `PORTFOLIO`, `TRADER_ID`, `COUNTERPARTY`, `PRODUCT_TYPE`, `BUY_SELL_CODE`, `QUANTITY`, `PRICE`, `CURRENCY`, `TRADE_DATE`, `MATURITY_DATE`, `SOURCE_UPDATE_TIME` |

The guide and tutorial: the bank data guide (`modules/banking/guides/BANK_DATA_GUIDE.md`, in the package `guides/BANK_DATA_GUIDE.md`; Help, this module's section).
