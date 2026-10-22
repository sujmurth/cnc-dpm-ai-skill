# Agent instructions

This repository builds custom Cisco Crosswork Network Controller (CNC) DPM KPI packages.

For any task about creating, validating or troubleshooting a DPM package, first read and follow
[.github/skills/cnc-dpm-builder/SKILL.md](.github/skills/cnc-dpm-builder/SKILL.md).

Key rules:
- New packages go in `packages/<name>/`. Create them with `python3 scripts/scaffold.py`.
- This repo is private: `lib/` and `cisco-internal/` hold Cisco proprietary jars and a Cisco Confidential guide.
  Never copy them elsewhere or make the repo public. Never commit IP addresses, hostnames or credentials.
- Before reporting done, run `scripts/validate_package.py`, `mvn clean package`, `scripts/smoke-test.sh` and
  `scripts/code-check.sh`, and fix any failures.
- Use `templates/` and `examples/` as working references.
