# Agent instructions

This repository builds custom Cisco Crosswork Network Controller (CNC) DPM KPI packages.

For any task about creating, validating or troubleshooting a DPM package, first read and follow
[.github/skills/cnc-dpm-builder/SKILL.md](.github/skills/cnc-dpm-builder/SKILL.md).

Key rules:
- New packages go in `packages/<name>/`. Create them with `python3 scripts/scaffold.py`.
- This repo is private: `lib/` and `cisco-internal/` hold Cisco proprietary jars and a Cisco Confidential guide.
  Never copy them elsewhere or make the repo public. Never commit IP addresses, hostnames or credentials.
- Before reporting done, run `scripts/preflight.sh packages/<name>` and fix failures until it prints
  `PREFLIGHT PASSED`.
- Use `templates/` and `examples/` as working references.
