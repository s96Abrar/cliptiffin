#!/usr/bin/env python3
"""Turn the report of LiveSpikeTest into a table for the run's summary, and judge it.

Only lines of the exact form below are accepted, so no title, address or engine message can reach a
public page. A site that refuses GitHub's machines is not a failure: the case goes to the owner.

Usage: live_report.py <live-spike.txt>
       live_report.py --self-test
"""
import pathlib
import re
import sys

import selftest

HOSTS = pathlib.Path(__file__).resolve().parent.parent / "config/allowed-hosts.txt"

LINE = re.compile(
    r"(?:(?P<what>engine|update)|(?P<task>details|captions|download|signs) (?P<name>[a-z]{1,20})) "
    r"(?P<code>[A-Z_]{2,30})(?P<facts>(?: (?:[a-z]+=)?[0-9.]{1,15}){0,12})"
    r"|host (?P<host>[a-z0-9.*-]{4,60})"
)

# What a site answers to a machine in a data centre. It says nothing about a phone at home.
REFUSED = {"BOT_CHECK", "RATE_LIMITED", "LOGIN_REQUIRED"}


def allowed_hosts(text):
    lines = [line.split() for line in text.splitlines() if line.strip() and not line.startswith("#")]
    return {host for network, host in lines if network == "NET-3"}


def is_allowed(host, allowed):
    return host in allowed or any(host.endswith(pattern[1:]) for pattern in allowed if pattern.startswith("*."))


def judge(text, allowed):
    """Return the table and the problems."""
    rows = []
    problems = []
    for number, line in enumerate(text.splitlines(), 1):
        match = LINE.fullmatch(line)
        if not match:
            problems.append(f"line {number} has a form that isn't allowed; it is not shown")
        elif match["host"]:
            fine = is_allowed(match["host"], allowed)
            rows.append(f"| host | `{match['host']}` | {'in TRD section 4' if fine else 'NOT ALLOWED'} |")
            if not fine:
                problems.append(f"{match['host']} is not in config/allowed-hosts.txt")
        else:
            what = match["what"] or f"{match['task']}, {match['name']}"
            code = match["code"]
            rows.append(f"| {what} | {'refused' if code in REFUSED else code} | {match['facts'].strip()} |")
            if code != "OK" and code not in REFUSED and match["task"] != "signs":
                problems.append(f"{what}: {code}")
    if not any(row.startswith("| engine |") for row in rows):
        problems.append("the engine didn't start")
    return "\n".join(["| Check | Answer | Numbers |", "|---|---|---|", *rows]), problems


def self_test():
    cases = selftest.load("live-report.json")
    allowed = allowed_hosts(cases["hosts"])
    problems = []
    for case in cases["reports"]:
        table, found = judge("\n".join(case["lines"]), allowed)
        if case["expect"] is None and found:
            problems.append(f"good example: {found}")
        elif case["expect"] is not None and not any(case["expect"] in problem for problem in found):
            problems.append(f"not found: {case['expect']}")
        if any(word in table + "".join(found) for word in cases["secrets"]):
            problems.append(f"shows what it must not: {case['lines']}")
    return problems


def main():
    broken = self_test()
    if broken or "--self-test" in sys.argv[1:]:
        return selftest.report("Live report, self-test", broken)
    text = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")
    table, problems = judge(text, allowed_hosts(HOSTS.read_text(encoding="utf-8")))
    print(table)
    print()
    return selftest.report("Live check", problems)


if __name__ == "__main__":
    sys.exit(main())
