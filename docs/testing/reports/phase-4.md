# Phase 4 test report: Save and library

Date: 2026-12-29. Branch `phase-4-save-library`: the Phase 4 commit plus the fixes below. Testing was kept short to save usage.

## What ran
| Run | Result |
|---|---|
| `check` on the Phase 4 work before the tester (run by the orchestrator, before a rebase) | Passed, 333 JVM tests |
| `check assembleDebugAndroidTest` after the fixes | Passed. 339 JVM tests, 0 failed. Device tests compiled, not run here |
| Code broken on purpose, one place at a time | Every place below ends red. Six of them stayed green at first and got tests |
| Phase 4 screenshots, looked at as contact sheets next to the mockups | Light, dark, 200 % text, right-to-left, Bangla, landscape: nothing essential cut off (defect 6) |
| Search of main code for logging calls | None |
| GitHub jobs | Run 1 (`21b39b0`): hostile extras crashed the app, `DeletedClipsTest` timed out; both fixed. Run 2 (`821008b`): `check` and `release-build` succeeded, 10 of 11 device tests passed, the minified app passed `scripts/smoke.py`; the walk looked for a pill by its text, but pills carry their name as a description. The test is corrected and pictures wait until the phone has drawn. Share to "Saved" on that emulator: 19 of 20 within 1,866 ms (debug build, reported, not judged). Runs 3 and 4 (`c25dad8`, `de4f3d2`): a real bug in the rename sheet. After the keyboard was closed, one Back did nothing visible, because the sheet only "collapsed" to a half-open position at the same place. Sheets have no half-open position any more (`ClipSheet.kt`, `ClipSheetTest`), which also makes tall sheets open whole. The speed test got 3 minutes instead of 1; it only reports. The merge needs all three green on the last commit |

Broken on purpose: saving a clip again (the answer, and clearing its deletion), a title arriving for a deleted clip, a picture arriving for a deleted clip, a clip deleted while its address is looked up (no test), picture host (no test), size limit and huge sides (no test), the three import limits, clean-up at the next start and its second round, the Finished question for a watched clip, selection after Delete (no test), selection of hidden rows, the browser fallback, the share action, saving twice after Android brings the sheet back.

## Defects
| # | Severity | Defect | State |
|---|---|---|---|
| 1 | High | Extras of another app's intent became the ViewModels' saved state. A share with an extra `savedClip` showed one of the owner's clips as "Saved" and did not save the link; a value of the wrong kind or a foreign object crashed the share sheet or the main screen (the `device` job's `TC_SEC_3` found the last) | Fixed for both exported activities. `SaveFlowTest`; the foreign object is covered only by the device test, not run here |
| 2 | Medium | A hostile library file with very deep nesting, or one endless number, could use up the memory | Fixed: depth 32, bare word 100 bytes. `LibraryTransferTest` |
| 3 | Low | A library file with two `clips` lists got past the 20,000 clip limit | Fixed: such a file is refused |
| 4 | Low | A user name or port in a shared link was passed to the app that opens it (Phase 3, defect 9) | Fixed in `OpenOutside`. The stored and exported link still has it |
| 5 | Low | The Undo message showed before the clean-up timer was asked for; `DeletedClipsTest` timed out on the `check` job | Fixed: timer first, and the test moves the clock until the timer ends. Proved with a pause put in on purpose |
| 6 | Low | At 200 % text the filter count covers most of the filter icon | Open |
| 7 | Low | When the other app is found but can't be started, the clip stays "Watching" | Open |
| 8 | Low | Selected rows that a filter hides are selected again when the filter is cleared | Open |

## Not tested
- Emulator tests and `scripts/smoke.py` here (no emulator); the GitHub jobs run them.
- The save sheet, Add a link and the delete dialog have no pictures at 200 % text, right-to-left or landscape (TC-UI-1 is not complete for them).
- TalkBack by ear, timing on a real phone, live sites.
- Frame timing and recomposition counts. By reading the code: rows are keyed, database and file work is off the main thread.

## Owner checks
Those of `docs/phases/phase-4.md` §8. None is ticked.
