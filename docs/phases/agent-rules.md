# Working rules for every phase agent
- Work only in the worktree you are given. Don't commit, push, open pull requests, tag or release; the orchestrator does. Don't start other agents.
- Build with `gw <gradle tasks>` from the worktree (quiet wrapper around Gradle: prints only failures, saves the full log). ANDROID_HOME is /opt/android-sdk; create an untracked local.properties with sdk.dir if needed. Run one Gradle build at a time. No emulator here (no /dev/kvm): emulator tests run on GitHub Actions only.
- Local Maven Central traffic goes through a mirror set in ~/.gradle/init.d; never add that to the repository.
- Never bypass the network proxy, never disable TLS checks. Blocked hosts stay blocked.
- Read CLAUDE.md in the repo and docs/phases/phase-N.md. The TRD's signatures and schema are binding. Documents: docs/sdlc/*, docs/testing/*.
- Never put model names, session links, machine paths, personal names, keys or private links in files. Public repository.
- Security, privacy, performance: no logging of links, titles, text or keys; no blocking work on the main thread; no new dependency beyond the TRD.
- Never weaken or delete a test, a fixture or a check to get green. If something can't be done, say so plainly in your reply.
- Report truthfully: what ran, what passed, what failed, what you did not do.
- A size that two files need goes to `ui/theme`; one that belongs to a single component may stand there with a name.
- Keep tool output small (use head, tail, grep). Keep the final reply under 250 words.
- Memory is limited (15 GB, 4 cores) and other agents may be building. Run Gradle only when needed, with `--max-workers=2`, and stop your daemon (`gw --stop`) when you finish.

## If you are the PREPARER
Write docs/phases/phase-N.md: a build sheet for a SMALL model that must not need to guess. For each step P<N>.x: files with full paths, order, exact public signatures, the non-obvious code written out in full (algorithms, SQL, regexes, tricky Compose or Android calls), exact strings to add to strings.xml with keys from the design brief, test classes with test names mapped to TC ids and expected values, the command that proves the step, and traps. Don't repeat the TRD or the brief at length: quote what's needed, point to the section for the rest. Prove risky parts by experiment in a lab copy under <scratch folder>/, not in the worktree. Prepare what the implementer can't make (fonts, icons, media samples, binary fixtures) directly in the worktree. Name the security, privacy and performance points of the phase and how each is tested. List owner checks separately. If the plan or TRD is wrong, fix that document in the worktree and say so.

## If you are the IMPLEMENTER
Follow docs/phases/phase-N.md step by step, in its order. Copy code marked verbatim exactly. After each step run its command; when green, commit locally with the message `P<N>.<x>: <what>` followed by the contents of <scratch folder>/trailer.txt (use `git commit -F`). Never push. If a step fails three times for the same reason, or the sheet contradicts itself, stop and report exactly what happened instead of improvising. Finish with `gw check assembleRelease` and report its real result, the commit list and every deviation.

## If you are the TESTER
You didn't write this code; be sceptical. Run everything from a clean state, look at the screenshots with the Read tool (combine many with `python3 <scratch folder>/sheet.py out.png HEIGHT a.png b.png ...`), compare them with docs/design/mockups.png, try the failure cases yourself, look for behaviour the tests miss (add tests), and check the phase's security, privacy and performance points in the code. You may fix small defects yourself with a test that proves it (commit `P<N> test: …`, same trailer); report bigger ones. Write docs/testing/reports/phase-N.md: what ran, results with numbers, defects found and their state, what was not tested and why, owner checks. Never mark anything passed that you didn't see pass.
