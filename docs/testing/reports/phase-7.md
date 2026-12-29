# Phase 7 test report: Watch and share

Date: 2026-12-29. Branch `phase-7-watch-share`.

## The player was removed
Built and tested as below, then removed on the owner's wish the same day: no player and no play controls in the app; stored files open in the phone's player. The history below is of the first build; its player tests and pictures are gone.

After the change (`OpenFile`, `PlayFile`, both Media3 libraries removed):
| Run | Result |
|---|---|
| `check assembleRelease assembleDebugAndroidTest` | Passed. 641 JVM tests, 0 failed (654 before; the player tests are gone). Device tests compiled: 29 expected to run. Release APK (unsigned) 24.8 MB before, 23.8 MB after |
| Code broken in four places: write permission added; failed start not undone; a gone file not forgotten; status not written | Each seen red (`OpenFileTest`, `PlayFileTest`) |
| Changed pictures recorded and looked at: clip page with video, with audio only, rows, Continue card; light, dark, 200 % | As expected |

Not run: the device tests (no emulator here), among them `OpenFileDeviceTest` with the stand-in player; any real player such as VLC.

## What ran
| Run | Result |
|---|---|
| `check assembleRelease assembleDebugAndroidTest` at the end | Passed. 654 JVM tests, 0 failed (650 before). Device tests compiled, not run here |
| Share sheet pictures, recorded again and looked at | One row of equal columns (light, dark, RTL); two columns with whole names at 200 % text |
| Code broken on purpose, one place at a time | See below |
| GitHub jobs, first run | API 36 and 16 KB: 29 of 31 passed; two player tests ended with the player still open, so its last work ran on the test's thread. API 29 hung until the job's limit, with no hint where. `check`: a race in one Library test |
| GitHub jobs, second run | All green: 31 device tests each on API 36, API 29 and 16 KB pages. The player tests now leave the player first. Whether that was also what hung on API 29 is likely but not proven; from now on a hang prints the test and what the app's threads wait for |
| GitHub jobs, third run | API 36 and API 29 green (31 each). 16 KB: Android ended the app after two tests because the emulator had no memory left (`lowmemorykiller`), the same crash as once in phase 6; emulators now get 4 GB. `check`: an earlier test had closed its database while its screen still read from it; the shared test set-up now waits for that |
| GitHub jobs without the player (`9ec1e61`) | All green on the first run: `check`, `release-build` and 29 device tests each on API 36, API 29 and 16 KB pages. A stand-in app opened the file. Real screens looked at |

## Defects
| # | Severity | Defect | State |
|---|---|---|---|
| 1 | High | With a share sheet open, "Share" in a second clip's notification kept the first clip's sheet: the wrong file could be sent | Fixed: a sheet that takes another's place starts afresh (`AppNav`) |
| 2 | Low | Share sheet: targets unevenly spaced, "More" alone on a second row | Fixed |
| 3 | Low | A title with line breaks went into the shared text as several lines | Fixed |
| 4 | Test | `TC-JOB-2` failed now and then | Fixed, see below |
| 5 | Test | The Downloads "groups" test took the first list with all groups, before the file sizes had arrived | Fixed: waits for the size |
| 6 | Test | Device player tests: controls can hide before a slow phone looks; the last assertion of `TC-PLY-1` allowed only a few seconds for pausing | Fixed; not run |
| 7 | Test | `TC-SHR-1`: the gallery may answer "no such file" instead of "refused" for another file | Both accepted for gallery files only; not run |
| 8 | Low | A clip of a few seconds, or one played fast, can end between two looks of the player and so not become Watched | Fixed: reaching the end counts too, dragging there does not. Two tests, red before |
| 9 | Medium | After coming back from the player, "Finished watching?" stood half behind the navigation bar on a clip with files (seen on the real screens of API 36 and 29) | Fixed: the page scrolls to it; test in `ClipScreenTest` |

## The two tests that failed now and then
Both were races in the tests, not in the queue. In a loop of 60 runs with 8 busy processes beside it, `TC-JOB-2` failed 16 times and the Downloads test once; after the fix, 0 of 100 each.

`TC-JOB-2`: after a real wait, the fake engine went on on a database thread while the test's clock moved on the test thread. The listener noted the time when it got a value, not when it was sent, so it saw gaps under 500 ms and too few values. Engine loop and listener now both run on the test thread.

## Broken on purpose
Seen red: paused on return; player released; damaged told from gone; no write permission; the tidied address and not the shared one; immutable intents; play and share only through the door that isn't exported; "then share" on a running job; the two FileProvider folders; screen on only while playing; a vanished file forgotten; "then share" passed on. One stayed green (the phone's menu could offer ClipTiffin itself) and has an assertion now.

## Checked, nothing found
By reading, with the tests that exist: no title or link in logs; a locked screen shows neither title nor buttons; the shared link of an unresolved Facebook link has no marks of who shared it; the player is single on two quick taps (`launchSingleTop`); the Continue card's label and action use the same row, also after the file is removed. The "Text" button on the recorded player picture is the sample's: the app passes `onText = null`.

## Not tested
- All device tests, including the second app, the network switched off and the walk: no emulator here.
- A damaged or zero-length file, audio focus and a start position beyond the end with the real player.
- The real sites: not contacted on purpose.

## Owner checks
Those of `docs/phases/phase-7.md`, none ticked.
