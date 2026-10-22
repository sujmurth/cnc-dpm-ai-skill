# Cisco internal files - CISCO CONFIDENTIAL

**This repository is private. Do not make it public, fork it publicly, or share these files outside Cisco.**

| File | What it is |
|---|---|
| `DPM CX 7.1 Guide – Adding New KPIs.pdf` | Cisco CX guide to adding DPM KPIs (Cisco Confidential) |
| `cx-starter-lib/*-20.12.20045.jar`, `.pom` | Compile libraries from the Cisco CX DPM starter project (CNC 7.x) |

The libraries copied from a CNC 7.2 pod (`20.12.20047-SNAPSHOT`) are in [../lib](../lib): `parser-api.jar`,
`performance-models.jar`, `performance-misc.jar`, `code-checker.jar` and `runtime/*.jar`.

To use the CX starter libraries instead of the CNC pod copies:

```bash
scripts/use-local-libs.sh cisco-internal/cx-starter-lib lib/code-checker.jar
```

Before you publish any part of this repository, remove `lib/` and `cisco-internal/` from the history
(for example with `git filter-repo`). Deleting them in a new commit is not enough.
