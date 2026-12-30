# Implementation plan: ClipTiffin v1

Version: 0.3   Status: In review   Owner: Project owner   Last updated: 2026-12-28
Depends on: PRD 0.3, TRD 0.3, App flow 0.3, Design brief 0.3, Test plan 0.3
Changelog: 0.3 rewritten as ten phases with small steps and three roles; library before engine; device tests on every pull request; export and import, several clips, rename and signed engine updates added · 0.2 emulator spikes, online transcripts, cleanup · 0.1 first version

## 1. Phases
| Phase | Branch | You can see at the end |
|---|---|---|
| 1 Foundation | `phase-1-foundation` | An empty app you can install from GitHub |
| 2 Design system | `phase-2-design` | The look, with sample data |
| 3 Data core | `phase-3-data` | Nothing new on screen; the rules are tested |
| 4 Save and library | `phase-4-library` | **A usable watch-later app** that no site change can break |
| 5 Engine | `phase-5-engine` | Length and details for both sites |
| 6 Downloads | `phase-6-downloads` | Video and audio on the phone |
| 7 Watch and share | `phase-7-watch-share` | Play offline, send to WhatsApp |
| 8 Transcripts | `phase-8-text` | Text from captions, Groq, paste or file; search |
| 9 Storage and settings | `phase-9-storage` | Clean-up and every setting |
| 10 Hardening | `phase-10-hardening` | Ready for a first release, not released |

Phases run in this order. One branch and **one pull request per phase**. One commit per step, named `P3.4: short description`.

## 2. Roles
| Role | Who | Does | Hands over |
|---|---|---|---|
| **Preparer** | A strong model | Reads the documents for the phase. Writes `docs/phases/phase-N.md`: for every step the exact file list, signatures copied from TRD §5, internal signatures it adds, the test list, and the order of work. Writes the phase's texts from design brief §7 and §8 into `strings.xml`. Prepares the environment: JDK 21, Android SDK platform `android-37.2`, build-tools 37.0.0, Gradle files downloaded, `./gradlew check` green | The branch with the phase file, nothing left to guess |
| **Implementer** | A small model | Works through the steps in order. Writes tests first, then code. Changes only files named in the step | One commit per step, `./gradlew check` green after each |
| **Tester** | A model that did not write the code | Runs every listed test, reads the code against the TRD, opens every new screenshot and compares it with the brief. Tries the failure cases by hand. Writes `docs/testing/reports/phase-N.md`: test IDs with results, links to the runs, screenshots looked at, faults found, owner checks still open | A report, or a list of faults for the implementer |

A phase is **ready to merge** when `check`, `release-build` and `device` are green, the report has no open fault, and `traceability.md` and `status.md` are up to date. The owner merges. Owner checks may stay open; they are listed in `status.md`.

## 3. Working a step
1. Read `CLAUDE.md`, the step here, and the same step in `docs/phases/phase-N.md`. Then only the TRD and brief sections named there.
2. Write the tests. See them fail.
3. Write the code with the signatures of TRD §5, unchanged.
4. Run `./gradlew check`. Commit.

**Stop and ask** when a signature or the database must change, a dependency is not in TRD §2.1, a fixture looks wrong, two documents disagree, or a test has failed three times.

**Every step is done when** its **Done when** line is true *and* `./gradlew check` passes. From P1.6 on, `check`, `release-build` and `device` must be green for the pushed branch. **Tests** lists what the step makes green. An ID in two steps means the first covers the part it can.

**Unfinished parts stay hidden.** `core/Ready.kt` holds four constants: `DOWNLOADS`, `WATCH_AND_SHARE`, `TEXT`, `STORAGE`, all `false` at first. A control whose constant is `false` is not shown. Phase 6 sets the first to `true`, phase 7 the second, phase 8 the third, phase 9 the fourth and then deletes the file. So every preview app works completely, as far as it goes.

Paths below are relative to `app/src/main/java/app/cliptiffin/` unless they start with a top folder. Test files have the name of the class they test plus `Test`.

---
## Phase 1: Foundation
**Goal:** a project that builds, tests itself on every pull request, and gives an app you can install.
**Security:** pinned actions, hashes for every dependency, exact manifest list, no secrets. **Privacy:** backup off from the first build. **Performance:** size limit checked from the first build.

### P1.1 Gradle project
Traces: NFR-COMP-1, NFR-SIZE-1
- **Files:** `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `gradle/wrapper/*`, `gradlew`, `gradlew.bat`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/main/AndroidManifest.xml`, `ClipTiffinApp.kt`, `MainActivity.kt`, `app/src/main/res/xml/data_extraction_rules.xml`, `version.txt` (`0.1.0`), `config/preview.p12`.
- **Tasks:** Enter the versions of TRD §2.1 and settings of §2.2. Add all libraries now. `MainActivity` shows the word ClipTiffin from `strings.xml`. Three build types. `versionCode` from the commit count through `providers.exec`; if git or its history is missing, the build fails with a clear message, and `-PversionCode=<number>` helps those who build from a source archive. The preview key: alias, passwords and purpose stand openly in `app/build.gradle.kts`, see release plan §3.
- **Tests:** none.
- **Done when:** `./gradlew assembleDebug assemblePreview assembleRelease` succeeds from a clean clone.

### P1.2 Shared core and contracts
Traces: NFR-REL-1
- **Files:** `core/Outcome.kt`, `core/AppError.kt`, `core/Types.kt`, `core/Clock.kt`, `core/AppDispatchers.kt`, `core/NetworkMonitor.kt`, `core/Ready.kt`, `AppContainer.kt`; test: `ContractsTest`, `fakes/FakeClock.kt`, `fakes/FakeNetwork.kt`, `app/src/test/resources/robolectric.properties`.
- **Tasks:** Copy the first part of TRD §5. `ContractsTest` uses each type once; every later step adds its own types to it. Test locale `en-US`, time zone `UTC`.
- **Tests:** TC-CON-1.
- **Done when:** TC-CON-1 passes and no file in `core/` except `NetworkMonitor.kt` imports `android.*`.

### P1.3 Dependency verification
Traces: NFR-SEC-2
- **Files:** `gradle/verification-metadata.xml`, `gradle/wrapper/gradle-wrapper.properties`.
- **Tasks:** Write SHA-256 for every artifact, for the tasks `check`, `assembleDebug`, `assemblePreview`, `assembleRelease`, `assembleDebugAndroidTest`, `connectedDebugAndroidTest`. Start with an empty Gradle cache: with a used one Gradle leaves out parent and BOM files. Add `distributionSha256Sum`. Compare the Gradle hash with the one on gradle.org.
- **Tests:** TC-CI-2.
- **Done when:** the tasks above succeed with an empty Gradle cache, and fail after one hash is changed.

### P1.4 Pattern, manifest and workflow checks
Traces: NFR-SEC-2, NFR-PRIV-1
- **Files:** `scripts/check_forbidden.py`, `scripts/check_manifest.py`, `scripts/check_workflows.py`, `scripts/check_fixtures.py`, `scripts/tests/` (one bad example for each rule), `config/manifest-allowlist.json`.
- **Tasks:** Python 3 standard library only. Rules from TRD §11.1, §11.3 and §12.3. `check_fixtures.py`: every fixture in test plan §3 exists, is valid, and holds no real media address. Each script has `--self-test`, which must find its own bad examples. Hook them into `./gradlew check` as a task `repoChecks`; `check_manifest.py` runs after `processReleaseMainManifest`.
- **Tests:** TC-CI-3, TC-SEC-4, TC-SEC-9, TC-BAK-1.
- **Done when:** all four `--self-test` runs pass, and `./gradlew check` runs the scripts.

### P1.5 Tests, screenshots and coverage set up
Traces: NFR-UX-1
- **Files:** `app/build.gradle.kts`, one sample screenshot test and its picture, one emulator test that starts `MainActivity`, `config/min-device-tests.txt` (`1`).
- **Tasks:** Roborazzi, with `verifyRoborazziDebug` part of `check`. Kover rule for the packages in TRD §12.1. `docs/testing` as a resource folder of the JVM tests. `fakes/` shared with `androidTest`.
- **Tests:** none.
- **Done when:** `./gradlew check` fails after the sample picture is deleted, and passes with it.

### P1.6 Pull request workflow
Traces: NFR-SEC-2, NFR-SIZE-1
- **Files:** `.github/workflows/ci.yml`, `.github/workflows/device-extra.yml`, `.github/dependabot.yml`, `.github/actions/` (steps that several jobs share), `scripts/run_device_tests.sh`, `scripts/check_release_apk.sh`.
- **Tasks:** Jobs `check`, `release-build`, `device` as in TRD §12.2; check out the full history, because the version code needs it. `release-build` also checks the APK size. `run_device_tests.sh` counts finished tests in the result files and fails below the number in `config/min-device-tests.txt`. Later steps raise that number whenever they add an emulator test.
- **Tests:** TC-REL-3.
- **Done when:** all three jobs are green on the pull request, and `device` fails when the minimum is set to 99.

### P1.7 Preview APK workflow
Traces: NFR-COMP-1
- **Files:** `.github/workflows/preview-apk.yml`, `scripts/pack_preview.sh`, `scripts/preview_summary.sh`.
- **Tasks:** Started by hand, on any branch. Builds `assemblePreview`, renames the file to `cliptiffin-preview-<versionCode>.apk`, adds `SHA256SUMS.txt` and `INSTALL.txt` and uploads the three as one artifact, `cliptiffin-preview-<versionName>-<versionCode>`, kept 30 days. An optional note is shown in the summary. The run's summary shows version, commit and hash. No secrets.
- **Tests:** none.
- **Done when:** `apksigner verify` in the workflow accepts the APK, and `aapt2 dump badging` shows `app.cliptiffin.preview`.

**Owner checks, phase 1**
- [ ] Switch on branch protection for `main`: pull request needed; `check`, `release-build` and `device` required.
- [ ] Run the preview workflow and install the app on the phone (release plan §4 and §5).
- [ ] Switch on Dependabot security updates and secret scanning in the repository settings.

---
## Phase 2: Design system
**Goal:** every building block of the design brief, with screenshots. Sample data only.
**Security:** texts come only from resources. **Privacy:** sample titles are invented. **Performance:** animations read their state in the draw phase; stable list keys; pictures decoded at the size shown.

### P2.1 Theme
Traces: NFR-UX-1, NFR-A11Y-1
- **Files:** `ui/theme/Color.kt`, `Type.kt`, `Shape.kt`, `Motion.kt`, `Spacing.kt`, `Theme.kt`; `app/src/main/res/font/`, `app/src/main/assets/licences/ofl.txt`; `config/compose-stability.conf`, `app/build.gradle.kts`, `gradle/verification-metadata.xml`. The placeholder screen of phase 1 goes.
- **Tasks:** Every colour role, text style, shape and duration from brief §4 to §6. Light and dark. The bundled font with its licence. No wallpaper colours.
- **Tests:** TC-A11Y-1, TC-UI-3.
- **Done when:** both tests pass for light and dark.

### P2.2 Icons and texts
Traces: NFR-UX-1, NFR-L10N-1, FR-10
- **Files:** `app/src/main/res/drawable/ic_*.xml`, `app/src/main/res/values/strings.xml`, `ui/theme/ErrorTexts.kt`, launcher icon.
- **Tasks:** The icons of brief §5 as vector files. All texts of brief §7, §8 and §11.1 under the keys given there. `ErrorTexts` maps every `ErrorCode` to title, body, short form and buttons with one `when` without `else`.
- **Tests:** TC-ERR-2.
- **Done when:** TC-ERR-2 passes, and Android lint reports no missing or unused plural.

### P2.3 Buttons, choices, sheets, error panel
Traces: NFR-UX-1, NFR-A11Y-1, FR-10
- **Files:** `ui/components/`: `Buttons.kt`, `ChoiceGroup.kt`, `ListGroup.kt`, `ClipSheet.kt`, `Notice.kt`, `ClipSnackbar.kt`, `EmptyState.kt`, `ConfirmDialog.kt`, `ScreenTitle.kt`, `SearchField.kt`, `StatusPills.kt`, `Texts.kt`.
- **Tasks:** As drawn in brief §6. Each takes plain values and callbacks; none knows a repository. Press, focus and disabled states.
- **Tests:** TC-UI-1, TC-A11Y-2.
- **Done when:** each component has pictures in light, dark, 200 % text and right-to-left.

### P2.4 Clip row, pills, tiffin box, status control
Traces: FR-06, FR-24, NFR-UX-1
- **Files:** `ui/components/`: `ClipPicture.kt`, `ClipRowItem.kt`, `MediaPills.kt`, `TiffinBox.kt`, `StatusControl.kt`, `ContinueCard.kt`, `FinishedCard.kt`, `ClipProgress.kt`, `LiveText.kt`; `data/ClipRow.kt` with the `SlotStatus`, `Slot` and `ClipRow` of TRD §5, which P3.6 adds to.
- **Tasks:** As in brief §3 and §6. `TiffinBox` takes three `Slot`s and draws every row of the brief's state table. Yellow only for something stored. Progress comes in as `() -> Int?` and is read only while drawing.
- **Tests:** TC-UI-1, TC-A11Y-6.
- **Done when:** every state in the brief's tiffin table has a picture, and TC-A11Y-6 passes for these components.

### P2.5 Navigation shell
Traces: NFR-UX-1, NFR-A11Y-1
- **Files:** `ui/nav/AppNav.kt`, `ui/nav/Routes.kt`, `ui/nav/SharedPicture.kt`, `MainActivity.kt`, empty screens for S-01, S-06, S-09. The last one shows the version.
- **Tasks:** Three destinations, bar or rail by window size (brief §10). Edge to edge. Pushed screens have their routes now. A sheet is saved state beside them, so it survives process death. Back behaviour as in app flow §4.
- **Tests:** TC-UI-1, TC-UI-4, TC-LIB-4 (tab only).
- **Done when:** pictures exist for portrait, landscape and 130 % text, and the chosen tab survives process death.

### P2.6 Screenshot rules and long texts
Traces: NFR-L10N-1, NFR-A11Y-1
- **Files:** `app/src/test/java/app/cliptiffin/ScreenshotMatrix.kt`, `ui/Samples.kt`, `ui/SampleScreensTest.kt`, `ui/components/Gallery.kt`, `ui/components/ComponentGalleryTest.kt`.
- **Tasks:** One helper that takes a composable and makes the set of pictures from TC-UI-1. Long, Bangla and right-to-left sample texts. Animations stand still in pictures.
- **Tests:** TC-A11Y-3, TC-A11Y-5, TC-CI-1.
- **Done when:** changing one colour makes `./gradlew check` fail (note the run in the report, then undo it).

**Owner checks, phase 2**
- [ ] Look at the screenshots in the pull request. Say what doesn't feel right.

---
## Phase 3: Data core
**Goal:** all rules for links, titles, saving, deleting, searching and settings, without screens.
**Order:** P3.1 to P3.5, then P3.7, P3.8, P3.6, P3.9, P3.10. P3.6 uses the watching rules and the transcript repository.
**Security:** links from other apps are hostile input; only parsed hosts count; redirects only to known hosts. **Privacy:** no logging. **Performance:** indexes as in the schema; search under 200 ms for 1,000 clips.

### P3.1 Link parser and shared title
Traces: FR-01, FR-03, NFR-SEC-1
- **Files:** `link/ParsedLink.kt`, `link/LinkParser.kt`, `link/SharedTitle.kt`.
- **Tasks:** TRD §6.1. Pure Kotlin. Both tests read their fixture file.
- **Tests:** TC-LNK-1, TC-LNK-2, TC-LNK-3, TC-SEC-1.
- **Done when:** all 40 and 10 fixture rows pass.

### P3.2 Title cleaner
Traces: FR-05
- **Files:** `link/TitleCleaner.kt`.
- **Tasks:** TRD §6.3.
- **Tests:** TC-META-5.
- **Done when:** all 10 rows pass.

### P3.3 Link resolver
Traces: FR-04, NFR-SEC-1
- **Files:** `link/LinkResolver.kt`; test: `fakes/RouteToMockServer.kt`.
- **Tasks:** TRD §6.2. Never follow a redirect automatically; check each address before asking for it.
- **Tests:** TC-RES-1, TC-RES-2, TC-RES-6.
- **Done when:** all 19 rows pass with the listed number of requests.

### P3.4 Database
Traces: NFR-REL-1
- **Files:** `app/build.gradle.kts` (Room schema folder), `data/db/*` (all entities, DAOs, `ClipTiffinDatabase`; Room stores enums by name without converters), `app/schemas/app.cliptiffin.data.db.ClipTiffinDatabase/1.json`.
- **Tasks:** Copy TRD §3.1 unchanged. `FTS_TOKENCHARS` from the fixture. Enums stored by name. Write-ahead logging on.
- **Tests:** TC-MIG-1.
- **Done when:** a build leaves `1.json` unchanged (`git diff --exit-code app/schemas`), and it contains the seven tables of TRD §3.1.

### P3.5 Files on the phone
Traces: FR-08, FR-18
- **Files:** `app/build.gradle.kts` (UTF-8 file names in tests), `files/FileNames.kt`, `files/WorkDirs.kt`, `files/StoredFile.kt`, `files/MediaTarget.kt`, `files/GalleryTarget.kt`, `files/PrivateTarget.kt`, `files/FreeSpace.kt`; test: `fakes/FakeMediaTarget.kt`, `fakes/FakeFreeSpace.kt`.
- **Tasks:** TRD §3.5 and §8.6 for names, folders and pending gallery items. No storage permission.
- **Tests:** TC-FILE-2, TC-DEL-4.
- **Done when:** both pass, TC-DEL-4 on the emulator.

### P3.6 Clip repository: save, rename, delete, merge
Traces: FR-01, FR-03, FR-04, FR-18, FR-25
- **Files:** `data/ClipRepository.kt`, `data/SaveResult.kt`, `data/ClipRow.kt`, `data/LibraryFilter.kt`, `data/DetailsScheduler.kt`, `link/BasicDetails.kt`, `engine/VideoEngine.kt` (interface and types only); test: `fakes/RecordingScheduler.kt`.
- **Tasks:** TRD §3.3, each rule in one transaction. The search row is written in the same transaction.
- **Tests:** TC-SAVE-2, TC-SAVE-3, TC-SAVE-9, TC-SAVE-10, TC-DEL-1, TC-DEL-2, TC-DEL-3, TC-RES-5, TC-REN-1, TC-REN-2.
- **Done when:** all pass, the parallel ones with 100 rounds.

### P3.7 Watching rules
Traces: FR-24
- **Files:** `watch/WatchRules.kt`.
- **Tasks:** The table and functions of TRD §9A. Pure Kotlin.
- **Tests:** TC-WCH-1.
- **Done when:** every pair of state and event is tested.

### P3.8 Media, transcript and job repositories
Traces: FR-10, FR-13, FR-23
- **Files:** `data/MediaRepository.kt`, `data/TranscriptRepository.kt`, `data/SearchText.kt`, `transcript/Segment.kt`, `jobs/JobRepository.kt`, `jobs/JobCanceller.kt`, `jobs/QueueScheduler.kt` (interface).
- **Tasks:** The database part only. The app uses a scheduler that does nothing until phase 6; the hidden controls make sure no job is made.
- **Tests:** TC-JOB-12.
- **Done when:** TC-JOB-12 passes, and replacing a transcript leaves no old rows.

### P3.9 Library list and search
Traces: FR-06, FR-17
- **Files:** `data/SearchRepository.kt`; test: `LibraryTest`, `QueryPlanTest`, `SearchSpeedTest`.
- **Tasks:** Lists come from the database as flows with exactly the columns a row needs. Search query, order and matching line as in TRD §9.5.
- **Tests:** TC-SRCH-1, TC-SRCH-2, TC-SRCH-3, TC-SRCH-4, TC-LIB-1.
- **Done when:** all pass; TC-SRCH-2 also in `device-extra` on API 29.

### P3.10 Settings
Traces: FR-20
- **Files:** `data/Settings.kt`, `data/SettingsRepository.kt`, `AppContainer.kt`.
- **Tasks:** TRD §3.4 with all keys and defaults from §5, `pendingFinish` and `cleanupEnabledAt` included.
- **Tests:** TC-SET-1, TC-SET-2.
- **Done when:** both pass.

**Owner checks, phase 3:** none.

---
## Phase 4: Save and library
**Goal:** a complete watch-later app without downloads.
**Security:** the share activity ignores everything but text and subject; the import file is hostile input. **Privacy:** the clipboard is read only after a tap; the first network request happens after the first save. **Performance:** saved within a second; cold start; no work in `Application.onCreate` beyond the container.

### P4.1 Share receiver and save sheet
Traces: FR-01, FR-02, FR-03, FR-24, FR-25, NFR-SEC-1
- **Files:** `share/SaveActivity.kt` (both activities), `ui/save/SaveSheet.kt`, `ui/save/SaveViewModel.kt`, `res/xml/shortcuts.xml` once per build type, manifest.
- **Tasks:** Brief S-02, every row of its table, name editing included. A see-through activity in its own task that returns to the other app. Add it to `config/manifest-allowlist.json`. Launcher shortcut "Save copied link"; its activity is not exported.
- **Tests:** TC-SAVE-1, TC-SAVE-4, TC-SAVE-5, TC-SAVE-8, TC-SAVE-11, TC-REN-1, TC-WCH-4, TC-SEC-3, TC-UI-1.
- **Done when:** all pass and S-02 has a picture for each state.

### P4.2 Add a link
Traces: FR-02
- **Files:** `ui/save/AddLinkSheet.kt`.
- **Tasks:** Brief S-13.
- **Tests:** TC-SAVE-6, TC-SAVE-7.
- **Done when:** both pass.

### P4.3 Details from oEmbed, pictures, details worker
Traces: FR-04, FR-05
- **Files:** `link/OEmbedClient.kt`, `files/Thumbnails.kt`, `jobs/DetailsWorker.kt`, `jobs/DetailsScheduler.kt`.
- **Tasks:** TRD §6.4, §6.5, §7.6 without the engine step. Store picture size and average colour. For Facebook: resolve the link; the title stays the shared words until phase 5.
- **Tests:** TC-META-1, TC-META-2, TC-META-3, TC-META-4, TC-RES-3.
- **Done when:** all pass, and TC-SEC-3 still shows no request before a save.

### P4.4 Library screen
Traces: FR-06, FR-24
- **Files:** `ui/library/LibraryScreen.kt`, `LibraryViewModel.kt`, `ShowAndSortSheet.kt`.
- **Tasks:** Brief S-01: pills with counts, Continue row, rows, filters, sorts, swipe actions with TalkBack equivalents, pull down, skeletons, and one message for **each** value of `LibraryEmpty`: `FIRST_USE`, `ALL_WATCHED`, `NO_WATCHING`, `NO_WATCHED`, `NO_MATCH`. The search field appears with `Ready.TEXT`.
- **Tests:** TC-LIB-1, TC-LIB-2, TC-LIB-3, TC-LIB-4, TC-LIB-5, TC-WCH-6, TC-A11Y-2, TC-A11Y-6.
- **Done when:** all pass and each state in the S-01 table has a picture.

### P4.5 Several clips
Traces: FR-27
- **Files:** `ui/library/SelectionBar.kt`, `LibraryViewModel.kt`.
- **Tasks:** Brief S-01 "Selecting several". Get video and Get audio appear with `Ready.DOWNLOADS`; their logic is tested now against `JobRepository`.
- **Tests:** TC-SEL-1, TC-SEL-2.
- **Done when:** both pass.

### P4.6 Clip screen
Traces: FR-05, FR-07, FR-24, FR-25
- **Files:** `ui/clip/ClipScreen.kt`, `ClipViewModel.kt`, `RenameSheet.kt`.
- **Tasks:** Brief S-03. The tiffin box and Protect row appear with `Ready.DOWNLOADS`. Rename, "Use the original name", copy link, status, "Try details again", "Check again".
- **Tests:** TC-REN-1, TC-REN-2, TC-UI-1.
- **Done when:** pictures exist for each row of the S-03 table that doesn't need a download.

### P4.7 Open outside and the Finished card
Traces: FR-07, FR-24
- **Files:** `share/OpenOutside.kt`, `watch/FinishedPrompt.kt`, `ui/library/LibraryScreen.kt`, `ui/clip/ClipScreen.kt`.
- **Tasks:** TRD §9A and §10. `pendingFinish` is written before the other app opens.
- **Tests:** TC-OPEN-1, TC-OPEN-2, TC-WCH-2, TC-WCH-3, TC-WCH-5.
- **Done when:** all pass.

### P4.8 Delete with Undo
Traces: FR-18
- **Files:** `ui/library/`, `ui/clip/`, `ui/components/UndoHost.kt`.
- **Tasks:** App flow F-07. Clips with stored files ask first, with the size and the gallery named. One **Delete clip** button; no other choice. `UndoHost` is shared by all screens and lasts 10 s, longer when accessibility settings say so.
- **Tests:** TC-DEL-1, TC-DEL-5.
- **Done when:** both pass.

### P4.9 First run
Traces: FR-21
- **Files:** `ui/firstrun/FirstRunScreen.kt`.
- **Tasks:** Brief S-10. Ask the system only for the two named apps (`<queries>`).
- **Tests:** TC-FST-1, TC-FST-2.
- **Done when:** both pass; pictures at 100 % and 200 % text.

### P4.10 Export and import
Traces: FR-26, NFR-SEC-1
- **Files:** `data/LibraryTransfer.kt`, `ui/settings/SettingsScreen.kt`, `SettingsViewModel.kt`.
- **Tasks:** TRD §9C. S-09 gets the rows Export library, Import library, How to save a clip and Version now; the rest comes in phase 9.
- **Tests:** TC-LEX-1, TC-LEX-2, TC-LEX-3, TC-LEX-4.
- **Done when:** all pass, TC-LEX-4 on the emulator.

### P4.11 Walk through and release smoke test
Traces: NFR-UX-1, NFR-SIZE-1
- **Files:** `app/src/androidTest/.../UiWalkTest.kt`, `scripts/smoke.py`, `.github/workflows/ci.yml`.
- **Tasks:** The walk opens every screen with sample data and saves pictures as `ui-screens`. `smoke.py` installs the minified x86_64 preview build, shares a link in flight mode and looks for "Saved". Later phases extend the walk.
- **Tests:** TC-UI-2, TC-REL-1, TC-PERF-1.
- **Done when:** `device` (which runs the smoke test) and `release-build` are green, and `ui-screens` has a picture of each screen built so far.

**Owner checks, phase 4**
- [ ] Install the preview app. Use it for real links for a few days.
- [ ] TC-LIVE-4: count taps in both apps; compare the first-run steps with what the apps show. This is also spike **SP-2**: share five Facebook links and note which don't get their real address.

---
## Phase 5: Engine
**Goal:** yt-dlp runs safely, keeps itself up to date, and gives details for both sites.
**Security:** own certificate list; signed updates; only resolved canonical links; two extractors only; engine errors never leave `YtDlpEngine`. **Privacy:** hosts listed in `config/allowed-hosts.txt`; no raw output in logs or CI. **Performance:** nothing of the engine starts on the main thread or at app start.

### P5.1 Commands, errors, sizes, redaction
Traces: FR-08, FR-09, FR-10, NFR-SEC-1, NFR-PRIV-1
- **Files:** `engine/YtDlpCommands.kt`, `YtDlpErrorMapper.kt`, `FormatSizes.kt`, `Redactor.kt`, `EngineDetails.kt` (reads the details JSON), `DownloadOutput.kt` (reads the lines of a download).
- **Tasks:** TRD §8.2 and §8.5. Pure Kotlin.
- **Tests:** TC-CMD-1, TC-CMD-2, TC-ERR-1, TC-SEC-2, TC-SEC-10.
- **Done when:** all pass, including all 33 error rows and 16 format rows.

### P5.2 Signature check
Traces: FR-19, NFR-SEC-1
- **Files:** `engine/ReleaseVerifier.kt` with the key as a constant, `docs/testing/fixtures/engine-releases/`; test: `fakes/TestSigner.kt`.
- **Tasks:** TRD §8.3, the paragraph on `ReleaseVerifier`, byte for byte. The key was taken from yt-dlp's `public.key` and its fingerprint compared. The sums files and signatures of four real releases are fixtures.
- **Tests:** TC-ENG-9.
- **Done when:** TC-ENG-9 passes, including a changed bit at each part of the packet.

### P5.3 Certificates
Traces: NFR-SEC-1
- **Files:** `engine/CaBundle.kt`, `app/src/main/assets/cacert.pem`, `config/cacert-date.txt`, `scripts/check_cacert.py`.
- **Tasks:** TRD §8.3, step 2.
- **Tests:** TC-SEC-7 (file part, JVM).
- **Done when:** the script passes on the shipped file and its `--self-test` finds the forbidden certificate.

### P5.4 Engine gate and wrapper
Traces: FR-05, NFR-REL-1, NFR-SEC-1
- **Files:** `engine/EngineGate.kt`, `engine/EngineProgram.kt`, `engine/YtDlpEngine.kt`, `AppContainer.kt`; test: `fakes/FakeVideoEngine.kt`, `fakes/FakeEngineProgram.kt`; `androidTest`: `engine/RealEngineTest.kt`.
- **Tasks:** TRD §7.5 for calls and cancelling, §8.3 `ensureReady`. Every exception becomes an `AppError`; `CancellationException` is rethrown.
- **Tests:** TC-ENG-10, TC-SEC-7, TC-CMD-3.
- **Done when:** the real engine prints its version on the emulator, and TC-CMD-3 passes without network.

### P5.5 Engine updater
Traces: FR-19, NFR-SEC-1, NFR-REL-1
- **Files:** `engine/EngineReleases.kt`, `engine/EngineUpdater.kt`; test: `fakes/FakeEngineUpdater.kt`, `fakes/FakeGitHub.kt`.
- **Tasks:** TRD §8.3 `update(force)`, in that order.
- **Tests:** TC-ENG-1, TC-ENG-2, TC-ENG-4, TC-ENG-6, TC-ENG-7, TC-ENG-8.
- **Done when:** all pass against the test server.

### P5.6 Details from the engine
Traces: FR-04, FR-05
- **Files:** `jobs/EngineDetailsStep.kt`, `jobs/DetailsWorker.kt`, `ui/clip/ClipScreen.kt`.
- **Tasks:** TRD §7.6 step 3 and `retryDetails()` with all its triggers.
- **Tests:** TC-META-1, TC-META-6, TC-META-7, TC-RES-4.
- **Done when:** all pass.

### P5.7 Unresolved links never reach the engine
Traces: FR-04, NFR-SEC-1
- **Files:** `engine/YtDlpEngine.kt`, `jobs/DetailsWorker.kt`.
- **Tasks:** The engine checks again that the address is one `LinkParser` made and is not a share link. It refuses with `UNKNOWN` otherwise.
- **Tests:** TC-SEC-8 (details part).
- **Done when:** the fake engine records no `/share/` or `fb.watch` address in any test.

### P5.8 Live spike SP-1
Traces: FR-08, FR-19
- **Files:** `.github/workflows/live-spike.yml`, `app/src/androidTest/.../LiveSpikeTest.kt` (runs only with an argument), `app/src/androidTest/assets/live-links.txt`, `config/allowed-hosts.txt`, `scripts/run_live_spike.sh`, `scripts/live_report.py`.
- **Tasks:** Started by hand. Updates the real engine, fetches details and downloads one small video per site, one of them a Short. Links: public clips under a Creative Commons licence or free of copyright (a government agency's), chosen by the preparer. Output: counts, error codes, sizes and host names only. Raw engine output stays on the emulator; `scripts/live_report.py` refuses any line of another form. Write results in the phase report, without links. If a site refuses the address, write "refused" and move the case to the owner.
- **Tests:** TC-LIVE-5.
- **Done when:** the workflow has run once on this branch and its outcome is in the report; `config/allowed-hosts.txt` equals TRD §4.

**Owner checks, phase 5**
- [ ] Install the preview app. Save three links from each site. Titles, pictures and lengths appear.
- [ ] If P5.8 was refused by a site: note whether it works from home.

---
## Phase 6: Downloads
**Goal:** video and audio on the phone, whatever happens in between.
**Security:** names made by `FileNames` only; immutable `PendingIntent`s. **Privacy:** a locked screen shows "Download in progress" (`notif_lockscreen`), never the title. **Performance:** no database write for progress; one download at a time; no second copy of a file.

### P6.1 Joiner, with the second half of SP-1
Traces: FR-08, FR-09, NFR-COMP-1
- **Files:** `files/MediaJoiner.kt`, `files/AndroidMediaJoiner.kt`, `scripts/make-samples.sh`, `app/src/androidTest/assets/sample-video.mp4`, `sample-audio.m4a`, `sample-whole.mp4`; test: `fakes/FakeMediaJoiner.kt`.
- **Tasks:** TRD §8.4. The script makes the samples with ffmpeg test pictures and tones; ffmpeg runs on the computer, never in the app. If writing into a gallery item fails, use the fallback in §8.4. If joining fails altogether: stop and ask.
- **Tests:** TC-ENG-5.
- **Done when:** TC-ENG-5 passes on API 36, API 29 and the 16 KB image.

### P6.2 Publisher
Traces: FR-08, FR-09
- **Files:** `files/MediaPublisher.kt`.
- **Tasks:** TRD §8.6, in that order. `output_uri` is stored before the first byte.
- **Tests:** TC-FILE-1, TC-FILE-3, TC-FILE-4, TC-CMD-4, TC-JOB-19.
- **Done when:** all pass.

### P6.3 Job runner
Traces: FR-10, FR-19
- **Files:** `jobs/JobRunner.kt`.
- **Tasks:** TRD §7.3, §7.4, §7.5, §7.7. Free space is checked as in §8.6. `requeueOutdated()` as in §7.4: only `FAILED` with `EXTRACTOR_OUTDATED`.
- **Tests:** TC-JOB-1, TC-JOB-2, TC-JOB-3, TC-JOB-4, TC-JOB-5, TC-JOB-6, TC-JOB-7, TC-JOB-16, TC-JOB-17, TC-JOB-18, TC-JOB-21, TC-ENG-3, TC-SEC-8.
- **Done when:** all pass, TC-JOB-18 on the emulator.

### P6.4 Workers and start-up recovery
Traces: FR-10, FR-18, NFR-REL-1
- **Files:** `jobs/DownloadQueue.kt`, `QueueWorks.kt`, `QueueWorker.kt`, `files/StartupRecovery.kt`, manifest.
- **Tasks:** TRD §7.1, §7.2, §7.8. The foreground type for WorkManager's service in the manifest.
- **Tests:** TC-JOB-8, TC-JOB-9, TC-JOB-10, TC-JOB-11, TC-JOB-14, TC-JOB-15, TC-JOB-20, TC-CLN-5, TC-SEC-4.
- **Done when:** all pass, TC-JOB-14 on API 29 and 36.

### P6.5 Notifications
Traces: FR-10
- **Files:** `jobs/QueueNotifier.kt`, `AndroidQueueNotifier.kt`, `DownloadNews.kt`.
- **Tasks:** `POST_NOTIFICATIONS` in the manifest and in `config/manifest-allowlist.json`. The channels and texts of the brief. Permission asked once, after the first job is queued. Open screen → snackbar instead of notification. No "needs you" for `EXTRACTOR_OUTDATED`.
- **Tests:** TC-JOB-13, TC-JOB-22.
- **Done when:** both pass.

### P6.6 Tiffin box live, quality sheet
Traces: FR-08, FR-09, FR-10
- **Files:** `ui/clip/ClipScreen.kt`, `ui/clip/QualitySheet.kt`, `core/Ready.kt`.
- **Tasks:** Brief S-03 and S-05. Set `Ready.DOWNLOADS` to `true`. First video per site opens S-05. Long press opens it later.
- **Tests:** TC-SEL-1, TC-UI-1, TC-A11Y-6.
- **Done when:** every state of the box has a picture on S-03, driven by the fake engine.

### P6.7 Downloads screen
Traces: FR-10, FR-19
- **Files:** `ui/downloads/DownloadsScreen.kt`, `DownloadsViewModel.kt`, `DownloadGroups.kt`.
- **Tasks:** Brief S-06. `downloadGroup` exactly as in TRD §7.9: a job waiting for an engine update is under **Next** with **Check now**. "Check now" calls `update(force = true)`.
- **Tests:** TC-JOB-22, TC-JOB-11, TC-UI-1, TC-UI-2.
- **Done when:** all pass and each row of the S-06 table has a picture.

**Owner checks, phase 6**
- [ ] Preview app: download a video, a reel and an audio file. Turn the phone's screen off meanwhile. Play them from the gallery.
- [ ] Switch Wi-Fi off in the middle; it waits and goes on.

---
## Phase 7: Watch and share
**Goal:** play offline and hand things on.
**Security:** FileProvider shows two folders only; read permission for one file at a time. **Privacy:** sharing sends only what the owner picked; Link comes first. **Performance:** no file is read on the main thread.

### P7.1 Open in the phone's player
Traces: FR-15, FR-24
- **Files:** `share/OpenFile.kt`, `watch/PlayFile.kt`.
- **Tasks:** TRD §9A.1. No player and no play controls in the app. Update `last_used_at`.
- **Tests:** TC-PLY-1, TC-PLY-2, TC-PLY-3, TC-PLY-4.
- **Done when:** all pass, TC-PLY-1 with a second test app on the emulator.

### P7.2 Play from library and clip
Traces: FR-15, FR-24
- **Files:** `ui/library/`, `ui/clip/`.
- **Tasks:** Picture tap plays a stored copy; Play button; "Opened in another app" on the Continue row.
- **Tests:** TC-LIB-5, TC-WCH-6.
- **Done when:** both pass with a stored copy.

### P7.3 Share out
Traces: FR-16
- **Files:** `share/ShareOut.kt`, `ui/shareout/ShareSheet.kt`, `app/src/main/res/xml/file_paths.xml`, manifest.
- **Tasks:** TRD §10 and brief S-11. Link first. Sizes for files. Hint above `LARGE_VIDEO_BYTES` (100 MB, an unverified placeholder). Text appears with `Ready.TEXT`.
- **Tests:** TC-SHR-1, TC-SHR-2, TC-SHR-4, TC-SEC-4.
- **Done when:** all pass, TC-SHR-1 with a second test app on the emulator.

### P7.4 Get it, then share
Traces: FR-16, FR-10
- **Files:** `ui/shareout/ShareViewModel.kt`, `jobs/AndroidQueueNotifier.kt`.
- **Tasks:** `then_share` on the job; snackbar or notification with Share when it is done. At the end, when Play and Share both work, set `Ready.WATCH_AND_SHARE` to `true`.
- **Tests:** TC-SHR-5.
- **Done when:** it passes for app open, app closed and process killed.

**Owner checks, phase 7**
- [ ] TC-LIVE-3: send a link and a video to WhatsApp and Facebook. Find the size at which WhatsApp refuses a video, and note it.

---
## Phase 8: Transcripts
**Goal:** the words of a clip, and finding clips by them.
**Security:** the Groq key is sealed with the Keystore and sent only in the header. **Privacy:** nothing is sent before **Agree and get text**, except the key check after Paste; sound is always called `audio.m4a`; the temporary sound file is deleted at once. **Performance:** long texts in a lazy list; parsing off the main thread.

### P8.1 Caption parser
Traces: FR-11
- **Files:** `transcript/CaptionParser.kt`.
- **Tasks:** TRD §9.2.
- **Tests:** TC-CAP-1, TC-CAP-2.
- **Done when:** all caption fixtures give exactly their expected files.

### P8.2 Exporter and importer
Traces: FR-14, FR-22
- **Files:** `transcript/TranscriptExporter.kt`, `TranscriptImporter.kt`.
- **Tasks:** TRD §9.4 and §9.5.
- **Tests:** TC-EXP-1, TC-IMP-1.
- **Done when:** both pass, round trip included.

### P8.3 Captions through the engine
Traces: FR-11, FR-10
- **Files:** `transcript/TranscriptJob.kt`, `jobs/JobRunner.kt`.
- **Tasks:** TRD §9.1, first half; passes in the order of §8.2.
- **Tests:** TC-CAP-3, TC-JOB-20.
- **Done when:** both pass.

### P8.4 Key store
Traces: FR-12, NFR-PRIV-1
- **Files:** `transcript/ServiceKeyStore.kt`, `KeyCipher.kt`, `KeystoreCipher.kt`; test: `fakes/FakeCipher.kt`.
- **Tasks:** TRD DATA-8 and §9.3. A key that can't be opened counts as not set.
- **Tests:** TC-TRN-7.
- **Done when:** it passes on the emulator and searches the app's files for the plain key.

### P8.5 Groq service
Traces: FR-12, NFR-PRIV-1
- **Files:** `transcript/GroqTranscriptService.kt`, `transcript/TranscriptJob.kt`, `scripts/groq_try.py`; test: `fakes/FakeTranscriptService.kt`.
- **Tasks:** TRD §9.3. `groq_try.py` is spike SP-3, for the owner's computer only: it asks for the key without showing it, keeps nothing, and prints the number of lines and the language.
- **Tests:** TC-TRN-1, TC-TRN-2, TC-TRN-3, TC-TRN-4, TC-TRN-5, TC-TRN-6, TC-JOB-3.
- **Done when:** all pass against the test server; no test uses a real key.

### P8.6 Text help sheet
Traces: FR-12, FR-22
- **Files:** `ui/transcript/TextHelpSheet.kt`, `ServiceViewModel.kt`, `ui/transcript/AddTextSheet.kt`.
- **Tasks:** Brief S-12: steps A and B, consent text directly above **Agree and get text**, "Finish setup". The key is stored and the consent recorded by that one tap. Paste and pick a file. Check both Groq addresses.
- **Tests:** TC-TRN-8, TC-TRN-2, TC-IMP-2, TC-IMP-3.
- **Done when:** all pass and each row of the step B table has a picture.

### P8.7 Reader
Traces: FR-13, FR-14
- **Files:** `ui/transcript/TranscriptScreen.kt`, `TranscriptLines.kt`, `TranscriptViewModel.kt`, `ui/components/MarkedText.kt`, `share/ShareOut.kt`, `core/Ready.kt`.
- **Tasks:** Brief S-04. Share text; over 50,000 characters as a file. Set `Ready.TEXT` to `true`.
- **Tests:** TC-RDR-1, TC-RDR-2, TC-SHR-3, TC-UI-1.
- **Done when:** all pass.

### P8.8 Search
Traces: FR-17
- **Files:** `ui/search/SearchScreen.kt`, `SearchViewModel.kt`, `transcript/Highlights.kt`.
- **Tasks:** Brief S-08. Results say where the words were found and open at that line.
- **Tests:** TC-SRCH-1, TC-SRCH-2, TC-SRCH-3, TC-UI-1, TC-UI-2.
- **Done when:** all pass through the screen, not only the repository.

**Owner checks, phase 8**
- [ ] SP-3: run `scripts/groq_try.py` at home with one clip in each language you use. Note the quality in `status.md`, never the key.
- [ ] TC-LIVE-2.

---
## Phase 9: Storage and settings
**Goal:** the app keeps itself small, and everything can be changed or removed.
**Security:** clean-up decides in one pure function. **Privacy:** Delete everything leaves nothing. **Performance:** clean-up runs once a day in the background, never at start.

### P9.1 Clean-up policy and worker
Traces: FR-23
- **Files:** `files/CleanupPolicy.kt`, `files/Cleanup.kt`, `data/MediaRepository.kt`, `data/DeletedClips.kt`.
- **Tasks:** TRD §9B. Once a day as unique work.
- **Tests:** TC-CLN-1, TC-CLN-3, TC-CLN-4, TC-CLN-6.
- **Done when:** all pass.

### P9.2 Storage screen and Protect
Traces: FR-23
- **Files:** `ui/storage/StorageScreen.kt`, `StorageViewModel.kt`, `ui/clip/ClipScreen.kt`, `ui/library/LibraryScreen.kt`, `core/Ready.kt`.
- **Tasks:** Brief S-14, the Protect switch on S-03, the one-time offer on S-01, "Free up space" from errors. Set `Ready.STORAGE` to `true`.
- **Tests:** TC-CLN-2, TC-CLN-7, TC-CLN-8, TC-SET-3, TC-UI-1.
- **Done when:** all pass.

### P9.3 Settings screen
Traces: FR-19, FR-20
- **Files:** `ui/settings/SettingsScreen.kt`, `SettingsViewModel.kt`.
- **Tasks:** Brief S-09, all groups. Changing "Video and audio only on Wi-Fi" calls `schedule()`. `smoke.py` now also reads the engine version here.
- **Tests:** TC-SET-1, TC-SET-5, TC-REL-1, TC-JOB-21.
- **Done when:** all pass.

### P9.4 Delete everything
Traces: FR-20, NFR-PRIV-1
- **Files:** `files/AppWiper.kt`, `ui/settings/DeleteEverythingDialog.kt`.
- **Tasks:** TRD §11.2 in that order; `dlg_wipe_rest_*` when files remain. The emulator test does all but the last call: Android's clearing of the storage ends the process, and a test in it. `smoke.py` looks at that on the installed app.
- **Tests:** TC-SET-4.
- **Done when:** it passes on the emulator.

### P9.5 Licences and about
Traces: FR-20, NFR-LIC-1
- **Files:** `config/licences.json`, `scripts/licences.py`, `ui/settings/LicencesScreen.kt`, `app/src/main/assets/licences/`, `docs/legal/licences.md`.
- **Tasks:** Every shipped part with its licence text. List the libraries inside the Python bundle one by one. `checkLicences` compares the list with what the release build contains and fails on a part without an entry. Source code link and commit of this build. Delete `core/Ready.kt`.
- **Tests:** TC-SET-6, TC-UI-2.
- **Done when:** both pass, and `Ready.` is found nowhere in the code.

**Owner checks, phase 9**
- [ ] Preview app: protect one clip, switch on removal after 7 days, look again after a week.

---
## Phase 10: Hardening
**Goal:** proof that it is ready, and a rehearsed release. **Nothing is released.**
**Security:** full review against TRD §11. **Privacy:** the hosts the app asks for recorded and compared. **Performance:** all budgets of TRD §13 measured.

### P10.1 Accessibility, landscape and large text
Traces: NFR-A11Y-1, NFR-L10N-1, NFR-UX-1
- **Files:** any screen with a fault; screenshots.
- **Tasks:** Go through brief §10 and §11 for every screen at 130 % and 200 %, in landscape, right-to-left, without animations. Take `UnusedResources` out of the disabled lint checks and remove texts nobody uses.
- **Tests:** TC-A11Y-2, TC-A11Y-3, TC-A11Y-5, TC-A11Y-6, TC-UI-1, TC-UI-2, TC-UI-4.
- **Done when:** the full picture set of TC-UI-1 exists for every screen S-01 to S-14.

### P10.2 Speed
Traces: NFR-PERF-1
- **Files:** `scripts/perf.py`.
- **Tasks:** 1,000 invented clips with transcripts, imported into the minified app. Measure and fix what misses a budget. Without a fix: write it in the report, don't add a module.
- **Tests:** TC-PERF-1, TC-PERF-2, TC-PERF-3.
- **Done when:** the numbers are in the report and the emulator run shows no more than 5 % slow frames, or a reason why the emulator can't.

### P10.3 Network and log capture
Traces: NFR-PRIV-1
- **Files:** `scripts/smoke.py`, `scripts/check_hosts.py`.
- **Tasks:** The minified app runs on an emulator that lets it ask for names and blocks every other packet, so no site is contacted. The script compares the names with `config/allowed-hosts.txt`. It shows the first host of every action, not where yt-dlp goes after an answer. The system log of the same run must hold no link and no text.
- **Tests:** TC-SEC-5, TC-SEC-6.
- **Done when:** both pass in `device-extra` on the Android 10 image, which has no other apps that talk.

### P10.4 Security review
Traces: NFR-SEC-1, NFR-SEC-2
- **Files:** `docs/testing/reports/phase-10-security.md`, and fixes.
- **Tasks:** A strong model that wrote none of the code checks every rule of TRD §11 and every SEC ruling in `critique-review.md` against the code. Each gets a file and line, or a fault. New certificate list if it is over 90 days old.
- **Tests:** TC-SEC-3, TC-SEC-4, TC-SEC-7, TC-SEC-9, TC-CI-2, TC-CI-3.
- **Done when:** no open fault of level High or above.

### P10.5 Update over an older version
Traces: NFR-REL-1
- **Files:** `scripts/upgrade_test.py`, `.github/workflows/device-extra.yml`.
- **Tasks:** Build the preview app of the last commit on main and of this branch. Install the first, add data, install the second over it, read the data.
- **Tests:** TC-REL-2, TC-MIG-1.
- **Done when:** the script is green in `device-extra`.

### P10.6 Release workflow and rehearsal
Traces: NFR-SEC-2, NFR-LIC-1
- **Files:** `.github/workflows/release.yml`, `docs/release/release-plan.md`, `scripts/rehearse_release.sh`.
- **Tasks:** Write the workflow as in TRD §12.3 and release plan §8. Rehearse **without a tag**: the script builds the unsigned release APK, signs it with a throwaway key made in a temporary folder, verifies it, installs it on an emulator, and deletes the key. With `--key <file>` it signs with an existing key and asks for the password. The workflow itself doesn't run.
- **Tests:** TC-REL-1, TC-REL-3.
- **Done when:** the rehearsal script ends without error, `check_workflows.py` accepts `release.yml`, and the repository has no tag.

**Owner checks, phase 10**
- [ ] TC-A11Y-4 with TalkBack.
- [ ] TC-PERF-1, TC-PERF-2 and TC-PERF-3 on the phone.
- [ ] TC-LIVE-1.
- [ ] Decide whether to release. If yes: release plan §7, then TC-REL-4.

---
## 4. Open spikes
| ID | Question | Step |
|---|---|---|
| SP-1 | Do real downloads work, and does joining work, also on 16 KB pages? | P5.8, P6.1 |
| SP-2 | What do Facebook share links answer from a home connection? Which words do both apps use for sharing? | Owner check, phase 4 |
| SP-3 | How good is Groq in the owner's languages? | P8.5, owner check |
