# Project Drishti Banking. Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""No fixed folders (the owner's rule, 2026-12-06: everything is configuration or an environment variable).

A shipped launcher (run-configs, the VS Code workspace), script, configuration default or document names a folder by its setting or environment
variable (DRISHTI_FRAMEWORK, DRISHTI_HOME, DRISHTI_LOCAL_MAVEN_REPO, DRISHTI_RISK_HOME, DRISHTI_DATA_DIR ...) or writes it as a <placeholder>; it
never carries a developer's home or machine path (``~/x``, ``$HOME/x``, ``%USERPROFILE%\\x``, ``/home/<name>``, ``C:\\Users``), a developer folder
(``IdeaProjects``, ``bench-scratch``), a sibling checkout reached as ``../drishti...``, or ``Path.home()``. Paths inside this repository, anchored to its
root, are fine. A genuine exception goes in ALLOWED with its reason. The framework's own guard (drishti-console/tests/test_no_relative_paths.py)
applies the same rule to the framework."""
from __future__ import annotations

import os
import re
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]

pytestmark = [pytest.mark.module_banking]

PATTERN = re.compile(
    r"""(?<![A-Za-z0-9_.\-/~])(~|\$HOME|\$\{HOME\}|%USERPROFILE%|\$USER_HOME\$)(?=/|\\(?!\|))"""
    r"""|(?<![A-Za-z0-9_])/home/(?!role|fact|market|trading|cards|search|disclaimer|landing|api)[a-z<{]|/Users/[a-z<]|C:[\\/]+Users"""
    r"""|IdeaProjects|bench-scratch"""
    r"""|(?<![A-Za-z0-9_-])\.\./drishti(?:-(?:engines?|rachana|lake|tools|risk|elements|framework|banking|genomics|genui)\b|(?=[/ `'")]|$))"""
    r"""|Path\.home\(\)""")
#: a location an operating-system tool or a shell chose, not a Drishti folder
OS_LOCATION = re.compile(
    r"~/\.(bashrc|zshrc|profile|aws|ssh|gitconfig|local/share/bash-completion|local/lib|config/(systemd|pip))|~/Library/LaunchAgents"
    r"|%USERPROFILE%\\\.m2\\settings|%APPDATA%")
SUFFIXES = (".md", ".py", ".sh", ".ps1", ".cmd", ".bat", ".xml", ".code-workspace", ".yaml", ".yml", ".ini", ".env", ".args", ".properties",
            ".toml", ".cfg", ".txt")
#: never scanned: output, environments, history, generated data, this repository's tests (they name machine-path text as examples)
SKIP_DIRS = {".git", "target", "node_modules", ".venv", "__pycache__", "data", "testdata", "vendor"}
SKIP = re.compile(r"(^|/)(CHANGELOG|RELEASE_NOTES)\.md$|(^|/)tests?/|(^|/)(test_[^/]*|conftest)\.py$|/src/test/|/web/static/|\.d\.ts$")
#: file or folder (a trailing slash) -> why the machine path there is genuine
ALLOWED: dict[str, str] = {}


def findings() -> list[str]:
    out = []
    for dirpath, dirs, names in os.walk(ROOT):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS and not os.path.islink(os.path.join(dirpath, d))]
        for n in names:
            if not n.endswith(SUFFIXES):
                continue
            rel = (Path(dirpath) / n).relative_to(ROOT).as_posix()
            if SKIP.search(rel) or any(rel == k or (k.endswith("/") and rel.startswith(k)) for k in ALLOWED):
                continue
            for i, line in enumerate((Path(dirpath) / n).read_text(encoding="utf-8", errors="ignore").splitlines(), 1):
                m = PATTERN.search(OS_LOCATION.sub("", line))
                if m:
                    out.append(f"{rel}:{i}: {m.group(0)}: {line.strip()[:100]}")
    return out


def test_no_shipped_launcher_script_or_doc_names_a_machine_path():
    found = findings()
    assert not found, "machine paths (name the setting or environment variable instead; in a document a <placeholder>):\n" + "\n".join(found[:400])


@pytest.mark.parametrize("text, hit", [
    ("--settings ~/drishti-envs/dev.ini", True),
    ('<option value="$USER_HOME$/drishti-framework/sdk/settings.xml" />', True),
    ("export DRISHTI_HOME=/home/you/drishti", True),
    ("cd C:\\Users\\me\\drishti", True),
    ("--risk-home ../drishti-risk", True),
    ("home = Path.home() / 'x'", True),
    ('python tools/fw.py mvn clean verify', False),
    ("export DRISHTI_FRAMEWORK=<framework install>", False),
    ("fetch('/api/home/market/desk')", False),
    ("add it to ~/.bashrc", False),
])
def test_the_guard_sees_what_it_should(text, hit):
    assert bool(PATTERN.search(OS_LOCATION.sub("", text))) is hit, text
