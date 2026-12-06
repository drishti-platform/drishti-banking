# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""Records the console's stand-in answers (tests/console/answers) from a REAL server.

Start the framework's server with the two packages installed (``tools/app.py install``), the distribution named by path or name, then::

    python3 tools/record_answers.py --server http://127.0.0.1:<port> --name banking      # bootstrap-banking.json
    python3 tools/record_answers.py --server http://127.0.0.1:<port> --admin-pages       # admin-pages.json

One server per distribution (all, risk, banking, finance, public-sector). The answer is written as the server gave it, less its digest (the stand-in
computes its own). tests/console/test_recorded_answers.py holds the recordings to this repository's modules."""
from __future__ import annotations

import argparse
import json
import urllib.request
from pathlib import Path

ANSWERS = Path(__file__).resolve().parents[1] / "tests" / "console" / "answers"


def get(server: str, path: str) -> dict:
    with urllib.request.urlopen(server.rstrip("/") + path, timeout=60) as r:
        return json.load(r)


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("--server", required=True)
    ap.add_argument("--name", help="the distribution's short name: writes bootstrap-<name>.json")
    ap.add_argument("--admin-pages", action="store_true", help="writes admin-pages.json (an administrator's answer)")
    a = ap.parse_args(argv)
    if a.name:
        doc = get(a.server, "/api/v1/console/bootstrap")
        doc.pop("digest", None)
        (ANSWERS / f"bootstrap-{a.name}.json").write_text(json.dumps(doc, indent=2, sort_keys=True, ensure_ascii=False) + "\n", encoding="utf-8")
    if a.admin_pages:
        pages = get(a.server, "/api/v1/me/console")["admin-pages"]
        (ANSWERS / "admin-pages.json").write_text(json.dumps({"admin-pages": pages}, indent=2) + "\n", encoding="utf-8")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
