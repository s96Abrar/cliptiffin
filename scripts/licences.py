#!/usr/bin/env python3
"""Compare what the app ships with config/licences.json and keep the lists made from it up to date.

What is shipped comes from Gradle: every module of the release app, and the archive of youtubedl-android,
which holds Python and the libraries Python needs. Every one of them, and every font, icon and asset of
the repository, must have an entry, and every entry must still be shipped.

Two lists are made: the one the app shows (assets/licences/parts.json) and the table in
docs/legal/licences.md. A check fails when one is out of date: gradlew updateLicences writes them.

Usage: licences.py [--write] <file with a module per line> <youtubedl-android archive>
       licences.py --self-test
"""
import collections
import copy
import fnmatch
import io
import json
import pathlib
import re
import sys
import zipfile

import selftest

ROOT = pathlib.Path(__file__).resolve().parent.parent
CONFIG = ROOT / "config/licences.json"
TEXTS = ROOT / "app/src/main/assets/licences"
IN_APP = TEXTS / "parts.json"
DOCUMENT = ROOT / "docs/legal/licences.md"
BEGIN, END = "<!-- parts: written by scripts/licences.py -->\n", "<!-- end of parts -->"

# Files of the repository that can hold somebody else's work. Layouts of our own, such as res/xml, can't.
OWN_FOLDERS = ("app/src/main/assets", "app/src/main/res/font", "app/src/main/res/raw", "app/src/main/res/drawable", "app/src/main/jniLibs")
FIELDS = {"name", "licence", "texts", "url", "version", "note", "maven", "bundle", "files", "within"}


def unit(path):
    """The thing a file of the bundle belongs to: a library without its version, a package, or a folder."""
    path = re.sub(r"\.so(\.\d+)+$", ".so", path)
    package = re.match(r"usr/lib/python[\d.]+/site-packages/([^/]+)", path)
    if package:
        return f"site-packages/{package[1]}"
    folder = re.match(r"(usr/(?:lib|etc)/[^/]+)/", path)
    return folder[1] if folder else path


def bundle_units(archive):
    """Everything the archive of youtubedl-android brings besides its own classes."""
    found = set()
    with zipfile.ZipFile(archive) as aar:
        for name in aar.namelist():
            if name.endswith("/"):
                continue
            if name.startswith(("assets/", "res/raw/")):
                found.add(name)
            elif name.startswith("jni/"):
                library = name.rsplit("/", 1)[1]
                if library.endswith(".zip.so"):
                    with zipfile.ZipFile(io.BytesIO(aar.read(name))) as inner:
                        found |= {unit(entry) for entry in inner.namelist() if not entry.endswith("/")}
                else:
                    found.add(f"jni/{library}")
    return found


def own_files():
    files = [file for folder in OWN_FOLDERS for file in (ROOT / folder).rglob("*") if file.is_file()]
    return {file.relative_to(ROOT).as_posix() for file in files if TEXTS not in file.parents}


def problems_of(config, shipped, texts):
    """shipped has "modules" (group:name to version), "bundle" and "files"; texts are the names of the texts."""
    problems = []
    parts = config["parts"]
    for part in parts:
        name = part.get("name", "?")
        problems += [f"{name}: unknown field {field}" for field in sorted(part.keys() - FIELDS)]
        problems += [f"{name}: {field} is missing" for field in ("name", "licence", "texts", "url") if not part.get(field)]
        problems += [f"{name}: the text {text}.txt is missing" for text in part.get("texts", []) if text not in texts]
        if not any(part.get(kind) for kind in ("maven", "bundle", "files", "within")):
            problems.append(f"{name}: says nothing about what it covers")
        within = part.get("within")
        if within and within not in shipped["modules"] and within not in shipped["bundle"]:
            problems.append(f"{name}: is inside {within}, which isn't shipped any more")
    problems += [f"{text}.txt belongs to no part" for text in sorted(set(texts) - {t for p in parts for t in p.get("texts", [])})]

    for kind, there in (("maven", shipped["modules"]), ("bundle", shipped["bundle"]), ("files", shipped["files"])):
        listed = collections.Counter(entry for part in parts for entry in part.get(kind, []))
        problems += [f"{entry} is listed {times} times" for entry, times in listed.items() if times > 1]
        # A star is allowed for our own files only. A new library must be looked at by somebody.
        stars = [entry for entry in listed if "*" in entry]
        if kind != "files":
            problems += [f"{entry}: a star isn't allowed here" for entry in stars]
        rest = [one for one in there if one not in listed]
        problems += [f"{one} is shipped, but has no entry in config/licences.json" for one in sorted(rest)
                     if kind != "files" or not any(fnmatch.fnmatch(one, star) for star in stars)]
        problems += [f"{entry} has an entry, but isn't shipped any more" for entry in sorted(listed)
                     if entry not in there and not (entry in stars and any(fnmatch.fnmatch(one, entry) for one in rest))]

    # The versions inside the bundle are written by hand, so a new bundle has to be looked at again.
    bundle = config["bundle"]
    version = shipped["modules"].get(bundle["module"])
    if version != bundle["checkedVersion"]:
        problems.append(f"{bundle['module']} is {version}, but its contents were checked in {bundle['checkedVersion']}: look at the versions and licences in it")
    return problems


def version_of(part, modules):
    """A part with one version says it. A family such as AndroidX has many, so it says none; "" means not known."""
    if "version" in part:
        return part["version"] or None
    versions = {modules[module] for module in part.get("maven", []) if module in modules}
    return versions.pop() if len(versions) == 1 else None


def list_for_app(config, modules):
    parts = [
        {key: value for key, value in (
            ("name", part["name"]), ("version", version_of(part, modules)), ("licence", part["licence"]),
            ("texts", part["texts"]), ("url", part["url"]), ("note", part.get("note")),
        ) if value is not None}
        for part in config["parts"]
    ]
    return json.dumps(parts, ensure_ascii=False, indent=1) + "\n"


def table(config, modules):
    lines = ["| Part | Licence | Where from |", "|---|---|---|"]
    for part in config["parts"]:
        name = " ".join(filter(None, (part["name"], version_of(part, modules))))
        note = f". {part['note']}" if "note" in part else ""
        lines.append(f"| {name} | {part['licence']}{note} | {part['url']} |")
    return "\n".join(lines) + "\n"


def with_table(document, rows):
    before, found, rest = document.partition(BEGIN)
    _, ended, after = rest.partition(END)
    if not found or not ended:
        raise SystemExit("docs/legal/licences.md has lost the marks around the list of parts")
    return before + BEGIN + rows + END + after


def self_test():
    cases = selftest.load("licences.json")
    good = {**cases["shipped"], "bundle": {unit(path) for path in cases["shipped"]["bundle"]}}
    problems = [f"good example: {p}" for p in problems_of(cases["config"], good, cases["texts"])]
    for case in cases["bad"]:
        parts = copy.deepcopy({"config": cases["config"], "shipped": cases["shipped"], "texts": cases["texts"]})
        parts = json.loads(selftest.changed(json.dumps(parts), case))
        parts["shipped"]["bundle"] = {unit(path) for path in parts["shipped"]["bundle"]}
        found = problems_of(parts["config"], parts["shipped"], parts["texts"])
        if not any(case["expect"] in problem for problem in found):
            problems.append(f"not found: {case['expect']}")
    return problems


def main():
    arguments = [argument for argument in sys.argv[1:] if not argument.startswith("--")]
    broken = self_test()
    if broken or "--self-test" in sys.argv[1:]:
        return selftest.report("Licences, self-test", broken)

    modules = dict(line.rsplit(":", 1) for line in pathlib.Path(arguments[0]).read_text(encoding="utf-8").split())
    shipped = {"modules": modules, "bundle": bundle_units(arguments[1]), "files": own_files()}
    config = json.loads(CONFIG.read_text(encoding="utf-8"))
    problems = problems_of(config, shipped, {file.stem for file in TEXTS.glob("*.txt")})
    if (TEXTS / "gpl-3.0.txt").read_bytes() != (ROOT / "LICENSE").read_bytes():
        problems.append("gpl-3.0.txt in the app differs from LICENSE")
    if problems:
        return selftest.report("Licences", problems)

    document = DOCUMENT.read_text(encoding="utf-8")
    for file, now, wanted in (
        (IN_APP, IN_APP.read_text(encoding="utf-8") if IN_APP.exists() else "", list_for_app(config, modules)),
        (DOCUMENT, document, with_table(document, table(config, modules))),
    ):
        if now == wanted:
            continue
        if "--write" in sys.argv[1:]:
            file.write_text(wanted, encoding="utf-8", newline="\n")
        else:
            problems.append(f"{file.relative_to(ROOT).as_posix()} is out of date: run gradlew updateLicences")
    return selftest.report("Licences", problems)


if __name__ == "__main__":
    sys.exit(main())
