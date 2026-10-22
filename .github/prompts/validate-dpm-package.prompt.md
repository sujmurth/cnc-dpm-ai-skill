---
agent: agent
description: Validate an existing DPM package (static checks, build, smoke test, CNC code checker) and fix problems
argument-hint: Path to the package folder, e.g. packages/iosxr-bgp-summary
---

Use the `cnc-dpm-builder` skill in [SKILL.md](../skills/cnc-dpm-builder/SKILL.md).

Validate the package at `${input:package:packages/<name>}`. Run `scripts/preflight.sh <package>`; it must end
with `PREFLIGHT PASSED`. To debug a failure, run its steps individually:
1. `python3 scripts/validate_package.py <package>`
2. `mvn -q -f <package>/pom.xml clean package`
3. `scripts/smoke-test.sh <package> <java.package>.ParserSmokeTest`
4. `scripts/code-check.sh <package>/target/*.jar` (the parser jar, not the tar.gz)

Fix errors. Then review the policy against the skill's dashboard rules (unitType, series count, legend, keys)
and the parser against the parser rules. Summarise the results and any remaining warnings.
