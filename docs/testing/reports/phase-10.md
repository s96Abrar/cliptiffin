# Phase 10 test report: Hardening

Date: 2026-12-30. Branch `phase-10-hardening`, pull request 15, at `a733a80`. No app code, test, script or workflow was changed by this report.

## What was checked
| Check | Result |
|---|---|
| Steps A1 to C4 of `docs/phases/phase-10.md`, read against the difference to `main` | Table below |
| JVM tests, counted from the result files of the `check` run made just before (not run again) | 974 tests in 120 suites, 0 failed, 0 errors, 0 skipped. Phase 9 had 942. The commit after that run changes only `UiWalkTest.kt`, which is not a JVM test |
| The 31 new and 3 changed pictures, all opened; new ones compared byte for byte with their light picture | Faults 1 and 7 |
| `bash -n` on every shell script, parsing of every Python script | Passed. `shellcheck` is not installed here |
| `check_workflows.py` (and its self-test), `check_hosts.py --self-test`, `check_forbidden.py` | OK |
| `verify_release.sh` with `TAG=v0.10.0` | Stops at the changelog, as it should |

No code was broken on purpose this time, so "the test would catch it" is judged by reading.

## Results
| Step | Result | Notes |
|---|---|---|
| A1 nothing behind the clock | Done | No automated check of the band itself (fault 6) |
| A2 storage page | Done | Three tests and the picture |
| A3 filter count at 200 % | Done | Picture only |
| A4 line through the icon | Done | Picture only. `box-starting-large_text` changed too, for the same reason |
| A5 wide screens | Done differently | As the sheet's "As built": 1000 dp, 8 dp, one column from 150 % text. The design brief says so |
| A6 missing pictures | Done, two of them prove nothing | Fault 1. Quality and text help keep their button fixed, so their tests only see that it is shown |
| A7 unused texts | Done | Eight texts and one icon; the lint check is on again |
| A8 small faults | Done, one line missing | The three faults are mended, each with a test (see fault 4). TRD §7.8 has its sentence. The rule for sizes is not in `agent-rules.md` (fault 3) |
| Going back from a clip (owner's wish) | Done | `BackGestureTest`, four tests, TC-UI-5. It looks at the middle pixel only, and not with animations off |
| No "Source code" row (owner's wish) | Done | Row, text and the commit number in the build are gone. Licences → ClipTiffin opens the project's page, not the commit of this build |
| B1 download while fenced in | Done differently | Every ClipTiffin app on the phone is fenced; the fence is checked again once online; at the end the apps are cleared before the fence goes |
| B2 the rest of the app | Done differently | "Add text" is reached through "More options" |
| B3 hosts and log | Done | See "Not tested" and fault 8 |
| B4 speed | Done | Reports only, never fails on a number |
| C1 rehearsal job | Done differently | As the sheet's "As built": one build script |
| C2 update over the app before | Done | With today's `main`, which keeps no names, the open sheet is not tried. The script says so |
| C3 rehearsal signing | Done | Also turns v4 signing off and takes `RELEASE_KEY_PASSWORD`. Not run here, on purpose |
| C4 release workflow | Done | Never started. Release plan §7, changelog and the bad examples are there |

## Faults found
None of level High or above was found by reading. **All eight were fixed after this report was written** (commit "P10: the tester's findings"): 1, 5 and 6 with a test that fails without the fix or checks what was not checked, 7 with the two buttons side by side, 8 by saying in the test plan what is really done.

| # | Severity | Fault | Where |
|---|---|---|---|
| 1 | Medium | `settings-theme-large_text.png` and `settings-quality-large_text.png` are the same files, byte for byte, as the light ones: the large text does not reach a sheet that has a window of its own. The test passes, and these two sheets are not checked at 200 % | `app/src/test/java/app/cliptiffin/ui/Phase9PicturesTest.kt:139,149`; `ScreenshotMatrix.kt` (`window = true`) |
| 2 | Medium | The rehearsal fails when the repository has any tag, and the job fetches the whole history with its tags. After the first real release the nightly run would be red every time. No effect today | `scripts/run_rehearsal.sh:25`, `.github/workflows/device-extra.yml` (`fetch-depth: 0`) |
| 3 | Low | The rule about sizes, which A8 says is in `agent-rules.md`, is not there | `docs/phases/agent-rules.md` |
| 4 | Low | The test for a longer "time to take action" looks only at a removed file. It would still pass if `purgeDeleted`, for whole clips, ignored the longer time (the code is right) | `app/src/test/java/app/cliptiffin/files/StartupRecoveryTest.kt:79`; `files/StartupRecovery.kt:51` |
| 5 | Low | The four "small landscape screen" tests run at normal text size. That the text help can be scrolled to "Not now" at 200 % is shown by no test; the picture shows the button cut at the lower edge | `ui/Phase8PicturesTest.kt:70`; `ui/components/ClipSheet.kt:76` |
| 6 | Low | Nothing fails when the band behind the clock is taken away: no JVM test, and the walk on the emulator only takes a picture of it | `ui/nav/AppNav.kt:237`; `androidTest/.../UiWalkTest.kt` |
| 7 | Low | Reader, on its side at 200 %: "Copy all" and "Share" stacked leave no whole line of the text in the first view. From before this phase, now visible in the new picture | `app/src/test/snapshots/reader-landscape-large_text.png` |
| 8 | Low | TC-SEC-6 in the test plan asks for a failed download and failed details. The run has a download that waits, and no failed details. Only the video id and the typed word are searched for | `scripts/smoke.py` (`download_without_internet`, `check_log`) |

## Looked at and left as it is (A8 of the sheet)
- *Another quality puts a job at the back of the queue:* it is a new request, and with one download at a time the order seldom matters.
- *Undo gives "Watched" a new date:* the file is then kept seven days longer, never shorter. A change would touch TRD §5.
- *A phone that stays full and has nothing to remove* still can't note the date; the button on the storage page works.
- *About 57 sizes stand in screens instead of the theme:* moving them changes no pixel and risks some. Rule from now on: "A size that two files need goes to `ui/theme`; one that belongs to a single component may stand there with a name."
- *`TC-SRCH-3` failed once:* the test tool reports an exception of an earlier test's left-over coroutine in the next test. The culprit was not named then. CI keeps `check-reports` of a red run; its "Suppressed" lines name the class. Mend it when that happens, never by running the test again.
- Bengali and Arabic marks after a link, and a name or port in a link, were fixed in P10.4.

## Emulator and rehearsal
From the GitHub runs, filled in by the orchestrator.

| Run | Result |
|---|---|
| `check`, `release-build`, `device` on the final commit | Green on `9d0bc97`, the last commit that changed code or tests. The first `check` stopped before any test, because Maven Central refused a download (429); the second try passed. After that only how CI ends an emulator and documents changed; those runs are on pull request 15 |
| `device-extra`: API 29 (here TC-SEC-5 is judged: names asked for) | 37 device tests and the smoke test passed on `c6e95a9` and `9d0bc97`; 3 names asked for, all allowed. Both jobs were then cut off at 30 minutes, and on `20177dd` the emulator failed to start and the second try never came. One cause for all three: the closed emulator left its crash reporter running, and the job waited for it. `scripts/end_leftovers.sh` now ends it |
| `device-extra`: 16 KB pages | Green |
| `device-extra`: rehearsal (update, signed release app, speed) | Green. Update from 0.1.0-99: clip, text, search and dark theme kept. An open sheet was not tried, because the old app keeps no names. Release app signed with a key that was thrown away |
| Cold start, ten times: median and worst (B4) | 938 and 1,096 ms; on `9d0bc97` 1,228 and 1,344 ms (target for the owner's phone: 1.5 s) |
| Slow frames in the library with 1,000 clips (B4) | 98 of 108 (90.7 %), half of them within 89 ms. **Far from the 5 % of TC-PERF-3, but not proof of a slow list:** Android's own settings on the same emulator, which draws without a graphics card, had 79 of 81 (97.5 %) and 150 ms. The app's own thread was slow in 72 of 108 frames, against 44 of 81. Reading the list found nothing to mend: stable keys, reused rows, texts worked out once. Only the owner's phone can decide it (owner check) |
| Share → "Saved" (`perf-share.txt`, TC-PERF-1) | 19 of 20 within 1,907 and 2,474 ms in two runs. **Target of 1 s missed** on the emulator, with the debug app. To be judged on the owner's phone |
| Real screens looked at, among them `walk-11b-settings-scrolled` | Yes: the walk, the minified app, the update and the library with 1,000 clips. Nothing shows through behind the clock. Nothing to correct |
| After the runs: no tag, no release | 0 tags, 0 releases |

## Not tested
- By the tester: everything that needs an emulator. It ran on GitHub, see above.
- `release.yml`, `verify_release.sh` past the changelog, and `sign_release.sh`: they need a tag and the owner's key.
- TC-SEC-5 covers the first host of what the run does. A clip picture is never fetched (no details answer), and no engine update is forced. It does not show where yt-dlp goes after an answer. Names asked as other record types than A and AAAA are not read.
- TC-PERF-3 during a download, and the time of a search on a phone: not measured.
- TalkBack, a real phone, a real back gesture, reduced motion on the back path.
- Groq, YouTube and Facebook: not contacted.

## Owner checks
All on one page, `docs/testing/owner-checks.md`. None ticked.
