#!/usr/bin/env python3
"""Static checks for a CNC DPM package source folder. Needs only Python 3 (no Cisco jars).

Usage: python3 scripts/validate_package.py <package-dir> [<package-dir> ...]
Exit code 1 if any ERROR is found. WARN lines are advice.
"""
import json
import re
import sys
from pathlib import Path

COLUMN_TYPES = {"string", "int", "long", "double", "float", "boolean"}
PROTOCOL_FIELDS = {
    "XDEPAL": ["packageId", "functionName", "collectorType"],
    "GNMI": ["sensorPath", "subscriptionMode"],
    "SNMPYANG": ["sensorPath", "columnFilter"],
}
GNMI_MODES = {"SAMPLE", "ON_CHANGE", "TARGET_DEFINED"}
COMMAND_TYPES = {"KPI", "CONFIGURATION", "MULTI_PART_KPI"}
SECRET_PATTERNS = [
    (re.compile(r"\b(?:(?:25[0-5]|2[0-4]\d|1?\d?\d)\.){3}(?:25[0-5]|2[0-4]\d|1?\d?\d)\b"), "IPv4 address"),
    (re.compile(r"(?i)\b(password|passwd|secret|token)\b\s*[:=]\s*\S+"), "credential"),
    (re.compile(r"/Users/[^/\s]+/|/home/[^/\s]+/|C:\\\\Users\\\\"), "local user path"),
]
SAFE_IPS = {"0.0.0.0", "127.0.0.1", "255.255.255.255"}


class Report:
    def __init__(self):
        self.errors = 0

    def error(self, where, msg):
        self.errors += 1
        print(f"ERROR {where}: {msg}")

    def warn(self, where, msg):
        print(f"WARN  {where}: {msg}")


def load_json(path, rep):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except Exception as e:  # noqa: BLE001
        rep.error(path, f"invalid JSON: {e}")
        return None


def check_policy(path, policy, rep):
    for field in ("name", "displayName", "tableColumns", "dataLevel"):
        if field not in policy:
            rep.error(path, f"missing '{field}'")
    columns = policy.get("tableColumns", [])
    names = set()
    keys = legends = graphs = 0
    for col in columns:
        name = col.get("name", "?")
        where = f"{path.name}:{name}"
        if name in names:
            rep.error(where, "duplicate column name")
        names.add(name)
        if not re.fullmatch(r"[a-z][a-z0-9_]*", name):
            rep.warn(where, "use lower_snake_case column names (they become database columns)")
        if col.get("type") not in COLUMN_TYPES:
            rep.error(where, f"unknown type '{col.get('type')}'")
        if col.get("type") == "string" and "size" not in col:
            rep.warn(where, "string column without 'size'")
        if col.get("key"):
            keys += 1
        if col.get("legend"):
            legends += 1
        numeric = col.get("type") in {"int", "long", "double", "float"}
        if numeric and not col.get("key") and col.get("graph", True) and not col.get("hidden"):
            graphs += 1
        if col.get("unitType") == "PERCENTAGE":
            rep.warn(where, "unitType PERCENTAGE pins the chart axis to 0-100; small values look flat. "
                            "Prefer NUMBER and put '(%)' in displayName")
    if keys == 0:
        rep.error(path, "no key column; add at least one 'key': true column (for example location)")
    if legends == 0:
        rep.warn(path, "no 'legend': true column; chart lines will be hard to tell apart")
    if graphs == 0:
        rep.warn(path, "no graphable numeric column")
    return names


def check_profile(path, profile, policy_names, pkg, rep):
    for field in ("id", "parent", "configuration", "features"):
        if field not in profile:
            rep.error(path, f"missing '{field}'")
    if not str(profile.get("id", "")).startswith("custom_"):
        rep.warn(path, "custom profile ids usually start with 'custom_'")
    parsers = []
    for feature, items in profile.get("features", {}).items():
        if policy_names and feature not in policy_names:
            rep.error(path, f"feature '{feature}' has no custompolicy with that name (have: {sorted(policy_names)})")
        for item in items:
            if "parser" not in item:
                rep.error(path, f"feature '{feature}' has no 'parser'")
            else:
                parsers.append(item["parser"])
            for cmd in item.get("commands", []):
                proto = cmd.get("protocol")
                if proto not in PROTOCOL_FIELDS:
                    rep.error(path, f"unknown protocol '{proto}'")
                    continue
                if cmd.get("type") not in COMMAND_TYPES:
                    rep.error(path, f"command type must be one of {sorted(COMMAND_TYPES)}")
                for field in PROTOCOL_FIELDS[proto]:
                    if field not in cmd:
                        rep.error(path, f"{proto} command missing '{field}'")
                if proto == "GNMI":
                    if cmd.get("subscriptionMode") not in GNMI_MODES:
                        rep.error(path, f"subscriptionMode must be one of {sorted(GNMI_MODES)}")
                    sp = cmd.get("sensorPath", "")
                    if re.match(r"^[A-Za-z0-9-]+:[a-z]", sp) and not sp.startswith(("openconfig", "Cisco-IOS-XR")):
                        rep.warn(path, "CNC gNMI sensor paths are written 'module/path', not 'module:path'")
                if proto == "XDEPAL" and cmd.get("collectorType") == "CLI":
                    cli = cmd.get("params", {}).get("cli_command", "")
                    if not cli:
                        rep.error(path, "CLI command without params.cli_command")
                    if "|" in cli:
                        rep.warn(path, f"'{cli}': avoid pipes; parse the full output in Java instead")
    for parser in parsers:
        src = pkg / "src/main/java" / (parser.replace(".", "/") + ".java")
        if not src.exists():
            rep.error(path, f"parser class {parser} not found at {src.relative_to(pkg)}")


def check_parser_properties(pkg, columns, rep):
    used = set()
    for java in (pkg / "src/main/java").rglob("*.java"):
        used |= set(re.findall(r'new\s+GenericRecordProperty\(\s*"([^"]+)"\s*\)', java.read_text(encoding="utf-8")))
    if not used:
        return
    for name in sorted(used - columns):
        rep.error(pkg.name, f"parser writes '{name}' but no custompolicy column has that name")
    for name in sorted(columns - used):
        rep.warn(pkg.name, f"policy column '{name}' is never written by the parser")


def scan_sensitive(pkg, rep):
    for f in pkg.rglob("*"):
        if not f.is_file() or "target" in f.parts or f.suffix in {".jar", ".class", ".zip", ".gz"}:
            continue
        try:
            text = f.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            continue
        for lineno, line in enumerate(text.splitlines(), 1):
            for pattern, label in SECRET_PATTERNS:
                for m in pattern.finditer(line):
                    value = m.group(0)
                    if label == "IPv4 address" and (value in SAFE_IPS or re.search(r"XR\s*$|version\s*$", line[:m.start()], re.I)):
                        continue
                    rep.warn(f"{f.relative_to(pkg)}:{lineno}", f"possible {label}: {value!r}; redact before sharing")


def validate(pkg):
    rep = Report()
    pkg = Path(pkg).resolve()
    res = pkg / "src/main/resources"
    policies = list((res / "custompolicy").glob("*.json")) if res.exists() else []
    profiles = list((res / "customprofile").rglob("*.json")) if res.exists() else []
    print(f"== {pkg.name}: {len(policies)} policy, {len(profiles)} profile")
    policy_names, columns = set(), set()
    for p in policies:
        data = load_json(p, rep)
        if data is not None:
            policy_names.add(data.get("name"))
            columns |= check_policy(p, data, rep)
    for p in profiles:
        data = load_json(p, rep)
        if data is not None:
            check_profile(p, data, policy_names, pkg, rep)
    if policies or profiles:
        check_parser_properties(pkg, columns, rep)
    scan_sensitive(pkg, rep)
    print(f"   {'FAILED' if rep.errors else 'OK'} ({rep.errors} errors)")
    return rep.errors


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    sys.exit(1 if sum(validate(p) for p in sys.argv[1:]) else 0)
