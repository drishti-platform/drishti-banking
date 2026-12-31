# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Proprietary and confidential: see the LICENSE file at the root of this repository.
"""A module's guides ship in its .dmod and Help serves them from there: every link of a page Help shows (help.yaml's pages, the manifest's
guides, tutorials and readme) names a file of the module's package or a Help address (/help/<slug>), read where the package puts the page
(content.yaml copies files in). A link to a repository file outside the module is a dead link in Help."""
from __future__ import annotations

import re
import sys
from pathlib import Path

import yaml

sys.path.insert(0, str(Path(__file__).resolve().parent))
import check_docs as cd  # noqa: E402

REPO = Path(__file__).resolve().parents[1]
IMG = re.compile(r"<img\b[^>]*\bsrc=\"([^\"]+)\"")


def copies(module: Path) -> dict[Path, Path]:
    """The files the module's content.yaml copies into its package: the place in the package -> the file it is made from."""
    f = module / "content.yaml"
    spec = (yaml.safe_load(f.read_text(encoding="utf-8")) or {}) if f.is_file() else {}
    return {(module / c["to"]).resolve(): (module / c["from"]).resolve() for c in spec.get("copy") or []}


def shipped(module: Path) -> list[Path]:
    """The pages Help shows of the module, as places in the package: help.yaml's pages, the manifest's guides, tutorials and readme."""
    manifest = yaml.safe_load((module / "module.yaml").read_text(encoding="utf-8")) or {}
    docs = manifest.get("docs") or {}
    pages: set[Path] = set()
    if docs.get("readme"):
        pages.add((module / docs["readme"]).resolve())
    if docs.get("help"):
        help_file = module / docs["help"]
        for section in (yaml.safe_load(help_file.read_text(encoding="utf-8")) or {}).get("sections") or []:
            for page in section.get("pages") or []:
                if page.get("file"):
                    pages.add((help_file.parent / page["file"]).resolve())
    for key in ("guides", "tutorials"):
        pages.update((module / g).resolve() for g in docs.get(key) or [])
    return sorted(p for p in pages if p.suffix == ".md")


def leaving_links(module: Path) -> list[str]:
    """Every link of a shipped guide that does not stay in the package, read where the package puts the guide (content.yaml copies)."""
    root = module.resolve()
    copied = copies(module)
    guides = shipped(module)
    bad = []
    for g in guides:
        source = copied.get(g, g)
        if not source.is_file():
            bad.append(f"{g.relative_to(REPO)}: the guide the module names is not there")
            continue
        text = re.sub(r"(?s)```.*?```", "", source.read_text(encoding="utf-8"))
        targets = [m.group(1) or m.group(2) for m in cd.LINK.finditer(text)] + IMG.findall(text)
        for t in targets:
            if re.match(r"[a-z][a-z0-9+.-]*:", t) or t.startswith(("#", "/help/")):
                continue
            path = t.partition("#")[0]
            dest = (g.parent / path).resolve()
            where = f"{g.relative_to(REPO)}: {t}"
            if not dest.is_relative_to(root):
                bad.append(f"{where} leaves the module")
            elif not (dest.is_file() or dest in copied):
                bad.append(f"{where} names no file of the package")
    return bad


def test_every_link_of_a_shipped_guide_stays_in_the_module():
    bad = [b for m in sorted((REPO / "modules").glob("*/module.yaml")) for b in leaving_links(m.parent)]
    assert not bad, "\n".join(bad)


def test_a_link_out_of_the_module_is_named(tmp_path):
    m = tmp_path / "modules" / "demo"
    (m / "docs").mkdir(parents=True)
    (m / "module.yaml").write_text("docs:\n  readme: docs/README.md\n", encoding="utf-8")
    (m / "docs" / "README.md").write_text("[out](../../../docs/X.md) [pic](../../../docs/a.png) [in](README.md#a)\n", encoding="utf-8")
    global REPO
    saved, REPO = REPO, tmp_path
    try:
        bad = leaving_links(m)
    finally:
        REPO = saved
    assert len(bad) == 2 and all("leaves the module" in b for b in bad), bad
