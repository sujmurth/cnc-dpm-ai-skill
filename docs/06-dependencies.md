# Dependencies

## What this repository contains

Original work (skill text, docs, templates, example sources, sanitised samples and helper scripts), plus
**Cisco proprietary libraries** in `lib/` and `cisco-internal/cx-starter-lib/`, and the **Cisco Confidential**
DPM CX 7.1 guide in `cisco-internal/`. Keep the repository private.

## Cisco proprietary (included in this private repo)

These are part of Cisco Crosswork Network Controller. To refresh them for another release, copy them from a
CNC with `scripts/fetch-cnc-libs.sh`, or from a CX DPM starter project with `scripts/use-local-libs.sh`.

| Jar | Used for | Where it is on CNC |
|---|---|---|
| `parser-api` | Compile: `Parser`, `Record`, `DeviceOutput`, `CommandKey`, `KPIRecordImpl`, test fixtures | `BOOT-INF/lib` inside `/opt/robot/bin/performance-service.jar` in the `cw-performance-service` pod |
| `performance-models` | Compile: `SnmpYangRecordProperty`, model classes | same |
| `performance-misc` | Compile: shared helpers | same |
| `code-checker` | Local safety check of parser jars (CNC runs the same check on upload) | `/opt/robot/bin/code-checker-*.jar` in the same pod |
| `mp-collectors`, `robot_api` | Runtime only (smoke tests) | `BOOT-INF/lib` as above |

Versions tested: CNC 7.2, `20.12.20045` (CX starter) and `20.12.20047-SNAPSHOT` (CNC pod).

## Open source

| Library | Use | How it is obtained |
|---|---|---|
| `jackson-databind` 2.19.x | gNMI JSON (`provided`) | Maven Central at build time; CNC at runtime |
| `slf4j-api` 1.7.x | Logging API (`provided`) | Maven Central at build time; CNC at runtime |
| Maven plugins (compiler, jar, assembly) | Build | Maven Central |
| Jackson, Guava, Gson, protobuf, Woodstox, commons-lang3, Kafka clients | Runtime only (smoke tests) | Copied into `lib/runtime` with the CNC jars, so that the versions match CNC |

The Python scripts use only the standard library.

## Why `system` scope?

The Cisco jars are not published to any public Maven repository. The POMs reference them with
`<scope>system</scope>` and `<systemPath>${dpm.lib.dir}/parser-api.jar</systemPath>`. The default
`dpm.lib.dir` is `<repo>/lib`. Override it with `-Ddpm.lib.dir=...`. If your team has an internal Maven
repository, you can install the jars there and switch to normal `provided` dependencies instead.
