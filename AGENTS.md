# Agent instructions

This repository builds custom Cisco Crosswork Network Controller (CNC) DPM KPI packages.

For any task about creating, validating or troubleshooting a DPM package, first read and follow
[.github/skills/cnc-dpm-builder/SKILL.md](.github/skills/cnc-dpm-builder/SKILL.md).

Key rules:
- New packages go in `packages/<name>/`. Create them with `python3 scripts/scaffold.py`.
- Never commit anything under `lib/` (Cisco proprietary jars), `*.jar`, IP addresses, hostnames or credentials.
- Before reporting done, run `scripts/validate_package.py`, `mvn clean package`, `scripts/smoke-test.sh` and
  `scripts/code-check.sh`, and fix any failures.
- Use `templates/` and `examples/` as working references.
