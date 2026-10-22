#!/usr/bin/env python3
"""Create a new DPM package from a template.

Usage:
  python3 scripts/scaffold.py --type cli  --name iosxr-bgp-summary --kpi IOSXRBgpSummary
  python3 scripts/scaffold.py --type gnmi --name iosxr-mem --kpi IOSXRMemory --java-package com.acme.dpm.mem

Creates packages/<name>/ with the parser, policy, profile and smoke test renamed.
Then edit the profile command, the policy columns, the parser logic and the sample output.
"""
import argparse
import re
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TYPES = {"cli": "Cli", "gnmi": "Gnmi", "snmp": "Snmp"}


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--type", required=True, choices=sorted(TYPES), help="collector type")
    ap.add_argument("--name", required=True, help="package folder / artifact name, kebab-case (e.g. iosxr-bgp-summary)")
    ap.add_argument("--kpi", required=True, help="KPI (policy) name, PascalCase (e.g. IOSXRBgpSummary)")
    ap.add_argument("--java-package", help="Java package (default com.example.cnc.dpm.<name without dashes>)")
    ap.add_argument("--group-id", default="com.example.cnc.dpm", help="Maven groupId")
    ap.add_argument("--display-name", help="KPI display name shown in the CNC UI")
    ap.add_argument("--out", default=str(ROOT / "packages"), help="output parent folder")
    a = ap.parse_args()

    if not re.fullmatch(r"[a-z0-9]+(-[a-z0-9]+)*", a.name):
        sys.exit("--name must be kebab-case, e.g. iosxr-bgp-summary")
    if not re.fullmatch(r"[A-Z][A-Za-z0-9]*", a.kpi):
        sys.exit("--kpi must be PascalCase letters/digits, e.g. IOSXRBgpSummary")
    java_pkg = a.java_package or "com.example.cnc.dpm." + a.name.replace("-", "")
    if not re.fullmatch(r"[a-z_][a-z0-9_]*(\.[a-z_][a-z0-9_]*)+", java_pkg):
        sys.exit("--java-package must be a lower-case dotted Java package")

    t, T = a.type, TYPES[a.type]
    src = ROOT / "templates" / t
    dst = Path(a.out) / a.name
    if dst.exists():
        sys.exit(f"{dst} already exists")
    display = a.display_name or re.sub(r"(?<=[a-z0-9])(?=[A-Z])", " ", a.kpi)
    snake = a.name.replace("-", "_")

    # Longest tokens first so partial matches do not clobber each other.
    replacements = [
        (f"com.example.cnc.dpm.{t}", java_pkg),
        (f"com/example/cnc/dpm/{t}", java_pkg.replace(".", "/")),
        (f"Example{T}Parser", f"{a.kpi}Parser"),
        (f"Example{T}Kpi", a.kpi),
        ("Example CLI KPI", display),
        ("Example gNMI KPI", display),
        ("Example SNMP KPI", display),
        (f"pm_example-{t}", f"pm_{a.name}"),
        (f"custom_example_{t}", f"custom_{snake}"),
        ("com.example.cnc.dpm", a.group_id),
    ]

    def sub(text):
        for old, new in replacements:
            text = text.replace(old, new)
        return text

    for f in sorted(src.rglob("*")):
        rel = f.relative_to(src)
        if "target" in rel.parts or f.name == ".DS_Store" or f.is_dir():
            continue
        out = dst / sub(str(rel))
        out.parent.mkdir(parents=True, exist_ok=True)
        try:
            out.write_text(sub(f.read_text(encoding="utf-8")), encoding="utf-8")
        except UnicodeDecodeError:
            shutil.copy2(f, out)

    depth = len(dst.resolve().relative_to(ROOT).parts) if dst.resolve().is_relative_to(ROOT) else None
    if depth != 2:
        print(f"NOTE: {dst} is not two levels below the repo; pass -Ddpm.lib.dir=<repo>/lib to mvn")
    print(f"Created {dst}")
    print("Next: edit the profile command, policy columns, parser and sample; then")
    print(f"  python3 scripts/validate_package.py {dst}")
    print(f"  mvn -f {dst}/pom.xml clean package")
    print(f"  scripts/smoke-test.sh {dst} {java_pkg}.ParserSmokeTest")


if __name__ == "__main__":
    main()
