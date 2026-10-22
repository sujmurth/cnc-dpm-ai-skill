# IOS XR drop-counter KPI package

This is a first custom DPM KPI package for CNC performance policies. It follows
the `essential-functions/device-performance` location in the CNC customization
library and the EMF PM aggregate-package layout.

## Collected command

The profile executes these commands:

```text
show cef drops
show controllers npu stats traps-all instance all location all
show drops voq location all
show lpts pifib hardware police location all
```

Each output is routed by its `cli_command` and read deterministically, one record per node location:

| KPI | Command | What is summed |
|---|---|---|
| `cef_drops` | `show cef drops` | every `... drops packets : N` line under `Node: <loc>` |
| `npu_trap_drops` | `show controllers npu stats traps-all ...` | the last column, `Packets Dropped`, of every trap row under `Trap stats for <loc>` |
| `voq_drops` | `show drops voq location all` | every `TC_n : N` line in `MODULE voq` |
| `lpts_drops` | `show lpts pifib hardware police location all` | the `Dropped` column of every flow-type row under `Node <loc>:` |
| `total_drops` | derived | CEF + NPU + VOQ + LPTS |

Values are the cumulative device counters exactly as shown by the CLI. They can be very large on lab boxes
with unroutable test traffic: for example, `L3_ROUTE_LOOKUP_FAILED` and CEF `No route drops` are in the
tens of trillions. Accepted packets, rates and burst columns are never summed.

`src/test/java/.../ParserSmokeTest.java` replays real Cisco 8201 captures from `src/test/resources/samples`
and checks the sums against independently computed values.

## Build

The CNC parser API jars are not in this repository. Populate the repo's `lib/` folder
from your own CNC first (`scripts/fetch-cnc-libs.sh <cnc-host>`), then:

```bash
mvn clean package
# Libraries somewhere else: mvn -Ddpm.lib.dir=/path/to/lib clean package
```

Parser smoke test (uses the sample outputs in `src/test/resources`):

```bash
../../scripts/smoke-test.sh . com.cisco.cw.custom.cisco.dropcounters.ParserSmokeTest
```

The output is:

```text
target/pm_iosxr-dropcounters-1.0.0.tar.gz
```

The archive has the CNC aggregate structure:

```text
common/pm_iosxr-dropcounters-1.0.0.zip
  bin/jars/*.jar
  custompolicy/custom_IOSXRDropCounters.json
  customprofile/custom_cisco_custompolicy_ios_xr_8k_dropcounters.json
```

## CNC deployment

Upload the `.tar.gz` as an **Aggregate package** under Data Collector Global
Settings. The `parent` value `custom_cisco_custompolicy_ios_xr_8k_pm` is not a
built-in profile. CNC 7.2 loads custom profiles into their own tree, and an unknown
parent falls back to the root, so the `configuration` matches still apply and the
package collects normally. New packages should use a built-in parent such as
`ios_xr_8k_pm`, as the NPU package does.

After upload, restart `cw-performance-service`, create an
`IOS XR Drop Counters` performance policy, and enable the feature. The first
poll should be checked in the performance pod logs before adding thresholds.

This package is a parser/build baseline, not a claim that every IOS XR release
prints identical labels. Capture one real command response and adjust the
section labels or parser tests for the target 8000 platform and release before
production use.
