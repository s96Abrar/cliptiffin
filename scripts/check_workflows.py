#!/usr/bin/env python3
"""Check the pipeline rules of TRD section 12.3 in .github.

Every action is pinned to a full commit with its version in a comment. Every workflow starts
read-only and without secrets, and none runs on pull_request_target. Only release.yml may have more.

Usage: check_workflows.py [--self-test]
"""
import pathlib
import re
import sys

import selftest

FOLDER = pathlib.Path(__file__).resolve().parent.parent / ".github"

USES = re.compile(r"""^\s*(?:-\s+)?["']?uses["']?\s*:\s*(.*?)\s*$""")
PINNED = re.compile(r"[\w.-]+/[\w./-]+@[0-9a-f]{40}\s+# v\d+(\.\d+)*")
LOCAL = re.compile(r"\./[\w./-]+")
# Values a stranger can choose. Put into a script they would run as commands.
UNTRUSTED = re.compile(
    r"\$\{\{[^}]*\b(inputs\b|github\.event\b|github\.(head_)?ref(_name)?\b|github\s*(\[|\)|\}\}))"
)
# "script" is what actions such as the emulator runner call the commands they are given.
SCRIPT = re.compile(r"^(\s*(?:-\s+)?)(?:run|script)\s*:")


def check(name, text):
    """name: path inside .github, such as workflows/ci.yml. Return the problems."""
    problems = []
    lines = text.splitlines()
    script_indent = None
    for number, line in enumerate(lines, 1):
        indent = len(line) - len(line.lstrip())
        if script_indent is not None and line.strip() and indent <= script_indent:
            script_indent = None
        run = SCRIPT.match(line)
        if run:
            script_indent = len(run[1])
        if script_indent is not None and UNTRUSTED.search(line):
            problems.append(f"{name}:{number}: pass this value through env, not into the script")

        match = USES.match(line)
        if match:
            if not PINNED.fullmatch(match[1]) and not LOCAL.fullmatch(match[1]):
                problems.append(f"{name}:{number}: write owner/name@<40-character commit> # v1.2.3")
        elif re.search(r"\buses\b[\"']?\s*:", line.split("#")[0]):
            problems.append(f"{name}:{number}: write uses: on its own line")

    if not name.startswith("workflows/"):
        return problems
    # Blank and comment lines don't end a YAML block, so look past them for more entries.
    if not re.search(r"^permissions:\n  contents: read\n(?!(?:[ \t]*(?:#.*)?\n)*[ \t]+[^\s#])", text, re.M):
        problems.append(f"{name}: needs a top-level 'permissions:' with only 'contents: read'")
    if "pull_request_target" in text:
        problems.append(f"{name}: pull_request_target is never allowed")
    if name != "workflows/release.yml":
        if re.search(r"^[ \t]+permissions:", text, re.M):
            problems.append(f"{name}: a job must not ask for its own permissions")
        if re.search(r"\bsecrets\b", text):
            problems.append(f"{name}: must not use secrets")
    return problems


def self_test():
    cases = selftest.load("workflows.json")
    good = "\n".join(cases["good"]) + "\n"
    problems = [f"good example: {problem}" for problem in check("workflows/good.yml", good)]
    for case in cases["bad"]:
        found = check("workflows/bad.yml", selftest.changed(good, case))
        if not any(case["expect"] in problem for problem in found):
            problems.append(f"not found: {case['with']}")
    return problems


def main():
    broken = self_test()
    if broken or "--self-test" in sys.argv[1:]:
        return selftest.report("Workflows, self-test", broken)
    paths = sorted((FOLDER / "workflows").glob("*.y*ml")) + sorted((FOLDER / "actions").rglob("action.y*ml"))
    problems = []
    for path in paths:
        problems += check(path.relative_to(FOLDER).as_posix(), path.read_text(encoding="utf-8"))
    return selftest.report(f"Workflows ({len(paths)} files)", problems)


if __name__ == "__main__":
    sys.exit(main())
