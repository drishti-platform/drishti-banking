# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""LOCAL ONLY: ``lake demo --with-real FILE[,FILE]`` adds real trade extracts (a JSON array of trades, as endur.json) to a local lake: the
trades themselves, a counterparty record for each real counterparty, an ISDA agreement and a netting set per counterparty and legal entity
holding its real trades. Nothing is written to the test data. The framework's lake build calls ``build(paths)`` through the test data's
``local-extras:`` (tools/itlake.py names it); it answers {test-data folder: {id: document text}}."""
from __future__ import annotations

import json
import pathlib
import re
import sys

HERE = pathlib.Path(__file__).resolve().parent


class RealExtras:
    """LOCAL ONLY: documents for the real counterparties of real trade extracts, with netting sets holding the real trades."""

    def __init__(self, paths: list[str]):
        self.paths = [pathlib.Path(p).expanduser() for p in paths]

    def trades(self) -> list[dict]:
        sys.path.insert(0, str(HERE))
        import schema as TS
        out: dict[str, dict] = {}
        for p in self.paths:
            data = json.loads(p.read_text(encoding="utf-8"))
            rows = data if isinstance(data, list) else (data.get("TRADES") or data.get("trades") or [data])
            for t in rows:
                d = TS.text_ids(TS.rename(t))                # a real extract's numeric ids (TRADE_ID, LEG_ID ...) become their text
                out[str(d.get("TRADE_ID"))] = d
        return list(out.values())

    @staticmethod
    def slug(name: str) -> str:
        return re.sub(r"[^A-Z0-9]+", "-", str(name).upper()).strip("-") or "UNNAMED"

    def build(self) -> dict[str, dict[str, str]]:
        """folder -> {id: json}: the extra documents per test-data folder."""
        trades = self.trades()
        extras: dict[str, dict[str, str]] = {}
        by_cp: dict[str, list[dict]] = {}
        for t in trades:
            system = str(t.get("SOURCE_SYSTEM") or "ENDUR").lower()
            folder = f"trades/{system if system in ('endur', 'calypso', 'murex') else 'endur'}"
            extras.setdefault(folder, {})[str(t["TRADE_ID"])] = json.dumps(t, separators=(",", ":"))
            by_cp.setdefault(str(t.get("COUNTERPARTY") or ""), []).append(t)
        for cp, ts in sorted(by_cp.items()):
            if not cp:
                continue
            first = lambda f: next((t.get(f) for t in ts if t.get(f) not in (None, "")), "")  # noqa: E731
            slug = self.slug(cp)
            agr = f"AGR-{slug}-ISDA"
            sets: dict[str, list[dict]] = {}
            for t in ts:
                le = t.get("LEGAL_ENTITY") or ""
                sets.setdefault(f"NS-{slug}-{self.slug(le) if le else 'ALL'}", []).append(t)
            for ns, members in sets.items():
                rows = []
                for t in members:
                    leg = (t.get("LEGS") or [{}])[0]
                    rows.append({"TRADE_ID": t["TRADE_ID"], "PRODUCT": t.get("PRODUCT_SUB_TYPE") or t.get("PRODUCT_TYPE"),
                                 "ASSET_CLASS": t.get("PRODUCT_GROUP") or "Commodity", "CURRENCY": t.get("CURRENCY") or "", "BOOK": t.get("PORTFOLIO") or "",
                                 "NOTIONAL": leg.get("NOTIONAL") or 0, "MATURITY": t.get("MATURITY_DATE") or "", "MTM": 0})
                extras.setdefault("counterparty-risk/netting-set", {})[ns] = json.dumps({
                    "NETTING_SET_ID": ns, "TRADE_COUNT": len(members), "NET_MTM": 0, "TRADES": rows, "TRADE_IDS": [str(t["TRADE_ID"]) for t in members],
                    "COUNTERPARTY": cp, "AGREEMENT": agr, "LEGAL_ENTITY": members[0].get("LEGAL_ENTITY") or "", "NETTING_ENFORCEABLE": True,
                    "SOURCE": "local extract (lake demo --with-real)"}, separators=(",", ":"))
            extras.setdefault("counterparty-risk/agreement", {})[agr] = json.dumps({
                "AGREEMENT_ID": agr, "TYPE": "ISDA 2002 Master", "COUNTERPARTY_NAME": cp, "CLOSE_OUT_NETTING": "Enforceable", "COUNTERPARTY": cp,
                "SOURCE": "local extract (lake demo --with-real)"}, separators=(",", ":"))
            extras.setdefault("core/counterparty", {})[cp] = json.dumps({
                "COUNTERPARTY_ID": cp, "NAME": cp, "COUNTRY_OF_RISK": first("COUNTERPARTY_COUNTRY_OF_RISK"), "UEN": first("COUNTERPARTY_UEN"),
                "LEGAL_ENTITY": first("LEGAL_ENTITY"), "INTERNAL_EXTERNAL_CODE": first("INTERNAL_EXTERNAL_CODE"),
                "NETTING_SETS": [{"ID": ns, "AGREEMENT": agr, "TRADES": len(m), "NET_MTM": 0} for ns, m in sets.items()],
                "SOURCE": "local extract (lake demo --with-real)"}, separators=(",", ":"))
        return extras


def build(paths: list[pathlib.Path]) -> dict[str, dict[str, str]]:
    """folder -> {id: json}: the extra documents per test-data folder for the given extracts."""
    return RealExtras([str(p) for p in paths]).build()
