# Upload a package to CNC and check the logs

This guide covers how to upload a DPM package, how CNC loads it, and which logs show each step. It was verified on CNC 7.2.
Run every command from a CNC node over SSH, as a user with sudo (for example `cw-admin`).
All commands are **read-only** except the restart and log-level steps, which say so.

> Use `<cnc-host>` for your CNC VIP or node address. Do not commit real addresses, credentials or device UUIDs.

## Quick check: one command

```bash
scripts/cnc-logs.sh <cnc-host> cw-admin <KPI-name>     # KPI-name = policy "name", e.g. IOSXR8kNPUResources
```

The script prints the pod status, the loaded packages, the installed jars, policies and profiles, the loader and
code checker output, the profile consistency check, and the policy scheduling lines and errors for your KPI.
It changes nothing on CNC. Each section is explained below.

---

## 1. How CNC loads a custom package

When the `cw-performance-service` pod starts, `/opt/robot/bin/prepare_device_packages.sh` runs. It:

1. Lists the uploaded zips in `/mnt/backup/dg-manager/southbound-packages/crosswork` inside the pod.
2. **Groups them by the file-name prefix before the first `-`**. For example, `pm_iosxr-8k-platform-1.0.0.zip`
   belongs to the group `pm_iosxr` and `pm_sonic-snmp-1.0.1.zip` belongs to `pm_sonic`.
3. Keeps only the **highest `x.y.z` version in each group**. If versions are equal, the first file alphabetically
   wins.
4. Unzips that package to `/tmp/custom/tmp.*` and runs the CNC **code checker** on it.
5. If the jar is safe, it adds a line to `/tmp/custom-packages.csv` and unzips the package into `/opt/robot`:
   - parser jar: `/opt/robot/bin/jars/pm_<name>-<ver>.jar`
   - policies: `/opt/robot/custompolicy/*.json`
   - profiles: `/opt/robot/customprofile/*.json`

What this means for you:

| Rule | Why it matters |
|---|---|
| Packages with the same prefix replace each other | `pm_iosxr-dropcounters-1.0.0` and `pm_iosxr-8k-npuresources-1.0.0` are both `pm_iosxr`, so only one loads. Put them in **one bundle** ([examples/iosxr-8k-platform](../examples/iosxr-8k-platform)) or give them different prefixes. |
| Packages with different prefixes load side by side | `pm_iosxr-*` and `pm_sonic-*` both stay active. |
| Always increase the version | An upload with an equal or lower version in the same group is ignored. |
| Nothing loads until the pod restarts | Loading happens only at pod start. |
| A jar that fails the code checker is skipped without an error | The upload succeeds in the UI, but `code-checker.log` shows the reason. |

## 2. Upload steps

1. Run preflight locally: `scripts/preflight.sh packages/<name>`. All 5 checks must pass
   (see [00-step-by-step-guide.md, Part C](00-step-by-step-guide.md#part-c-tests-that-must-pass-before-upload)).
2. In the CNC UI, open **Administration > Data Collector(s) Global Settings > Custom packages**. The menu name
   varies slightly between releases.
3. Click **Add / Upload**. Select type **Aggregate southbound package** and choose
   `target/pm_<name>-<version>.tar.gz` (it contains `common/pm_<name>-<version>.zip`).
   *Check:* the package appears in the list with no error.
4. Restart the performance service. **This changes CNC state**, so run it in a maintenance window on shared
   systems:

   ```bash
   K="sudo kubectl --kubeconfig /etc/kubernetes/admin.conf -n default"
   $K rollout restart deployment/cw-performance-service
   $K rollout status deployment/cw-performance-service       # waits until the new pod is Running 1/1
   ```

5. Confirm the package loaded (section 3 below, or `scripts/cnc-logs.sh`).
6. Create the policy: **Performance > Policies** > create > choose your KPI (its `displayName`) > 5-minute
   interval > attach one or two lab devices.
7. After 2-3 intervals, open the device > **History** > your KPI. Compare one value with the router CLI.

## 3. Logs and checks, in order

Set these once in your SSH session:

```bash
K="sudo kubectl --kubeconfig /etc/kubernetes/admin.conf -n default"
P=$($K get pods -o name | grep cw-performance-service | head -1)
X="$K exec $P --"
L=/var/log/robot
```

If there is more than one `cw-performance-service` pod, run the checks on each pod.

### 3.1 Was the package loaded?

```bash
$X cat /tmp/custom-packages.csv                                        # zip,timestamp,md5 per loaded package
$X sh -c 'ls /opt/robot/bin/jars | grep ^pm_; ls /opt/robot/custompolicy /opt/robot/customprofile'
$X sh -c "grep -E 'Preparing third party|Sorting PM|Latest version|jar is safe|not safe' $L/cw-performance-service_stdout.log | tail -15"
```

Good output:

```text
Sorting PM packages for vendor pm_iosxr
Latest version: pm_iosxr-8k-platform-1.0.0.zip
... - jar is safe without warnings
Preparing third party device packages - END ...
```

Bad: your zip is missing from `Latest version`, which means a same-prefix package with a higher version won. Or
there is no `jar is safe` line after it; go to 3.2.

### 3.2 Did the code checker accept the jar?

```bash
$X tail -20 $L/code-checker.log
```

Expect `jar is safe without warnings`. Any other result lists the forbidden API (file, network, thread or
reflection use). Fix the parser and rebuild; `scripts/code-check.sh` reproduces the result locally.

### 3.3 Do the profiles and packages match on every pod?

```bash
$X curl -s localhost:8080/crosswork/performance/v1/debug/dps/verify    # {"valid":true,"message":"OK"}
$X curl -s localhost:8080/crosswork/performance/v1/debug/dps/status    # "matchProfiles":true,"matchPackages":true
```

`status` lists the profiles and packages on each pod. Your `custom_*.json` profile and `pm_<name>` zip must be
listed. `/opt/robot/bin/verify_device_profiles.sh -verify|-status` does the same, but it installs `jq` in the
pod the first time you run it.

### 3.4 Was the policy scheduled on the devices?

```bash
KPI=<policy name>          # for example IOSXR8kNPUResources
$X sh -c "grep -E 'PM Schema=$KPI\]' $L/performance-collectors.log | tail -20"
```

Good output:

```text
[PM Schema=<KPI>] addPolicy with 3 devices
[PM Schema=<KPI>] Successfully scheduled request PM_<n>_<KPI>_custom_<profile id>
[PM Schema=<KPI>] ###Completed addPolicy for <KPI> ###
```

| Line | Meaning |
|---|---|
| `addPolicy with 0 devices` | No devices attached, or the devices are not reachable or managed |
| `Failed to find pollingDetails` | The profile `configuration` (product series or software) does not match the device, or the profile `features` key differs from the policy `name` |
| no `Successfully scheduled` after a restart (`shouldSyncWithDLM =true`) | Normal: the existing job is reused. Look for the first `addPolicy` after you created the policy. |

### 3.5 Did collection and parsing work?

```bash
$X sh -c "grep -hE 'ERROR|Exception' $L/performance-collectors.log $L/performance-service_stdout.log | grep -F '$KPI' | tail -20"
$X ls -t $L | grep deviceOutput | head                                 # raw device outputs, newest first
```

- Parser exceptions name your parser class. Replay the raw `deviceOutput-*` file through the smoke test
  (`src/test/resources`) to reproduce the problem locally.
- `performance-service_stdout.log` WARN `registered requests in Helios which don't exist locally` after a
  restart is normal.

Collector side (did the device answer?):

```bash
$K logs deploy/cli-collector  --since=30m | grep -iE 'error|timeout|<device name>' | tail
$K logs deploy/gnmi-collector --since=30m | grep -iE 'error|subscribe|<device name>' | tail
$K logs deploy/snmp-collector --since=30m | grep -iE 'error|timeout|<device name>' | tail
```

### 3.6 Test one device on demand

```bash
$X /opt/robot/bin/verify_device_profiles.sh -whereis <device-ip>       # which perf pod last processed the device
$X /opt/robot/bin/verify_device_profiles.sh -collect <device-uuid-or-ip> gnmi '<sensor path>'
$X /opt/robot/bin/verify_device_profiles.sh -collect <device-uuid-or-ip> snmpyang '<sensor path>'
```

`-collect` runs one collection immediately and prints the raw response. Use it to confirm that the device
returns data before you debug the parser. It supports only `gnmi` and `snmpyang`. For CLI KPIs, run the
command on the router and check the `deviceOutput-*` files and `cli-collector` logs. In a multi-pod cluster,
run the section 3 checks on the pod that `-whereis` returns. `-profile-by-ip` upper-cases the schema name, so it
does not work for most custom schemas.

### 3.7 Turn on more detail (changes CNC state)

```bash
$X /opt/robot/bin/get_log_level.sh
$X /opt/robot/bin/set_log_level.sh <logger, e.g. com.cisco> DEBUG
# reproduce, read the logs, then set it back:
$X /opt/robot/bin/set_log_level.sh <logger> INFO
```

Always set the level back. DEBUG fills the log volume quickly.

## 4. Log file reference (`/var/log/robot` in `cw-performance-service`)

| File | What it shows | Search for |
|---|---|---|
| `cw-performance-service_stdout.log` | Package loader at pod start | `Latest version`, `jar is safe`, `Preparing third party` |
| `code-checker.log` | Code checker verdict for each package | `jar is safe without warnings` |
| `performance-collectors.log` | Policy add, scheduling, collection results, parser errors | `PM Schema=<KPI>`, `Successfully scheduled`, `pollingDetails`, `Exception` |
| `performance-service_stdout.log` | Service runtime warnings and errors | `ERROR`, `<KPI>` |
| `performance-metric.log` | Metric write path | `ERROR` |
| `dependency_manager.log` | Startup dependencies | `ERROR` |
| `deviceOutput-*.json` / `.xml` | Raw device responses | your command or sensor path |
| `supervisord.log`, `*_stderr.log` | Process crashes and restarts | `exited`, `Exception` |

## 5. Symptom to log

| Symptom | Look at | Likely cause |
|---|---|---|
| KPI missing from the policy list | 3.1, 3.2 | Not restarted; a same-prefix package with a higher version won; code checker rejected the jar |
| Another custom KPI disappeared | 3.1 | It has the same `pm_<prefix>`; bundle them or change a prefix |
| `matchProfiles: false` | 3.3 | Pods loaded different packages; restart the deployment again |
| Policy created, no data | 3.4 | `Failed to find pollingDetails`: profile does not match the device |
| Scheduled, still no data | 3.5, 3.6 | Device does not answer the command or path; parser exception |
| Data for some devices only | 3.4, 3.6 | `productSeries`/`software` in the profile; gNMI not enabled on some devices |
| Values look wrong | 3.5 `deviceOutput-*` | Parser logic; compare with the router CLI and add the sample to the smoke test |
