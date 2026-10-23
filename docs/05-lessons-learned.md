# Lessons learned

These come from building the [examples](../examples) and running them on a lab CNC 7.2 with three Cisco 8000
routers (5-minute polling).

## Dashboards

### 1. Do not use `PERCENTAGE` as the unit type

`unitType: PERCENTAGE` pins the History chart axis to 0-100. NPU utilisation of 0.3-3 % drew as flat lines
at the bottom. **Fix:** `unitType: NUMBER`, `minValue: 0`, and `(%)` in the `displayName`. The axis then
auto-scales.

### 2. Series count drives UI speed

History draws one line per key combination per graphed column. The first NPU parser emitted every bank of
every resource: 484 records per device, with labels such as `ASIC Q200 | Bank Name X | OOR State Name Green`.
The chart was unreadable and slow. **Fix:** keep the 6 headline resources (LPM TCAM, Central EM, stage-1/2
ECMP group and member), aggregate their banks, and use a single legend column (`resource_type`). Hide
technical columns with `"graph": false` or `"hidden": true`.

Rule of thumb: keep `keys x graphed columns` per device in the tens, not hundreds.

### 3. Old rows remain after you change keys

Rows written by an earlier parser version (different keys, or a `location = all` summary row) stay in the
KPI table. The History query still returns them. On the lab CNC, 1-hour History took **23.8 s** to load; after
the admin deleted about 11,000 legacy rows it took **3.2 s**. If you change keys or meanings, plan a data
clean-up with your CNC administrator, or use a new policy name.

### 4. Group charts into tabs

`"ui": {"group": "Utilization"}` puts columns on separate tabs, so one KPI can show utilisation, in-use entries
and OOR state without crowding one chart.

## Data correctness

### 5. Never double count with "location all" commands

`show ... location all` prints one section per node, and some commands also print a summary. The first
drop-counters parser emitted a `location = all` record and per-node records, so totals counted twice.
**Fix:** one record per real location only. Make "total" a column (`total_drops = cef + npu + voq + lpts`),
not an extra row.

### 6. Parse the output you really get

- Lab CLI output had CRLF line endings, prompts and timestamps.
- gNMI updates arrived as bare list entries, while `gnmic get` showed fully wrapped trees. The parser handles both.
- gNMI list keys are prefixed with the list name (`npu-hwr-npu-id`, `bank-bank-id`).
- Some gNMI resources report `is-max-valid = false`. Decide whether to report or skip those values, and document it.

Always save at least one real response per platform and release in `src/test/resources` and assert on it.

## Deployment

### 7. Packages with the same file-name prefix replace each other

CNC groups uploaded zips by the name before the first `-` (`pm_iosxr`, `pm_sonic`) and loads only the highest
version in each group (`/opt/robot/bin/prepare_device_packages.sh`). Uploading `pm_iosxr-8k-npuresources`
stopped `pm_iosxr-dropcounters`, but `pm_sonic-snmp` kept working. To run several KPIs with the same prefix,
**bundle them into one archive** ([iosxr-8k-platform](../examples/iosxr-8k-platform)) and re-upload the bundle
with a higher version when any part changes. See [07-cnc-upload-and-logs.md](07-cnc-upload-and-logs.md).

### 8. Restart and verify

The performance service did not always pick up a new upload by itself. Restart it
(`kubectl rollout restart deployment/cw-performance-service`), wait for `Running`, then check History after
two or three intervals.

### 9. Profile parent

Use a built-in parent (`ios_xr_pm`, `ios_xr_8k_pm`). CNC 7.2 loads custom profiles into their own tree, and an
unknown parent falls back to the root, so an unusual parent may still work. A built-in parent is clearer and
inherits the expected device matches.

### 10. Run the code checker locally

CNC runs `code-checker` on every uploaded jar. Running the same checker locally
(`scripts/code-check.sh`) catches rejections before the upload.
