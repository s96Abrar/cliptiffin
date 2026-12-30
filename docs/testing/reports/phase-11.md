# Phase 11 test report: Cards, floating bar, ready for a release

Date: 2026-12-30. Branch `phase-11-cards-bar-release`, pull request 16. Written by the one who built it, not by a separate tester: a small phase, checked by machines and by looking.

## What was checked
| Check | Result |
|---|---|
| All JVM tests, lint, pictures, coverage and the repository's own checks | The `check` job of the pull request |
| All changed pictures, light, dark, 200 % text, right-to-left, on its side, wide | Looked at |
| Emulators with Android 10 and Android 16 (16 KB pages), the minified app, the speed run and the update over the app before | First run: one fault, below |
| Screens of the real emulators | Blur on Android 16; nearly solid bar on Android 10 |
| `verify_release.sh` with `v1.0.0-rc.1` | Stops only at the missing fingerprint of the owner's key |
| Certificate list | Good enough for a release until 2027-02-17 |

## Faults found
| # | Fault | How it was mended |
|---|---|---|
| 1 | Below the floating bar a slice of the row behind it could still be tapped, and a screen reader found it without a name (`UiWalkTest`, Android 16) | The area around the bar takes no taps and counts as covering. `FloatingBarTest` fails without either half |
| 2 | On phones with three buttons, words of the page could be read behind them | The page fades out below the bar |
| 3 | Two cards of the Continue row were squeezed at 200 % text in the test's gallery | The gallery scrolls sideways, as the app does |
| 4 | A test of "Delete everything" failed once in several runs: two parts cleared the same working folder at the same moment. On Android this did no harm | One at a time now. `WorkDirsTogetherTest` failed before |

## Not checked
- Real downloads from YouTube: GitHub's machines are refused. Only the owner's phone can show it
- The release workflow: it has never run, because only a tag starts it. Its signing was rehearsed with a throwaway key in phase 10
- The owner checks in `docs/testing/owner-checks.md`

## Verdict
Good to try as a preview. Good to tag once the owner has made the key and gone through the owner checks.
