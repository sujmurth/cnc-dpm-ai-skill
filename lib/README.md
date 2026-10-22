# lib/ - CISCO PROPRIETARY

This folder holds the Cisco libraries needed to **compile** and **test** DPM parsers, copied from a CNC 7.2
performance service pod (`20.12.20047-SNAPSHOT`). They are committed to this **private** repository only.
Do not publish them.

To refresh them for a different CNC release:

| Option | Command | Result |
|---|---|---|
| From your own CNC 7.x cluster | `scripts/fetch-cnc-libs.sh <cnc-host> [ssh-user]` | API jars, code checker and `runtime/` jars |
| From a Cisco CX DPM starter project | `scripts/use-local-libs.sh <starter>/lib [code-checker.jar]` | API jars (and code checker if given) |

Expected layout:

```text
lib/
  parser-api.jar            # compile: Parser, Record, DeviceOutput, CommandKey ...
  performance-models.jar    # compile: SnmpYangRecordProperty ...
  performance-misc.jar      # compile
  code-checker.jar          # CNC's own safety checker for parser jars
  runtime/*.jar             # local smoke tests (copied from the CNC performance service)
```

The Maven projects reference these by fixed names through `${dpm.lib.dir}` (default `<repo>/lib`).
Use `-Ddpm.lib.dir=/other/path` to point somewhere else.
See [docs/06-dependencies.md](../docs/06-dependencies.md) for what each jar is and where it comes from.
