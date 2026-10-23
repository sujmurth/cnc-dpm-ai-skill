# CNC DPM AI Skill

Build **custom Device Performance Measurement (DPM) KPI packages** for Cisco Crosswork Network Controller (CNC) 7.x
by describing what you want to an AI coding assistant in **VS Code (GitHub Copilot)**, **Cursor**, or **Claude Code**.

> "Create a DPM package that collects `show controllers npu resources all location all` from Cisco 8000
> routers over gNMI and charts LPM TCAM and Central EM utilization per NPU."

The assistant follows the skill in this repo to scaffold the Maven project, write the device profile, policy
and Java parser, add a smoke test from real device output, build the `.tar.gz`, and run CNC's code checker.

> **PRIVATE - CISCO INTERNAL.** This repository includes Cisco proprietary libraries (`lib/`,
> `cisco-internal/cx-starter-lib/`) and a Cisco Confidential guide (`cisco-internal/`). Do not make it public
> or share it outside Cisco. Not an official Cisco product. Test every package in a lab before production use.

## What is in the repo

| Path | Contents |
|---|---|
| [.github/skills/cnc-dpm-builder/SKILL.md](.github/skills/cnc-dpm-builder/SKILL.md) | The AI skill: workflow, rules, schemas, API cheat sheet |
| [.github/prompts/](.github/prompts) | Ready-made VS Code prompts (`/new-dpm-kpi`, `/validate-dpm-package`, `/debug-dpm-dashboard`) |
| [AGENTS.md](AGENTS.md), [CLAUDE.md](CLAUDE.md), [.github/copilot-instructions.md](.github/copilot-instructions.md), [.cursor/rules/](.cursor/rules) | Pointers so each assistant finds the skill |
| [templates/](templates) | Compilable starter packages for the three collectors: `cli`, `gnmi`, `snmp` |
| [examples/](examples) | Real packages built and validated on a lab CNC 7.2 with Cisco 8000 routers |
| [scripts/](scripts) | Library fetch, scaffold, validate, smoke test and code check helpers |
| [docs/](docs) | Step-by-step guides (start with the [VS Code guide](docs/01-vscode-guide.md)) |
| [lib/](lib) | Cisco parser API, code checker and runtime jars (CNC 7.2, `20.12.20047-SNAPSHOT`). **Cisco proprietary** |
| [cisco-internal/](cisco-internal) | DPM CX 7.1 guide (Cisco Confidential) and CX starter jars (`20.12.20045`) |

### Examples

| Example | Collector | KPI |
|---|---|---|
| [iosxr-drop-counters](examples/iosxr-drop-counters) | CLI (XDEPAL) | CEF, NPU trap, VOQ, LPTS and total drops per location |
| [iosxr-8k-npu-resources](examples/iosxr-8k-npu-resources) | gNMI | Cisco 8000 NPU hardware resource utilization and OOR state |
| [iosxr-8k-platform](examples/iosxr-8k-platform) | both | One upload bundle that combines the two packages above |

## Quick start

Prerequisites: JDK 17+ (tested with 21), Maven 3.9+, Python 3.9+, SSH access to a CNC 7.x node, and VS Code with
GitHub Copilot (or Cursor or Claude Code).

```bash
git clone https://github.com/sujmurth/cnc-dpm-ai-skill.git
cd cnc-dpm-ai-skill

# 1. lib/ already holds the CNC 7.2 libraries. For another CNC release, refresh them:
#    scripts/fetch-cnc-libs.sh <cnc-host> cw-admin

# 2. Prove the tool chain works (validate, build, smoke test, archive check, CNC code checker)
scripts/preflight.sh templates/cli

# 3. Open the folder in VS Code, switch Copilot Chat to Agent mode, and type
#    /new-dpm-kpi
```

Before uploading, `scripts/preflight.sh packages/<name>` must end with `PREFLIGHT PASSED`. Then upload
`packages/<name>/target/pm_<name>-1.0.0.tar.gz` to CNC. See
[docs/04-validate-and-deploy.md](docs/04-validate-and-deploy.md). After the upload and restart, check that
CNC loaded it with `scripts/cnc-logs.sh <cnc-host> cw-admin <KPI-name>`. This is a read-only report of the
package loader, code checker, profile status and policy scheduling logs; see
[docs/07-cnc-upload-and-logs.md](docs/07-cnc-upload-and-logs.md).

## Documentation

**New here? Start with the [step-by-step guide](docs/00-step-by-step-guide.md)**: VS Code setup, building a
package, and the tests that must pass before upload.

1. [Using the skill in VS Code](docs/01-vscode-guide.md) (also Cursor and Claude Code)
2. [Package anatomy](docs/02-package-anatomy.md): profile, policy, parser, archive layout
3. [Collectors](docs/03-collectors.md): CLI, gNMI and SNMP, with parser patterns
4. [Validate and deploy](docs/04-validate-and-deploy.md)
5. [Lessons learned](docs/05-lessons-learned.md): dashboard performance and data-quality pitfalls
6. [Dependencies](docs/06-dependencies.md): what is open source and what is Cisco proprietary
7. [Upload to CNC and logs to check](docs/07-cnc-upload-and-logs.md): how CNC loads packages, log files,
   symptom-to-log table

## Status

- The examples were built, code-checked, deployed and observed collecting on a lab CNC 7.2.
- The three templates compile, pass their smoke tests and pass the CNC code checker. Their **device commands
  and sample outputs are illustrative**. Replace them with real output from your devices.
- Tested with CNC 7.2 libraries (`20.12.x`). Other releases may need small API changes.

## Licence

No licence has been chosen yet. Until one is added, all rights are reserved by the author.
