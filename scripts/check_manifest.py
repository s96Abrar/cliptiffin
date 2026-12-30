#!/usr/bin/env python3
"""Compare the merged release manifest with config/manifest-allowlist.json (TRD section 11.1).

Also checks that the backup rules shut out everything, because allowBackup alone doesn't stop
a transfer from phone to phone.

Usage: check_manifest.py <merged AndroidManifest.xml>
       check_manifest.py --self-test
"""
import json
import pathlib
import sys
import xml.etree.ElementTree as ET

import selftest

ROOT = pathlib.Path(__file__).resolve().parent.parent
RULES = ROOT / "app/src/main/res/xml"

ANDROID = "{http://schemas.android.com/apk/res/android}"
COMPONENTS = ("activity", "activity-alias", "service", "receiver", "provider")
APPLICATION = (
    "allowBackup",
    "dataExtractionRules",
    "debuggable",
    "fullBackupContent",
    "networkSecurityConfig",
    "testOnly",
    "usesCleartextTraffic",
)


# Every place of an app that Android could copy.
DOMAINS = {
    "root", "file", "database", "sharedpref", "external",
    "device_root", "device_file", "device_database", "device_sharedpref",
}


def filter_text(entry):
    """What an intent filter lets in, in one line: a new action, type or link can't slip in."""
    parts = []
    for element in entry:
        values = sorted(f"{key.removeprefix(ANDROID)}={value}" for key, value in element.attrib.items())
        parts.append(f"{element.tag} {' '.join(values)}")
    return ", ".join(sorted(parts))


def describe(manifest):
    """Return the facts of the manifest, given as text, in the shape of the allow-list."""
    root = ET.fromstring(manifest)
    application = root.find("application")
    if application is None:
        raise SystemExit("The manifest has no <application>")

    def attribute(element, name):
        return element.get(ANDROID + name)

    exported, filters, foreground = {}, {}, {}
    for tag in COMPONENTS:
        for element in application.findall(tag):
            name = attribute(element, "name")
            if attribute(element, "exported") == "true":
                guards = [
                    attribute(element, key)
                    for key in ("permission", "readPermission", "writePermission")
                ]
                exported[f"{tag} {name}"] = ", ".join(g for g in guards if g) or None
                asked = [filter_text(entry) for entry in element.findall("intent-filter")]
                if asked:
                    filters[f"{tag} {name}"] = " | ".join(sorted(asked))
            if attribute(element, "foregroundServiceType"):
                foreground[name] = attribute(element, "foregroundServiceType")

    return {
        "application": {
            key: attribute(application, key)
            for key in APPLICATION
            if attribute(application, key) is not None
        },
        "exported": exported,
        "filters": filters,
        "foregroundServices": foreground,
        "permissions": sorted(
            {
                attribute(element, "name")
                for tag in ("uses-permission", "uses-permission-sdk-23")
                for element in root.findall(tag)
            }
        ),
        "declaredPermissions": {
            attribute(element, "name"): attribute(element, "protectionLevel")
            for element in root.findall("permission")
        },
    }


def differences(manifest, allowed):
    problems = []
    for section, found in describe(manifest).items():
        wanted = allowed[section]
        if isinstance(found, list):
            found, wanted = dict.fromkeys(found, "yes"), dict.fromkeys(wanted, "yes")
        for key in sorted(found.keys() | wanted.keys()):
            if key not in wanted:
                problems.append(f"{section}: not allowed: {key} ({found[key]})")
            elif key not in found:
                problems.append(f"{section}: allowed but gone: {key}")
            elif found[key] != wanted[key]:
                problems.append(f"{section}: {key} is {found[key]}, allowed is {wanted[key]}")
    return problems


def backup_gaps(text, sections):
    """Return what a backup rules file fails to shut out."""
    root = ET.fromstring(text)
    problems = []
    for section in sections:
        element = root if section is None else root.find(section)
        if element is None:
            problems.append(f"backup: <{section}> is missing")
            continue
        place = section or root.tag
        excluded = {rule.get("domain") for rule in element.findall("exclude") if rule.get("path") in (None, ".")}
        problems += [f"backup: {place} doesn't exclude {domain}" for domain in sorted(DOMAINS - excluded)]
        if element.find("include") is not None:
            problems.append(f"backup: {place} includes something")
    return problems


def self_test():
    cases = selftest.load("manifest.json")
    problems = [f"good example: {p}" for p in differences(cases["manifest"], cases["allowed"])]
    problems += [f"good example: {p}" for p in backup_gaps(cases["backup"], ["cloud-backup", "device-transfer"])]
    for case in cases["bad"]:
        manifest, backup = cases["manifest"], cases["backup"]
        if case["in"] == "manifest":
            manifest = selftest.changed(manifest, case)
        else:
            backup = selftest.changed(backup, case)
        found = differences(manifest, cases["allowed"]) + backup_gaps(backup, ["cloud-backup", "device-transfer"])
        if not any(case["expect"] in problem for problem in found):
            problems.append(f"not found: {case['expect']}")
    return problems


def main():
    broken = self_test()
    if broken or "--self-test" in sys.argv[1:]:
        return selftest.report("Release manifest, self-test", broken)

    manifest = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")
    allowed = json.loads((ROOT / "config/manifest-allowlist.json").read_text(encoding="utf-8"))
    problems = differences(manifest, allowed)
    rules = (RULES / "data_extraction_rules.xml").read_text(encoding="utf-8")
    problems += backup_gaps(rules, ["cloud-backup", "device-transfer"])
    problems += backup_gaps((RULES / "full_backup_content.xml").read_text(encoding="utf-8"), [None])
    return selftest.report("Release manifest", problems)


if __name__ == "__main__":
    sys.exit(main())
