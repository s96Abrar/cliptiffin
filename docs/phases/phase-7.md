# Phase 7 build sheet: Watch and share

Branch `phase-7-watch-share`. Needs phases 1 to 6. Read `CLAUDE.md`, then this file step by step. Rules are in TRD §9A and §10, looks in the brief (S-01, S-03, S-07, S-11); this sheet doesn't repeat them.

`M` = `app/src/main/java/app/cliptiffin`, `T` = `app/src/test/java/app/cliptiffin`, `A` = `app/src/androidTest/java/app/cliptiffin`.

## 0. Before the first step

**The player, the share sheet and everything behind them are finished, wired in and tested. Don't rewrite them.** Nothing in the app opens them yet, because `Ready.WATCH_AND_SHARE` is `false`. Your work is to put the buttons in: steps A to D.

| Finished | Files |
|---|---|
| Player | `M/ui/player/`: `PhonePlayer`, `PlayerViewModel`, `PlayerScreen`; rules in `M/watch/WatchRules.kt`; route `Route.Player(clipId, atMs, soundOnly)` |
| Sharing | `M/share/ShareOut.kt`, `res/xml/file_paths.xml`, FileProvider in the manifest |
| S-11 | `M/ui/shareout/`: `ShareViewModel`, `ShareSheet`; sheet `Sheet.Share(clipId, first)` |
| Get it, then share | `JobDao.alsoShare`, `JobRepository`, `JobRunner`, `DownloadNews`, `AndroidQueueNotifier`, `MainActivity` (`Opening`), `.FromNotification` in the manifest |
| Left from phase 6 | A switch in a sheet can be seen (`GroupSwitch(inSheet = true)`); an app that doesn't start changes nothing (`FinishedPrompt.notOpened`) |
| JVM tests | `PlayerViewModelTest`, `PlayerScreenTest`, `ShareOutTest`, `ShareViewModelTest`, `ShareSheetTest`, `Phase7PicturesTest`, additions in `AndroidQueueNotifierTest`, `JobRunnerTest`, `JobRepositoryTest`, `MainActivityTest`, `FinishedPromptTest`; `FakePlayer` |
| Device tests | `A/ui/player/PlayerDeviceTest` (5), `A/share/ShareOutDeviceTest` (3) with `OtherAppActivity`; `config/min-device-tests.txt` is 31 |

**Not proven, so look closely:** nothing ran on an emulator. The player with a real file, the other test app and the second name of `MainActivity` are only compiled.

**Traps**
- Playing and sharing never start from `MainActivity` itself, only through `MainActivity.playing` and `MainActivity.sharing`. Don't give `MainActivity` new extras.
- A picture of something that goes into a sheet needs `matchesLooks(…, sheet = true)`.
- `PlayerViewModelTest` uses its own `playerTest`: a player answers only on the main thread. `FakePlayer` doesn't move by itself.
- `ClipRow.playable` (video or audio stored) is in `ClipPicture.kt`. Always ask `Ready.WATCH_AND_SHARE && row.playable`.
- The player and the share sheet take the clip's id from the page. On the clip page use `container.movedClips.current(id)`, as the other actions there do.
- `JobRunnerTest` TC-JOB-2 (twice) and one `DownloadsViewModelTest` (once) failed while lint ran beside them on a busy computer, and passed alone and in the next full `check`. The code they test didn't change. If one fails, run it alone; if it fails there too, stop and say so.
- All texts exist in `strings.xml`. No new text, no new library.
- **Don't change:** `PlayerViewModel.start`, `stop` and `onTick`; `ShareOut.file` and `link`; `file_paths.xml`; the manifest; the `Ready` line in `AndroidQueueNotifier.finished`.

## Every place that `Ready.WATCH_AND_SHARE` switches on

| Place | What appears | Who |
|---|---|---|
| `AndroidQueueNotifier.finished` | Play and Share | finished |
| `ClipScreen`, `SlotUi.playable` | The box says "Play" | finished; the tap is step A |
| `LibraryScreen.rowActions` | TalkBack says "Play" | finished; what it does is step B |
| `ClipScreen`: main button, hero, box, top buttons | Play, Resume, Share | step A |
| `LibraryScreen` and `ContinueCard` | Tap on the picture plays | step B |
| `rowActions`, `SelectionBar` | Share | step B |
| `ContractsTest`, `TC-CON-1` | Second value becomes `true` | step C |

`Ready` stays `false` until step C. Tests of steps A and B must therefore run after step C; do A, B and C in one go and commit them as `P7.2`.

## Step A. The clip page (P7.2, P7.3)
Files: `M/ui/clip/ClipScreen.kt`, `M/ui/ClipTiffinRoot.kt` (`Clip`), `T/ui/clip/ClipScreenTest.kt`.

1. `ClipActions` gets two more, **at the end** (tests pass the first ones by position):
   - `val onPlay: (soundOnly: Boolean) -> Unit = {}`
   - `val onShare: (ShareKind?) -> Unit = {}`
2. In `ClipTiffinRoot.Clip`:
   - `onPlay = { soundOnly -> nav.open(Route.Player(container.movedClips.current(id), soundOnly = soundOnly)) }`
   - `onShare = { first -> nav.open(Sheet.Share(container.movedClips.current(id), first)) }`
3. In `ClipScreen`, one helper: `private val ClipRow.plays get() = Ready.WATCH_AND_SHARE && playable`.
4. `Details`, at the comment "Phase 7 puts Play before it":

| `row.plays` | Buttons |
|---|---|
| no | `MainButton` "Watch in …", as now |
| yes | `MainButton(text, { actions.onPlay(false) }, icon = R.drawable.ic_play_arrow_filled, stored = true)`; 8 dp (`Spacing.small`) below it `TonalButton(watchText(row), actions.onWatch, Modifier.fillMaxWidth(), icon = R.drawable.ic_open_in_new, large = true)` |

   `text`: `action_resume` with `clockText(row.positionMs)` when `positionMs > 0`, else `action_play`.
5. Both `ClipHero` calls do what the main button does: label `action_play` or `action_resume` and `onPlay(false)` when `row.plays`, else as now.
6. `TopButtons`: when `Ready.WATCH_AND_SHARE`, a `PictureButton(R.drawable.ic_share, stringResource(R.string.action_share), { if (clip != null) actions.onShare(null) })` before the menu's `Box`, 8 dp apart.
7. `ClipBox`, stored boxes. `onTap`: `SlotStatus.STORED` with `Ready.WATCH_AND_SHARE` → `actions.onPlay(type == JobType.AUDIO)`. A long press still opens the menu. Its lines, in this order: `action_play` (`ic_play_arrow_filled`), `action_share` (`ic_share`, `onShare(ShareKind.VIDEO)` or `AUDIO`), Remove file as now. Delete the comment "Until Play is there".

| Test in `ClipScreenTest` | Expect |
|---|---|
| Nothing stored | "Watch in YouTube" is the only main button, no "Play" |
| Video stored, `positionMs = 0` | "Play", then "Watch in YouTube" |
| Video stored, `positionMs = 478_000` | "Resume at 7:58"; hero and button both call `onPlay(false)` |
| Tap on a stored audio box | `onPlay(true)` |
| Long press on a stored video box, Share | `onShare(VIDEO)` |
| Share at the top | `onShare(null)` |

`Samples.redis` has every file and stopped at 7:58, `Samples.ridge` has none. The box itself also needs `ClipView.video` or `audio`: build them as `Phase6PicturesTest` does.

## Step B. The library (P7.2)
Files: `M/ui/library/LibraryScreen.kt`, `SelectionBar.kt`, `M/ui/ClipTiffinRoot.kt` (`Library`), `T/ui/library/LibraryScreenTest.kt`.

1. `ClipTiffinRoot.Library`: `onWatch = { row -> if (Ready.WATCH_AND_SHARE && row.playable) nav.open(Route.Player(row.id)) else outside.watch(row.id) }`. This one line serves the picture of a row, the Continue card and TalkBack's action.
2. `LibraryActions` gets `val onShare: (Long) -> Unit = {}` at the end; in `Library`: `onShare = { id -> nav.open(Sheet.Share(id)) }`.
3. `rowActions`: when `Ready.WATCH_AND_SHARE`, `CustomAccessibilityAction(share) { actions.onShare(row.id); true }` after the first action. `share` is `action_share`, and it belongs into the keys of `remember`.
4. `SelectionActions` gets `val onShare: () -> Unit = {}` at the end; `SelectionBar`, menu More: `MenuLine(R.string.action_share, R.drawable.ic_share)` between Copy link and Rename when `Ready.WATCH_AND_SHARE`. In `ClipTiffinRoot`: `onShare = { nav.open(Sheet.Share(selected.first())); library.stopSelecting() }`.
5. "Stopped at 7:58" on the Continue card is there already (`startedLine`).

| Test in `LibraryScreenTest` | Expect |
|---|---|
| `TC-LIB-5` (exists) | Still passes |
| Actions of a row without a file | "Watch in YouTube", "Share", … |
| Actions of a row with a stored video | "Play", "Share", … |
| `TC-WCH-6` Continue card, stored and stopped at 7:58 | "Stopped at 7:58" and "Play" |

The existing test that lists the row's actions gets "Share" as second one: that is a new rule, not a weaker test.

## Step C. Switch it on (P7.2)
1. `M/core/Ready.kt`: `WATCH_AND_SHARE = true`. `T/ContractsTest.kt`, `TC-CON-1`: `true, true, false, false`.
2. `T/jobs/AndroidQueueNotifierTest.kt`: delete the line `assumeTrue(Ready.WATCH_AND_SHARE)` and its two imports. That test must run from now on.
3. Pictures. Expected to change: `box-stored…` and those of clips with a stored file; every picture of the clip page gets the Share button. Record only the classes that failed: `./gradlew :app:recordRoborazziDebug --tests '*Phase4PicturesTest' --tests '*Phase6PicturesTest'`. Look at each changed picture next to `docs/design/mockups.png`: the yellow button is Play and nothing else, the Watch button under it is grey, Share stands left of the menu.
4. Add to `T/ui/Phase7PicturesTest.kt`: the clip page with a stored video stopped at 7:58 (`clip-resume`, `Samples.redis`, `Look.everywhere`), built as `clip(…)` in `Phase6PicturesTest`.

Prove: `./gradlew :app:testDebugUnitTest --tests '*ClipScreenTest' --tests '*LibraryScreenTest' --tests '*ContractsTest' --tests '*AndroidQueueNotifierTest' --tests '*Player*' --tests '*Share*'`

## Step D. The walk (P7.4)
`A/UiWalkTest.kt`, after `walk-07b-quality` and its `waitGone`:
```kotlin
compose.onNode(hasContentDescription("Share") and hasClickAction()).performClick()
compose.wait(hasText("Works everywhere"))
savePhoneScreenshot("walk-07c-share")
goBack()
compose.waitGone(hasText("Works everywhere"))
```
The button stands above the scrolling part, so don't scroll to it. The walk adds no test; `config/min-device-tests.txt` stays 31. `scripts/smoke.py` belongs to the orchestrator. Commit as `P7.4`.

## What the device tests do
All run on API 29 and 36, offline from YouTube and Facebook, with files from `scripts/make-samples.sh`.

| Test | Shows |
|---|---|
| `TC_PLY_1` | Saved while playing; same place after turning and after leaving; paused on return |
| `TC_PLY_2` | Damaged: "Couldn't play this file", file kept. Missing: "This file is gone", file forgotten |
| `TC_PLY_3` | Watching after 5 s, Watched past 90 %, Undo |
| `TC_PLY_4` | Sound only, with Wi-Fi and mobile data off. It switches both on again |
| `another_app_that_takes_the_sound…` | Pauses |
| `TC_SHR_1` (2) | A second app with its own user id reads the one file, can't write it, can't read another; the link comes without a file. Gallery on and off |
| `TC_SHR_5` | Share from a notification opens S-11 with Video chosen |

`OtherAppActivity` is in the test's APK and in Java, because Kotlin's library isn't in that APK. If it doesn't answer, read the log of the process `app.cliptiffin.debug.test`.

## Decisions
1. **Media3's own Compose controls:** used for everything they do (`ContentFrame`, play, back, forward, speed, progress). The finished-looking ones are in another library that the TRD doesn't have, and can't look as S-07 asks. So only the looks are ours.
2. **Coming back to the player:** paused at the same place. Turning the phone: it goes on without a gap.
3. **No playback behind other apps or with the screen off.** So no service, no media session, no wake lock.
4. **Captions are off.** The app has no captions of its own before phase 8.
5. **An app that doesn't start** (6c): the clip gets its old status back, and an older "Finished watching?" question too. Nothing was watched.
6. **"Marked as watched"** comes after leaving the player, not over the video.
7. **Copy on S-11** only for the link; a file can't be pasted anywhere useful.
8. **The size hint** names no size and no limit. `LARGE_VIDEO_BYTES` stays an unmeasured placeholder until TC-LIVE-3.
9. **A clip that is asked for twice:** "Get video, then share" on a running download adds the Share offer to it.

## Security, privacy, performance of this phase
| Point | Shown by |
|---|---|
| FileProvider: two folders, not exported | `ShareOutTest`, `checkManifest` |
| Read permission for one file; no writing | `ShareOutTest`, `ShareOutDeviceTest` |
| Another app can't start playing or sharing | `MainActivityTest`, `TC-SEC-4` |
| Immutable `PendingIntent`s with a number only; no title or buttons on a locked screen | `AndroidQueueNotifierTest` |
| The link has no marks of who shared it; Link comes first | `ShareOutTest`, `ShareViewModelTest` |
| The player can't use the network | `phonePlayer` (`PlaceholderDataSource`); `TC_PLY_4` |
| Player released with the screen; screen kept on only while playing | `PlayerViewModelTest`, `PlayerScreenTest` |
| Files and app pictures are read off the main thread | `ShareOut` uses `dispatchers.io` |

## For later phases
- **Phase 8:** `ShareKind.TEXT` in `ShareOut.intent` (over 50,000 characters as a file in `cacheDir/export`, TC-SHR-3) and `transcripts` in its constructor; `PlayerActions.onText`; `Route.Player(atMs)` from a line of the text; Read and Share in the notification of a transcript.
- **Phase 9:** the clean-up may rely on `last_used_at`: playing and sharing set it.

## Hand over
`./gradlew check assembleRelease assembleDebugAndroidTest`; push; `check`, `release-build` and `device` green; `device-extra` once by hand. Update `traceability.md` (FR-15, FR-16) and `status.md`.

**Owner checks, phase 7** (never ticked by an agent)
- [ ] TC-LIVE-3: send a link and a video to WhatsApp and Facebook. Find the size at which WhatsApp refuses a video, and note it.
- [ ] Play with headphones and pull them out: it pauses. Do it once with Bluetooth.
- [ ] Turn TalkBack on and play a clip: the controls stay, the slider says the time.
- [ ] Play an upright and a wide video, and turn the phone while each plays.
