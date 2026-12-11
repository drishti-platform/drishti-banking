#!/usr/bin/env python3
# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.

"""Banking's ``trades`` schema (tools/bench/schemas/trades.schema.json) for the framework's neutral generator (tools/bench/schemagen.py of the
framework, found through DRISHTI_FRAMEWORK): with the same seed it writes the very rows the framework's pivot benchmark made before the generator
was neutral (``trade_row`` of tools/bench/pivot_bench.py, i10a). The SHA-256 below are those rows' (JSON Lines, compact separators, one
line a row), taken from that function before it was removed; one small run (a few hundred trades) goes through the pivot benchmark's own
view of the schema."""
import hashlib
import importlib.util
import json
import os
import sys
import unittest
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SCHEMA = ROOT / "tools" / "bench" / "schemas" / "trades.schema.json"

#: (business date, first index, rows, seed, counterparties) -> sha256 of the lines of i10a's trade_row
GOLDEN = {
    (date(2026, 10, 30), 0, 2000, 20261102, 250000): "a89604c0b8f2e5ecb0233b0ea17bdd4994d7e62f948c4541a925f84bd1def229",
    (date(2026, 3, 2), 7000, 1000, 5, 1000): "ce304de40ab9119a5da913606d805856ee01b0c8f4148f560598b7c1756b6fce",
}
FIRST_ROW = ('{"TRADE_ID":"BT-0000007000","BUSINESS_DATE":"2026-03-02","TRADE_DATE":"2025-07-23","VALUE_DATE":"2025-07-25","MATURITY_DATE":"2035-07-21",'
             '"DESK":"FX-TKY","BOOK":"FX-TKY-B0","LEGAL_ENTITY":"LE-US","REGION":"APAC","PRODUCT_GROUP":"FX","PRODUCT_TYPE":"FX_SPOT",'
             '"INSTRUMENT":"FX-JPY-10Y","CURRENCY":"JPY","COUNTERPARTY":"CP-000289","CPTY_RATING":"A","CPTY_COUNTRY":"GB","TRADER":"T040",'
             '"STRATEGY":"S25","TRADE_STATUS":"AMENDED","BUY_SELL":"BUY","NOTIONAL":251833.54,"NOTIONAL_USD":1687.28,"PRICE":88.1704,'
             '"QUANTITY":9513,"MTM":513.86,"MTM_USD":3.44,"PNL_1D":228.89,"PNL_MTD":-430.68,"PNL_YTD":-3737.73,"DV01":248.23,"CS01":0.0,'
             '"VEGA":-34.65,"DELTA":-0.3971,"GAMMA":0.02293,"FX_RATE":0.0067,"TENOR_YEARS":10,"COUPON":0.02406,"SPREAD_BP":420.5,"VERSION":1,'
             '"UPDATED_AT":"2026-03-02T16:40:00Z"}')


def generator():
    fw = os.environ.get("DRISHTI_FRAMEWORK") or os.environ.get("DRISHTI_HOME")
    if not fw:
        raise unittest.SkipTest("DRISHTI_FRAMEWORK is not set: the neutral generator is the framework's tools/bench/schemagen.py")
    path = Path(fw).expanduser() / "tools" / "bench" / "schemagen.py"
    if not path.is_file():
        raise unittest.SkipTest(f"{path} is not there: the framework is older than the neutral generator")
    if "drishti_schemagen" not in sys.modules:
        spec = importlib.util.spec_from_file_location("drishti_schemagen", path)
        mod = importlib.util.module_from_spec(spec)
        sys.modules["drishti_schemagen"] = mod
        spec.loader.exec_module(mod)
    return sys.modules["drishti_schemagen"]


class TradesSchemaTest(unittest.TestCase):
    def test_the_schema_reproduces_the_rows_of_the_old_trade_row_byte_for_byte(self):
        sg = generator()
        schema = sg.load(SCHEMA)
        for (day, start, n, seed, cpties), want in GOLDEN.items():
            lines = [json.dumps(r, separators=(",", ":")) for r in schema.rows("trade", seed=seed, day=day, start=start, count=n,
                                                                              params={"cpties": cpties})]
            self.assertEqual(len(lines), n)
            self.assertEqual(hashlib.sha256("\n".join(lines).encode()).hexdigest(), want, f"{day} from {start}, seed {seed}")
            if start == 7000:
                self.assertEqual(lines[0], FIRST_ROW)

    def test_the_schema_has_the_forty_columns_and_the_views_the_pivot_benchmark_asked_of_trades(self):
        sg = generator()
        schema = sg.load(SCHEMA)
        self.assertEqual(len(schema.kinds["trade"].columns), 40)
        self.assertEqual((schema.bench["source"], schema.bench["key"]), ("bench_trade", "TRADE_ID"))
        self.assertEqual(sorted(schema.bench["views"]), ["V1", "V2", "V3", "V4", "V5"])
        self.assertEqual(schema.params, {"cpties": 250000})

    def test_a_small_run_through_the_framework_cli_by_name_and_by_application_folder(self):
        import tempfile
        sg = generator()
        old = os.environ.get("DRISHTI_APP_HOME")
        os.environ["DRISHTI_APP_HOME"] = str(ROOT)
        try:
            with tempfile.TemporaryDirectory() as d:
                out = Path(d) / "trades"
                code = sg.main(["generate", "--schema", "trades", "--out", str(out), "--days", "2", "--rows", "300", "--param", "cpties=50"])
                self.assertEqual(code, 0)
                names = sorted(p.name for p in out.iterdir())
                self.assertEqual(names, ["bench_trade.2026-10-29.jsonl", "bench_trade.2026-10-30.jsonl"])
                rows = [json.loads(x) for p in out.iterdir() for x in p.read_text(encoding="utf-8").splitlines()]
                self.assertEqual(len(rows), 600)
                self.assertEqual(len({r["TRADE_ID"] for r in rows}), 600)
                self.assertTrue(all(r["COUNTERPARTY"] <= "CP-000049" for r in rows))
        finally:
            if old is None:
                os.environ.pop("DRISHTI_APP_HOME", None)
            else:
                os.environ["DRISHTI_APP_HOME"] = old


if __name__ == "__main__":
    unittest.main()
