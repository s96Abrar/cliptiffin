# Implementation plan: ClipTiffin v1

Version: 0.2   Status: In review   Owner: Project owner   Last updated: 2026-12-28
Depends on: PRD 0.2, TRD 0.2, App flow 0.2, Design brief 0.2, Test plan 0.2

## How to work a step
1. Read `CLAUDE.md`, then only the sections named under **Read**.
2. Write the listed tests. See them fail.
3. Write the code. Use the signatures in TRD §5 exactly.
4. Run `./gradlew check`. Everything must pass.
5. Tick the boxes, update `traceability.md`, and open one pull request for the step.

**Stop and ask** if a signature must change, a fixture looks wrong, a dependency is missing from TRD §2.1, or the same test has failed three times.

**S / M / L** at the end of each title is relative size.

**Model** says which model the step is safe for. *Small* steps are fully specified. *Large* steps involve unknowns, native code or concurrency; giving them to a small model is likely to cost more than it saves.

| Milestone | Steps | You can see |
|---|---|---|
| M0 Foundation and spikes | 01–04 | Empty app, CI, risks answered |
| M1 Save and library | 05–08 | Share a link, see it listed, open it |
| M2 Downloads | 09–13 | Video and audio on the phone |
| M3 Watch and share | 14 | Play offline, send to WhatsApp |
| M4 Text | 15–19 | Transcripts from captions, service or import; search |
| M5 Finish | 20–22, 25 | Storage cleanup, settings, all states, accessibility |
| M6 Release | 23–24 | Signed 1.0 |

M1 alone is already a usable watch-later app that no site change can break.

---
## M0 Foundation and spikes

### IP-01 Project skeleton — *Large* — M
Traces: NFR-COMP-1, NFR-SIZE-1   Depends on: –   Read: TRD §2
Tasks:
1. Create the Gradle project, `:app` only, with the version catalog from TRD §2.1.
2. Build an empty Compose activity titled ClipTiffin.
3. If versions clash, switch to the fallback set as a whole and record it in the TRD.
4. `LICENSE` is already there. Add `.gitignore`, and `scripts/size-check.sh`.

Acceptance:
- [ ] `./gradlew assembleDebug assembleRelease check` passes from a clean clone
- [ ] Merged manifest matches TRD §2.2

Rollback: none needed

### IP-02 Continuous integration — *Small* — S
Traces: NFR-SEC-2   Depends on: 01   Read: TRD §12
Tasks: one `ci.yml` (lint, tests, debug build, size check, APK as artifact); one `nightly.yml` (emulator API 29 and 36); `dependabot.yml`; a check that fails on `Color(0x`, `fontSize =` or `RoundedCornerShape(` outside `ui/theme`.
Acceptance:
- [ ] A pull request with a failing test is blocked
- [ ] The debug APK can be downloaded from the run

Rollback: revert the workflow files

### IP-03 Spikes — *Large* — M
Traces: R-2, R-3, R-4, TRD §15   Depends on: 01, 02   Read: TRD §6.2, §8, §9
A throwaway branch and one ugly debug screen. **Not merged.** Runs first on the GitHub Actions emulator, started by hand (the one exception to CLAUDE.md rule 13), then on the Android Studio emulator on your computer wherever a site refuses the online one.

| Spike | Question | Pass | If it fails |
|---|---|---|---|
| SP-1 | Does the engine update and download from YouTube and Facebook? Does joining work without ffmpeg, also on a 16 KB-page image? | 720p MP4 with sound from both, plays in the gallery | Joining fails: add ffmpeg (TRD §8.4). Engine fails: stop and rethink ADR-4 |
| SP-2 | Do `facebook.com/share/r/…` links resolve without sign-in? Needs 10 links you share from the Facebook app | 8 of 10 | Try yt-dlp's generic redirect handling; else show LOGIN_REQUIRED and keep the link |
| SP-3 | Is Groq's free service good enough in your languages, and what are your account's real limits? | Text you can use from 5 of 5 reels | Try Supadata, else rely on captions and import |

Acceptance:
- [ ] `docs/spikes/results.md` holds results, emulator image and connection used
- [ ] TRD updated wherever a **[spike]** mark is settled

Rollback: delete the branch

### IP-04 Theme and shared parts — *Small* — M
Traces: NFR-UX-1, NFR-A11Y-1   Depends on: 01   Read: Design brief §4, §5, §8; mockups
Tasks: `ui/theme` (colours, type, shapes, bundled Schibsted Grotesk from the `google/fonts` repository with its licence); `ui/components`: `SlotSmall`, `SlotLarge`, `ClipRow`, `MessagePanel`, `EmptyState`, `PrimaryButton`, `QuietButton`; screenshot tests for each.
Tests: TC-A11Y-1, TC-A11Y-2
Acceptance:
- [ ] All five slot states in light, dark, 200 % text and right-to-left match the brief
- [ ] TalkBack text for slots is exactly as in §4

Rollback: revert

---
## M1 Save and library

### IP-05 LinkParser — *Small* — S
Traces: FR-01, NFR-SEC-1   Depends on: 01   Read: TRD §5, §6.1
Files: `core/AppError.kt`, `core/Outcome.kt`, `link/LinkParser.kt`
Tests: TC-LNK-1, TC-LNK-2, TC-SEC-1
Acceptance:
- [ ] All 40 fixture rows pass, run from the JSON file and not copied into code
- [ ] No Android imports

Rollback: revert

### IP-06 Database and saving — *Small* — M
Traces: FR-01, FR-03, FR-06, FR-18, FR-24, NFR-REL-1   Depends on: 05   Read: TRD §3
Files: `data/db/*`, `data/ClipRepository.kt`, `data/SettingsRepository.kt`, `AppContainer.kt`
Tasks: all entities now, including jobs and transcripts, so version 1 is complete; `save()` inside a transaction with insert-or-ignore on `media_key`, then update; soft delete, `undoDelete`, `purgeDeleted`; `nextWatchState` as a pure function; list queries as `Flow`; export the schema.
Tests: TC-SAVE-1, 2, 3, TC-LIB-1, TC-WCH-1, TC-DEL-1, 3, TC-SET-2, TC-MIG-1 (set up)
Acceptance:
- [ ] The parallel save test passes 100 times in a row

Rollback: revert; nothing released yet

### IP-07 Share in, resolve and details — *Large* — M
Traces: FR-01, FR-02, FR-04, FR-05   Depends on: 04, 06   Read: TRD §6.2, §7, §10; App flow F-01, F-02; Design brief S-02, S-13
Files: `share/ShareReceiverActivity.kt`, `link/LinkResolver.kt`, `link/TitleCleaner.kt`, `jobs/MetadataWorker.kt`, `engine/VideoEngine.kt`, `engine/FakeVideoEngine.kt`, S-02 and S-13
Tasks: the sheet only confirms; it never starts a download. Use the fake engine until IP-09.
Tests: TC-SAVE-4…8, TC-RES-1…6, TC-META-1…5, TC-SEC-3, TC-PERF-1
Acceptance:
- [ ] Sharing from the real YouTube and Facebook apps saves the clip and returns there
- [ ] Merge test proves files and jobs survive

Rollback: revert

### IP-08 Library, clip screen, open in app — *Small* — M
Traces: FR-06, FR-07, FR-18, FR-21, FR-24   Depends on: 07   Read: App flow §4, F-05, F-07; Design brief S-01, S-03, S-10
Files: `ui/library`, `ui/clip`, `ui/firstrun`, navigation
Tests: TC-LIB-2, 3, 4, TC-WCH-2, 3, 4, TC-OPEN-1, 2, TC-DEL-2, TC-FST-1, screenshots of every state
Acceptance:
- [ ] Both screens match the mockups
- [ ] Swipes also exist in the long-press menu and as TalkBack actions

Rollback: revert

---
## M2 Downloads

### IP-09 Engine: commands, errors, details — *Small* for the pure parts, *Large* for `YtDlpEngine` — M
Traces: FR-05, FR-08, FR-09, FR-10, NFR-SEC-1   Depends on: 03, 07   Read: TRD §8.1, §8.2, §8.5
Files: `engine/YtDlpCommands.kt`, `YtDlpErrorMapper.kt`, `YtDlpEngine.kt`
Tasks: commands as pure functions; mapper as an ordered rule list; engine calls `YoutubeDL.execute(request, "job-<id>", callback)` on IO, parses details JSON with unknown fields ignored, and kills the process when its coroutine is cancelled. Save real, anonymised details output from IP-03 as new fixtures.
Tests: TC-CMD-1, TC-ERR-1, TC-SEC-2
Acceptance:
- [ ] Rule order is exactly TRD §8.5
- [ ] Real titles appear in the app

Rollback: switch the container back to the fake engine

### IP-10 Publishing files — *Small* — M
Traces: FR-08, FR-09, FR-18   Depends on: 06   Read: TRD §3 Files, §8.4, §8.6
Files: `engine/MediaJoiner.kt`, `files/MediaPublisher.kt`, `files/WorkDirs.kt`, `files/StorageStats.kt`, `file_paths.xml`
Tests: TC-FILE-1…4, TC-DEL-4, TC-SET-3, TC-ENG-5 (joining is a device test: Robolectric has no codecs)
Acceptance:
- [ ] No storage permission in the manifest
- [ ] After every failure test, no pending rows and no work folders remain

Rollback: revert

### IP-11 The queue — *Large* — L (split if it grows)
Traces: FR-08, FR-09, FR-10, NFR-REL-1   Depends on: 09, 10   Read: TRD §7; App flow F-03
Files: `data` job access, `jobs/JobRepository.kt`, `QueueWorker.kt`, `JobRunner.kt`, `QueueNotifier.kt`
Tasks: state changes as conditional updates (`UPDATE … WHERE id = ? AND state = ?`), so a cancel can't be overwritten; one active job per clip and type; keep `JobRunner` free of WorkManager so it can be tested alone; turn on the slots on S-03.
Tests: TC-JOB-1…13, TC-CMD-2
Acceptance:
- [ ] Every arrow in TRD §7 has a test, and forbidden changes are rejected
- [ ] Killing the app mid-download on the emulator resumes it

Rollback: hide the slots with a build flag

### IP-12 Engine updates — *Large* — S
Traces: FR-19   Depends on: 11   Read: TRD §8.3
Files: `engine/EngineUpdater.kt`
Tests: TC-ENG-1…4
Acceptance:
- [ ] A fresh install downloads its first video with a current engine

Rollback: keep the engine that came with the app

### IP-13 Downloads screen and quality sheet — *Small* — M
Traces: FR-08, FR-10   Depends on: 11   Read: Design brief S-05, S-06, §6 errors
Files: `ui/downloads`, `ui/clip/QualitySheet.kt`, `strings.xml` for all errors
Tests: screenshots of each group and state; one test that every `ErrorCode` has a title, and that no `NEVER` code offers a retry
Acceptance:
- [ ] Matches the mockup; notification permission is asked at the first download only

Rollback: revert

---
## M3 Watch and share

### IP-14 Player and share out — *Small* — M
Traces: FR-15, FR-16   Depends on: 10, 11   Read: TRD §10; App flow F-05, F-06; Design brief S-07, S-11
Files: `ui/player`, `share/ShareOut.kt`, S-11
Tests: TC-PLY-1, 2, 3, TC-SHR-1, 2, 3
Acceptance:
- [ ] Plays in flight mode
- [ ] Link, video and audio reach a test receiver app on the emulator; WhatsApp itself is TC-LIVE-3

Rollback: revert

---
## M4 Text

### IP-15 Caption parsing and export — *Small* — S
Traces: FR-11, FR-14   Depends on: 05   Read: TRD §9
Files: `transcript/CaptionParser.kt`, `TranscriptExporter.kt`
Tests: TC-CAP-1, 2, TC-EXP-1
Acceptance:
- [ ] All fixtures match exactly; add one real capture per format from IP-03

Rollback: revert

### IP-16 Transcripts from captions, reader — *Small* — M
Traces: FR-11, FR-13, FR-14   Depends on: 11, 14, 15   Read: App flow F-04; Design brief S-04
Files: `data/TranscriptRepository.kt`, captions in `YtDlpEngine`, transcript job in `JobRunner`, `ui/transcript`
Tests: TC-CAP-3, TC-RDR-1, 2
Acceptance:
- [ ] A YouTube video with captions becomes readable text with no repeated lines

Rollback: hide the Text slot

### IP-17 Free transcript service — *Small* — M
Traces: FR-12, NFR-PRIV-1   Depends on: 03, 11, 16   Read: TRD §9; App flow F-04; Design brief S-12
Files: `transcript/TranscriptService.kt`, `GroqTranscriptService.kt`, `ServiceKeyStore.kt`, transcript job in `JobRunner`, S-12
Tasks: test only against MockWebServer; the key is typed into the app, never into code, tests or CI.
Tests: TC-TRN-1…7
Acceptance:
- [ ] Without key and consent, the mock server receives nothing
- [ ] The temporary sound file is gone after success, failure and cancel

Rollback: hide "Set up"; captions and import still work

### IP-18 Paste or import a transcript — *Small* — S
Traces: FR-22   Depends on: 15, 16   Read: TRD §9 TranscriptImporter; Design brief S-12, S-04
Files: `transcript/TranscriptImporter.kt`, import in S-03 and S-12
Tests: TC-IMP-1, 2, 3
Acceptance:
- [ ] Text copied from a transcript website becomes a searchable transcript

Rollback: hide the menu item

### IP-19 Search — *Small* — S
Traces: FR-17   Depends on: 16   Read: TRD §3 DATA-6; Design brief S-08
Files: search access, `ui/search`
Tasks: quote each word and add `*`, so typed symbols are plain text.
Tests: TC-SRCH-1…4, TC-PERF-3
Acceptance:
- [ ] Tapping a transcript result opens the matching line

Rollback: hide the field

---
## M5 Finish

### IP-25 Storage cleanup — *Small*, `CleanupWorker` reviewed by *Large* — M
Traces: FR-23   Depends on: 10, 11, 14   Read: TRD §9B; App flow F-09; Design brief S-14
Files: `files/CleanupPolicy.kt`, `files/CleanupWorker.kt`, `ui/storage`
Tasks: policy as a pure function with all its tests first; it is the only code allowed to choose files for removal.
Tests: TC-CLN-1…6
Acceptance:
- [ ] Off by default, and nothing is ever removed for a clip that isn't Watched
- [ ] Links, transcripts and status survive every clean-up

Rollback: turn the worker off; removing by hand stays

### IP-20 Settings — *Small* — M
Traces: FR-19, FR-20, NFR-PRIV-1   Depends on: 12, 17, 25   Read: Design brief S-09; TRD §11
Tests: TC-SET-1, 3, 4
Acceptance:
- [ ] Delete everything leaves no files or rows, even during a download

Rollback: revert

### IP-21 States and accessibility — *Small*, reviewed by *Large* — M
Traces: NFR-UX-1, NFR-A11Y-1, NFR-L10N-1   Depends on: 08, 13, 14, 16, 19, 20   Read: all of the design brief; App flow §5
Tasks: run `ui-states-audit` on the code; fix Missing and Weak; test App flow §5 line by line.
Tests: TC-A11Y-3, 4, 5
Acceptance:
- [ ] `docs/ux/ui-states.md` has no Blocker

Rollback: per fix

### IP-22 Performance — *Large* — S
Traces: NFR-PERF-1, NFR-SIZE-1   Depends on: 21   Read: TRD §13
Tasks: measure first, then baseline profile and R8 rules.
Tests: TC-PERF-1, 2, 3
Acceptance:
- [ ] Before and after numbers in `docs/performance/launch-audit.md`
- [ ] The *release* build downloads and gets transcripts (R8 can break both)

Rollback: revert

---
## M6 Release

### IP-23 Pre-launch gate — *Large* — M
Traces: all NFRs   Depends on: 22
Tasks: run `vibe-app-security-check` (#4 and #10; the rest are n/a), `secure-app-server-comm` (transport and leakage), `launch-data-protection-audit` (inventory and deletion); live tests from your connection; one Firebase Test Lab run on a real ARM phone.
Tests: TC-SEC-4, 5, 6, TC-LIVE-1, 2, 3
Acceptance:
- [ ] Zero Blockers in `docs/lifecycle/status.md`
- [ ] Every Must FR has evidence in `traceability.md`

Rollback: fix and repeat

### IP-24 Release 1.0 — *Small* — S
Traces: NFR-LIC-1   Depends on: 23   Read: TRD §12
Tasks: signing from GitHub secrets, tag workflow, third-party notices from `docs/legal/licences.md` with the Python bundle listed one by one, README with install steps and personal-use note.
Acceptance:
- [ ] Installs on a clean emulator and a real phone, and updates over the previous build without losing data
- [ ] You hold a backup of the signing key

Rollback: withdraw the release and publish the previous code with a higher version number

## Done means
Build and tests pass; acceptance boxes ticked with evidence; documents updated; no new Blocker.
