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

"""This repository's own documentation guards (the framework holds none of this application's documents, so it cannot guard them):

  links     every relative link and image of every Markdown file resolves to a file of this repository, and a #fragment to a heading of it
  headers   every source and document file carries the copyright header (Markdown inside an HTML comment, YAML and Python as comments)
  rot       no unfinished marker (TODO, FIXME, TBD, "coming soon"), no link into a framework checkout (../drishti*, /home/...), no Markdown
            file of docs/ that no other document links to

    python3 tools/check_docs.py          # prints the problems; exit 1 when there are any
"""
from __future__ import annotations

import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MARK = "Copyright (c) 2026 Ashutosh Sinha"
HEADER_SUFFIXES = {".md", ".py", ".yaml", ".yml", ".java", ".js", ".html", ".xml", ".sh", ".ps1"}
SKIP_PARTS = {"connector-upgrade", "target", "__pycache__", "node_modules", "testdata", "fixtures", "samples", "recorded", "answers", "snapshots"}
LINK = re.compile(r"(?<!\!)\[[^\]\n]*\]\(([^)\s]+)(?:\s+\"[^\"]*\")?\)|!\[[^\]\n]*\]\(([^)\s]+)\)")
ROT = re.compile(r"\b(TODO|FIXME|TBD|XXX)\b|coming soon", re.IGNORECASE)
FRAMEWORK_PATH = re.compile(r"\]\((?:\.\./)+drishti[a-z-]*/|/home/[a-z]+/")


def tracked() -> list[Path]:
    out = subprocess.run(["git", "-C", str(ROOT), "ls-files", "-z"], capture_output=True, check=True).stdout.decode("utf-8", "ignore")
    return [ROOT / f for f in out.split("\0") if f and not (set(Path(f).parts) & SKIP_PARTS)]


def slug(heading: str) -> str:
    s = re.sub(r"[`*_]", "", heading.strip().lower())
    s = re.sub(r"[^\w\- ]", "", s, flags=re.UNICODE)
    return s.replace(" ", "-")


def anchors(p: Path) -> set[str]:
    text = p.read_text(encoding="utf-8", errors="ignore")
    named = {m.group(1) for m in re.finditer(r"<a\s+(?:id|name)=\"([^\"]+)\"", text)}      # an explicit anchor (the contract pages' example-<pack>-<kind>)
    return {slug(m.group(1)) for m in re.finditer(r"(?m)^#{1,6}\s+(.+?)\s*#*\s*$", text)} | {slug(n) for n in named}


def markdown(files: list[Path]) -> list[Path]:
    return [p for p in files if p.suffix == ".md"]


def links(files: list[Path]) -> list[str]:
    bad = []
    for p in markdown(files):
        text = re.sub(r"(?s)```.*?```", "", p.read_text(encoding="utf-8", errors="ignore"))
        for m in LINK.finditer(text):
            target = m.group(1) or m.group(2)
            if re.match(r"[a-z][a-z0-9+.-]*:", target) or target.startswith("#") and False:
                continue
            path, _, frag = target.partition("#")
            dest = p if not path else (p.parent / path).resolve()
            if path and not dest.exists():
                bad.append(f"link {p.relative_to(ROOT)}: {target} does not exist")
            elif frag and dest.suffix == ".md" and dest.is_file() and slug(frag) not in anchors(dest):
                bad.append(f"link {p.relative_to(ROOT)}: {target} names no heading")
    return bad


def headers(files: list[Path]) -> list[str]:
    return [f"header {p.relative_to(ROOT)}: no copyright header" for p in files
            if p.suffix in HEADER_SUFFIXES and p.is_file() and MARK not in p.read_text(encoding="utf-8", errors="ignore")[:2000]]


def rot(files: list[Path]) -> list[str]:
    bad, md = [], markdown(files)
    for p in md:
        text = p.read_text(encoding="utf-8", errors="ignore")
        for n, line in enumerate(text.splitlines(), 1):
            if ROT.search(line):
                bad.append(f"rot {p.relative_to(ROOT)}:{n}: unfinished marker")
            if FRAMEWORK_PATH.search(line):
                bad.append(f"rot {p.relative_to(ROOT)}:{n}: a link into a checkout on a disk")
    linked = set()
    for p in md:
        for m in LINK.finditer(p.read_text(encoding="utf-8", errors="ignore")):
            t = (m.group(1) or m.group(2)).partition("#")[0]
            if t and not re.match(r"[a-z][a-z0-9+.-]*:", t):
                linked.add((p.parent / t).resolve())
    for p in md:
        rel = p.relative_to(ROOT).parts
        if rel[0] == "docs" and rel[1] != "plans" and p.name != "README.md" and p.resolve() not in linked:   # docs/plans are internal design notes: no customer document links to them
            bad.append(f"rot {p.relative_to(ROOT)}: no document links to it")
    return bad


def problems() -> list[str]:
    files = tracked()
    return links(files) + headers(files) + rot(files)


if __name__ == "__main__":
    found = problems()
    print("\n".join(found) if found else "docs guards: clean")
    sys.exit(1 if found else 0)
