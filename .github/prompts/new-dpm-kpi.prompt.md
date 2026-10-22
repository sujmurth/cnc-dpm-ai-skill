---
agent: agent
description: Create a new CNC DPM KPI package (profile, policy, parser, smoke test) from a CLI command, gNMI path or SNMP table
argument-hint: Describe the data source and what to chart, e.g. "gNMI memory summary per node on IOS XR"
---

Use the `cnc-dpm-builder` skill in [SKILL.md](../skills/cnc-dpm-builder/SKILL.md) to build a new DPM package.

Request: ${input:request:What should the KPI collect and chart?}

Steps:
1. Check that `lib/parser-api.jar` and `lib/runtime/` exist. If not, ask me for the CNC host and SSH user, then
   run `scripts/fetch-cnc-libs.sh`.
2. Ask me only for missing information: collector type, device scope, chart values, row key, and a **real**
   device output sample. Save the sample under the package's `src/test/resources/`.
3. Scaffold with `scripts/scaffold.py`, then edit the profile, policy, parser and smoke test.
4. Run the validator, the Maven build, the smoke test and the code checker. Fix every failure.
5. Report the `.tar.gz` path, the KPI columns, and the deployment steps from
   [docs/04-validate-and-deploy.md](../../docs/04-validate-and-deploy.md).
