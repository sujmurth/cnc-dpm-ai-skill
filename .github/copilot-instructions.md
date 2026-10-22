This repository builds custom Cisco Crosswork Network Controller (CNC) DPM KPI packages
(device profile JSON + policy JSON + Java parser, packaged as an aggregate `.tar.gz`).

When the user asks to create, change, validate or debug a DPM package, KPI, collector or dashboard, follow
`.github/skills/cnc-dpm-builder/SKILL.md` (the `cnc-dpm-builder` agent skill). Read it first if it is not already loaded.

Never commit files under `lib/`, `*.jar`, IP addresses, hostnames or credentials.
