# Phase 6 build sheet: Downloads

Branch `phase-6-downloads`. Needs phases 1 to 5. Read `CLAUDE.md`, then this file step by step. Rules are in TRD §7 and §8.6, looks in the brief (S-03, S-05, S-06, §3.1, §7); this sheet doesn't repeat them.

`M` = `app/src/main/java/app/cliptiffin`, `T` = `app/src/test/java/app/cliptiffin`, `A` = `app/src/androidTest/java/app/cliptiffin`.

## 0. Before the first step

**P6.1 to P6.5 are finished, wired in and tested. Don't rewrite them.** Your work is P6.6 to P6.9: the screens.

| Finished | Files |
|---|---|
| Joining, publishing, tidying up | `M/files/`: `MediaJoiner`, `AndroidMediaJoiner`, `MediaPublisher`, `StartupRecovery`, `WorkDirs` |
| Queue | `M/jobs/`: `JobRunner`, `DownloadQueue`, `QueueWorks`, `QueueWorker`, `SlowJobs`; queries in `JobDao` |
| Notifications | `M/jobs/`: `QueueNotifier`, `AndroidQueueNotifier` (with `CancelDownloadReceiver`), `DownloadNews`; `ic_notification.xml` |
| Downloads screen, logic only | `M/ui/downloads/`: `DownloadGroups`, `DownloadsViewModel` |
| Wiring | `AppContainer`, `ClipTiffinRoot` (`isInFront`, tap on a notification), manifest, allow-list |
| Tests | `T/jobs/`: `JobRunnerTest`, `DownloadQueueTest`, `WorkManagerQueueTest`, `QueueWorkerTest`, `AndroidQueueNotifierTest`; `T/files/StartupRecoveryTest`, `T/ui/downloads/DownloadsViewModelTest`; `T/testing/QueueRig` |
| Emulator | `A/files/MediaJoinerTest` (5), `A/jobs/RealQueueTest` (2), samples from `scripts/make-samples.sh`; `config/min-device-tests.txt` is 23 |

**Not proven, so look closely:** nothing ran on an emulator. Joining, the gallery, the foreground service and the notification are only compiled. If `MediaJoinerTest` fails into the gallery item only, use the fallback of TRD §8.4. If joining fails altogether: stop and report.

**Traps**
- No test and no CI job may download anything from a site. Use `FakeVideoEngine`.
- `CancellationException` is an `IllegalStateException`. Catch and rethrow it first.
- Percent is only in `JobRunner.progress`. Never put it into a `UiState` or the database; read it inside the lambda that draws.
- Everything the owner starts runs in `appScope`, not in `viewModelScope`.
- Never log or show an exception's text. The only engine words are in `JobRunner.details`, and only "Copy details" uses them.
- `WaitingFor` is in `TiffinBox.kt`; use that one.
- All texts exist in `strings.xml`. No new text, no new library.
- **Don't change:** the order of steps in `MediaPublisher`, `JobRunner.end`, `DownloadQueue.work` and `StartupRecovery`; `EngineUpdater`; any `WHERE state = …` in `JobDao`.

## P6.1 to P6.5: run and read
Prove: `./gradlew :app:testDebugUnitTest --tests '*JobRunnerTest' --tests '*DownloadQueueTest' --tests '*WorkManagerQueueTest' --tests '*QueueWorkerTest' --tests '*AndroidQueueNotifierTest' --tests '*StartupRecoveryTest' --tests '*DownloadsViewModelTest' :app:assembleDebugAndroidTest`

| Step | Shown by |
|---|---|
| P6.1 | TC-ENG-5 (emulator) |
| P6.2 | TC-FILE-1 (emulator), TC-FILE-3, TC-FILE-4, TC-JOB-19 |
| P6.3 | TC-JOB-1 to 7, 15, 16, 17, 21, TC-ENG-3, TC-SEC-8; TC-JOB-18 from phase 5 |
| P6.4 | TC-JOB-8 to 11, 20; TC-JOB-14 and TC-CLN-5 (emulator); `checkManifest` |
| P6.5 | TC-JOB-10, TC-JOB-13 (first half) |

## P6.6 The clip's box
Files: `M/ui/clip/ClipViewModel.kt`, `ClipScreen.kt`, `M/ui/ClipTiffinRoot.kt`, `M/AppContainer.kt`, `T/testing/Rig.kt`, `T/ui/clip/ClipViewModelTest.kt`.

1. `ClipViewModel` gets `media: MediaRepository`, `jobs: JobRepository`, `settings: SettingsRepository`, `val progress: StateFlow<Map<Long, EngineProgress>>`, `val details: StateFlow<Map<Long, String>>`. `AppContainer.clipViewModel` and `Rig.clipPage` pass them (`Rig`: a `MutableStateFlow(emptyMap())` each).
2. `ClipUiState.Ready` gets three more fields:
   - `jobs: Map<JobType, DownloadItem>`: from `jobs.observe()`, this clip only.
   - `waiting: Map<JobType, WaitingFor>`: `waitingFor(item, net, saved.wifiOnly)` where it isn't null.
   - `quality: VideoQuality?`: `saved.qualityYouTube` or `qualityFacebook`.

   Fill `slow` with "one of this clip's job ids is in `progress.slowJobs()`" and `showSlotHint` with `!saved.slotHintDone`. `combine` takes five flows; combine the settings, network and slow ones first.
3. Actions, all in `appScope`:

| Function | Does |
|---|---|
| `get(type, onAskQuality)` | Video and `quality == null` → `onAskQuality()`. Else `jobs.enqueue(id, type, quality)` (quality for video only). Always set `slotHintDone = true` |
| `getVideo(quality, remember)` | From S-05. `remember` → save it for this site. A running or waiting video job → `jobs.cancel` it **first**, or `enqueue` changes nothing. Then `enqueue` |
| `cancel(jobId)`, `useMobileData(jobId)`, `tryAgain(jobId)` | As in `DownloadsViewModel`, Undo included |
| `protect(on)` | `media.setProtected` for video and audio, those that exist |
| `removeFile(kind)` | `media.remove(listOf(file.id))`, `deleted.removeAfter(messages.undoMs)`, then `showUndo(Words.text(R.string.snack_removed, size)) { media.undoRemove(…) }`. Size: a `(Long) -> String` parameter, as `fileSize` in `ClipTiffinRoot` makes it |

4. `ClipScreen`, where the comment "Phase 6" is, inside `if (Ready.DOWNLOADS)`:
   - Heading `clip_put_here`, or `clip_on_phone` when something is stored. `clip_box_hint` under it while `showSlotHint`.
   - `TiffinBox` with Video and Audio; Text joins with `Ready.TEXT`. `unavailable` = the clip's `metaError` is in `SHOWN_ERRORS` and `metaState` is `FAILED`. `retryAt` = `clockTime(error.retryAtMs)`, a small helper with `DateFormat.getTimeFormat(context)`.
   - `progress = { type -> model.progress.value… }`: hand in a `State` and read it **inside** the lambda.
   - `clip_slow` with the site's name while `slow`.
   - `GroupSwitch` `clip_protect` when video or audio is stored; on only when all stored files are protected.
5. Taps, exactly as the table in brief §3.1. `menu` of `TiffinBox` holds one `DropdownMenu` with `MenuLine`s: waiting → Use mobile data (only `WIFI`), Cancel; working → Change quality (video), Cancel; stored → Remove file. A tap on a **stored** box opens that menu too until phase 7 brings Play. Until then the box must not say "Play": show and read `slot_play` only when `Ready.WATCH_AND_SHARE` is `true`. Long press on an empty Video box opens S-05.
6. A failed box: one `Notice` below the Watch button with `errorTitle`, `errorBody` and the actions of `texts()`. The details' notice comes first; never two. `CHOOSE_QUALITY` → S-05. `TRY_AGAIN` and `TRY_NOW` → `tryAgain`, disabled until `retryAtMs`. `CHECK_NOW` → as `DownloadsViewModel.checkNow`. `COPY_DETAILS` only if `details` has the job; then `snack_details_copied`. `FREE_UP_SPACE` is left out until phase 9. For `EXTRACTOR_OUTDATED` use `err_outdated_auto_off` when updates are off.
7. Clip menu: "Remove video, 188 MB" and "Remove audio, …" for what is stored.
8. `M/core/Ready.kt`: `DOWNLOADS = true`. In `T/ContractsTest.kt`, `TC-CON-1`: the first value becomes `true`, the others stay `false`.

| Test in `ClipViewModelTest` | Expect |
|---|---|
| `TC-JOB-12` five quick calls of `get(AUDIO)` | One job |
| `get(VIDEO)` without a saved quality | `onAskQuality` called, no job |
| `getVideo(P480, remember = true)` while a 720p job waits | One job, `P480`; `qualityYouTube` saved |
| `removeFile`, then Undo | Gone from the state, then back; the file is still there |
| `protect(true)` with two files | Both protected |
| Failed with `RATE_LIMITED` | `jobs[VIDEO].error.retryAtMs` is there |

Prove: `./gradlew :app:testDebugUnitTest --tests '*ClipViewModelTest' --tests '*ContractsTest' --tests '*TiffinBoxTest' --tests '*EngineAtStartTest'`

## P6.7 Quality sheet
Files: `M/ui/clip/QualitySheet.kt`, `ClipTiffinRoot.kt` (`Sheet.Quality` exists), `T/ui/clip/QualitySheetTest.kt`.

`QualityBody(platform, sizes, chosen, onGet: (VideoQuality, Boolean) -> Unit)` inside `ClipSheet`, built like `RenameSheet`.
- YouTube: `quality_best`, `quality_720`, `quality_480`, `quality_saver`. Facebook: `BEST` = `quality_better`, `DATA_SAVER` = `quality_smaller`.
- `RadioRow` with support `quality_about` and the size, if known. When `sizes` isn't empty, leave out what isn't in it.
- Chosen at first: `Settings.qualityFor(platform)`; if that is left out, the first row.
- `GroupSwitch` `quality_remember`, on. `InkButton` `action_get_video`.
- The sheet closes, then `getVideo`. It uses the clip page's ViewModel functions through a second `ClipViewModel` owned by the sheet (`rememberViewModelStoreOwner`, as `Sheet.AddLink` does).

Tests (TC-SEL-1 and): sizes known → only those rows; none known → all, no sizes; Facebook → two rows; switch off → `remember = false`.

## P6.8 Downloads screen, permission, progress in the library
Files: `M/ui/downloads/DownloadsScreen.kt`, `ClipTiffinRoot.kt`, `M/ui/library/LibraryScreen.kt`, tests `T/ui/downloads/DownloadsScreenTest.kt`.

1. `DownloadsScreen(state, progress, details, checking, mayNotify, actions, padding)`. Groups come ready from `DownloadsViewModel.state`; `groups == null` draws nothing, an empty list draws the `EmptyState` that is there.

| Group | Status line | Extra |
|---|---|---|
| Now | `dl_line_working` (kind, percent), or `slot_starting`, `slot_finishing` | `ClipProgress`; `clip_slow` when `isSlow` |
| Next | `dl_waiting_turn`, `_wifi`, `_internet` by `waitingFor`; `dl_waiting_update` when `waitsForUpdate(item)` | `action_use_mobile_data` for `WIFI`; `action_check_now` for an update, off while `checking` |
| Needs you | `errorTitle` in `error`, then `errorBody` | The first action of `texts()` with the rules of P6.6, as `SmallTonalButton`. Choose quality → `Sheet.Quality` |
| Done today | `dl_line_done` (kind, size or quality) | |

   Cancel (`a11y_cancel_job`, 48 dp) in Now and Next, but not for `waitsForUpdate`: that job is over already. A tap on the row opens the clip.
2. Top row `dl_notif_off` with `dl_notif_settings` (`Settings.ACTION_APP_NOTIFICATION_SETTINGS`) when `!mayNotify && !hintClosed`; its close button calls `closeHint()`.
3. Permission (`ClipTiffinRoot`, API 33 and up): when `jobRepository.observe()` first shows a `QUEUED` or `RUNNING` job, permission isn't given and `notificationsAsked` is false: set `notificationsAsked = true`, **then** launch `RequestPermission`. Whatever the answer is, nothing else happens.
4. `LibraryScreen` hands `progress: (Long, JobType) -> Int?` to `ClipRowItem`. It needs the job's id: `row.slots` has it. Read the `StateFlow` inside the lambda.

| Test | Expect |
|---|---|
| `TC-JOB-13` a job is queued twice, answer "no" | Asked once; the job stays queued |
| `TC-JOB-22` job `EXTRACTOR_OUTDATED` | Under Next, "Check now", no Cancel |
| `TC-JOB-11` tap "Use mobile data" | The action gets that job's id |
| Too early for "Try again" | Button disabled |

## P6.9 Pictures and the walk
1. `T/ui/Phase6PicturesTest.kt`, built like `Phase4PicturesTest`: every state of the box on S-03 (empty, waiting for each of three, starting, 62 %, almost done, stored and protected, failed, slow); **the sign-in notice together with two "Not available" boxes**; S-05 with sizes, without, Facebook; every row of the S-06 table. Light and dark; the clip, S-05 and S-06 also with `Look.everywhere`.
2. The pictures of phase 4 with a clip page change, because the box is there now. Look at each new one next to `docs/design/mockups.png` before recording.
3. `UiWalkTest`: after `walk-07-clip` tap the empty Video box → S-05 → `walk-07b-quality`, back. Insert one failed, one waiting and one done job through `container.database.jobs()` before the Downloads tab, so `walk-10-downloads` shows three groups. `CleanApp` queues work that never runs, so nothing is fetched; still **don't tap "Get video"**.
4. The walk adds no test. `config/min-device-tests.txt` stays 23.

## Decisions on what phase 5 left open
1. **"Can't be downloaded" before downloads existed:** right as soon as `Ready.DOWNLOADS` is `true`. The picture in P6.9 shows it.
2. **The daily engine check holds both locks while it fetches about 3 MB:** stays. At most once a day, never during a download, with a time limit, and it can be cancelled. A download that starts meanwhile shows "Starting". The update after an `UPDATE_ENGINE` error fetches without the locks.
3. **A repair may delete a half-fetched update:** stays. The update fails once and is tried again an hour later; nothing unsigned can run.

## Security, privacy, performance of this phase
| Point | Shown by |
|---|---|
| No title on a locked screen; immutable `PendingIntent`s with a number at most | `AndroidQueueNotifierTest` |
| No job data in WorkManager; no exception reaches it | `WorkManagerQueueTest`, `QueueWorkerTest` |
| Nothing left after cancel, stop, failure or a kill at any step | TC-JOB-3, 4, 19, TC-FILE-3, TC-CLN-5 |
| No link, title or engine text in an error | `JobRunnerTest`, "an exception with a link in it" |
| Unresolved links never reach the engine | TC-SEC-8 |
| No database write for progress, two updates a second | TC-JOB-2 |
| Nothing at app start | `EngineAtStartTest` |

## For later phases
- **Phase 7:** Play and Share in `AndroidQueueNotifier.finished` (`offerShare` is there), and on a stored box.
- **Phase 8:** `TranscriptJob` in `JobRunner.download`, where `TRANSCRIPT` answers `UNKNOWN` now. Until then nothing may queue a `TRANSCRIPT` job.
- **Phase 9:** after changing "Wi-Fi only" call `downloadQueue.schedule()`. `FREE_UP_SPACE` opens S-14.

## Hand over
`./gradlew check assembleRelease assembleDebugAndroidTest`; push; `check`, `release-build` and `device` green; `device-extra` once by hand (Android 10 and 16 KB pages: joining and the worker). Update `traceability.md` and `status.md`.

**Owner checks, phase 6** (never ticked by an agent)
- [ ] Preview app: download a video, a reel and an audio file. Turn the screen off meanwhile. Play them from the gallery.
- [ ] Switch Wi-Fi off in the middle; it waits and goes on.
- [ ] Lock the phone during a download: no title on the lock screen. If one shows, Android's own setting "show all content" is on.
