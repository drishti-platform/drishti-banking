<!-- Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. PROPRIETARY AND CONFIDENTIAL. -->

# Golden applications

One folder per application: the application document, its pages and a scenario file (test steps and expected outcomes; no runner reads
them yet).

The write applications pass `id` (the record) and, where the action asks for one, `reason` in `host:`. The host adds those inputs to its write
contracts; until that change lands, `checkApp` against the contracts of `module.yaml` alone refuses them (`RCH-2154`).
