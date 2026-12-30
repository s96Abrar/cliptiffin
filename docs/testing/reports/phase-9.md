# Phase 9 test report: Storage and settings

Date: 2026-12-29. Branch `phase-9-storage-settings`, on the final phase 8.

## What ran
| Run | Result |
|---|---|
| `check assembleRelease assembleDebugAndroidTest` before any change | Passed |
| The same at the end | Passed. 942 JVM tests, 0 failed. Device tests compiled, not run here |
| Pictures of phase 9, all of them looked at; those that changed, recorded again and looked at | Defects 1 and 4 to 10 |
| New tests with the fixes taken out | 7 of 7 failed (`Phase9LooksTest`, `StorageViewModelTest`); the new one in `CleanupTest` failed too |
| yt-dlp inside the shipped `youtubedl-android` 0.18.1, opened and read | 2025.11.12, as Licences says. Settings shows the engine that runs, which an update replaces |
| Code broken on purpose | See below |

`config/min-device-tests.txt` stays 37: there are 38 device tests, and the live one is left out.

## Defects
| # | Severity | Defect | State |
|---|---|---|---|
| 1 | High | In the dark theme the icons of the settings rows were black on near-black: they were drawn in the file's own colour, not tinted | Fixed |
| 2 | Medium | The daily clean-up chose all files once and then deleted them one after another: a clip marked "Not watched", or queued for a download, while the run was at work still lost its files | Fixed: each file is asked about again when its turn comes |
| 3 | Medium | The total and "… used" in Settings counted files of a clip that had just been deleted and could be brought back: "2.0 GB" above "Nothing downloaded" | Fixed: the figures count what the list shows; an empty page has no figure |
| 4 | Low | The back arrow of Storage, Licences and one licence stood 12 dp further in than in the reader and on the clip page | Fixed |
| 5 | Low | "Nothing downloaded" stood 20 dp inside the title's edge | Fixed |
| 6 | Low | The licences list had 12 dp between its rows | Fixed: one group |
| 7 | Low | The engine's indicator stood at the card's edge and was small | Fixed: 20 dp, where the switches stand |
| 8 | Low | Nothing said which colour of the bar was video and which audio | Fixed: dots, added to the brief |
| 9 | Low | At 200 % a row's small picture said "Yo…" | Fixed: only the icon |
| 10 | Low | The pictures of the loading list showed nothing, that of the engine row cut off its last state | Fixed |
| 11 | Low | Screen tests on a phone would have fetched a new engine from GitHub, because opening Settings asks for its version | Fixed: updating is off in those tests |
| 12 | Low | On a phone that stays completely full, the time of the last run can't be written; after three days the daily clean-up takes the clock for unsteady and removes nothing | Open. It errs on the side of keeping |
| 13 | Low | With the rule on and nothing stored, the switch is not on the page (as the brief says), so it can't be switched off then | Open: a question for the brief |
| 14 | Low | With a longer "time to take action" than 10 s set in Android, the tidy-up of a fresh start could delete a file while its Undo still shows | Open. Read from the code, not reproduced |
| 15 | Low | The arrow of the search screen stands inside the search field, 20 dp from the edge, not at 4 dp | Open: that is the field's design (S-08) |
| 16 | **Critical** | The minified app closed as soon as the engine was started: R8 had taken away the constructors of the zip fields that Commons Compress makes from their classes. In every minified build since phase 5, so also in the preview app: no download could work there. The debug build, which the device tests use, was never affected. Found by the first smoke test that starts the engine (TC-REL-1) | Fixed: a keep rule; and a library that can't be loaded is now a failed download, not the end of the app |

## First round on the emulators
36 of 37 tests passed on both Android 16 emulators, 35 of 37 on Android 10. What failed:
- The smoke test: defect 16.
- The walk on Android 16: an invented download "waiting for an update" was queued again when Settings started the engine, and Android's question about notifications covered the app. A fault of the test; the entry is now removed first. For about a second that download may have asked YouTube for a video that doesn't exist.
- The walk and the import on Android 10: rows were tapped behind the navigation bar. A fault of the tests.

## Second round
The walk passed on all three, and the engine starts in the minified app on all three. The real screens were looked at. Two faults of the tests were left: the import row was tapped under the "exported" message (Android 10), and the smoke test started the app again 0.2 s after "Delete everything", while Android was still clearing its data (Android 16, once).

For phase 10, low: a scrolled Settings page shows its text behind the clock; "Audio 0 B" is said on the storage page when there is no audio.

## Code broken on purpose
Each was caught by a test.

| Broken | Red tests |
|---|---|
| `CleanupPolicy`: a protected file may go | 6 |
| `CleanupPolicy`: what was watched before the rule was on may go | 2 |
| `CleanupPolicy`: the last use is not looked at | 3 |
| `Cleanup`: no look at the clock | 1 |
| `MediaRepository`: the row is forgotten although the file stays | 4 |
| `AppWiper`: the key is not cleared | 2 |
| `AppWiper`: goes on although files remain | 2 |
| `PrivateTarget`: any path may be deleted | 1 |
| The word to delete everything in any case | 1 |

## `scripts/smoke.py`, read only
`delete_everything` matches the screen's texts and can work. Two things could make it flaky:
- `scroll_to` can find "Delete everything" while the row still lies behind the navigation bar; the tap then hits the bar. One more swipe before the tap would settle it.
- It takes for granted that the sheet's button stays above the keyboard. That has not been seen on a phone.

## Not tested
- All device tests, among them `CleanupDeviceTest` (2) and the walk, and `smoke.py`: no emulator here. They were read through: the walk scrolls before it taps and waits for what it checks; whether it is fast enough on a slow emulator or API 29 is not known.
- Android's own clearing of the storage, which ends "Delete everything".
- TalkBack, a real keyboard, a cut-out, landscape on a phone, reduced motion. The new pushed screens use `safeDrawing`.
- Times with 2,000 clips and 500 files: not measured. The queries run off the main thread and `QueryPlanTest` passed.
- Delete everything while an export is still being written.
- Groq, YouTube and Facebook: not contacted on purpose.

## Owner checks
Those of `docs/phases/phase-9.md`, none ticked.
