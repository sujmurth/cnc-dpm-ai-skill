# Package anatomy

A DPM package teaches CNC to collect a new KPI. It has four parts:

```text
<package>/
  pom.xml                                       Maven build: parser jar + aggregate tar.gz
  src/assembly/distribution.xml                 zip layout (bin/jars, custompolicy, customprofile)
  src/assembly/distribution-targz.xml           tar.gz wrapping the zip under common/
  src/main/resources/customprofile/cisco/*.json DEVICE PROFILE: what to collect, from which devices, which parser
  src/main/resources/custompolicy/*.json        POLICY: KPI columns, keys, charts, thresholds
  src/main/java/.../*Parser.java                PARSER: device output -> KPI records
  src/test/java/.../ParserSmokeTest.java        Replays a saved sample through the parser
  src/test/resources/...                        Real device output samples
```

## How CNC uses it

```mermaid
flowchart LR
  A[Policy attached to device] --> B[Profile matched by configuration]
  B --> C[Collector runs command: CLI / gNMI / SNMP]
  C --> D[Parser.parse -> Records]
  D --> E[(Time-series table named after policy)]
  E --> F[Dashboard / History / TCA alerts]
```

1. The user creates a performance policy of the new KPI type and attaches devices.
2. CNC walks the profile tree for each device and keeps the profiles whose `configuration` matches (for example
   `software==IOS XR`).
3. For the feature whose key equals the policy `name`, CNC runs the commands each interval.
4. CNC calls the parser with the outputs. Each returned record becomes one row. The policy's key columns
   identify the row; the other columns are values.
5. The UI draws one series per key combination per graphed column.

## Naming that must match

| Item | Must equal |
|---|---|
| Profile `features` key | Policy `name` |
| Profile `parser` | Fully qualified class name in the jar |
| `GenericRecordProperty("x")` in the parser | A policy `tableColumns[].name` |
| Policy file name | `custom_<PolicyName>.json` (convention) |
| Profile `id` | Unique; starts with `custom_` (convention) |

`scripts/validate_package.py` checks all of these.

## Archive layout

```text
pm_<name>-1.0.0.tar.gz
  common/pm_<name>-1.0.0.zip
    bin/jars/pm_<name>-1.0.0.jar
    custompolicy/custom_<Kpi>.json
    customprofile/custom_<name>.json
```

Upload the `.tar.gz`. Several packages can share one archive: put several jars, policies and profiles in one
zip. See [examples/iosxr-8k-platform](../examples/iosxr-8k-platform).

## Dependencies in pom.xml

| Dependency | Scope | Source |
|---|---|---|
| `parser-api`, `performance-misc`, `performance-models` | `system` from `${dpm.lib.dir}` | Your CNC (see [06-dependencies.md](06-dependencies.md)) |
| `jackson-databind` (gNMI) | `provided` | Maven Central; CNC supplies it at runtime |
| `slf4j-api` | `provided` | Maven Central; CNC supplies it at runtime |

Do not bundle third-party libraries in the parser jar. CNC loads the parser with its own class path.
