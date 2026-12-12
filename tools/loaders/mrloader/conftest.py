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

"""The mrloader tests import ``loaders.mrloader``. The framework's tools/ has its own ``loaders`` package (a regular one, with ``__init__.py``), and
it wins over this repository's namespace folder tools/loaders, so ``loaders.mrloader`` is not found. The framework's package is extended with this
repository's folder, so both resolve under the one name."""
import importlib
from pathlib import Path

HERE = Path(__file__).resolve().parents[1]      # tools/loaders

try:
    _loaders = importlib.import_module("loaders")
    _path = getattr(_loaders, "__path__", None)
    if _path is not None and str(HERE) not in list(_path):
        _path.append(str(HERE))
except ImportError:
    pass          # no framework package of that name: the folder resolves as a namespace package
