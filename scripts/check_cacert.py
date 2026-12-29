#!/usr/bin/env python3
"""Check the list of certificate authorities that ships with the app (TRD section 8.3).

A stolen authority must not be in it, and for a release the list may not be over 90 days old.
config/cacert-date.txt holds the date of the certifi release and the SHA-256 of the file, so the list
can't be changed without its date.

New list: take cacert.pem unchanged out of the newest certifi wheel on pypi.org, after comparing the
wheel's SHA-256 with the one shown there, and write the two lines of config/cacert-date.txt.

Usage: check_cacert.py [--release] [--self-test]
"""
import base64
import binascii
import datetime
import hashlib
import pathlib
import re
import sys

import selftest

ROOT = pathlib.Path(__file__).resolve().parent.parent
LIST = ROOT / "app/src/main/assets/cacert.pem"
DATE = ROOT / "config/cacert-date.txt"

MAX_AGE_DAYS = 90
MIN_COUNT = 100

# emSign ECC Root CA - G3: its key was stolen. Looked for by name as well, in case it is issued again.
FORBIDDEN_PRINTS = {"86a1ecba089c4a8d3bbe2734c612ba341d813e043cf9e8a862cd5c57a36bbe6b"}
FORBIDDEN_NAMES = (b"emSign ECC Root CA - G3",)

BLOCK = re.compile(r"-----BEGIN CERTIFICATE-----(.*?)-----END CERTIFICATE-----", re.S)


def check(text, date_text, today, release=False, min_count=MIN_COUNT):
    """Return the problems of a list. today is a date."""
    problems = []
    blocks = BLOCK.findall(text)
    if len(blocks) < min_count or text.count("BEGIN CERTIFICATE") != len(blocks):
        problems.append(f"the list is not complete: {len(blocks)} certificates")
    for number, block in enumerate(blocks, 1):
        try:
            content = base64.b64decode("".join(block.split()), validate=True)
        except binascii.Error:
            problems.append(f"certificate {number} can't be read")
            continue
        if hashlib.sha256(content).hexdigest() in FORBIDDEN_PRINTS or any(name in content for name in FORBIDDEN_NAMES):
            problems.append(f"certificate {number} is a forbidden one")

    lines = date_text.split()
    try:
        date = datetime.date.fromisoformat(lines[0])
        sha256 = lines[1]
    except (IndexError, ValueError):
        return problems + ["config/cacert-date.txt must hold a date and a SHA-256"]
    if hashlib.sha256(text.encode("utf-8")).hexdigest() != sha256:
        problems.append("config/cacert-date.txt belongs to another list")
    age = (today - date).days
    if age < 0:
        problems.append("the date is in the future")
    if release and age > MAX_AGE_DAYS:
        problems.append(f"the list is {age} days old, at most {MAX_AGE_DAYS} for a release")
    return problems


def self_test():
    cases = selftest.load("cacert.json")
    good = "".join(cases["certificates"]["good"])
    today = datetime.date(2026, 12, 29)
    problems = []

    def expect(words, text, date="2026-11-20", sha256=None, **options):
        sha256 = sha256 or hashlib.sha256(text.encode("utf-8")).hexdigest()
        found = check(text, f"{date}\n{sha256}\n", today, min_count=1, **options)
        if words is None and found:
            problems.append(f"good example: {found}")
        elif words is not None and not any(words in problem for problem in found):
            problems.append(f"not found: {words}")

    expect(None, good, release=True)
    expect("forbidden", good + "".join(cases["certificates"]["forbidden"]))
    expect("can't be read", good.replace("MII", "M*I", 1))
    expect("not complete", "")
    expect("not complete", good + "-----BEGIN CERTIFICATE-----\n")
    expect("another list", good, sha256="0" * 64)
    expect("a date and", good, date="soon")
    expect("in the future", good, date="2026-12-30")
    expect("at most 90", good, date="2026-09-29", release=True)
    expect(None, good, date="2026-09-30", release=True)
    expect(None, good, date="2025-01-01")
    return problems


def main():
    broken = self_test()
    if broken or "--self-test" in sys.argv[1:]:
        return selftest.report("Certificates, self-test", broken)
    found = check(
        LIST.read_text(encoding="utf-8"),
        DATE.read_text(encoding="utf-8"),
        datetime.datetime.now(datetime.timezone.utc).date(),
        release="--release" in sys.argv[1:],
    )
    return selftest.report("Certificates", found)


if __name__ == "__main__":
    sys.exit(main())
