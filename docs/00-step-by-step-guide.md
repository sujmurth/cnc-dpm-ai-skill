# Step-by-step: set up VS Code, build a DPM package, test it, upload it to CNC

Follow the steps in order. Each step ends with a **check** that tells you it worked. If a check fails, stop and
fix it before you go on (see [Troubleshooting](#troubleshooting)).

| Part | You will | Time |
|---|---|---|
| [A. Set up](#part-a-set-up-vs-code-one-time) | Install the tools, clone the repo, open it in VS Code | 20 min, once |
| [B. Build](#part-b-build-a-dpm-package) | Create a package with Copilot (or by hand) | 15-60 min |
| [C. Test](#part-c-tests-that-must-pass-before-upload) | Run the five pre-upload checks | 2 min |
| [D. Upload](#part-d-upload-to-cnc-and-verify) | Upload to CNC, create a policy, verify data | 20 min |

---

## Part A: Set up VS Code (one time)

### A1. Install the tools

| Tool | macOS | Linux (Debian/Ubuntu) | Check |
|---|---|---|---|
| VS Code 1.105+ | [code.visualstudio.com](https://code.visualstudio.com) | same | `code --version` |
| JDK 17+ (21 tested) | `brew install openjdk@21` | `sudo apt install openjdk-21-jdk` | `java -version` |
| Maven 3.9+ | `brew install maven` | `sudo apt install maven` | `mvn -v` |
| Python 3.9+ | `brew install python` | `sudo apt install python3` | `python3 --version` |
| Git and GitHub CLI | `brew install git gh` | `sudo apt install git gh` | `gh --version` |

**Check:** all five commands print a version. `mvn -v` must show Java 17 or newer.

### A2. Clone the repository

The repository is **private**, so sign in to GitHub first with an account that has access:

```bash
gh auth login                    # choose github.com, HTTPS, browser login
gh repo clone sujmurth/cnc-dpm-ai-skill
cd cnc-dpm-ai-skill
code .
```

**Check:** VS Code opens with `README.md`, `docs/`, `templates/` and `lib/` in the Explorer.

### A3. Install the recommended extensions

VS Code shows *"This workspace has extension recommendations"*. Click **Install All**. If you miss it, open the
Command Palette (`Cmd+Shift+P` / `Ctrl+Shift+P`), run **Extensions: Show Recommended Extensions**, and install:

- GitHub Copilot and GitHub Copilot Chat
- Extension Pack for Java
- Python

Sign in to GitHub Copilot when asked (status bar Copilot icon > **Sign in**).

**Check:** the Copilot icon in the status bar shows no warning, and **Java: Ready** appears in the status bar
after a minute.

### A4. Turn on the Copilot features the skill needs

[.vscode/settings.json](../.vscode/settings.json) already sets these for the workspace. Confirm them in
**Settings** (`Cmd+,`) if your organisation manages settings:

| Setting | Value | Why |
|---|---|---|
| `chat.useAgentSkills` | on | Copilot loads the `cnc-dpm-builder` skill |
| `chat.promptFiles` | on | Enables `/new-dpm-kpi`, `/validate-dpm-package`, `/debug-dpm-dashboard` |
| `github.copilot.chat.codeGeneration.useInstructionFiles` | on | Loads `.github/copilot-instructions.md` |

Open Copilot Chat (`Ctrl+Cmd+I` on macOS, `Ctrl+Alt+I` on Windows/Linux) and set the mode picker to **Agent**.

**Check:** ask Copilot *"Which skills are available in this workspace?"*. The answer lists `cnc-dpm-builder`.
Typing `/` in the chat shows `new-dpm-kpi`.

### A5. Check the Cisco libraries

`lib/` already contains the CNC 7.2 libraries. If your CNC runs a different release, refresh them from it:

```bash
scripts/fetch-cnc-libs.sh <cnc-host> cw-admin     # prompts for the SSH password
```

**Check:**

```bash
ls lib/parser-api.jar lib/performance-models.jar lib/performance-misc.jar lib/code-checker.jar
ls lib/runtime | wc -l          # about 18
```

### A6. Prove the whole tool chain works

Open the VS Code terminal (`Ctrl+``) and run the pre-upload checks on a template:

```bash
scripts/preflight.sh templates/cli
```

**Check:** the last line is `PREFLIGHT PASSED - ready to upload: .../pm_example-cli-1.0.0.tar.gz`.
Setup is complete.

---

## Part B: Build a DPM package

### B1. Decide what to collect

Write down these five things before you start. Copilot will ask for any you leave out.

| Question | Example |
|---|---|
| Data source | CLI `show memory summary location all`, gNMI path `Cisco-IOS-XR-nto-misc-oper/memory-summary/nodes/node/summary`, or SNMP table |
| Collector | `cli`, `gnmi` or `snmp` ([how to choose](03-collectors.md)) |
| Devices | `software==IOS XR`, optionally `productSeries==Cisco 8000 Series Routers` |
| Row key | What identifies a row: location, interface, NPU... |
| Chart values | 2-6 numeric values, for example free and used memory |

### B2. Capture a real output sample

Run the command on a lab router and save the complete output:

| Collector | Command |
|---|---|
| CLI | Run the exact show command; copy everything including the prompt line |
| gNMI | `gnmic -a <router>:57400 -u <user> -p <pass> --skip-verify get --path '<path>' --encoding json_ietf` |
| SNMP | `snmpbulkwalk -v2c -c <community> <router> <TABLE-NAME>` |

Replace hostnames, serial numbers and IP addresses (for example with `LAB-ROUTER`) before you share it.

### B3 (option 1, recommended). Build it with Copilot

In Copilot Chat, **Agent** mode:

```text
/new-dpm-kpi Collect "show memory summary location all" from IOS XR over CLI and chart
physical, free and application memory per location. Sample output attached. #file:memory.txt
```

Copilot will scaffold `packages/<name>/`, write the profile, policy, parser and smoke test, then run the checks
in Part C and fix failures. Approve each terminal command after reading it.

When it finishes, **review** the four files it wrote (see [B5](#b5-review-the-four-files)).

### B3 (option 2). Build it by hand

1. Create the package from a template, either from the terminal:

   ```bash
   python3 scripts/scaffold.py --type cli --name iosxr-memory --kpi IOSXRMemory
   ```

   or from VS Code: **Terminal > Run Task... > DPM: new package (scaffold)**.

   **Check:** `packages/iosxr-memory/` exists and `Created ...` is printed.

2. Put your sample in `packages/iosxr-memory/src/test/resources/samples/` (gNMI: `src/test/resources/`).
3. Edit the files described in B4.

### B4. Edit the four parts

| # | File (under `packages/<name>/src/`) | What to change |
|---|---|---|
| 1 | `main/resources/customprofile/cisco/custom_<name>.json` | The command / `sensorPath`, the `configuration` device match, the `parent` |
| 2 | `main/resources/custompolicy/custom_<Kpi>.json` | `displayName` and `tableColumns`: key columns, value columns, units, legend |
| 3 | `main/java/.../<Kpi>Parser.java` | Turn the device output into records; one `GenericRecordProperty` per policy column |
| 4 | `test/java/.../ParserSmokeTest.java` | Load your real sample; assert record count and two or three real values |

Reference: [SKILL.md](../.github/skills/cnc-dpm-builder/SKILL.md) (schemas and API),
[02-package-anatomy.md](02-package-anatomy.md), working examples in [examples/](../examples).

### B5. Review the four files

| File | Must be true |
|---|---|
| Profile | Feature key equals the policy `name`; `parser` is the full class name; `configuration` matches only the intended devices |
| Policy | At least one `key` column; one `legend` column; `unitType` is `NUMBER`, not `PERCENTAGE`; few graphed columns |
| Parser | No file, network, thread or reflection use; bad rows are skipped, not thrown; one record per real row (no "all" summary record) |
| Smoke test | Uses the **real** sample; asserts real values, not just "not empty" |

---

## Part C: Tests that must pass before upload

Run one command:

```bash
scripts/preflight.sh packages/<name>
```

or in VS Code: **Terminal > Run Task... > DPM: preflight (all checks before upload)**, or ask Copilot
`/validate-dpm-package packages/<name>`.

It runs five checks in order and stops at the first failure:

| # | Check | What it proves | Pass criterion |
|---|---|---|---|
| 1 | **Static validation** (`validate_package.py`) | JSON is valid; profile and policy have the required fields; feature key = policy name; parser class exists; every parser column exists in the policy; no `PERCENTAGE`; no IPs or credentials | `OK (0 errors)`. Read every `WARN` |
| 2 | **Build** (`mvn clean package`) | The parser compiles against the CNC 7.2 API; the archive is assembled | `target/pm_<name>-<version>.tar.gz` exists |
| 3 | **Parser smoke test** (`ParserSmokeTest`) | The parser turns your real sample into the expected records, using CNC's own runtime libraries | `Parser smoke test passed: ...` with the values you expect |
| 4 | **Archive layout** | The archive is `common/<artifact>.zip` with `bin/jars/`, `custompolicy/` and `customprofile/`, and does not bundle CNC classes | The file list is printed |
| 5 | **CNC code checker** | The same safety check CNC runs on upload accepts the jar | `jar is safe without warnings` for every jar |

Expected output (CLI template):

```text
[1/5] Static validation
== cli: 1 policy, 1 profile
   OK (0 errors)

[2/5] Build
built .../templates/cli/target/pm_example-cli-1.0.0.tar.gz

[3/5] Parser smoke test
Parser smoke test passed: {location=0/RP0/CPU0, cpu_15min=2.0, cpu_5min=3.0, cpu_1min=4.0}

[4/5] Archive layout
  bin/jars/pm_example-cli-1.0.0.jar
  custompolicy/custom_ExampleCliKpi.json
  customprofile/custom_example_cli.json

[5/5] CNC code checker
pm_example-cli-1.0.0.jar: jar is safe without warnings

PREFLIGHT PASSED - ready to upload: .../templates/cli/target/pm_example-cli-1.0.0.tar.gz
```

A failing run ends with `PREFLIGHT FAILED: <reason>`, for example:

```text
ERROR neg-test: parser writes 'cpu_5min' but no custompolicy column has that name
PREFLIGHT FAILED: validator reported errors
```

### Manual checks preflight cannot do

Tick these too before you upload:

- [ ] The sample in `src/test/resources` is **real output** from the target platform and XR release.
- [ ] One value in the smoke test output matches what the router CLI shows.
- [ ] Series per device (key values x graphed columns) is in the tens, not hundreds.
- [ ] `pom.xml` `<version>` is higher than any version already uploaded.
- [ ] Other custom packages on CNC with the **same file-name prefix** (for example `pm_iosxr-`) are **in the same
      bundle**. CNC loads only the highest version per prefix; see
      [examples/iosxr-8k-platform](../examples/iosxr-8k-platform). Run preflight on the bundle too.
- [ ] Package `README.md` states the data source, columns and how it was tested.

---

## Part D: Upload to CNC and verify

1. **Upload.** CNC UI > **Administration > Data Collector(s) Global Settings > Custom packages** >
   upload `target/pm_<name>-<version>.tar.gz` as an **Aggregate southbound package**.
   *Check:* the package appears in the list with no error.
2. **Restart** the performance service (SSH to a CNC node as a user with sudo):

   ```bash
   sudo kubectl rollout restart deployment/cw-performance-service
   sudo kubectl get pods | grep cw-performance-service      # wait for 1/1 Running
   ```

   *Check:* from your laptop, run `scripts/cnc-logs.sh <cnc-host> cw-admin <KPI-name>`. Your zip appears under
   `Latest version`, followed by `jar is safe without warnings`, and `dps/status` shows `"matchProfiles":true`.
   Every log is explained in [07-cnc-upload-and-logs.md](07-cnc-upload-and-logs.md).

3. **Create a policy.** **Performance > Policies** > create > choose your KPI (its policy `displayName`) > set a
   5-minute interval > attach one or two lab devices.
4. **Verify data.** After 2-3 intervals, open the device > **History** > your KPI.
   *Check:* one line per key value, and one value matches the router CLI at the same time.
5. **Roll out.** Add thresholds on `tca` columns, then attach more devices.

If no data appears, follow the symptom-to-log table in
[07-cnc-upload-and-logs.md](07-cnc-upload-and-logs.md#5-symptom-to-log), the troubleshooting table in
[SKILL.md](../.github/skills/cnc-dpm-builder/SKILL.md#troubleshooting-checklist) or ask Copilot
`/debug-dpm-dashboard packages/<name> - <what you see>`.

---

## Troubleshooting

| Step | Problem | Fix |
|---|---|---|
| A2 | `gh repo clone` returns *not found* | Your GitHub account has no access to the private repo; ask the owner to add you |
| A4 | Copilot does not list the skill | Mode is not **Agent**; `chat.useAgentSkills` off; the opened folder is not the repo root |
| A5 | `fetch-cnc-libs.sh`: `sudo: a password is required` | Use a CNC user with sudo for kubectl (for example `cw-admin`) |
| C1 | `parser writes 'x' but no custompolicy column` | Make the `GenericRecordProperty` name and the policy column name identical |
| C1 | `feature 'X' has no custompolicy with that name` | The profile `features` key must equal the policy `name` |
| C2 | `systemPath ... lib/parser-api.jar` not found | Repeat A5, or build with `-Ddpm.lib.dir=/path/to/lib` |
| C2 | Maven cannot download plugins | Offline or proxy: configure `~/.m2/settings.xml` |
| C3 | `ClassNotFoundException` | `lib/runtime/` is empty (A5) or the package was not built (C2) |
| C3 | `AssertionError` | The parser does not produce what the test expects; debug with the real sample |
| C4 | `bundles Cisco CNC classes` | A CNC library has `compile` scope; keep them `system`/`provided` as in the templates |
| C5 | Code checker warnings | Remove file, network, thread or reflection use from the parser |
| D4 | No data in History | Profile `configuration` does not match the device; service not restarted; gNMI not enabled on the device |
