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

"""A temporary limit that could not be read is said wherever the VaR screens show a limit use (VAR_GUIDE.md section 15.15)."""
import pathlib

JS = pathlib.Path(__file__).resolve().parents[1] / "console-plugin/banking/static/js"


def test_the_screens_that_show_limit_use_show_the_warning():
    for name, answer in (("drishti_var-explorer.js", "d"), ("drishti_mr-lens.js", "h")):
        assert answer + ".limitWarning" in (JS / name).read_text(encoding="utf-8"), name
