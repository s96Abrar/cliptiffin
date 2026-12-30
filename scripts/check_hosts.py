#!/usr/bin/env python3
"""Compares the names a phone asked for with config/allowed-hosts.txt (TC-SEC-5).

Usage: check_hosts.py <output of tcpdump>
       check_hosts.py --self-test
The examples are in scripts/tests/hosts.json. smoke.py records the names and calls the functions here.
"""
import pathlib
import re
import sys

import selftest

ALLOWED = pathlib.Path(__file__).resolve().parent.parent / "config" / "allowed-hosts.txt"

# What an Android without Google's apps asks for by itself. Complete names only, never a whole domain.
OWN = {"connectivitycheck.gstatic.com", "www.google.com", "time.android.com", "play.googleapis.com"}


def names(text: str) -> set[str]:
    """Every name asked for after `A? ` or `AAAA? `, without the last dot, in lower case."""
    return {name.rstrip(".").lower() for name in re.findall(r"\b(?:A|AAAA)\? (\S+)", text)}


def allowed_hosts(text: str | None = None) -> set[str]:
    """The hosts of the list: the last word of each line that is not a comment."""
    text = ALLOWED.read_text(encoding="utf-8") if text is None else text
    return {line.split()[-1].lower() for line in text.splitlines() if line.strip() and not line.startswith("#")}


def unexpected(asked: set[str], allowed: set[str], own: set[str]) -> set[str]:
    """Those that no entry allows and that are not Android's own. `*.x` allows every subdomain of x, not x."""
    below = tuple(entry[1:] for entry in allowed if entry.startswith("*."))
    return {name for name in asked if name not in allowed and name not in own and not name.endswith(below)}


def self_test() -> list[str]:
    cases = selftest.load("hosts.json")
    heard = names(cases["heard"])
    problems = []
    if heard != set(cases["names"]):
        problems.append(f"names read from the example: {sorted(heard)}")
    real = allowed_hosts()
    for name, fine in [(n, True) for n in cases["allowed"]] + [(n, False) for n in cases["unexpected"]]:
        if (not unexpected({name}, real, OWN)) != fine:
            problems.append(f"{name} should be {'allowed' if fine else 'unexpected'}")
    return problems


def main() -> int:
    broken = self_test()
    if broken or "--self-test" in sys.argv[1:]:
        return selftest.report("Hosts, self-test", broken)
    others = unexpected(names(pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")), allowed_hosts(), OWN)
    return selftest.report("Hosts", sorted(others))


if __name__ == "__main__":
    sys.exit(main())
