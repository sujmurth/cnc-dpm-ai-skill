# Using the skill in VS Code

> For a shorter, numbered walkthrough with a check at each step, see the
> [step-by-step guide](00-step-by-step-guide.md).

This guide takes you from a fresh laptop to a CNC DPM package built by GitHub Copilot in VS Code. Cursor and
Claude Code are covered at the end.

## 1. What you need

| Item | Version / notes |
|---|---|
| VS Code | Recent stable release (agent skills and prompt files need 1.105 or later) |
| GitHub Copilot | Copilot Chat extension, signed in, with **Agent** mode available |
| JDK | 17 or newer (tested with 21). `java -version` |
| Maven | 3.9 or newer. `mvn -v` |
| Python | 3.9 or newer. `python3 --version` (validator and scaffolder; standard library only) |
| CNC | Crosswork Network Controller 7.x with DPM. You need: SSH user with `sudo` (for example `cw-admin`) to copy libraries, and a UI user who can upload packages |
| Devices | At least one onboarded device that your KPI targets, for real output samples |
| `sshpass` (optional) | Only to run the library fetch without a password prompt |

On macOS: `brew install openjdk@21 maven python`. On Linux, use your package manager.

## 2. Get the repository

```bash
git clone https://github.com/sujmurth/cnc-dpm-ai-skill.git
cd cnc-dpm-ai-skill
code .
```

When VS Code asks, install the recommended extensions ([.vscode/extensions.json](../.vscode/extensions.json)):
Copilot Chat, the Java Extension Pack, and Python.

## 3. Copy the Cisco libraries from your CNC (one time)

The parser API and code checker are Cisco proprietary and are not in this repo. Copy them from your own CNC
into `lib/`, which Git ignores:

```bash
scripts/fetch-cnc-libs.sh <cnc-host> cw-admin
# enter the SSH password when asked
```

The script runs `kubectl` on the CNC node, copies `performance-service.jar` (about 170 MB) and the code
checker out of the `cw-performance-service` pod, then extracts:

```text
lib/parser-api.jar  lib/performance-models.jar  lib/performance-misc.jar  lib/code-checker.jar
lib/runtime/*.jar   (about 18 jars, used only for local smoke tests)
```

Alternatives:
- Already have a Cisco CX DPM starter project? Run `scripts/use-local-libs.sh <starter>/lib [code-checker.jar]`.
  The smoke tests still need `lib/runtime/`, which only the fetch script fills.
- No password prompt: `SSHPASS='...' SSH="sshpass -e ssh" scripts/fetch-cnc-libs.sh <cnc-host> cw-admin`.

Check the tool chain:

```bash
mvn -q -f templates/cli/pom.xml clean package
scripts/smoke-test.sh templates/cli com.example.cnc.dpm.cli.ParserSmokeTest
# ... Parser smoke test passed
```

## 4. Turn on the skill in VS Code

The workspace settings in [.vscode/settings.json](../.vscode/settings.json) already enable these. Check them
if your organisation manages settings centrally:

| Setting | Purpose |
|---|---|
| `chat.useAgentSkills: true` | Lets Copilot load skills from `.github/skills/*/SKILL.md` |
| `chat.promptFiles: true` | Enables the `/new-dpm-kpi`-style prompts in `.github/prompts/` |
| `github.copilot.chat.codeGeneration.useInstructionFiles: true` | Loads `.github/copilot-instructions.md` |

Open Copilot Chat (`Ctrl+Alt+I` / `Ctrl+Cmd+I`) and choose **Agent** in the mode picker. Ask mode and Edit mode
cannot run the build and test commands the skill relies on.

To confirm the skill is visible, ask: *"Which skills are available in this workspace?"* The answer should
include `cnc-dpm-builder`.

## 5. Build a KPI with a prompt

### Option A: the guided prompt

Type `/new-dpm-kpi` in the chat, then describe what you want:

```text
/new-dpm-kpi Collect "show controllers npu resources all location all" on Cisco 8000 over gNMI
and chart LPM TCAM and Central EM utilization per NPU, with Yellow/Red OOR state
```

Copilot will:
1. Check `lib/`.
2. Ask for anything missing, especially a **real output sample**.
3. Scaffold `packages/<name>/` and edit the profile, policy and parser.
4. Build the package, run the smoke test, and run the code checker; then fix failures.
5. Report the `.tar.gz` path.

Approve terminal commands when VS Code asks. Read each command before you allow it.

### Option B: plain chat

The skill is picked up from its description, so normal requests work too:

```text
Create a DPM package for IOS XR that runs "show memory summary location all" and charts free and
used memory per location. Here is the output from a router: <paste>
```

### Getting real samples

Paste device output straight into the chat, or save it to a file and attach it with `#file`.

| Collector | How to capture a sample |
|---|---|
| CLI | Run the exact command on the router and copy all of the output, including the prompt line |
| gNMI | `gnmic -a <router>:57400 -u <user> -p <pass> --skip-verify get --path '<sensor path>' --encoding json_ietf` |
| SNMP | `snmpbulkwalk -v2c -c <community> <router> <TABLE-NAME>` (with the MIB loaded) |

Remove hostnames, serial numbers, IP addresses and customer names before you share samples.

### Useful follow-up prompts

```text
/validate-dpm-package packages/iosxr-memory
Add a column "free_pct" computed from free/total and make it the dashboard summary value
Reduce the number of chart series: only keep rows where location ends in CPU0
Combine packages/iosxr-memory and packages/iosxr-bgp into one upload bundle like examples/iosxr-8k-platform
/debug-dpm-dashboard packages/iosxr-memory - History shows flat lines at 0
```

## 6. Review what Copilot produced

Before you deploy, read these four files in `packages/<name>/`:

| File | Check |
|---|---|
| `customprofile/cisco/custom_<name>.json` | Right command or path; `configuration` matches only the intended devices |
| `custompolicy/custom_<Kpi>.json` | Column names and types; keys unique; `NUMBER`, not `PERCENTAGE`; few graphed columns |
| `<Kpi>Parser.java` | No I/O, threads or reflection; skips bad rows instead of throwing |
| `ParserSmokeTest.java` and sample | Asserts real values from the real sample |

Then run the checks yourself (or ask Copilot to run them):

```bash
python3 scripts/validate_package.py packages/<name>
mvn -q -f packages/<name>/pom.xml clean package
scripts/smoke-test.sh packages/<name> <java.package>.ParserSmokeTest
scripts/code-check.sh packages/<name>/target/pm_<name>-1.0.0.jar
```

## 7. Deploy

Upload `packages/<name>/target/pm_<name>-1.0.0.tar.gz` to CNC, create a policy, and attach devices. The full
procedure is in [04-validate-and-deploy.md](04-validate-and-deploy.md).

## 8. Cursor and Claude Code

| Tool | How it finds the skill | How to start |
|---|---|---|
| Cursor | [.cursor/rules/cnc-dpm.mdc](../.cursor/rules/cnc-dpm.mdc) applies to `packages/`, `templates/` and `examples/`, and points to `SKILL.md` | Open the folder, use Agent chat, and paste the request (or `@cnc-dpm` the rule) |
| Claude Code | [CLAUDE.md](../CLAUDE.md) imports [AGENTS.md](../AGENTS.md) and `SKILL.md`; `.claude/skills/cnc-dpm-builder` links to the same skill | `claude` in the repo folder, then describe the KPI |
| Other agents | [AGENTS.md](../AGENTS.md) | Point the agent at `AGENTS.md` |

Every assistant uses the same `SKILL.md`, scripts and templates. Only the entry point differs.

## 9. Troubleshooting the tooling

| Problem | Fix |
|---|---|
| `lib/parser-api.jar` missing / Maven `systemPath` error | Run step 3, or build with `-Ddpm.lib.dir=/path/to/lib` |
| `fetch-cnc-libs.sh`: `sudo: a password is required` | The SSH user needs sudo for `kubectl` on the CNC node; use `cw-admin` or ask the CNC admin |
| `fetch-cnc-libs.sh`: no pod found | DPM is not installed, or the pod name differs in your release; check `kubectl get pods \| grep performance` |
| Smoke test `ClassNotFoundException` | `lib/runtime/` is empty (use the fetch script), or the class name is wrong |
| Maven cannot download plugins | You are offline or behind a proxy. Configure `~/.m2/settings.xml`; `-o` works once the plugins are cached |
| Copilot does not mention the skill | Agent mode is off, `chat.useAgentSkills` is disabled, or the folder opened is not the repo root |
| Prompt files missing from `/` | `chat.promptFiles` is disabled by policy; paste the contents of `.github/prompts/*.prompt.md` instead |
| Code checker reports problems | Remove the flagged API usage; parsers must be pure functions of the device output |
