# Phase 6 test report: Downloads

Date: 2026-12-29. Branch `phase-6-downloads`.

## What ran
| Run | Result |
|---|---|
| Unit tests after the rebase, before any change | Passed |
| `check assembleRelease assembleDebugAndroidTest` at the end | Passed. 593 JVM tests, 0 failed (578 before). Device tests compiled, not run here |
| Changed pictures (Downloads, quality sheet, stored box), looked at beside the mockup | Rows are cards, buttons visible in light and dark, hint wraps at 200 % text |
| Code broken on purpose, one place at a time | See below |
| GitHub jobs | All green on the first run: check, release-build, and device (API 36). By hand also Android 10 and 16 KB memory pages. 23 device tests on each, among them joining, gallery items and the real worker in the foreground; the live check is skipped there on purpose. Screens looked at on API 36 and API 29 |

## Defects
| # | Severity | Defect | State |
|---|---|---|---|
| 1 | Medium | `STORAGE_FULL` had only "Free up space", which arrives in phase 9: the job had no button anywhere | Fixed: "Try again" until then |
| 2 | Medium | Downloads: enabled buttons had the row's colour and could not be seen; headings left of the title | Fixed: rows are the cards of Settings |
| 3 | Low | A failed audio job could offer "Choose quality", which starts a video | Fixed: "Try again" |
| 4 | Low | A disk that filled in the middle, when something threw, was reported as "unknown" | Fixed |
| 5 | Low | "Get video" with the quality already queued or running cancelled it, lost its progress and "Use mobile data" | Fixed |
| 6 | Low | On the clip, "Try again" stayed off after its time until the app was left and opened again | Fixed |
| 7 | Low | No size on a finished row; "Get video" not full width; TalkBack had no words for the running percentage | Fixed (the stored box already showed its size; only the test picture had none) |
| 8 | Test | A test that started the app without a test WorkManager threw on the app's scope, failing whichever test came next (reproduced in the first run, gone in 6 runs) | Fixed in `EngineAtStartTest` and `NoRealWork` |
| 9 | Test | "check again asks for this clip" looked before the scheduler was asked (failed once) | Fixed |
| 10 | Test | `UiWalkTest`: without the notification permission two nodes read "Settings"; the video box can be below the fold. `RealQueueTest` could take the finished notification of clip 1 for the progress one | Fixed by reading; not run |
| 11 | Low | A failed row under "Needs you" can't be dismissed; the mockup shows a cancel there, the build sheet only in Now and Next | Fixed: its own button, without Undo |
| 12 | Low | S-06 is one column also from 600 dp (brief section 10 asks for a grid) | Open |
| 13 | Low | A new quality for a running video puts it behind the other waiting jobs | Open |
| 14 | Low | A private file is created just before its "unfinished" mark; a kill between the two leaves an empty file | Open |

## Broken on purpose
Seen red: the half file removed after a failure; the work folder removed after cancel; percentage never backwards; the engine stopped on cancel; no title on the lock screen; the permission asked once; no Cancel on a job waiting for an update; a removed file purged after Undo; Undo after Cancel on the clip; "Use mobile data" on the box; "Use this every time" off; the hint under the box ending; each box showing its own job's percentage. Five of these stayed green at first and have a test now.

Stayed green, no test added: leaving out the message for a job whose clip was deleted in the moment after it ended.

## Checked, nothing found
By reading, with the tests that exist: two quick taps make one job; cancel while waiting and running leaves no work folder; a deleted clip stops its job and its folder goes; a kill after each step of publishing (TC-JOB-19); no title, link or job data in WorkManager or logs; the Cancel receiver is not exported and its intent is immutable; the Downloads intent of the exported activity only opens that tab. Undo of a deleted clip does not restart its download, as TRD section 3.3 has it.

## Not tested
- Emulator tests (`MediaJoinerTest`, `RealQueueTest`, `GalleryTargetTest`, `UiWalkTest`) and the minified app: no emulator here.
- The real sites and GitHub's release list: not contacted on purpose.
- TalkBack on a phone; 50 jobs on a phone (the list composes only what shows).

## Owner checks
Those of `docs/phases/phase-6.md`, none ticked.

## Found on the real screens, for phase 7
- Low: in the quality sheet "Use this every time" looks indented. Its white card can't be seen on the white sheet; the recorded picture has a grey background and hides that.
