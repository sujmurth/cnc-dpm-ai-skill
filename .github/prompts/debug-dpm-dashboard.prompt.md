---
agent: agent
description: Diagnose a DPM KPI that shows no data, wrong values, or a slow History dashboard in CNC
argument-hint: Package path and the symptom, e.g. "packages/iosxr-mem - History is empty"
---

Use the `cnc-dpm-builder` skill in [SKILL.md](../skills/cnc-dpm-builder/SKILL.md), especially its
troubleshooting checklist and dashboard rules, and [docs/05-lessons-learned.md](../../docs/05-lessons-learned.md).

Symptom: ${input:symptom:Describe what you see in CNC}

1. Inspect the package's profile, policy and parser for the causes in the checklist.
2. If needed, ask me for a fresh device output sample and replay it through the smoke test.
3. Estimate the series count per device (keys x graphed columns) and flag anything that will slow History.
4. Propose concrete fixes. Apply them in the package, rebuild, and re-run the smoke test and code checker.
Do not run commands against CNC or devices unless I confirm.
