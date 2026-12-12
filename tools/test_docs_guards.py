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

"""The documentation guards of this repository (tools/check_docs.py): links, licence headers, documentation rot."""
from __future__ import annotations

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import check_docs as cd  # noqa: E402


def test_every_link_resolves():
    bad = cd.links(cd.tracked())
    assert not bad, "\n".join(bad)


def test_every_file_carries_the_copyright_header():
    bad = cd.headers(cd.tracked())
    assert not bad, "\n".join(bad)


def test_the_documents_are_free_of_rot():
    bad = cd.rot(cd.tracked())
    assert not bad, "\n".join(bad)


def test_the_slug_matches_a_markdown_heading_anchor():
    assert cd.slug("1.6 The `module` SDK") == "16-the-module-sdk"


def test_the_settings_reference_is_what_the_files_say():
    import settings_reference as sr
    assert sr.OUT.exists() and sr.OUT.read_text(encoding="utf-8") == sr.render(), "run: python3 tools/settings_reference.py"


def test_no_tracked_path_mentions_mrloader():
    """A local, client-specific loader lives outside the repository: no tracked path may carry its name."""
    bad = [str(f) for f in cd.tracked() if "mrloader" in str(f).lower()]
    assert not bad, "\n".join(bad)
