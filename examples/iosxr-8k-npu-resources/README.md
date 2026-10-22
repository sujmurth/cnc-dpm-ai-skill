# IOS XR 8000 NPU hardware resources KPI package

Custom DPM KPI package for CNC 7.2 that builds a **Platform HW Resources**
dashboard for Cisco 8000 routers. It collects the same data as
`show controllers npu resources all location all`, but over gNMI.

## Collection

| Item | Value |
|---|---|
| Protocol | gNMI, `SAMPLE` subscription |
| Sensor path | `Cisco-IOS-XR-platforms-ofa-oper/ofa/stats/nodes/node/Cisco-IOS-XR-8000-platforms-npu-resources-oper:hw-resources-datas/hw-resources-data` |
| gNMI keys used | `node-node-name` (location), `hw-resources-data-resource` (resource) |
| Resources | Headline resources only: central-em, lpm-tcam, stage1-lb-group, stage1-lb-member, stage2-lb-group, stage2-lb-member |

## KPIs (one row per location / resource / NPU)

Only the resource-level summary bank is kept: the bank whose name equals the resource, e.g. `lpm_tcam`. This is
the "Current Hardware Usage" line of `show controllers npu resources <resource>`. Sub-banks such as `v4_lpm` and
`acl_v4_central_em` are dropped, so each History chart shows one line per resource and NPU (6 on a fixed
8201), not hundreds.

| Column | Source leaf | Notes |
|---|---|---|
| `max_entries` | `bank/counter/max-entries` | Reported even when `is-max-valid=false` (XR's estimated max, same as the CLI). Stored, not charted |
| `inuse_entries` | `bank/counter/inuse-entries` | TCA, dashboard |
| `utilization_pct` | `inuse / max * 100` | Derived; omitted when max is 0. TCA, dashboard. Unit `NUMBER` (not `PERCENTAGE`), so the History axis auto-scales; CNC pins `PERCENTAGE` charts to 0–100 |
| `oor_state` | `bank/oor-state/oor-state` | 0=Green, 1=Yellow, 2=Red. TCA, dashboard |
| `oor_state_name` | `bank/oor-state/oor-state` | Hidden |
| `oor_change_count` | `bank/oor-state/oor-change-count` | TCA |
| `yellow_oor_threshold`, `red_oor_threshold` | `bank/oor-state/*-oor-threshold` | Hidden context |

Rows are skipped when `cmd-invalid=true`, when a bank has `is-bank-valid=false`, or when there is no in-use value.
The OOR columns are omitted when `is-oor-valid=false`.

The NPU and bank ids come from the gNMI list keys (`npu-hwr-npu-id`, `bank-bank-id`), which CNC passes as update keys.

## Build

```bash
# Populate ../../lib first: scripts/fetch-cnc-libs.sh <cnc-host>
mvn clean package
```

Output: `target/pm_iosxr-8k-npuresources-1.0.0.tar.gz`

```text
common/pm_iosxr-8k-npuresources-1.0.0.zip
  bin/jars/pm_iosxr-8k-npuresources-1.0.0.jar
  custompolicy/custom_IOSXR8kNPUResources.json
  customprofile/custom_cisco_custompolicy_ios_xr_8k_npuresources.json
```

Parser smoke test, which uses `src/test/resources/sample_gnmi_updates.json`:

```bash
../../scripts/smoke-test.sh . com.cisco.cw.custom.cisco.npuresources.ParserSmokeTest
```

## CNC deployment

1. The device must have gNMI enabled, and the device must be onboarded with a gNMI
   connectivity entry and the `GNMI` capability.
2. The profile matches `software==IOS XR` and `productSeries==Cisco 8000 Series Routers`, and requires the `gnmi`
   capability. Custom profiles load into a separate tree; an unknown `parent` simply falls back to its root.
3. Upload the `.tar.gz` as an **Aggregate package** under Data Collector Global Settings.
4. Restart `cw-performance-service`.
5. Create an `IOS XR 8000 NPU HW Resources` performance policy and attach it to the
   Cisco 8000 devices.
6. Suggested thresholds: `utilization_pct` > 80 (minor) and > 95 (major), and
   `oor_state` >= 1 (Yellow) and = 2 (Red).

Before you use this in production, check one real gNMI response from the target
XR release, for example with `gnmic get --path <sensor path>`. The key names and
the payload wrapping can differ between releases. The parser accepts both the fully
wrapped payload (`ofa/stats/nodes/node/...`) and the bare list-entry payload.

## Live validation (lab CNC 7.2)

- Real gNMI data for the sensor path, collected from a Cisco 8201-24H8FH (XR 26.3.1.15I, Q200),
  was replayed through CNC's own conversion (`ParserDataUtils.createGnmiDeviceOutput` and
  `GnmiUpdatesMergeUtils.simpleMerge`): 56 resources became 484 bank records (before the headline filter), with 0 duplicate keys. With the headline filter the same data yields 6 records.
- CNC's code checker (`code-checker-20.12.20047-SNAPSHOT.jar`) reported "jar is safe without warnings".
- After upload and restart, `debug/dps/status` lists `pm_iosxr-8k-npuresources-1.0.0.zip`, `dps/verify` returns
  `OK`, and the `PM_CUSTOM_IOSXR8kNPUResources` table is created.
- `debug/dps/profile-by-ip/<schema>/<ip>` upper-cases the schema name, so it always returns empty for
  mixed-case custom schemas such as `IOSXR8kNPUResources`. CNC's `DeviceProfileService` called with the exact
  schema name resolves the Cisco 8201 to this profile and parser.
