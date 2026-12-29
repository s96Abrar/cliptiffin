# Phase 5 test report: Engine

Date: 2026-12-29. Branch `phase-5-engine`: the Phase 5 commit plus the fix below. Testing was kept short to save usage.

## What ran
| Run | Result |
|---|---|
| `check` on the Phase 5 work before the tester (run by the orchestrator, before a rebase) | Passed, 461 JVM tests |
| `check assembleDebugAndroidTest` after the fix | Passed. 463 JVM tests, 0 failed. Device tests compiled, not run here |
| Code broken on purpose, one place at a time | See below |
| Read for security and privacy: updater, release check, command building, engine wrapper, details runner, app wiring, live check | Findings below |
| Changed pictures (save sheet, library, rows), looked at | A waiting Facebook clip now says "Getting the title…"; nothing else differs |
| GitHub jobs | All green on `597f092`; 16 emulator tests, the real engine started on its first run |
| Live check | Engine 2026.12.12 and its update OK. **Facebook OK:** details in 2 s, a 5.4 MB reel in 2 s, only allowed hosts. **YouTube refused GitHub's machines** (HTTP 429, no sign of a certificate, runtime or puzzle problem), so YouTube is unproven until the owner tries it at home. It showed one bug: such a refusal was read as "private or removed"; now it is RATE_LIMITED |

Broken on purpose and seen red: the signature check, the host check, the engine's hash, "never an older version", removing a half download at start, the swap waiting for running calls, `--ignore-config`, the language filter, refusing share links, redaction of error details, a try counted twice, a live video not marked, a certificate list that was not written right (stayed green at first, now has a test).

Stayed green, no test added: `DetailsWorker` asking again after a failure; `schedule()` when the app comes to the front. Read only, no test can reach it: what `AppContainer` queues after an engine update.

## Defects
| # | Severity | Defect | State |
|---|---|---|---|
| 1 | Medium | A kill right after the swap, before the version was compared, left a genuine but older engine in use under a newer release name: the repair accepted any engine that starts. Needs a tampered release list and a kill within seconds | Fixed: the mark holds the replaced version and the repair goes back below it. `EngineUpdaterTest`; TRD 8.3 says so now |
| 2 | Low | The daily check holds both engine locks while it downloads, so other engine calls wait for it on a slow network | Open |
| 3 | Low | If the engine fails to repair while an update is already fetching, the repair can remove that half-fetched file and the swap then fails. The next start repairs it; nothing unsigned can run. Found by reading, not reproduced | Open |
| 4 | Low | `AGE_RESTRICTED` and `LOGIN_REQUIRED` show "Can't be downloaded" on the clip page while the app offers no downloads yet (Phase 6) | Open |

## Checked, nothing found
Only a file whose hash is in a list signed by yt-dlp's key becomes the engine; redirects stay on the four update hosts; links reach the engine only in the form `LinkParser` writes them; no link, title or engine output in logs, exception messages or WorkManager data (the library itself logs only a failed stream read); nothing new at app start; a deleted or renamed clip is not changed; no loop between `details` and `details-again`; no new button leads to a download.

## Not tested
- Emulator tests (`RealEngineTest`, `LiveSpikeTest`) and the minified app: no emulator here.
- GitHub's release list and the real sites: not contacted on purpose.

## For the live check
The job passes even when a line is bad: read the summary. No `host` lines means the traffic lookup failed, not that no host was used.
