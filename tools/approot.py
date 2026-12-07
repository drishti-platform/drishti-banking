# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The folder the framework's resolver reads when it must see the framework's modules and this application's together: ``target/resolve-root``,
made of links (the framework's stock module folders, this repository's two, and the framework's config, data and docs). Nothing is written into
the framework. ``patch_resolver()`` makes the framework's ``resolved.repository`` read it."""
from __future__ import annotations

from pathlib import Path

import framework

APP = Path(__file__).resolve().parents[1]
MODULES = ("banking", "trading_systems")


def resolve_root() -> Path:
    fw = framework.root()
    root = APP / "target" / "resolve-root"
    (root / "modules").mkdir(parents=True, exist_ok=True)
    links = {p.name: p for p in (fw / "modules").iterdir() if p.is_dir()}
    links.update({mid: APP / "modules" / mid for mid in MODULES})
    pairs = [(root / "modules" / n, t) for n, t in links.items()] + [(root / n, fw / n) for n in ("config", "data", "docs") if (fw / n).exists()]
    (root / "tools").mkdir(exist_ok=True)
    pairs.append((root / "tools" / "testdata", APP / "tools" / "testdata"))        # the edited trades the sample audit adds
    for link, target in pairs:
        if not (link.is_symlink() and link.resolve() == target.resolve()):
            try:                                       # pytest-xdist workers make it together: one wins, the others find it made
                if link.is_symlink() or link.exists():
                    link.unlink()
                link.symlink_to(target, target_is_directory=True)
            except (FileExistsError, FileNotFoundError):
                pass
    return root


def patch_resolver() -> Path:
    import resolved
    root, original = resolve_root(), resolved.repository
    resolved.repository = lambda r=None, connectors=None: original(r or root, connectors)
    return root
