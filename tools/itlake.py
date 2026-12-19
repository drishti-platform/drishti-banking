# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The lake of the packaged-server tests (tests/it): the framework's stock test data plus this application's testdata/, built by the framework's
own lake build and kept in the framework's lake cache. Prints the lake's cache folder (``delta/`` and ``connectors/`` inside) on its last line.

    python3 tools/itlake.py --framework DIR --shared                         the ONE shared lake (every dataset, lane_profile.AS_OF, its options)
    python3 tools/itlake.py --framework DIR --only PREFIXES --as-of DATE [-- EXTRA...]
    python3 tools/itlake.py --framework DIR --merged-only                    only the merged test-data folder (printed)
    python3 tools/itlake.py --framework DIR --shared --store risk=iceberg --store all=iceberg     the stores of the build (lake demo --store), as the framework's own lake build takes them

The two data roots become one test-data folder in the cache (``<cache>/<hash>/testdata``): a link to every folder of the framework's
data/testdata but this application's, a link to each of this application's folders (testdata/market-risk, trades, counterparty-risk), and one
testdata.yaml: the framework's datasets that are not this application's, then this application's (testdata/testdata.yaml), with the business
dates and as-of of both, which must be equal. The lake is ``lake demo --testdata <that folder>`` through the framework's lake_cache, under a hash
of both repositories' sources (the framework's lake_cache hash, or DRISHTI_LAKE_HASH, and this repository's test data, packs and module files)."""
from __future__ import annotations

import argparse
import hashlib
import os
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
APP_SOURCES = ("testdata", "modules/*/packs", "modules/*/module.yaml", "modules/*/data", "tools/itlake.py")


#: the exposure run is generated for the demo (lake demo --exposure demo or ten-thousand) from the committed netting sets and CSAs by this
#: repository's generator; --exposure committed (the tests' shared lake) loads the committed run. The framework's lake build runs what the
#: test data names (testdata.yaml generated: {by, call}); the paths are absolute because the merged folder lives in the lake cache.
GENERATED_FOLDERS = ("counterparty-risk/simulation-run", "counterparty-risk/exposure-path")
GENERATED = {"by": str(ROOT / "tools" / "packgen" / "ccr" / "make_ccr_data.py"), "call": "lake_demo"}
#: lake demo --with-real (LOCAL ONLY): real trade extracts added to a local lake by this repository's builder
LOCAL_EXTRAS = {"by": str(ROOT / "tools" / "packgen" / "trades" / "real_extras.py"), "call": "build"}


def app_hash(root: Path = ROOT) -> str:
    """This repository's part of the key: the index's blob ids of its lake inputs and the content of every one edited or added."""
    def git(*a: str) -> str:
        return subprocess.run(["git", *a], cwd=root, capture_output=True, text=True, check=True).stdout
    h = hashlib.sha256(git("ls-files", "-s", "--", *APP_SOURCES).encode())
    for line in sorted(set(git("ls-files", "-m", "--others", "--exclude-standard", "--", *APP_SOURCES).splitlines())):
        p = root / line
        h.update(line.encode())
        h.update(p.read_bytes() if p.is_file() else b"deleted")
    return h.hexdigest()


def app_folders(root: Path = ROOT) -> list[str]:
    return sorted(p.name for p in (root / "testdata").iterdir() if p.is_dir())


def merged_doc(fw_doc: dict, app_doc: dict, mine: list[str]) -> dict:
    """The framework's testdata.yaml without this application's datasets, then this application's rows; dates must agree."""
    for k in ("business-dates", "as-of"):
        if fw_doc.get(k) != app_doc.get(k):
            raise SystemExit(f"itlake: the framework's and this application's testdata.yaml differ in {k}: the two data roots are not one test data")
    theirs = [d for d in fw_doc.get("datasets", []) if (d.get("folder") or "").split("/")[0] not in mine]
    ours = [({**d, "generated": GENERATED} if d.get("folder") in GENERATED_FOLDERS else d) for d in app_doc.get("datasets", [])]
    return {**fw_doc, "datasets": theirs + ours, "local-extras": LOCAL_EXTRAS}


def link_dir(target: Path, link: Path) -> None:
    """A folder link: a symbolic link, or on Windows (where a link needs a privilege) a directory junction, which needs none."""
    try:
        link.symlink_to(target)
    except OSError:
        if os.name != "nt":
            raise
        import _winapi
        _winapi.CreateJunction(str(target), str(link))


def merge(fw: Path, into: Path, root: Path = ROOT) -> Path:
    """Writes the merged test-data folder ``into`` (once: a stamp file says it is whole)."""
    import yaml
    stamp = into.parent / (into.name + ".MERGED")
    if stamp.exists() and (into / "testdata.yaml").is_file():
        return into
    mine = app_folders(root)
    src = fw / "data" / "testdata"
    if into.exists():
        for p in sorted(into.iterdir()):
            if p.is_junction():
                os.rmdir(p)
            elif p.is_symlink() or p.is_file():
                p.unlink()
    into.mkdir(parents=True, exist_ok=True)
    for p in sorted(src.iterdir()):
        if p.is_dir() and p.name not in mine:
            link_dir(p.resolve(), into / p.name)
    for name in mine:
        link_dir((root / "testdata" / name).resolve(), into / name)
    doc = merged_doc(yaml.safe_load((src / "testdata.yaml").read_text(encoding="utf-8")),
                     yaml.safe_load((root / "testdata" / "testdata.yaml").read_text(encoding="utf-8")), mine)
    (into / "testdata.yaml").write_text("# Written by drishti-banking tools/itlake.py: the framework's stock datasets, then the application's. Do not edit.\n"
                                        + yaml.safe_dump(doc, sort_keys=False, allow_unicode=True), encoding="utf-8")
    stamp.write_text("merged\n", encoding="utf-8")
    return into


def prepare(fw: Path, modules_home: Path | None = None) -> tuple[str, Path, Path]:
    """The two data roots made one: (the cache key of both repositories' sources, the merged test-data folder, the settings file the lake build is
    handed). Sets DRISHTI_LAKE_HASH to the key (the framework's lake_cache reads it)."""
    sys.path[:0] = [str(fw / "tools" / "drillkit"), str(fw / "tools")]
    import lake_cache
    fw_hash = os.environ.get("APP_TEST_FW_HASH") or os.environ.get(lake_cache.HASH_ENV) or lake_cache.source_hash(fw)
    os.environ["APP_TEST_FW_HASH"] = fw_hash                    # a second call (a pytest-xdist worker) keys the same, not on the key set below
    key = hashlib.sha256(f"{fw_hash}\n{app_hash()}".encode()).hexdigest()[:16]
    os.environ[lake_cache.HASH_ENV] = key                       # the cache folder of both roots' sources (lake_cache reads it)
    base = lake_cache.cache_root(fw) / key
    base.mkdir(parents=True, exist_ok=True)
    import fcntl                                     # the test runs are Linux and macOS: the operator path (tools/app.py demo-lake) calls merge() alone
    with open(base / "testdata.lock", "w") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        td = merge(fw, base / "testdata")
    # the lake build resolves every dataset's pack through the framework's resolver: it must see this application's modules, so it boots the
    # packages of the run's modules folder (the framework's stock packages and this repository's, written by tests/it's pre-integration step)
    homes = module_homes(fw, modules_home)
    if not any(next(h.glob("banking-*.dmod"), None) is not None for h in homes):
        raise SystemExit(f"itlake: {', '.join(str(h) for h in homes)} hold no banking package: pack and install first (tools/app.py pack, then install into "
                         "APP_TEST_APP_HOME), or name the folder with DRISHTI_ITLAKE_MODULES")
    # a folder outside the framework's checkout is taken only from a settings file named on purpose (the framework's trust rule): one beside
    # the merged test data, naming the framework's home and this run's module folders, handed to the lake build with --settings
    ini = base / "lake-settings.ini"
    ini.write_text(f"drishti.home={fw.as_posix()}\ndrishti.modules.home={','.join(h.resolve().as_posix() for h in homes)}\n", encoding="utf-8")
    server_ini(base, fw, modules_home)
    return key, td, ini


def app_home() -> Path | None:
    """The folder the application was installed into (``tools/app.py install``: APP_TEST_APP_HOME, a name the framework conftest does not scrub), when the run names one."""
    given = (os.environ.get("APP_TEST_APP_HOME") or os.environ.get("DRISHTI_APP_HOME") or "").strip()
    return Path(given).expanduser().resolve() if given else None


def module_homes(fw: Path, modules_home: Path | None = None) -> list[Path]:
    """The module folders of the servers the tests start: the framework's own and the application's installed ones (as the installer's settings file
    names them), else the one folder a run names (DRISHTI_ITLAKE_MODULES: tests/it's modules-home)."""
    app = app_home()
    if app is not None:
        return [fw / "modules", app / "modules"]
    return [modules_home or Path(os.environ.get("DRISHTI_ITLAKE_MODULES") or ROOT / "tests" / "it" / "target" / "modules-home")]


def server_ini(base: Path, fw: Path | None = None, modules_home: Path | None = None) -> Path:
    """``banking.ini``, this application's own settings file for the servers its tests start (the framework's launch helper gives every JVM
    ``-Ddrishti.settings.file``): the distribution named by path (this repository's ``distribution/drishti.banking.yaml``), the switches of the
    application's two modules, and where the installed modules and Risk engines are (the same two keys ``tools/app.py install`` writes to
    ``banking.ini`` of the settings folder: the framework's folders first, then the application's). Nothing is written into the framework's folders."""
    import framework

    fw = fw or framework.root()
    homes = module_homes(fw, modules_home)
    text = (f"drishti.distribution={(ROOT / 'distribution' / 'drishti.banking.yaml').as_posix()}\n"
            "drishti.modules.banking.enabled=true\ndrishti.modules.trading_systems.enabled=true\n"
            f"drishti.modules.home={','.join(h.resolve().as_posix() for h in homes)}\n")
    app = app_home()
    if app is not None:
        text += f"drishti.engine-lib.path={(fw / 'lib' / 'engines').resolve().as_posix()},{(app / 'engines').as_posix()}\n"
    ini = base / "banking.ini"
    if not ini.is_file() or ini.read_text(encoding="utf-8") != text:
        ini.write_text(text, encoding="utf-8")
    return ini


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("--framework", required=True, help="the pinned framework checkout (its tools/drillkit/lake_cache.py builds the lake)")
    ap.add_argument("--shared", action="store_true")
    ap.add_argument("--merged-only", action="store_true")
    ap.add_argument("--only", default="")
    ap.add_argument("--as-of", default="data")
    ap.add_argument("--store", action="append", default=[], metavar="NAME=FORMAT", help="passed through to lake demo --store (a source system, a domain such as risk, or all; delta or iceberg); repeatable")
    ap.add_argument("extra", nargs="*")
    a = ap.parse_args(argv)
    fw = Path(a.framework).expanduser().resolve()
    _key, td, ini = prepare(fw)
    import lake_cache
    if a.merged_only:
        print(td)
        return 0
    if a.shared:
        import lane_profile
        only, as_of, extra = "", lane_profile.AS_OF, tuple(lane_profile.EXTRA)
    else:
        only, as_of, extra = a.only, a.as_of, tuple(a.extra)
    stores = tuple(x for v in a.store for x in ("--store", v))
    folder = lake_cache.demo_lake(only, as_of, (*extra, *stores, "--testdata", str(td), "--settings", str(ini)), root=fw, python=sys.executable)
    print(folder)
    return 0


if __name__ == "__main__":
    sys.exit(main())
