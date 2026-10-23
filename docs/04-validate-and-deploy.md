# Validate and deploy

## 1. Local checks (no CNC needed beyond `lib/`)

Run all of them with `scripts/preflight.sh packages/<name>` (see the
[step-by-step guide, Part C](00-step-by-step-guide.md#part-c-tests-that-must-pass-before-upload)).
Individually:

```bash
P=packages/<name>
python3 scripts/validate_package.py $P                               # structure, names, dashboard pitfalls, secrets
mvn -q -f $P/pom.xml clean package                                   # parser jar + tar.gz
scripts/smoke-test.sh $P <java.package>.ParserSmokeTest              # replay real sample through the parser
scripts/code-check.sh $P/target/pm_<name>-1.0.0.jar                  # CNC's own safety checker
tar tzf $P/target/pm_<name>-1.0.0.tar.gz                             # common/pm_<name>-1.0.0.zip
```

Expected code checker result: `jar is safe without warnings`.

## 2. Upload to CNC

1. In the CNC UI, open **Administration > Data Collector(s) Global Settings > Custom packages**. The menu name
   varies slightly between releases.
2. Upload `pm_<name>-1.0.0.tar.gz` as an **Aggregate southbound package**.
   > CNC loads only the **highest version per file-name prefix** (`pm_iosxr-...`, `pm_sonic-...`). Packages that
   > share a prefix replace each other, so bundle them into one archive (see
   > [examples/iosxr-8k-platform](../examples/iosxr-8k-platform)). Details:
   > [07-cnc-upload-and-logs.md](07-cnc-upload-and-logs.md#1-how-cnc-loads-a-custom-package).
3. Restart the performance service so it loads the new parser and profile. From the CNC node, as a user with
   kubectl rights:
   ```bash
   sudo kubectl rollout restart deployment/cw-performance-service
   ```
   Wait until the pod is `Running` again.
4. Confirm that the package loaded: `scripts/cnc-logs.sh <cnc-host> cw-admin <KPI-name>`. For each log to check,
   see [07-cnc-upload-and-logs.md](07-cnc-upload-and-logs.md).

## 3. Create a policy and attach devices

1. Open **Performance > Policies** (Device Performance Management) and create a policy.
2. Choose the new KPI. Its `displayName` from the policy JSON appears in the list.
3. Set the collection interval (5 minutes is a sensible start) and optional thresholds on `tca` columns.
4. Attach a few lab devices first.

## 4. Verify collection

- After two or three intervals, open the device's **Performance > History** for the KPI. You should see one
  line per key value.
- If nothing appears, follow the logs in [07-cnc-upload-and-logs.md](07-cnc-upload-and-logs.md#5-symptom-to-log)
  and the troubleshooting table in
  [SKILL.md](../.github/skills/cnc-dpm-builder/SKILL.md#troubleshooting-checklist).
- Compare one value with the device CLI at the same time.

## 5. Updating a package

- Rebuild with a higher `<version>` in `pom.xml`. Upload it, then restart the performance service.
- Adding columns is safe. Renaming or retyping columns, or changing what a key means, leaves old rows behind;
  see [05-lessons-learned.md](05-lessons-learned.md).

## 6. Removing a package

Detach and delete the policy first, then remove the package from **Custom packages** and restart the
performance service.
