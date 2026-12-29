"""Shared by the check scripts: runs a check against its own bad examples.

A cases file in scripts/tests holds one good text and a list of bad changes to it. Each bad change
names the words its problem must contain. A check that no longer finds them is broken.
"""
import json
import pathlib
import sys

CASES = pathlib.Path(__file__).parent / "tests"


def load(name):
    with open(CASES / name, encoding="utf-8") as file:
        return json.load(file)


def changed(text, case):
    if case["replace"] not in text:
        raise SystemExit(f"Bad example no longer fits the good one: {case['replace']!r}")
    return text.replace(case["replace"], case["with"], 1)


def report(title, problems):
    """Print the result and return the exit code."""
    if problems:
        print(f"{title}: FAILED", *problems, sep="\n  ", file=sys.stderr)
        return 1
    print(f"{title}: OK")
    return 0
