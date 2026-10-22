# Collectors: CLI, gNMI and SNMP

| | CLI (XDEPAL) | gNMI | SNMP (SNMPYANG) |
|---|---|---|---|
| Best for | Show commands that have no model | Model-driven oper data on IOS XR / NX-OS / XE | Standard MIB tables |
| Template | [templates/cli](../templates/cli) | [templates/gnmi](../templates/gnmi) | [templates/snmp](../templates/snmp) |
| Example | [iosxr-drop-counters](../examples/iosxr-drop-counters) | [iosxr-8k-npu-resources](../examples/iosxr-8k-npu-resources) | none yet |
| Device needs | CLI credentials in CNC | gNMI enabled + gNMI connectivity + `GNMI` capability | SNMP credentials in CNC |
| Parser input | `XDEPALDeviceOutput` | `GnmiDeviceOutput` | `SnmpTable` |
| Parsing effort | Highest (text) | Low (JSON) | Lowest (typed columns) |

Prefer gNMI or SNMP when a model exists; text output changes between releases more often than models do.

## CLI (XDEPAL)

Profile command:

```json
{"protocol": "XDEPAL", "type": "KPI", "packageId": "run_generic_cli_command", "functionName": "procedure",
 "collectorType": "CLI", "params": {"cli_command": "show processes cpu"}}
```

Parser input: `((XDEPALDeviceOutput) output).getXml()` returns an XML document; the command text is in the
`<response>` element. The templates show a secure extraction: DOCTYPE disallowed and external entities off.

Text parsing tips:
- Split on `\r?\n`. Lab output often has CRLF.
- Ignore the prompt (`RP/0/RP0/CPU0:host#`), the timestamp line, blank lines and headers.
- Track the current location from section headers (for example `Node: 0/RP0/CPU0` or `LC 0/0/CPU0`).
- Use anchored regular expressions per row type; skip non-matching lines.
- Several commands in one feature reach the parser together. Use the `cli_command` param of each
  `CommandKey` to tell them apart (see `examples/iosxr-drop-counters`).
- Avoid `| include` and other pipes in the command; filter in Java.

## gNMI

Profile command:

```json
{"protocol": "GNMI", "type": "KPI", "subscriptionMode": "SAMPLE",
 "sensorPath": "Cisco-IOS-XR-wdsysmon-fd-oper/system-monitoring/cpu-utilization"}
```

Also add `"requirements": {"capability": "gnmi"}` to the feature item.

- **Path format:** `<module>/<path>`. A nested augmenting model is written inline, for example
  `Cisco-IOS-XR-platforms-ofa-oper/ofa/stats/nodes/node/Cisco-IOS-XR-8000-platforms-npu-resources-oper:hw-resources-datas/hw-resources-data`.
- **Updates:** `getUpdates()` returns one `GnmiDeviceUpdate` per list entry. `getKeys()` holds the YANG list keys,
  prefixed with the list name (`node-node-name`, `npu-hwr-npu-id`, `bank-bank-id`). `getData()` is a Jackson
  `JsonNode`, sometimes the bare entry and sometimes wrapped in its parents. Use `findValue()`/`findPath()`, or
  check both shapes.
- **Verify on a real device first:** `gnmic get --path ... --encoding json_ietf`. Key and leaf names differ
  between releases and platforms.
- Large lists (hundreds of entries) are normal in gNMI. Filter to the rows you will chart.

## SNMP (SNMPYANG)

Profile command:

```json
{"protocol": "SNMPYANG", "type": "KPI",
 "sensorPath": "CISCO-PROCESS-MIB:CISCO-PROCESS-MIB/cpmCPUTotalTable/cpmCPUTotalEntry",
 "columnFilter": ["cpmCPUTotalPhysicalIndex", "cpmCPUTotal1minRev", "cpmCPUTotal5minRev", "cpmCPUTotal15minRev"]}
```

- **Path format:** `<MIB>:<MIB>/<table>/<entry>`.
- `columnFilter` lists the columns to walk. `rowFilter` (optional) keeps matching rows only, for example
  `"\"hrStorageDescr\" == 'Physical Memory'"`.
- Parser input: an `SnmpTable` whose `getRecords()` rows expose the columns. Read them with
  `row.getLong(new SnmpYangRecordProperty("cpmCPUTotal1minRev"), -1)` or `getString(...)`.
- The SNMP table index is not automatically a column. Include an index column in `columnFilter`
  (for example `cpmCPUTotalPhysicalIndex`) if you need it as a key.
- Counter64 values arrive as `long`. Compute rates yourself if you need them (store the counter; CNC charts it).

The SNMP template's MIB and columns are standard, but it has not been run against a live device. Confirm the
column names with an SNMP walk on your platform.
