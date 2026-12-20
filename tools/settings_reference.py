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

"""The settings reference of Drishti Banking: every setting this application brings, generated from its own files (the framework's
CONFIGURATION.md holds the framework's settings only).

    python3 tools/settings_reference.py            # write docs/SETTINGS.md
    python3 tools/settings_reference.py --check    # exit 1 when docs/SETTINGS.md is not what the files say

Sources: modules/*/engines/*.yaml (each key with its comment), config/modules/*.yaml (the module switch), distribution/*.yaml (modules, lenses, Home roles),
and the settings records of modules/*/java (a key the server reads and no shipped file sets, with its ``@param`` text).
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "docs" / "SETTINGS.md"
KEY = re.compile(r"^(\s*)(?:- )?([A-Za-z0-9_.-]+):\s*(.*)$")


def flatten(path: Path) -> list[tuple[str, str, str]]:
    """(dotted key, value text, comment) for each key of a YAML file that carries a value (a trailing ``# comment`` is the comment)."""
    rows, stack = [], []
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.lstrip().startswith("#") or line.startswith("- "):
            continue
        m = KEY.match(line)
        if not m:
            continue
        indent, key, rest = len(m.group(1)), m.group(2), m.group(3)
        while stack and stack[-1][0] >= indent:
            stack.pop()
        stack.append((indent, key))
        parts = re.split(r"\s+#\s?", rest, maxsplit=1)
        value, comment = parts[0].strip(), (parts[1].strip() if len(parts) > 1 else "")
        if value and not value.startswith("#"):
            rows.append((".".join(k for _, k in stack), value, comment.replace("|", "\\|")))
    return rows


def camel_to_key(name: str) -> str:
    return re.sub(r"[A-Z]", lambda m: "-" + m.group(0).lower(), name)


def records(text: str) -> dict[str, list[tuple[str, str, str]]]:
    """Each record of a Java file: (component type, component name, its ``@param`` text)."""
    out = {}
    for m in re.finditer(r"\brecord (\w+)\(", text):
        depth, end = 1, m.end()
        while depth:
            depth += {"(": 1, ")": -1}.get(text[end], 0)
            end += 1
        doc, _, between = text[:m.start()].rpartition("/**")[2].partition("*/")
        doc = "" if re.search(r"[;{}]", between) else re.sub(r"\n\s*\* ?", "\n", doc)      # the comment of something before this record
        said = {n: " ".join(t.split()) for n, t in re.findall(r"@param (\w+)\s+(.*?)(?=\n\s*@|\Z)", doc, re.S)}
        parts, part, angle = [], "", 0
        for c in text[m.end():end - 1]:
            angle += {"<": 1, ">": -1}.get(c, 0)
            if c == "," and not angle:
                parts.append(part)
                part = ""
            else:
                part += c
        parts.append(part)
        out[m.group(1)] = [(" ".join(p.split()[:-1]), p.split()[-1], said.get(p.split()[-1], "")) for p in parts if p.strip()]
    return out


def plain(text: str) -> str:
    """A ``@param`` text as a table cell."""
    for pair in (("&amp;", "&"), ("&lt;", "<"), ("&gt;", ">")):
        text = text.replace(*pair)
    text = re.sub(r"\{@code ([^{}]*(?:\{[^{}]*\}[^{}]*)*)\}", r"`\1`", text).replace("|", "\\|")
    return re.sub(r"`([a-z]+(?:[A-Z][a-z]*)+)`", lambda m: f"`{camel_to_key(m.group(1))}`", text)      # another setting, by its key


def unset_keys(shown: set[str]) -> list[tuple[str, str]]:
    """(key, what it does) of each key the modules' settings records read that is not in ``shown``: no shipped file sets it. Left out: the
    keys a module's manifest took over (``retired:``, and the ones ``ModuleBound.bind`` maps to them) and the engines' own ``enabled`` (the
    switch is ``drishti.engines.<id>.enabled``)."""
    retired, files, roots = set(), [], []
    for f in sorted(ROOT.glob("modules/*/module.yaml")):
        items = ((yaml.safe_load(f.read_text(encoding="utf-8")) or {}).get("settings") or {}).get("items") or []
        retired |= {i["retired"] for i in items if i.get("retired")}
    for f in sorted(ROOT.glob("modules/*/java/*/src/main/java/**/*.java")):
        files.append((f, f.read_text(encoding="utf-8")))
    for _, text in files:
        for prefix, name, mapped in re.findall(r"ModuleBound\.bind\(env, \"([\w.-]+)\", (\w+)\.class(.*?);", text, re.S):
            roots.append((prefix, name))
            retired |= {f"{prefix}.{k}" for k in ["enabled", *re.findall(r"entry\(\"([\w.-]+)\"", mapped)]}
        roots += re.findall(r"@ConfigurationProperties\(\"([\w.-]+)\"\)\s*public record (\w+)\(", text)
    rows = {}

    def walk(prefix: str, components: list, nested: dict) -> None:
        for kind, name, said in components:
            key = f"{prefix}.{camel_to_key(name)}"
            if kind in nested:
                walk(key, nested[kind], nested)
            elif key not in shown and key not in retired and not any(k.startswith(key + ".") for k in shown):
                rows[key] = plain(said)

    for prefix, name in sorted(set(roots)):
        nested = records(next(text for f, text in files if f.name == name + ".java"))
        walk(prefix, nested[name], nested)
    return sorted(rows.items())


def render() -> str:
    out = ["<!--\n  Project Drishti · Any data. Any domain. One grammar.\n  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.\n-->\n",
           "# Drishti Banking: settings reference\n",
           "Generated by `python3 tools/settings_reference.py` from the files of this repository; do not edit by hand.\n"]
    shown: set[str] = set()
    for f in sorted(ROOT.glob("modules/*/engines/*.yaml")):
        out += [f"\n## Engine file `{f.relative_to(ROOT).as_posix()}`\n", "| Setting | Value | What it does |", "|---|---|---|"]
        rows = flatten(f)
        shown |= {k for k, _, _ in rows}
        out += [f"| `{k}` | `{v.replace('|', '\\|')}` | {c} |" for k, v, c in rows]
    out += ["\n## Read by the server, set by no shipped file\n", "Add one to the engine file of its prefix to set it.\n", "| Setting | What it does |", "|---|---|"]
    out += [f"| `{k}` | {c} |" for k, c in unset_keys(shown)]
    for f in sorted(ROOT.glob("config/modules/*.yaml")):
        out += [f"\n## Module switch `{f.relative_to(ROOT).as_posix()}`\n", "| Setting | Value | What it does |", "|---|---|---|"]
        out += [f"| `{k}` | `{v}` | {c} |" for k, v, c in flatten(f)]
    for f in sorted((ROOT / "distribution").glob("*.yaml")):
        doc = yaml.safe_load(f.read_text(encoding="utf-8")) or {}
        out += [f"\n## Distribution `{doc.get('distribution', f.stem)}`\n", "| Setting | Value |", "|---|---|"]
        for role, homes in ((doc.get("homes") or {}).get("roles") or {}).items():
            out.append(f"| `homes.roles.{role}` | `{', '.join(homes)}` |")
        out.append(f"| `modules` | `{', '.join(m['id'] for m in doc.get('modules') or [])}` |")
        out.append(f"| `lenses.offered` | `{', '.join((doc.get('lenses') or {}).get('offered') or [])}` |")
    return "\n".join(out) + "\n"


if __name__ == "__main__":
    text = render()
    if "--check" in sys.argv:
        have = OUT.read_text(encoding="utf-8") if OUT.exists() else ""
        if have == text:
            sys.exit(0)
        old_rows, new_rows = set(have.splitlines()), set(text.splitlines())
        print(f"{OUT.relative_to(ROOT)} is not what the files say. Rows that differ:")
        for row in sorted(old_rows - new_rows):
            print(f"  in the document only: {row[:160]}")
        for row in sorted(new_rows - old_rows):
            print(f"  in the files only:    {row[:160]}")
        print("Fix: python3 tools/settings_reference.py   (it rewrites the document; commit it)")
        sys.exit(1)
    OUT.write_text(text, encoding="utf-8")
    print(f"wrote {OUT.relative_to(ROOT)}")
