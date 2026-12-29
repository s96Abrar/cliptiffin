#!/usr/bin/env python3
"""Prints how many device tests ran (skipped ones don't count). Failures with the start of their trace go to stderr.

Usage: device_results.py <results-folder>
One result file holds one <testsuite> for each test class, so every one of them has to be counted.
"""
import pathlib
import sys
import xml.etree.ElementTree as ElementTree

LINES_OF_TRACE = 12


def main(folder: str) -> None:
    ran = 0
    for file in sorted(pathlib.Path(folder).rglob("TEST-*.xml")):
        for case in ElementTree.parse(file).getroot().iter("testcase"):
            if case.find("skipped") is not None:
                continue
            ran += 1
            for problem in [*case.findall("failure"), *case.findall("error")]:
                print(f"FAILED: {case.get('classname')}.{case.get('name')}", file=sys.stderr)
                for line in (problem.text or problem.get("message") or "").splitlines()[:LINES_OF_TRACE]:
                    print(f"    {line[:300]}", file=sys.stderr)
    print(ran)


if __name__ == "__main__":
    main(sys.argv[1])
