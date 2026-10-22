# IOS XR 8000 platform performance bundle

One CNC aggregate package containing the existing drop-counter and NPU hardware
resource collectors. It reuses their sources without copying or changing parser
behavior. Existing schema names, profile IDs, and parser class names are preserved.

| Performance policy | Collection | Metrics |
|---|---|---|
| IOS XR Drop Counters | CLI/XDEPAL | CEF, NPU trap, VOQ, LPTS, derived total drops |
| IOS XR 8000 NPU HW Resources | gNMI | Maximum and in-use entries, utilization, OOR state and changes |

## Build

Use the wrapper so both collector jars are rebuilt before assembly:

```sh
# Populate ../../lib first (see the top-level README): scripts/fetch-cnc-libs.sh <cnc-host>
sh build.sh -q
```

Output: `target/pm_iosxr-8k-platform-1.0.0.tar.gz`.

```text
common/pm_iosxr-8k-platform-1.0.0.zip
  bin/jars/pm_iosxr-dropcounters-1.0.0.jar
  bin/jars/pm_iosxr-8k-npuresources-1.0.0.jar
  custompolicy/custom_IOSXRDropCounters.json
  custompolicy/custom_IOSXR8kNPUResources.json
  customprofile/custom_cisco_custompolicy_ios_xr_8k_dropcounters.json
  customprofile/custom_cisco_custompolicy_ios_xr_8k_npuresources.json
```

## Deployment

1. Upload the `.tar.gz` as an **Aggregate southbound package** under
   **Data Collector(s) Global Settings > Custom packages**.
2. Allow CNC to finish applying the package and restarting the performance service.
   Confirm both custom profiles are loaded and `debug/dps/verify` returns `OK`.
3. Keep or create an **IOS XR Drop Counters** policy and create an
   **IOS XR 8000 NPU HW Resources** policy for the Cisco 8000 devices.
   One upload supplies both collectors; they remain two independent policies.
4. Devices need working CLI connectivity for drops and gNMI connectivity/capability
   for resources. Check data after each policy's first collection interval.

This bundle does not include the separate SONiC package. Preserve unrelated
packages in CNC and verify the loaded package list after applying the aggregate.
Uploading this bundle is not itself evidence of successful scheduled collection.

For collector behavior, commands, prerequisites, and test instructions, see
[drop counters](../iosxr-drop-counters/README.md) and
[NPU resources](../iosxr-8k-npu-resources/README.md).

## Build validation

The combined archive was checked for integrity and contains both jars, both
policies, and both profiles. Both packaged parsers passed their executable smoke
tests against CNC's runtime libraries. The drop smoke test replays real 8201 CLI captures. Replaying the
previously captured real NPU telemetry through the packaged parser produced 6 records (one per headline resource)
with no duplicate keys, matching the CLI. CNC's `20.12.20047-SNAPSHOT` code checker, run locally on both packaged
jars, reported "jar is safe without warnings".

Version 1.0.0 was uploaded to the lab CNC 7.2 (`<cnc-host>`) and collected every 5 minutes from 3 devices. This
rebuild changes the History view: one NPU line per resource, an auto-scaled utilization axis, the resource name
as the legend, and drop values that no longer double-count. Both table schemas are unchanged.
