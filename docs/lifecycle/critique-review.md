# Critique review: plan 0.2 → 0.3

2026-12-28. Five independent reviewers read plan 0.2: security (SEC), architecture and performance (ARC), UI/UX (UX), testing and release (QA), daily user and scope (USR). They raised 66 findings. Each was checked before being accepted; the ruling is below.

**Verified first-hand before ruling**
- The planned library versions build together. Debug, minified release (20.6 MB, arm64) and Robolectric tests pass on JDK 21 with compileSdk 37.2.
- A screenshot test without record or verify mode passes and compares nothing (QA-3).
- The download library's `cert.pem` dates from 9 Sep 2025 and contains `emSign ECC Root CA - G3`; yt-dlp's changelog carries the matching warning (SEC-1).
- The library's updater has no checksum or signature check and deletes the old engine first (SEC-2).
- YouTube's oEmbed address answers in 0.13 s without a key (UX-1).

## Accepted as proposed
| ID | What changes |
|---|---|
| SEC-1 | We ship a current `cacert.pem` and overwrite the engine's copy after every init |
| SEC-3 | Links are resolved before any engine call; engine limited to the YouTube and Facebook extractors; no generic fallback |
| SEC-5 | No keys, private links or raw engine output in CI, fixtures or results |
| SEC-6 | Network privacy test captures packets on the emulator and lists hosts |
| SEC-8 | Honest consent text; upload always named `audio.m4a`; key check defined |
| SEC-9 | Exact allow-list for exported components of the merged release manifest, on every pull request |
| SEC-10 | "Delete everything" clears gallery files, then all app storage |
| SEC-12 | Engine exceptions never leave `YtDlpEngine`; copied details are redacted |
| ARC-1, QA-4 | JDK 21 for Gradle and tests, bytecode 17 |
| ARC-2 | Quality picks the short side (`-S res:H`); no picture file means failure, not success |
| ARC-3 | Foreground service type declared for WorkManager's service |
| ARC-4, QA-11 | All types and signatures written out |
| ARC-5, 6, 9, 10 | Queue rules rewritten: append policy, one lock, `not_before`, per-item mobile data, crash-loop limit, real cancellation, safe recovery |
| ARC-7 | `EngineGate`; updates before any engine call; one details worker |
| ARC-8 | Saving a just-deleted link revives it |
| ARC-11 | Engine returns raw files; joining writes straight into the gallery item; names limited to 160 bytes |
| ARC-12 | Search works for part-words and for Bangla |
| UX-1 to UX-11, 13, 14 | See the design brief; small changes noted below |
| QA-3, 5, 6, 7, 8, 9, 12, 14 | Screenshot verification, test seams, test locations, release build on every PR, one retry rule, caption fix, UI walk with screenshots, CI set-up |
| USR-1, 2, 4, 6, 7, 8, 9, 12 | Rename a clip, retry details, fewer taps, select several, Wi-Fi rule only for media, protect a file from the clip screen, automatic re-queue after an engine update, sorting |

## Accepted with changes
| ID | Change to the proposal | Why |
|---|---|---|
| SEC-2 | Own updater with signature and hash check, atomic swap, automatic rollback, 3-day wait and an "Update automatically" switch. **No** manual "go back" button. A small RSA verifier instead of Bouncy Castle | Rollback is automatic when the new engine fails to start; a second control adds confusion. Bouncy Castle adds megabytes for one signature format |
| SEC-4 | Pinned actions, read-only tokens, separate signing job behind an approval. The owner creates the key when releasing | No release is wanted yet, so no real key exists or is needed |
| SEC-7, ARC-13 | Android backup and device transfer are off. The library export (USR-3) replaces them, so no restore repair code | One clear, visible way to move data, and nothing goes to a third party silently |
| SEC-11 | Checksums for every dependency; Dependabot for security fixes and actions only, never merged automatically | |
| ARC-14 | Progress stays in memory and the release build is tested early. **No** baseline profile module in v1 | Adds a module and tools for a gain nobody has measured. Reconsider if cold start misses its budget |
| UX-1 | oEmbed for YouTube only | Facebook's needs an access token |
| UX-6 | Ask if away 20 s or more; no length rule | A second rule is hard to explain and test |
| UX-12 | Two guided steps accepted; the sentence "nothing else about you" is not | SEC-8 shows it is untrue |
| QA-1 | Required checks are named and must be green before the phase is merged. Items only a person can check are listed for the owner, never ticked by an agent | Branch protection is a repository setting; the owner can switch it on |
| QA-2 | Test APKs are a separate app, `app.cliptiffin.preview`, installable next to the later release, with a fixed preview key. Version code is the commit count | The proposal needed the owner's permanent signing key before the first test build. Export and import carries the library over |
| QA-10 | Coverage target only for pure logic packages, with a tool if it works with this Android plugin | Coverage of native and worker code would invite empty tests |
| QA-13 | The phase planner writes texts straight into `strings.xml` | A second list of texts would drift |
| USR-3 | Library export and import moves into v1 | |
| USR-5 | File size shown when sharing, and Link offered first. **No** separate small copy | Needs a second download and temporary storage; "Data saver" quality already exists |
| USR-10 | Launcher shortcut "Save copied link" and better first-run steps. **No** sharing shortcut | Its ranking effect is uncertain |

## Not accepted
| ID | Proposal | Why not |
|---|---|---|
| USR-11 | Move search, subtitle import, `.srt` export, the in-app player and theme choice out of v1 | The owner saw these in plan 0.2 and asked for a better product, not a smaller one. The player also gives the automatic Watched status. Only wallpaper colours move to v1.1, because they would hide the stored-file colour |
