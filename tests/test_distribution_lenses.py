# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The distributions list every lens of every module they install. A site's or a distribution's lens list wins over a module's own lens:
a lens the list leaves out is not offered, so each lens of Banking's modules and of the catalogue modules installed beside them must be named,
or the list holds the word ``default``, which offers every lens of the modules that are on."""
from __future__ import annotations

import os
from pathlib import Path

import pytest
import yaml

ROOT = Path(__file__).resolve().parents[1]
DISTRIBUTIONS = sorted((ROOT / "distribution").glob("*.yaml"))

#: the sample modules (drishti-modules) a site may install beside Banking, each with its lens files (lenses/<lens>.yaml); the tests that name them carry the
#: mark ``sample``: Banking works without them
SAMPLES = {"sa_cva_py": ["sa_cva_py"], "sa_ccr_py": ["sa_ccr_py"], "large_exposures_py": ["large_exposures_py"]}
#: the role and cube lenses the banking registry declares that both distributions leave out on purpose (a site names them in drishti.lenses)
LEFT_OUT = {"cro", "mr-cube", "ccr-cube"}
#: the word of a lens list that offers every other lens of the modules that are on (the kernel's LensOffer)
DEFAULT = "default"


def declared() -> set[str]:
    """The lenses this repository's module registries declare (META-INF/drishti/lenses.yaml)."""
    out: set[str] = set()
    for p in (ROOT / "modules").glob("*/java/*/src/main/resources/META-INF/drishti/lenses.yaml"):
        out |= {str(x["id"]) for x in (yaml.safe_load(p.read_text(encoding="utf-8")) or {}).get("lenses") or []}
    return out


def own_lenses() -> set[str]:
    """Every lens of this repository's modules: their lens files and the lenses their registry declares, but those left out on purpose."""
    return {p.stem for p in (ROOT / "modules").glob("*/lenses/*.yaml")} | (declared() - LEFT_OUT)


def offered(path: Path) -> list[str]:
    return [str(x) for x in ((yaml.safe_load(path.read_text(encoding="utf-8")) or {}).get("lenses") or {}).get("offered") or []]


def test_there_are_distributions_and_banking_modules_have_lenses():
    assert DISTRIBUTIONS and {"risk", "trading", "market"} <= own_lenses()
    assert LEFT_OUT <= declared(), "a lens left out on purpose that no registry declares any more: take it out of LEFT_OUT"


@pytest.mark.parametrize("path", DISTRIBUTIONS, ids=lambda p: p.name)
def test_a_distribution_lists_every_lens_of_every_module_it_installs(path):
    if DEFAULT in offered(path):
        return
    missing = sorted(own_lenses() - set(offered(path)))
    assert not missing, f"{path.name} leaves out the lenses {missing}: a lens the list does not name is not offered"


@pytest.mark.sample
@pytest.mark.parametrize("path", DISTRIBUTIONS, ids=lambda p: p.name)
def test_a_distribution_offers_the_lenses_of_the_samples(path):
    if DEFAULT in offered(path):
        return
    missing = sorted({lens for lenses in SAMPLES.values() for lens in lenses} - set(offered(path)))
    assert not missing, f"{path.name} leaves out the samples' lenses {missing}: a lens the list does not name is not offered"


@pytest.mark.sample
def test_the_sample_lenses_are_the_modules_own_when_a_checkout_is_here():
    home = os.environ.get("DRISHTI_MODULES_HOME", "")
    if not home or not (Path(home) / "modules").is_dir():
        pytest.skip("DRISHTI_MODULES_HOME names no drishti-modules checkout")
    for module, lenses in SAMPLES.items():
        files = sorted(p.stem for p in (Path(home) / "modules" / module / "lenses").glob("*.yaml"))
        assert files == sorted(lenses), f"{module}'s lens files are {files}; SAMPLES says {lenses}"


# ---- every lens a shipped distribution names is a lens something publishes (a typo, sa_cav_py, is red here; a site's own list only warns at run time)

def _folder(env: str, sibling: str, marker: str) -> Path | None:
    for cand in (os.environ.get(env, ""), str(ROOT.parent / sibling)):
        if cand and (Path(cand) / marker).exists():
            return Path(cand)
    return None


def _lens_names(root: Path, files: str, registries: str) -> set[str]:
    """The lens files' names under ``root`` (glob ``files``) and the lens ids its registries (glob ``registries``) declare; build output left out."""
    out = {p.stem for p in root.glob(files) if "target" not in p.parts}
    for p in root.glob(registries):
        if "target" not in p.parts:
            out |= {str(x["id"]) for x in (yaml.safe_load(p.read_text(encoding="utf-8")) or {}).get("lenses") or []}
    return out


def stock_lenses(home: Path) -> set[str]:
    """The lenses the kernel ships: config/lenses/**, its stock modules' lens files and every registry in its sources."""
    return ({p.stem for p in (home / "config" / "lenses").rglob("*.yaml")}
            | _lens_names(home, "modules/*/lenses/*.yaml", "**/src/main/resources/META-INF/drishti/lenses.yaml"))


def published_lenses(modules_repo: Path) -> set[str]:
    """The lenses of the modules drishti-modules publishes: each module folder's lenses/<lens>.yaml (module.yaml names the file)."""
    return _lens_names(modules_repo, "modules/*/lenses/*.yaml", "modules/*/**/META-INF/drishti/lenses.yaml")


def unknown_lenses(named: list[str], known: set[str]) -> list[str]:
    return sorted(set(named) - known - {DEFAULT})


def _known() -> set[str]:
    home = _folder("DRISHTI_HOME", "drishti", "config/distributions") or _folder("DRISHTI_FRAMEWORK", "drishti", "config/distributions")
    modules_repo = _folder("DRISHTI_MODULES_HOME", "drishti-modules", "modules")
    if home is None:
        pytest.skip("no drishti checkout (DRISHTI_HOME, DRISHTI_FRAMEWORK, or ../drishti): the stock lenses cannot be read")
    if modules_repo is None:
        pytest.skip("no drishti-modules checkout (DRISHTI_MODULES_HOME, or ../drishti-modules): the published lenses cannot be read")
    return stock_lenses(home) | published_lenses(modules_repo) | own_lenses() | declared()


@pytest.mark.parametrize("path", DISTRIBUTIONS, ids=lambda p: p.name)
def test_every_lens_a_distribution_names_is_published(path):
    bad = unknown_lenses(offered(path), _known())
    assert not bad, f"{path.name} names lenses no kernel, module or domain repository publishes: {bad} (a typo?)"


def test_a_typo_in_a_lens_list_is_red():
    known = _known()
    assert "market" in known and not unknown_lenses(["risk", "market"], known)
    assert unknown_lenses(["risk", "markte"], known) == ["markte"]
    assert not unknown_lenses(["risk", DEFAULT], known)
