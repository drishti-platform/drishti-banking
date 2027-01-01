# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The console hosting banking's real console part (``modules/banking`` of this repository), so its declared API answers at /m/banking/api/.
The framework's test helpers (``module_api_fake``) name no application; this one is the application's own."""
from __future__ import annotations

import dataclasses
import tempfile
import time
from pathlib import Path

from core.module_parts import ModuleParts, Snapshot
from module_api_fake import WEB, host

APP = Path(__file__).resolve().parents[2]
BANKING = APP / "modules" / "banking"
TRADING = APP / "modules" / "trading_systems"


def host_banking(app, monkeypatch=None, tmp_path: Path | None = None) -> ModuleParts:
    """The console hosting banking's real console part. A test that owns its app for the module (no ``monkeypatch``) just sets it."""
    if monkeypatch is not None:
        return _with_doors(host(app, monkeypatch, tmp_path, BANKING))
    parts = ModuleParts(Path(tempfile.mkdtemp(prefix="drishti-parts-")), WEB, 1e9)
    found, refused = {}, {}
    parts._read("banking", BANKING, "server", found, refused)
    assert not refused, refused
    parts.snapshot = Snapshot(found, {}, {}, "test")
    parts._checked = time.monotonic()
    app.state._state["module_parts"] = parts
    app.state.editions.modules.parts = parts
    return parts


def _with_doors(parts: ModuleParts) -> ModuleParts:
    """The part with its playground and Admin doors as the server's own rule makes them: without them the console draws neither."""
    import server_answers

    part = parts.snapshot.parts["banking"]
    doors = {(d["kind"], d["id"]): d for d in server_answers.doors_of(BANKING, kinds=("playground", "admin"))}
    parts.snapshot.parts["banking"] = dataclasses.replace(part, doors={**part.doors, **doors})
    return parts


def host_shipped(app) -> ModuleParts:
    """The console hosting every console part the stand-in server lists as shipped (``server_answers._shipped``: the framework's folder modules and
    this application's two), as a console of a server with them all loaded does."""
    import server_answers

    parts = ModuleParts(Path(tempfile.mkdtemp(prefix="drishti-parts-")), WEB, 1e9)
    found, refused = {}, {}
    for mid, (folder, _version, _title) in server_answers._shipped().items():
        parts._read(mid, folder, "server", found, refused)
    assert not refused, refused
    parts.snapshot = Snapshot(found, {}, {}, "test")
    parts._checked = time.monotonic()
    app.state._state["module_parts"] = parts
    app.state.editions.modules.parts = parts
    return parts


def host_both(app) -> ModuleParts:
    """The console hosting both of this application's console parts (banking and trading_systems), for a console of a test's own that owns its app."""
    parts = ModuleParts(Path(tempfile.mkdtemp(prefix="drishti-parts-")), WEB, 1e9)
    found, refused = {}, {}
    for folder in (BANKING, TRADING):
        parts._read(folder.name, folder, "server", found, refused)
    assert not refused, refused
    parts.snapshot = Snapshot(found, {}, {}, "test")
    parts._checked = time.monotonic()
    app.state._state["module_parts"] = parts
    app.state.editions.modules.parts = parts
    return parts
