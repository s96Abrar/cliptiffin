#!/usr/bin/env python3
"""Fail when a file contains something the project rules forbid (TRD section 11.3).

Usage: check_forbidden.py [--self-test]
The examples are in scripts/tests/forbidden.json: at least one bad line for every rule.
"""
import os
import pathlib
import re
import sys
from typing import NamedTuple

import selftest

ROOT = pathlib.Path(__file__).resolve().parent.parent

SOURCES = r"app/src/.*\.(kt|xml)"
KOTLIN = r"app/src/.*\.kt"
TESTS = r"app/src/(test|androidTest)/.*"
THEME = r"app/src/main/java/app/cliptiffin/ui/theme/.*"
CLOCK = r"app/src/main/java/app/cliptiffin/core/Clock\.kt"
CONTAINER = r"app/src/main/java/app/cliptiffin/AppContainer\.kt"
NOWHERE = r"(?!)"
EVERYWHERE = r".*"
EXAMPLES = r"scripts/tests/.*"

SKIPPED_FOLDERS = {".git", ".gradle", ".idea", ".kotlin", "build", "__pycache__"}


class Rule(NamedTuple):
    message: str
    applies_to: str
    allowed_in: str
    pattern: str


RULES = [
    Rule("Colours belong in ui/theme", KOTLIN, THEME, r"\bColor\(\s*0[xX]"),
    Rule("Text sizes belong in ui/theme", KOTLIN, THEME, r"\bfontSize\s*=(?!=)|\d\.sp\b"),
    Rule("Corner shapes belong in ui/theme", KOTLIN, THEME, r"\bRoundedCornerShape\("),
    Rule(
        "Texts belong in strings.xml",
        KOTLIN,
        TESTS,
        r"\bText\(\s*(text\s*=\s*)?\"|\bcontentDescription\s*=\s*\"",
    ),
    Rule("Ask the injected Clock for the time", KOTLIN, CLOCK, r"\bcurrentTimeMillis\b|\bInstant\.now\b"),
    Rule(
        "Use the injected AppDispatchers",
        KOTLIN,
        CONTAINER,
        r"\bDispatchers\.(IO|Default)\b|\bGlobalScope\b|\brunBlocking\b",
    ),
    Rule("Never sleep", KOTLIN, NOWHERE, r"\bThread\.sleep\b"),
    Rule(
        "Not this engine call (TRD 7.5 and 8.1)",
        KOTLIN,
        NOWHERE,
        r"\bupdateYoutubeDL\b|\bdestroyProcessById\b|\bgetInfo\(",
    ),
    Rule(
        "No unencrypted or local addresses in the app",
        SOURCES,
        TESTS,
        r"(usesCleartextTraffic|cleartextTrafficPermitted)\s*=\s*\"true\""
        r"|\blocalhost\b|\b127\.0\.0\.1\b|http://(?!schemas\.android\.com/)",
    ),
    Rule(
        "Only the debug app may trust certificates added by the user",
        SOURCES,
        r"app/src/debug/.*",
        r"\bsrc\s*=\s*\"user\"",
    ),
    Rule(
        "Don't log or print",
        KOTLIN,
        TESTS,
        r"\bandroid\.util\.Log\b|(?<![\w.])Log\.\w|\bprintln\(|\bprintStackTrace\b",
    ),
    Rule("Compare parsed hosts", KOTLIN, NOWHERE, r"\bcontains\(\s*\"[^\"]*(youtube|facebook)"),
    Rule("This looks like a service key", EVERYWHERE, EXAMPLES, r"gsk_[A-Za-z0-9]{20,}"),
    Rule(
        "This looks like a real media address",
        EVERYWHERE,
        EXAMPLES,
        r"(googlevideo\.com|fbcdn\.net)/[A-Za-z0-9]",
    ),
    Rule("This looks like a private key", EVERYWHERE, EXAMPLES, r"BEGIN [A-Z ]*PRIVATE KEY"),
]


def scan(name, text):
    """Return the problems in one file. name is its path from the repository root."""
    problems = []
    for rule in RULES:
        if not re.fullmatch(rule.applies_to, name) or re.fullmatch(rule.allowed_in, name):
            continue
        for match in re.finditer(rule.pattern, text):
            line = text.count("\n", 0, match.start()) + 1
            problems.append(f"{name}:{line}: {rule.message}")
    return problems


def files():
    for folder, folders, names in os.walk(ROOT):
        folders[:] = sorted(name for name in folders if name not in SKIPPED_FOLDERS)
        for name in sorted(names):
            path = pathlib.Path(folder, name)
            yield path.relative_to(ROOT).as_posix(), path


def self_test():
    problems, seen = [], set()
    for case in selftest.load("forbidden.json"):
        found = scan(case["path"], case["line"])
        for problem in found:
            seen.add(problem.split(": ", 1)[1])
        if bool(found) != case["bad"]:
            problems.append(f"expected {'a problem' if case['bad'] else 'no problem'}: {case['line']}")
    problems += [f"no bad example for: {rule.message}" for rule in RULES if rule.message not in seen]
    return problems


def main():
    broken = self_test()
    if broken or "--self-test" in sys.argv[1:]:
        return selftest.report("Forbidden patterns, self-test", broken)

    problems, kotlin_files = [], 0
    for name, path in files():
        kotlin_files += name.endswith(".kt")
        # latin-1 reads any bytes, so an odd file can't stop the scan.
        problems += scan(name, path.read_text(encoding="latin-1"))
    if kotlin_files == 0:
        problems.append("no Kotlin files were found, so nothing was checked")
    return selftest.report("Forbidden patterns", problems)


if __name__ == "__main__":
    sys.exit(main())
