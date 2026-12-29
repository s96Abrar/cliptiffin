# Phase 4 build sheet: Save and library

Branch `phase-4-library`, from a base that holds phases 1, 2 and 3. Read `CLAUDE.md`, then this file. Look, words and rules are in the brief (S-01, S-02, S-03, S-10, S-13), TRD §6.3 to §6.5, §7.6, §9A, §9C, §10; this sheet doesn't repeat them.

**The code of this phase is already written**, tests included. You apply it, record the pictures, fill the gaps in §4, and get the emulator green. Don't rewrite what works.

| | |
|---|---|
| **Proven** on the finished phase 3 | `./gradlew check` green: lint, all JVM tests, pictures, coverage, forbidden patterns. The merged release manifest matches the allow-list. The minified preview APK builds. Emulator tests compile |
| **Not proven** | Every emulator test, `scripts/smoke.py`, the file picker, the back gesture under a finger, blur and picture movement on a real phone, any time measurement, anything against a live site, the picture addresses `hq720.jpg` and `mqdefault.jpg` |

`M` = `app/src/main/java/app/cliptiffin`, `T` = `app/src/test/java/app/cliptiffin`, `A` = `app/src/androidTest/java/app/cliptiffin`.

## 1. Put it together (once, before P4.1)
1. The new files under `app/src` and `scripts/smoke.py` are in this branch. Two of them **replace** phase 2 stubs of the same name: `M/ui/library/LibraryScreen.kt` and `M/ui/settings/SettingsScreen.kt`. In a merge conflict there, take the phase 4 file whole.
2. Every other change to a file of phase 1, 2 or 3 is in `docs/phases/phase-4-edits.patch`:
   ```bash
   git apply --check docs/phases/phase-4-edits.patch && git apply docs/phases/phase-4-edits.patch
   ```
   If a part doesn't fit because that file changed since, use `git apply --reject`, make that edit by hand and delete the `.rej` file. The patch shows the exact lines.
3. The first screens replace the invented ones, so remove their pictures (their tests are gone from `SampleScreensTest` through the patch; `Phase4PicturesTest` shows the real screens instead):
   ```bash
   git rm app/src/test/snapshots/sample-library*.png app/src/test/snapshots/sample-watching*.png app/src/test/snapshots/sample-dialog.png
   ```
4. `./gradlew :app:recordRoborazziDebug`, then **look at every changed picture**. Expected: new `library*`, `clip*`, `save-*`, `first-run*`, `filter-sheet*`, `rename-sheet*`, `delete-dialog*`, `settings*`; changed `shell-library*`, `shell-landscape*`, `shell-settings*`, and `component-rows*` (a clip without a title now also shows when it was saved: "Facebook reel, Thu 12:00 AM"). Any other changed picture that looks the same: `git checkout` it. One that looks different: stop and find out why.
5. `./gradlew check` must be green. Then commit in the order of §3.

The files need each other, so a commit in the middle doesn't build alone. That is accepted for this phase only; the last commit must be green. The patch file is removed in the P4.11 commit.

### What the patch changes
| File | Change | Why |
|---|---|---|
| `AndroidManifest.xml` | `<queries>`; `ShareReceiverActivity` (exported, only `SEND` `text/plain`), `SaveCopiedActivity` (not exported), shortcuts; `enableOnBackInvokedCallback` | P4.1, P4.6, P4.7 |
| `AppContainer.kt` | Section "Phase 4"; `ClipRepository` gets the real details scheduler | all |
| `MainActivity.kt` | Shows `ClipTiffinRoot`; `openingClip()` and `onNewIntent` for **Open** on the save sheet | P4.1 |
| `core/Ready.kt` | `ENGINE = false`; phase 5 turns it on | P4.3, P4.6 |
| `ClipTiffinDatabase.kt` | `transfer(): TransferDao`; no schema change | P4.10 |
| `ui/nav/Routes.kt`, `AppNav.kt` | `Sheet.Rename`; a bar that stands in while selecting; messages also on pushed screens | P4.5, P4.6, P4.8 |
| `ui/nav/SharedPicture.kt` | No shape any more: a clip given to the transition ran a frame late and cut the moving picture | P4.6 |
| `ClipPicture.kt`, `ClipRowItem.kt`, `ContinueCard.kt` | Picture fades in when it arrives; it moves into the clip screen | P4.4, P4.6 |
| `Texts.kt`, `Spacing.kt` | Name of a clip without a title; height of the bar | P4.4, P4.5 |
| Tests, `manifest-allowlist.json`, `min-device-tests.txt` (11), `run_device_tests.sh` | Follow the above | P4.1, P4.11 |

## 2. Rules that are easy to break here
- `NoRealWork` (`@get:Rule(order = 0)`) in every test that starts an activity. Without it a JVM test would ask a live site. On the emulator `CleanApp` does the same.
- Writing goes through `appScope`, not `viewModelScope`: the save sheet can be gone a moment after the tap.
- "Saved" is not a text of its own but the start of a content description: `Saved. <title>`. Tests look for that.
- `SaveCopiedActivity` reads the clipboard only once its window has focus. Robolectric gives none, so the test calls `onWindowFocusChanged(true)`.
- `sharedPicture(id)` stands **before** the modifier that rounds the corners.
- `shortcuts.xml` exists once per build type, because `targetPackage` can't use a placeholder. A changed application id has to be changed there too.
- `Ready.*` stays false. Never change a constant to test something.

## 3. Steps
Each row is one commit. "Prove" runs with `./gradlew :app:testDebugUnitTest --tests '…'`.

| Commit | Files | Prove with | Cases |
|---|---|---|---|
| `P4.1: Share receiver and save sheet` | the whole patch; `M/share/SaveActivity.kt`, `M/ui/save/SaveViewModel.kt`, `SaveSheet.kt`, `M/ui/ViewModels.kt`, `M/ui/ClipTiffinRoot.kt`, `M/data/MovedClips.kt`, `themes_save.xml`, `ic_shortcut_paste.xml`, the three `shortcuts.xml`; `T/testing/*`, `T/ui/save/*`, `T/share/SaveFlowTest.kt` | `*SaveViewModelTest`, `*SaveSheetTest`, `*SaveFlowTest` | TC-SAVE-1, 4, 5, 8, 11; TC-REN-1; TC-WCH-4; TC-SEC-3 |
| `P4.2: Add a link` | `M/ui/save/AddLinkSheet.kt` | `*SaveSheetTest` | TC-SAVE-6, 7 |
| `P4.3: Details, pictures, worker` | `M/link/OEmbedClient.kt`, `M/files/Thumbnails.kt`, `M/jobs/DetailsRunner.kt`, `DetailsWorker.kt` and their tests; gap **G1** | `*OEmbedClientTest`, `*ThumbnailsTest`, `*DetailsRunnerTest`, `*WorkDetailsSchedulerTest` | TC-META-1 to 4; TC-RES-3 |
| `P4.4: Library screen` | `M/ui/library/LibraryViewModel.kt`, `RowTexts.kt`, `LibraryScreen.kt`, `ShowAndSortSheet.kt` and tests; `T/ui/Phase4PicturesTest.kt`, all pictures | `*LibraryViewModelTest`, `*LibraryScreenTest`; `verifyRoborazziDebug` | TC-LIB-1 to 5; TC-WCH-6; TC-A11Y-2, 6; TC-UI-1 |
| `P4.5: Several clips` | `M/ui/library/SelectionBar.kt` | `*LibraryViewModelTest`, `*AppNavTest` | TC-SEL-1, 2 |
| `P4.6: Clip screen` | `M/ui/clip/*` and tests | `*ClipViewModelTest`, `*ClipScreenTest` | TC-REN-1, 2; TC-UI-1 |
| `P4.7: Open outside, Finished card` | `M/share/OpenOutside.kt`, `M/watch/FinishedPrompt.kt` and tests | `*OpenOutsideTest`, `*FinishedPromptTest` | TC-OPEN-1, 2; TC-WCH-2, 3, 5 |
| `P4.8: Delete with Undo` | `M/data/DeletedClips.kt`, `M/ui/components/UndoHost.kt` and tests | `*DeletedClipsTest`, `*UndoHostTest` | TC-DEL-1, 5 |
| `P4.9: First run` | `M/ui/firstrun/FirstRunScreen.kt` and test | `*FirstRunScreenTest`, `*SaveFlowTest` | TC-FST-1, 2 |
| `P4.10: Export and import` | `M/data/LibraryTransfer.kt`, `M/data/db/TransferDao.kt`, `M/ui/settings/*` and tests | `*LibraryTransferTest`, `*SettingsViewModelTest` | TC-LEX-1 to 3 |
| `P4.11: Walk and smoke test` | `A/ShareFlowTest.kt`, `A/UiWalkTest.kt`, `A/testing/Phone.kt`, `scripts/smoke.py`; remove the patch file | `device` job | TC-UI-2, TC-LEX-4, TC-REL-1, TC-PERF-1, TC-SEC-3, TC-SAVE-11 |

## 4. Gaps: your work
**G1. `T/jobs/WorkDetailsSchedulerTest.kt`** (Robolectric, rule `NoRealWork`). Build `WorkDetailsScheduler({ WorkManager.getInstance(context) }, CoroutineScope(Dispatchers.Unconfined))`; read work with `getWorkInfosForUniqueWork(name).get()`.
- `schedule()` → one entry named `details`, state `ENQUEUED`, `constraints.requiredNetworkType == CONNECTED`, `initialDelayMillis == 0`.
- `schedule()` twice → two entries, the second `BLOCKED` (appended, nothing lost).
- `scheduleAgain()` twice → exactly one entry named `details-again` that isn't finished, `initialDelayMillis == 60_000`; `details` stays empty.

**G2. Emulator tests: written and compiled, never run.** Expect small repairs in timing and in how a node is found. Never loosen what is asserted. Likely places:
- `UiWalkTest` turns accessibility checks on. A finding is a real fault of the screen: fix the screen, or stop and ask when the brief demands it that way. Never switch the check off.
- `TC_LEX_4`: the picker's **Save** button and the exported file are looked up by text in the system's file app. If they differ on the image, change only `tapInOtherApp(...)`'s condition. Save the picker's screen with `savePhoneScreenshot` to see it.
- `TC_SEC_3`: `Unknown` lives in the test APK, so the app can't read it. The app must say "No link in that share" and stay open.
- `goBack()` uses the system's Back, so an open keyboard swallows the first one.

**G3. `scripts/smoke.py`: never run.** Order: flight mode, install, share a link into the minified app, wait for `Saved…`, start the app, leave the first run, open Settings, find `Version `, look for a crash. It runs in the `device` job, not in `release-build`, to save a second emulator. The test plan also wants the engine's version: phase 5 adds that line.

**G4. Look at `ui-screens`** from the `device` job, all of it, next to `docs/design/mockups.png`: `share-1` to `share-5`, `walk-01` to `walk-11`, `minified-1`, `minified-2`. Also read `perf-share.txt`. Report what looks weaker; fix only what departs from the brief.

**G5. Known polish, not proven, only if time is left.** On opening a clip, the length chip is at its final place while the picture still travels. Give it the same fade as the screen's text. Record frames in a throw-away test; don't commit it.

## 5. Security, privacy, performance
| Point | Where | Tested by |
|---|---|---|
| Share activity reads only `EXTRA_TEXT` and `EXTRA_SUBJECT`, 10,000 characters each; a foreign object among the extras can't crash it | `SaveActivity.kt` | TC-SEC-3, JVM and emulator |
| Any app can start `MainActivity`: a number at most shows one of the owner's own clips | `MainActivity.kt` | review; opening a right number: `SaveFlowTest` |
| No request before the first save; clipboard only after a tap on Paste or the shortcut | `ClipTiffinRoot`, `AddLinkSheet` | TC-SEC-3, TC-SAVE-7, TC-SAVE-11 |
| Pictures: HTTPS, named hosts, no redirect elsewhere, 5 MB, decoded small | `Thumbnails.kt` | `ThumbnailsTest` |
| Import file is hostile: checked whole before anything is written; limits are the constants at the end of the file | `LibraryTransfer.kt` | TC-LEX-2, 3 |
| Worker catches its exceptions, so WorkManager logs no link | `DetailsWorker.kt` | review |
| Saving shows its result before details are asked for; no disk or database work on the main thread | `SaveViewModel`, `appScope` | TC-PERF-1; an emulator's time is reported, never judged |

## 6. Decisions the documents didn't settle
- A save that fails for a reason of its own is `Rejected(UNKNOWN)` and reads "couldn't save", not "no link".
- **Copy link** gives the canonical address. **More** in the selection bar reuses `share_more`.
- A Watched clip that is opened again never brings the Finished card.
- `SettingsViewModel` holds only the library file's state until phase 9.
- Changed in the TRD: §3.5, §6.4, §7.6, §9A, §9C, §12.2. In the plan: file names of P4.1, place of the smoke test.

## 7. Stop and ask when
The patch doesn't fit in more than two files, a test of phase 2 or 3 fails, a fixture seems wrong, or an emulator test fails three times.

## 8. Owner checks (never ticked by an agent)
- [ ] Install the preview app. Use it for real links for a few days.
- [ ] Share → "Saved" feels immediate, also when the app wasn't running (TC-PERF-1 on the phone).
- [ ] Drag the back gesture slowly on a clip: the picture follows into its row.
- [ ] A YouTube clip gets its title and picture within seconds.
- [ ] TC-LIVE-4: count taps in both apps; compare the first-run steps with what the apps show. This is also spike **SP-2**: share five Facebook links and note which don't get their real address.
