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

"""Every file of Drishti Elements that a page, a script or a test of this application names is there, in the copy the pinned framework serves
(vendor/drishti-elements/<version>/): an Elements release renames the folder of a library it carries (Apache Arrow's has its version in it), and
a page that still names the old one gets a 404, which the browser only writes to its console. Static: no server, no browser."""
from __future__ import annotations

import re
from pathlib import Path

from conftest import APP, ELEMENTS, FW

PACK = FW / "vendor" / "drishti-elements" / ELEMENTS
#: an address inside the pack: after the template global, or after the folder with a version (a literal one, or a test's ELEMENTS)
NAMED = re.compile(r"(?:\{\{\s*ELEMENTS_DIR\s*\}\}|static/vendor/drishti-elements/(?P<version>[0-9][0-9A-Za-z.-]*|\{ELEMENTS\}))/(?P<file>[A-Za-z0-9_./-]+\.[A-Za-z0-9]+)")


def named(root: Path) -> list[tuple[str, str | None, str]]:
    """(place, the version written out or None, the file inside the pack) of every address in the application's pages, scripts, styles and tests."""
    out = []
    for folder, kinds in ((root / "console-plugin", (".html", ".js", ".css", ".py", ".yaml")), (root / "tests" / "console", (".py",))):
        for f in sorted(p for p in folder.rglob("*") if p.suffix in kinds and p.is_file()):
            for n, line in enumerate(f.read_text(encoding="utf-8").splitlines(), 1):
                for m in NAMED.finditer(line):
                    v = m["version"]
                    out.append((f"{f.relative_to(root)}:{n}", None if v in (None, "{ELEMENTS}") else v, m["file"]))
    return out


def test_every_elements_file_a_page_or_a_test_names_is_in_the_vendored_pack():
    found = named(APP)
    assert len({f for _, _, f in found}) >= 20, "the pages' addresses are written another way now: teach NAMED the new form"
    missing = [f"{place}: {file}" for place, _, file in found if not (PACK / file).is_file()]
    assert not missing, f"not in Drishti Elements {ELEMENTS} (a 404 on the page):\n" + "\n".join(missing)


def test_no_page_writes_the_elements_version_out():
    written = [f"{place}: {v}" for place, v, _ in named(APP) if v]
    assert not written, "use ELEMENTS_DIR (pages) or conftest.ELEMENTS (tests), which follow the framework's pin:\n" + "\n".join(written)


# --- test tags (tools/test_tags.py) ---
import pytest as _tag_pytest  # noqa: E402
_TAGGED = ['module', 'module_banking']
_mine = globals().get('pytestmark', [])
pytestmark = [*(_mine if isinstance(_mine, (list, tuple)) else [_mine]), *(getattr(_tag_pytest.mark, _t) for _t in _TAGGED)]
