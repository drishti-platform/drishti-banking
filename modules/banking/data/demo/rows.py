#!/usr/bin/env python3
# Project Drishti · Any data. Any domain. One grammar.
#
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
# All rights reserved.
#
# PROPRIETARY AND CONFIDENTIAL.
#
# This file is the confidential and proprietary property of Ashutosh Sinha.
# Unauthorised copying, use, modification, distribution or disclosure of this
# file, via any medium, is strictly prohibited except with the express prior
# written permission of the copyright holder.
#
# See the LICENSE file in the root of this repository for the full terms.

"""Banking's demo-rows generator: the hook ``drishti.py data load`` asks of a module that brings its own demo data
(docs/guides/CLI_REFERENCE.md, ``data load``). It is the module's only trade generator for ``--trades N`` and is self-contained: it ships
in the module's own .dmod beside its schema (``trade.schema.json``) and reaches the framework's neutral generator
(``tools/bench/schemagen.py``) and calendar through ``DRISHTI_FRAMEWORK``, which ``demo_rows.py`` sets.

    python rows.py --out DIR --days N --as-of YYYY-MM-DD [--trades N] [--seed S] [--max-trades M]

With no ``--trades`` it writes nothing (the stock samples of the installed packs are the framework's). With ``--trades N`` it writes ONE tar
``DIR/banking-trades.tar`` of ``trade/<YYYY-MM-DD>/rows.jsonl`` folders: the N trades of a book, shown on each of the last ``--days``
business days that follow their trade date (so a day lists the trades booked by then, and a trade's id is the same every day). A row is a
loader row ``{"domain", "kind", "table", "id", "date", "doc", "columns"}``; ``doc`` is a trade of the trading pack's trade contract (TRD) in
the production-shaped Endur UPPER_SNAKE names with its LEGS (cash flows) and EVENTS, ``columns`` the fields the trading pack promotes.

The rows are the same for the same seed, N, days and as-of date, byte for byte. By default at most 10,000 trades: a bigger book is
asked for with ``--max-trades`` or ``DRISHTI_DEMO_MAX_TRADES`` (a scale test; tools/samplegen/bulk_trades.py writes the large books)."""
from __future__ import annotations

import argparse
import json
import os
import random
import sys
import tarfile
import tempfile
import zlib
from datetime import date, timedelta
from pathlib import Path

HERE = Path(__file__).resolve().parent
SCHEMA = HERE / "trade.schema.json"
MAX_TRADES = 10_000
TABLE, DOMAIN = "trade", "trading"
OPTION_AFTER = "PRODUCT_SUB_GROUP"                      # OPTION_TYPE and STRIKE_PRICE follow it, as in the contract's field order
UNITS = {"ComSwap": "MMBTU", "ComFut": "MMBTU", "Commodity": "MMBTU"}


class Refused(RuntimeError):
    """Said in words on stderr, exit code 2."""


def framework() -> Path:
    given = (os.environ.get("DRISHTI_FRAMEWORK") or os.environ.get("DRISHTI_HOME") or "").strip()
    if not given:
        raise Refused("DRISHTI_FRAMEWORK is not set: the demo rows are made with the framework's generators; run this through "
                      "`drishti.py data load`, or set it to the framework's folder")
    fw = Path(given).expanduser().resolve()
    if not (fw / "tools" / "bench" / "schemagen.py").is_file():
        raise Refused(f"{fw} has no tools/bench/schemagen.py: DRISHTI_FRAMEWORK must name the framework's folder (a checkout or an install)")
    for rel in ("tools", "tools/lake", "tools/packgen/common"):
        if str(fw / rel) not in sys.path:
            sys.path.insert(0, str(fw / rel))
    return fw


def business_days(end: date, n: int) -> list[date]:
    from samplegen.dates import Calendar
    cal = Calendar.of("USNY")
    out, d = [], end
    while len(out) < n:
        if cal.is_business_day(d):
            out.append(d)
        d -= timedelta(days=1)
    return sorted(out)


def _plus(iso: str, days: int) -> str:
    return (date.fromisoformat(iso) + timedelta(days=days)).isoformat()


def trade_doc(row: dict, seed: int) -> dict:
    """The schema's header fields of one trade, in the contract's order, with its option, LEGS and EVENTS (all from the trade's own seed)."""
    rng = random.Random(seed * 1_000_003 + zlib.crc32(row["TRADE_ID"].encode()))
    doc = {}
    for k, v in row.items():
        doc[k] = v
        if k == OPTION_AFTER:
            doc["OPTION_TYPE"], doc["STRIKE_PRICE"] = None, None
    doc["STRATEGY"] = None
    ccy, notional = row["CURRENCY"], round(row["QUANTITY"] * row["PRICE"], 2)
    swap = row["PRODUCT_TYPE"] == "ComSwap"
    legs = []
    for n, kind in enumerate(("FIXED", "FLOAT") if swap else ("FIXED",), start=1):
        flows, start = [], row["START_DATE"]
        for m in range(3):
            first, last = _plus(start, 30 * m), _plus(start, 30 * m + 29)
            flows.append({"FLOW_ID": f"{50_000_000 + (int(row['TRADE_ID']) % 1_000_000) * 100 + n * 10 + m}", "FLOW_TYPE": "Fixed price" if kind == "FIXED" else "Floating price",
                          "NOTIONAL": round(notional / 3, 2), "RATE": str(row["PRICE"]) if kind == "FIXED" else "", "FLOAT_SPREAD": "",
                          "START_DATE": first, "END_DATE": last, "PAYMENT_DATE": _plus(last, 7), "RATE_DETERMINATION_DATE": last,
                          "FIRST_RESET_DATE": first, "LAST_RESET_DATE": last, "STRIKE_PRICE": row["PRICE"], "RESETS": []})
        legs.append({"LEG_ID": str(n), "LEG_TYPE": kind, "LEG_ECONOMIC_TYPE": "Fixed price" if kind == "FIXED" else "Floating price", "CURRENCY": ccy,
                     "LEASE_CURRENCY": ccy, "FLOAT_SPREAD": "", "PRICE_UNIT": UNITS.get(row["PRODUCT_TYPE"], ""), "NOTIONAL": notional,
                     "DISCOUNT_INDEX": f"DISC-{ccy}", "SPOT_CONVERSION_FACTOR": "1", "PHYSICAL_LOCATION_NAME": "", "INDEX_LOCATION_NAME": "",
                     "RESET_FIXING_SHIFT": "", "RESET_HOLIDAY_SCHEDULE": None, "RESET_CONVENTION": "", "EMISSIONS_VINTAGE_MIN": "",
                     "EMISSIONS_VINTAGE_MAX": "", "EMISSIONS_VINTAGE_DELIVERY_TYPE": "", "SETTLEMENT_TYPE": "Cash Settlement", "NY_CURVE_FLAG": "",
                     "NUM_RRDC_REC": "", "NUM_PROFILE_REC": "", "DAILY_VOLUME": str(int(row["QUANTITY"] // 30)),
                     "INDEX": {"NAME": "NG-HENRY-HUB" if kind == "FLOAT" else "", "GROUP": "", "SUB_GROUP": ""}, "CASH_FLOWS": flows})
    events = [{"LEG_ID": "1", "EVENT_ID": f"{90_000_000 + int(row['TRADE_ID']) % 10_000_000}", "EVENT_NUMBER": 1,
               "EVENT_TYPE": "AMENDMENT" if row["TRADE_STATUS"] == "AMENDED" else "RESET", "PAYMENT_TYPE": "Fee" if rng.random() < 0.5 else "Fixing",
               "EVENT_DATE": row["START_DATE"], "AMOUNT": round(rng.uniform(100, 100_000), 2), "CURRENCY": ccy, "SEQUENCE_NUMBER": 1,
               "VAULT_LOCATION_ALLOCATION": "", "NY_CURVE_FLAG": ""}]
    doc["LEGS"], doc["EVENTS"] = legs, events
    return doc


def limit(asked: int | None) -> int:
    env = (os.environ.get("DRISHTI_DEMO_MAX_TRADES") or "").strip()
    try:
        return asked if asked else int(env) if env else MAX_TRADES
    except ValueError:
        raise Refused(f"DRISHTI_DEMO_MAX_TRADES={env} is not a number") from None


def write(out: Path, *, days: int, end: date, trades: int, seed: int, cap: int | None = None) -> Path:
    cap = limit(cap)
    if not 0 < trades <= cap:
        raise Refused(f"--trades {trades}: the demo book is 1 to {cap:,} trades (--max-trades or DRISHTI_DEMO_MAX_TRADES raises the limit for a scale test)")
    fw = framework()
    import importlib.util
    spec = importlib.util.spec_from_file_location("drishti_schemagen", fw / "tools" / "bench" / "schemagen.py")
    sg = importlib.util.module_from_spec(spec)
    sys.modules["drishti_schemagen"] = sg
    spec.loader.exec_module(sg)
    schema = sg.load(SCHEMA)
    layout = None
    try:
        from samplegen.layout import layouts_for_domain, promote
        layout = layouts_for_domain(DOMAIN).get("trade")
    except Exception:                      # a site without the trading pack's layout: documents only, as the stock rows then are
        layout = None
    names = dict(zip(layout.names, layout.columns)) if layout else {}
    book = [trade_doc(r, seed) for r in schema.rows("trade", seed=seed, day=end, start=0, count=trades)]
    book.sort(key=lambda d: d["TRADE_DATE"])
    tar_path = out / "banking-trades.tar"
    out.mkdir(parents=True, exist_ok=True)
    with tarfile.open(tar_path, "w", format=tarfile.USTAR_FORMAT) as tar, tempfile.TemporaryDirectory(dir=out) as tmp:
        for d in business_days(end, days):
            f = Path(tmp) / f"{d.isoformat()}.jsonl"
            with open(f, "w", encoding="utf-8") as fh:
                for doc in book:
                    if doc["TRADE_DATE"] > d.isoformat():
                        break
                    row = {"domain": DOMAIN, "kind": "trade", "table": TABLE, "id": doc["TRADE_ID"], "date": d.isoformat(),
                           "doc": json.dumps(doc, ensure_ascii=False)}
                    if layout:
                        row["columns"] = {names[k]: v for k, v in promote(doc, layout).items()}
                    fh.write(json.dumps(row, ensure_ascii=False) + "\n")
            info = tarfile.TarInfo(f"{TABLE}/{d.isoformat()}/rows.jsonl")
            info.size, info.mtime, info.mode = f.stat().st_size, 0, 0o644
            with open(f, "rb") as fh:
                tar.addfile(info, fh)
    return tar_path


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("--out", required=True, help="the folder the tar is written to")
    ap.add_argument("--days", type=int, default=10)
    ap.add_argument("--as-of", default=None, help="the last business day (default: the business day on or before today)")
    ap.add_argument("--trades", type=int, default=0, help="the book's trades; 0 writes nothing")
    ap.add_argument("--seed", type=int, default=20261214)
    ap.add_argument("--max-trades", type=int, default=None)
    a = ap.parse_args(argv)
    if not a.trades:
        print("banking demo rows: no --trades, nothing to write (the stock samples are the framework's)")
        return 0
    try:
        framework()
        end = date.fromisoformat(a.as_of) if a.as_of else date.today()
        end = business_days(end, 1)[0]
        tar = write(Path(a.out), days=a.days, end=end, trades=a.trades, seed=a.seed, cap=a.max_trades)
    except Refused as e:
        print(f"banking demo rows: {e}", file=sys.stderr)
        return 2
    print(f"banking demo rows: {a.trades:,} trades, {a.days} days to {end} in {tar.name}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
