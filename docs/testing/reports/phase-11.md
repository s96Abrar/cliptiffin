# Phase 11 test report: Cards, floating bar, ready for a release

Date: 2026-12-30. Branch `phase-11-cards-bar-release`, pull request 16. Written by the one who built it, not by a separate tester: a small phase, checked by machines and by looking.

## What was checked
| Check | Result |
|---|---|
| All JVM tests, lint, pictures, coverage and the repository's own checks | The `check` job of the pull request |
| All changed pictures, light, dark, 200 % text, right-to-left, on its side, wide | Looked at |
| Emulators with Android 10 and Android 16 (16 KB pages), the minified app, the speed run and the update over the app before | First run: faults 1 and 2. Second run, Android 10, Android 16, the minified app and the update passed. On the emulator with 16 KB pages Android itself stopped answering ("Process system isn't responding"); that job was repeated |
| Screens of the real emulators | Blur on Android 16; nearly solid bar on Android 10 |
| Speed of the minified app with 1,000 clips, emulator without a graphics card | Cold start 976 ms in the middle, 1,167 ms at worst. Half of the library's frames within 101 ms; it was 89 ms before the blur. Android's own settings there: 150 ms. Says little about a phone |
| `verify_release.sh` with `v1.0.0-rc.1` | Stops only at the missing fingerprint of the owner's key |
| Certificate list | Good enough for a release until 2027-02-17 |
| Size of the text (P11.6), beside a real database with invented words | 8 % and 6 % too low in Latin letters, 11 % too high in Bangla. 15,000 lines are added up in a few milliseconds on a computer |

## Faults found
| # | Fault | How it was mended |
|---|---|---|
| 1 | Below the floating bar a slice of the row behind it could still be tapped, and a screen reader found it without a name (`UiWalkTest`, Android 16) | The area around the bar takes no taps and counts as covering. `FloatingBarTest` fails without either half |
| 2 | On phones with three buttons, words of the page could be read behind them | The page fades out below the bar |
| 3 | Two cards of the Continue row were squeezed at 200 % text in the test's gallery | The gallery scrolls sideways, as the app does |
| 4 | A test of "Delete everything" failed once in several runs: two parts cleared the same working folder at the same moment. On Android this did no harm | One at a time now. `WorkDirsTogetherTest` failed before |

## Not checked
- Real downloads from YouTube: GitHub's machines are refused. Only the owner's phone can show it
- Whether scrolling is smooth on a real phone with the blurred bar (TC-PERF-3)
- The release workflow: it has never run, because only a tag starts it. Its signing was rehearsed with a throwaway key in phase 10
- The owner checks in `docs/testing/owner-checks.md`

## Verdict
Good to try as a preview. Good to tag once the owner has made the key and gone through the owner checks.
