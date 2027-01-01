# Project Drishti · Any data. Any domain. One grammar.
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL.
"""The values this application's test lane is built and read with, in one place: tests/console/conftest.py (the console and browser tests)
and the lake part of tools/drill.py take them from here, so both build and read the same lake. A value the caller's environment sets wins.
The packaged-server tests (tests/it) keep the framework's day and do not read this file."""

LANE = {
    # the lane's business date: the last test trade date (the VaR golden test's day)
    "APP_TEST_LANE_AS_OF": "2026-09-30",
    # the modules of this application's distribution: the framework's pack views bind only their packs
    "APP_TEST_SERVED_MODULES": "banking,trading_systems,market_data,reference_data",
    # the lane's cast (rita, hana, ...) is seeded with the packs of the modules the models read: the trade, trade-valuation, market-risk and
    # counterparty-risk kinds, the source systems' packs and GLEIF
    "APP_TEST_LANE_PACKS": "trading,market-risk,counterparty-risk,gleif,calypso,endur,ici,murex,swapone,wss",
    # the lane serves the lake's banking trades (kind trade), not the framework fixture's neutral ones
    "APP_TEST_LANE_OWN_TRADES": "1",
}
