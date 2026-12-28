#!/usr/bin/env python3
"""Check docs/testing/fixtures against the list in test plan section 3.

Every fixture is there, readable and as long as it was, and none holds a real media address.
A step that adds a fixture or a case also changes EXPECTED here and the table in the test plan.

Usage: check_fixtures.py [--self-test]
"""
import json
import pathlib
import re
import sys

import selftest

FOLDER = pathlib.Path(__file__).resolve().parent.parent / "docs/testing/fixtures"

# Name -> number of entries in a JSON file, or None for a file that only has to be there.
EXPECTED = {
    "captions-auto.expected.json": 3,
    "captions-auto.json3": 2,
    "captions-corrupt.vtt": None,
    "captions-manual.expected.json": 4,
    "captions-manual.srt": None,
    "captions-repeated.expected.json": 4,
    "captions-repeated.srt": None,
    "captions-rolling.expected.json": 3,
    "captions-rolling.vtt": None,
    "error-cases.json": 33,
    "format-cases.json": 16,
    "formats-1080-only.info.json": 7,
    "formats-facebook.info.json": 7,
    "formats-landscape.info.json": 7,
    "formats-portrait.info.json": 7,
    "fts-tokenchars.txt": None,
    "import-cases.json": 11,
    "library-import.expected.json": 4,
    "library-import.json": 4,
    "oembed-cases.json": 5,
    "redirect-cases.json": 19,
    "service-response.expected.json": 2,
    "service-response.json": 6,
    "shared-text-cases.json": 10,
    "title-cases.json": 10,
    "url-cases.json": 40,
}

PRIVATE = re.compile(r"googlevideo\.com|fbcdn\.net|[?&](ip|sig|lsig|signature|expire)=|gsk_[A-Za-z0-9]", re.I)


def check(files, expected):
    """files: name -> bytes. Return the problems."""
    problems = [f"{name}: is missing" for name in sorted(expected.keys() - files.keys())]
    problems += [f"{name}: is not in the list" for name in sorted(files.keys() - expected.keys())]
    for name in sorted(expected.keys() & files.keys()):
        try:
            text = files[name].decode("utf-8")
        except UnicodeDecodeError:
            problems.append(f"{name}: is not UTF-8")
            continue
        if not text.strip():
            problems.append(f"{name}: is empty")
        if PRIVATE.search(text):
            problems.append(f"{name}: holds a real media address or a key")
        if expected[name] is not None:
            try:
                count = len(json.loads(text))
            except ValueError:
                problems.append(f"{name}: is not valid JSON")
                continue
            if count != expected[name]:
                problems.append(f"{name}: has {count} entries, expected {expected[name]}")
    return problems


def self_test():
    cases = selftest.load("fixtures.json")
    problems = []
    for case in cases:
        files = {name: text.encode("latin-1") for name, text in case["files"].items()}
        found = check(files, case["expected"])
        if case["expect"] is None and found:
            problems.append(f"good example: {found}")
        elif case["expect"] is not None and not any(case["expect"] in problem for problem in found):
            problems.append(f"not found: {case['expect']}")
    return problems


def main():
    broken = self_test()
    if broken or "--self-test" in sys.argv[1:]:
        return selftest.report("Fixtures, self-test", broken)
    files = {path.name: path.read_bytes() for path in FOLDER.iterdir() if path.is_file()}
    return selftest.report("Fixtures", check(files, EXPECTED))


if __name__ == "__main__":
    sys.exit(main())
