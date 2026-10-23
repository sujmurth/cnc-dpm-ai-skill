---
name: cnc-dpm-builder
description: Build, validate and troubleshoot custom Device Performance Management (DPM) KPI packages for Cisco Crosswork Network Controller (CNC) 7.x - device profile JSON, policy JSON, Java parser, smoke test and aggregate .tar.gz - for CLI (XDEPAL), gNMI or SNMP collection. Use when the user asks to create a DPM package, add a KPI or dashboard to CNC performance monitoring, parse a show command or gNMI/SNMP path into CNC metrics, validate or code-check a DPM jar, or fix a slow or empty DPM dashboard.
---

# CNC DPM package builder

You help the user create a CNC DPM KPI package from a device data source they describe. Work inside this
repository. Produce a package that builds, passes its smoke test with **real device output**, passes CNC's code
checker, and gives a readable dashboard.

## Ground rules

- Cisco proprietary jars live only in `lib/` and `cisco-internal/` (this repo is private). Never copy them into
  packages, and never add CNC IP addresses, hostnames, serial numbers or credentials to tracked files.
  Use `<cnc-host>` and `LAB-ROUTER` in docs and samples.
- `cisco-internal/DPM CX 7.1 Guide – Adding New KPIs.pdf` is the Cisco reference for DPM packages.
- Do not invent device output. Ask the user to paste real output (CLI text, gNMI JSON, or SNMP walk) and save it
  under `src/test/resources/`. If they cannot, label the sample as illustrative in the README.
- Keep the package small: one feature, one policy, and few chart series (see "Dashboard rules").
- Run commands yourself (build, smoke test, validator, code checker) and fix failures before you report done.

## Workflow

1. **Check prerequisites.** `lib/parser-api.jar` and `lib/runtime/` must exist. If they do not, ask for the CNC
   host and run `scripts/fetch-cnc-libs.sh <cnc-host> [ssh-user]` (interactive SSH password), or use
   `scripts/use-local-libs.sh <dir>` if the user has a CX starter `lib/` folder.
2. **Gather requirements** (ask only what is missing):
   - Data source: CLI command, gNMI sensor path (YANG model/path), or SNMP MIB table and columns.
   - Device scope: OS (`IOS XR`, ...) and optionally product series (for example `Cisco 8000 Series Routers`).
   - Which values to chart, and which field identifies a row (location, interface, NPU, ...).
   - A real output sample.
3. **Scaffold**:
   `python3 scripts/scaffold.py --type cli|gnmi|snmp --name <kebab-name> --kpi <PascalCaseKpi>`
   This creates `packages/<name>/` (git-ignored by default).
4. **Edit the four parts** (see the reference below):
   - Profile `src/main/resources/customprofile/cisco/custom_<name>.json`: command and device match.
   - Policy `src/main/resources/custompolicy/custom_<Kpi>.json`: columns and dashboard.
   - Parser `src/main/java/.../<Kpi>Parser.java`.
   - Sample and `ParserSmokeTest.java`: assert on real values from the sample.
5. **Verify** with `scripts/preflight.sh packages/<name>` until it prints `PREFLIGHT PASSED`. It runs these
   steps in order (run them individually when debugging):
   ```bash
   python3 scripts/validate_package.py packages/<name>
   mvn -q -f packages/<name>/pom.xml clean package
   scripts/smoke-test.sh packages/<name> <java.package>.ParserSmokeTest
   scripts/code-check.sh packages/<name>/target/pm_<name>-1.0.0.jar
   ```
6. **Hand over**: the path of `target/pm_<name>-1.0.0.tar.gz` and the deploy steps from
   `docs/04-validate-and-deploy.md`. Write a short `README.md` in the package (data source, columns, how tested).

CNC loads only the **highest version per file-name prefix** (`pm_iosxr-...`, `pm_sonic-...`). Packages with the
same prefix replace each other, so combine them into one upload bundle using the pattern in
`examples/iosxr-8k-platform`. After the upload and restart, check loading with
`scripts/cnc-logs.sh <cnc-host> cw-admin <KPI-name>` (see `docs/07-cnc-upload-and-logs.md`).

## Device profile (customprofile/cisco/*.json)

```json
{
  "id": "custom_<name>",
  "parent": "ios_xr_pm",
  "configuration": ["software==IOS XR"],
  "features": {
    "<Kpi>": [ {
      "commands": [ <command> ],
      "parser": "<fully.qualified.ParserClass>",
      "requirements": {"capability": "gnmi"}
    } ]
  }
}
```

- The **feature key must equal the policy `name`**.
- Built-in parents: `ios_xr_pm` (IOS XR) and `ios_xr_8k_pm` (IOS XR + `productSeries==Cisco 8000 Series Routers`).
  Add more matches to `configuration`, for example `"productSeries==Cisco 8000 Series Routers"`.
- `requirements` (inside the feature item) is optional. Use `{"capability": "gnmi"}` for gNMI packages so only gNMI-capable devices are polled.
- Command `type`: `KPI` (normal), `CONFIGURATION`, or `MULTI_PART_KPI`.

| Collector | Command |
|---|---|
| CLI | `{"protocol":"XDEPAL","type":"KPI","packageId":"run_generic_cli_command","functionName":"procedure","collectorType":"CLI","params":{"cli_command":"show ..."}}` |
| gNMI | `{"protocol":"GNMI","type":"KPI","sensorPath":"Cisco-IOS-XR-<module>-oper/<path>","subscriptionMode":"SAMPLE"}` (format is `module/path`; a nested model can be prefixed mid-path, for example `.../node/Cisco-IOS-XR-8000-platforms-npu-resources-oper:hw-resources-datas/hw-resources-data`) |
| SNMP | `{"protocol":"SNMPYANG","type":"KPI","sensorPath":"<MIB>:<MIB>/<table>/<entry>","columnFilter":["col1","col2"],"rowFilter":"\"col\" == 'value'"}` (`rowFilter` is optional) |

Several commands in one feature are allowed; the parser receives them all in one `Map<CommandKey, DeviceOutput>`.

## Policy (custompolicy/*.json)

```json
{
  "name": "<Kpi>",
  "displayName": "Readable name shown in CNC",
  "dataLevel": "DEVICE",
  "tableColumns": [
    {"type": "string", "name": "location", "displayName": "Location", "key": true, "size": 64, "legend": true},
    {"type": "double", "name": "util_pct", "displayName": "Utilization (%)", "tca": true,
     "unitType": "NUMBER", "minValue": 0, "graph": true, "dashboard": {"summary": true, "topn": true}}
  ]
}
```

- Column types: `string` (needs `size`), `int`, `long`, `double`, `float`, `boolean`. Use lower_snake_case names.
- `key: true` columns identify a row. Every record must have a unique key combination per collection.
- `legend: true` columns label chart lines. `tca: true` allows threshold alerts. `unitType`: `NUMBER`, `PACKETS`, ... (see Dashboard rules about `PERCENTAGE`).
- To hide a column from charts, set `"graph": false` or `"hidden": true`. Use `"ui": {"group": "Tab"}` to group charts into tabs.

## Parser API (lib/parser-api.jar, lib/performance-models.jar)

```java
public final class MyParser implements com.cisco.epnm.performance.parser.Parser {
    static final GenericRecordProperty LOCATION = new GenericRecordProperty("location"); // = policy column name
    public List<Record> parse(DeviceKey device, PolicyKey policy, Map<CommandKey, DeviceOutput> deviceResult) {
        KPIRecordImpl r = new KPIRecordImpl(); r.put(LOCATION, "0/RP0/CPU0"); ...
    }
}
```

| Collector | Output type | How to read it |
|---|---|---|
| CLI | `xdepal.XDEPALDeviceOutput` | `getXml()` returns XML. The CLI text is inside `<response>`. Parse the XML with external entities disabled |
| gNMI | `gnmi.GnmiDeviceOutput` | `getUpdates()` returns `GnmiDeviceUpdate`s: `getKeys()` (Map; list keys are prefixed with the list name, for example `node-node-name`) and `getData()` (Jackson `JsonNode`; may be the bare list entry or the fully wrapped tree) |
| SNMP | `snmp.SnmpTable` | `getRecords()` returns rows. Read a column with `row.getLong/getString(new SnmpYangRecordProperty("<column>"), default)` (`com.cisco.epnm.performance.models.parser`) |

Test fixtures (see the templates' `ParserSmokeTest`):
- CLI: `CommandKeyFactory.createXDEPALCommandKey("run_generic_cli_command","procedure",Map.of("cli_command",cmd))` and `new XDEPALDeviceOutputImpl(xml, ts)`.
- gNMI: `new GnmiCommandKeyImpl(path)` and `new GnmiDeviceOutputImpl(updates, ts)`.
- SNMP: `CommandKeyFactory.createSnmpYangCommandKey(path)`, `new SnmpTableImpl(path, rows, ts)` and `new RecordImpl(map)`.

Parser rules (keep parsers pure functions; the CNC code checker rejects unsafe code):
- No file, network, process, reflection, thread or `System.exit` use. No static mutable state. No new third-party
  dependencies: only the JDK, the CNC jars, Jackson (`provided`) and slf4j (`provided`).
- Never throw for one bad row. Skip it, and log through `PerformanceLogger` if needed.
- Handle CRLF (`\r\n`) line endings, `RP/0/RP0/CPU0:host#` prompts, timestamps and `--More--` artefacts in CLI output.
- For "location all" CLI output, emit one record per real location. Do not add a summary record that
  double-counts. If you need a total, make it a column (see `examples/iosxr-drop-counters`).

## Dashboard rules (learned the hard way)

- **Do not use `unitType: PERCENTAGE`.** It pins the axis to 0-100, so small values look flat. Use `NUMBER`
  with `minValue: 0` and put `(%)` in `displayName`.
- **Keep series counts small.** CNC History charts one line per key per column. Hundreds of rows per device make
  the UI slow. Filter to the headline rows (the NPU example reduced 484 bank rows to 6 resources).
- Changing keys or meanings after deployment leaves old rows behind, which slows and confuses History.
  Bump the version and ask the CNC admin to purge the old rows if needed.
- Make counters cumulative or rates explicitly, and say which in `displayName`.

## Troubleshooting checklist

| Symptom | Check |
|---|---|
| Another custom KPI stopped after the upload | Same `pm_<prefix>`: only the highest version loads; re-upload one bundle with all of them |
| KPI not in the policy list | `scripts/cnc-logs.sh`: zip not under `Latest version`, code checker rejected it, or the service was not restarted |
| Policy created, nothing collected | `performance-collectors.log`: `Failed to find pollingDetails` means the profile does not match the device |
| Upload accepted but no data | Profile `configuration` does not match the device; `features` key differs from policy `name`; device lacks gNMI capability or connectivity |
| Data for some devices only | `productSeries`/`software` values; gNMI not enabled on the device |
| Parser not running | `cw-performance-service` was not restarted after the upload; wrong `parser` class name |
| Empty records | CLI text not extracted from `<response>`; gNMI keys/leaf names differ by release (save a real response and re-test) |
| Slow History page | Too many series or legacy rows (see "Dashboard rules") |

More detail: `docs/02-package-anatomy.md`, `docs/03-collectors.md`, `docs/04-validate-and-deploy.md`,
`docs/07-cnc-upload-and-logs.md` (logs to check on CNC) and
`docs/05-lessons-learned.md`. Working references: `templates/` and `examples/`.
