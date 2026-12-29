# Phase 9 build sheet: Storage and settings

Branch `phase-9-storage-settings`. Needs phases 1 to 8. Read `CLAUDE.md`, then this file step by step. **There is no player in this app**, so there is no playback setting. Rules are in TRD §9B and §11.2, looks and texts in the brief (S-09, S-14, §8.10 to §8.12) and `docs/design/mockups.png`; this sheet doesn't repeat them.

`M` = `app/src/main/java/app/cliptiffin`, `T` = `app/src/test/java/app/cliptiffin`, `A` = `app/src/androidTest/java/app/cliptiffin`.

## 0. Before the first step

**Everything that thinks is finished and tested. Don't rewrite it.** You write three screens on top of it, connect them, and take `Ready` out: steps A to F.

| Finished | Files |
|---|---|
| What may be removed, and the daily run | `M/files/CleanupPolicy.kt`, `Cleanup.kt` (`Cleanup`, `DailyCleanup`, `CleanupWorker`) |
| Removing, Undo, files that can't be deleted, a full phone | `MediaRepository`, `DeletedClips`, `MediaTarget.allUris` |
| Delete everything | `M/files/AppWiper.kt`, `DownloadQueue.whileStopped` |
| Logic of the screens | `M/ui/storage/StorageViewModel.kt`, `CleanupSwitch.kt`; `M/ui/settings/SettingsViewModel.kt`, `LicencesViewModel.kt`; `LibraryViewModel.answerOffer` and `automatic`. All are in `AppContainer` (`storageViewModel`, `settingsViewModel`, `licencesViewModel`) |
| Languages to choose from | `M/transcript/TranscriptLanguages.kt` |
| Theme | `M/ui/theme/ChosenTheme.kt`; both windows of the app follow `AppContainer.theme` already |
| Licences | `config/licences.json`, `scripts/licences.py`, `app/src/main/assets/licences/`, `M/data/Licences.kt`; `checkLicences` is part of `check` |
| Whole documents or none | `M/files/Documents.kt`, used by export and "Save as" |
| Test doubles | `FakeDailyCleanup`, `FakeMediaTarget.stuck`, `Rig.storagePage`, `Rig.settingsPage`, `Rig.library`, `Rig.settingsFull`, `Rig.fillPhone` |
| Device tests | `A/files/CleanupDeviceTest.kt` (2). `config/min-device-tests.txt` is 37 |

**Not proven:** nothing of this phase ran on an emulator yet, and Android's own clearing of the storage was never called in a test (see "What the device tests do").

**Traps**
- **`scripts/smoke.py` breaks with step C** and belongs to the orchestrator: it waits for "Version " on S-09, and uiautomator sees only what is on the screen. The version moves below the fold. See "For the orchestrator".
- A write that is started in a screen's scope ends the app on a full phone. All ViewModels here write in `appScope`. If you ever launch something that writes in `viewModelScope`, use `launch(appScope.failures)`.
- A name of a part of the app, a licence text and an address are data: show them as they are, never through `strings.xml`.
- `GroupItem` and `GroupSwitch` get `index` and `count` of their group. A group whose rows come and go needs a list first, then `forEachIndexed`.
- Yellow (`stored`) on S-14 only in the bar for video. The remove button is `RemoveButton`, not red by hand.
- A dialog that asks before removing keeps its question in `rememberSaveable` as an **id**, never as a row: the row may change below it.
- Sizes: `Formatter.formatShortFileSize`, as `fileSize` in `ClipScreen.kt`. Make that one `internal` and delete the copy in `ClipTiffinRoot.kt`. Never build "188 MB" by hand.
- A test that reads a state waits for exactly that state: `state.first { … }` or `until { … }`.
- All texts exist in `strings.xml`. No new text, no new library, no new permission.
- **Don't change:** anything in the table above, unless a test shows a mistake; then stop and say so.

## Every place that `Ready.STORAGE` switches on

| Place | What appears | Who |
|---|---|---|
| `ErrorTexts.jobActions` | "Free up space" before "Try again" for `STORAGE_FULL` | finished; the button does something after step B |
| `ClipScreen.jobButtons`, `DownloadsScreen.RowAction` | They ignore `FREE_UP_SPACE` today | step B |
| `ContractsTest`, `TC-CON-1` | goes with `Ready.kt` | step F |

Nothing else asks for it: the offer in the library, S-14 and the new groups of S-09 simply don't exist before their step. So `Ready.STORAGE` becomes `true` in step B, and the whole file goes in step F.

## Step A. Storage, S-14 (P9.2)
New: `M/ui/storage/StorageScreen.kt`, `T/ui/storage/StorageScreenTest.kt`.

```kotlin
@Immutable
class StorageActions(
    val onBack: () -> Unit = {}, val onOpen: (clipId: Long) -> Unit = {}, val onRemove: (StoredFileRow) -> Unit = {}, val onProtect: (StoredFileRow, Boolean) -> Unit = { _, _ -> },
    val onRemoveWatched: () -> Unit = {}, val onTryAgain: () -> Unit = {}, val onAutomatic: (Boolean) -> Unit = {},
)
@Composable fun StorageScreen(state: StorageUiState, actions: StorageActions, modifier: Modifier = Modifier)
@Composable fun CleanupQuestionDialog(question: CleanupQuestion, onAnswer: (Boolean?) -> Unit)   // dlg_auto_*, also for the library
```

One `LazyColumn` (width ≥ 600 dp: `LazyVerticalGrid(GridCells.Adaptive(320.dp))`, everything above the files over the full width), key `mediaId`, `Sizes.choiceGap` apart:

1. **Bar:** back, as in `TranscriptScreen`.
2. **Total:** `store_title` as heading, below it `fileSize(video + audio)` in `displayLarge`. With `usage == null` the line is empty but keeps its height.
3. **Bar and figures:** 12 dp high, round ends, video in `clipColors.stored`, audio in `clipColors.storageAudio`, 2 dp apart, each part at least 4 dp, a part with 0 bytes left out; `clearAndSetSemantics {}`, because the figures say the same: `store_video`, `store_audio`, `store_free`.
4. **Notice:** `state.failed != null` → `Notice(errorTitle(it, ""), errorBody(it, ""), listOf(NoticeAction(action_try_again, onClick = onTryAgain)))`.
5. **`RemoveButton`** only when `watchedFiles > 0`: `store_bulk` with **`watchedClips`**, `store_bulk_frees`. It asks: `ConfirmDialog(dlg_bulk_title with` **`watchedFiles`**`, dlg_bulk_body with the size, dlg_bulk_button, danger = true)` → `onRemoveWatched`.
6. **`GroupSwitch`** `store_auto`, `store_auto_body`, checked = `rule == CleanupRule.DAYS_7` → `onAutomatic`.
7. **`store_largest`** as `GroupHeading`, then a `GroupItem` for each file: `leading` = `ClipPicture` 56 dp wide without length and disc (`PictureUi(row.thumbPath, row.platform, …)`), title = the clip's title or the site's name as `clipTitle` does it, one line; support = `store_row` with size, kind and status, both in lower case with the phone's locale (`statusText`). Protected: `ic_lock_filled` 16 dp before the size, described as `snack_protected`. Tap → `onOpen`. `endButton`: `ic_more_vert` (`a11y_menu`) with a `DropdownMenu`: `action_protect` or `action_unprotect` (`ic_lock`), `action_remove_file` (`ic_delete`), `action_open_clip` (`ic_open_in_new`); use `MenuLine`.
8. **Remove file** of a protected one asks: `ConfirmDialog(dlg_protected_title, dlg_protected_body with the size, dlg_protected_button, danger = true)`. Make it `internal fun ProtectedDialog(size: String, onRemove, onCancel)`; step B needs it too. Any other file goes at once.
9. **Loading** (`files == null`): 2 and 3, and after 300 ms six grey rows as in `TranscriptScreen`. **Empty** (`files` is empty): `EmptyState(store_empty_title, body = store_empty_body)` under the title; no bar, notice, button or switch.

**In `ClipTiffinRoot`:** `screen<Route.Storage>` with `app.storageViewModel()`. `onRemove = { model.remove(it) { bytes -> Formatter.formatShortFileSize(context, bytes) } }`, `onRemoveWatched` the same with `removeWatched`, `onAutomatic = { on -> if (on) model.automatic.turnOn() else model.automatic.turnOff() }`. `model.automatic.question` not null → `CleanupQuestionDialog(it, model.automatic::answer)`.

`CleanupQuestionDialog`: `AlertDialog` in the style of `ConfirmDialog`, `dlg_auto_title`, `dlg_auto_body` (count, size), two `PlainButton`s below each other: `dlg_auto_all` → true, `dlg_auto_new` → false. Closing it → null.

| Test (`StorageScreenTest`) | Expect |
|---|---|
| `TC-CLN-2` 2 clips with 3 files | "Remove files from 2 watched clips"; the dialog says "Remove 3 files?"; only its red button calls `onRemoveWatched` |
| `watchedFiles = 0` | No such button |
| `TC-CLN-7` menu of a protected file and of another | "Stop protecting" gives false, "Protect" gives true |
| Remove a protected file | Asks first; Cancel calls nothing |
| Remove another file | `onRemove` at once |
| `TC-CLN-3` `failed` | Title of `DELETE_FAILED`, "Try again" calls `onTryAgain` |
| Empty | `store_empty_title`; no switch |
| `CleanupQuestionDialog` | "Remove them too" true, "Only from now on" false, back null |

## Step B. Free up space, Protect, the offer (P9.2)
Files: `M/core/Ready.kt`, `M/ui/clip/ClipScreen.kt`, `M/ui/downloads/DownloadsScreen.kt`, `M/ui/library/LibraryScreen.kt`, `M/ui/ClipTiffinRoot.kt`.

1. `Ready.STORAGE = true`; `T/ContractsTest.kt`: `true, true, true, true`.
2. `ClipActions` and `DownloadsActions` get **at the end** `val onFreeSpace: () -> Unit = {}`. `jobButtons` and `RowAction`: `ErrorAction.FREE_UP_SPACE -> actions.onFreeSpace`. In the root both are `{ nav.open(Route.Storage) }`. The clip's notice then has "Free up space" and "Try again"; Downloads shows one button, so only the first.
3. The two tests that say `no space can be tried again …` were written for the time without S-14. `ClipScreenTest`: expect **both** buttons, and that "Free up space" calls `onFreeSpace`. `DownloadsScreenTest`: "Free up space" calls it. Rename them; don't delete them.
4. `ClipScreen`: `onRemove(kind)` of a file with `isProtected` asks with `ProtectedDialog`, from the menu at the top and from the box's menu. The switch itself is there since phase 6.
5. `LibraryActions` gets at the end `val onOffer: (Boolean) -> Unit = {}`. In `Clips`, directly after the item `"finished"`: `if (state.offerCleanup && !selecting) item("offer", whole) { QuestionCard(offer_title, offer_body, action_turn_on, action_no_thanks, { actions.onOffer(true) }, { actions.onOffer(false) }, …) }` with the modifier of the finished card. In the root: `onOffer = model::answerOffer`, and `model.automatic.question` as in step A.

| Test | Expect |
|---|---|
| `ClipScreenTest`: remove a protected video from both menus | Asks; the red button calls `onRemove(VIDEO)` once |
| `LibraryScreenTest`: `offerCleanup = true` | Card; "Turn on" true, "No thanks" false; not there while clips are selected |

## Step C. Settings, S-09 (P9.3)
Files: `M/ui/settings/SettingsScreen.kt`; new `M/ui/settings/SettingsSheets.kt`, `T/ui/settings/SettingsScreenTest.kt`.

```kotlin
@Immutable
class SettingsActions(
    val onQuality: (Platform, VideoQuality) -> Unit = { _, _ -> }, val onWifiOnly: (Boolean) -> Unit = {}, val onGallery: (Boolean) -> Unit = {},
    val onLanguage: (String?) -> Unit = {}, val onGroq: () -> Unit = {}, val onGroqOff: () -> Unit = {},
    val onStorage: () -> Unit = {}, val onExport: () -> Unit = {}, val onImport: () -> Unit = {}, val onCloseBadFile: () -> Unit = {},
    val onTheme: (ThemeChoice) -> Unit = {}, val onCheckNow: () -> Unit = {}, val onAutoUpdate: (Boolean) -> Unit = {},
    val onHowTo: () -> Unit = {}, val onSource: () -> Unit = {}, val onLicences: () -> Unit = {}, val onWipe: () -> Unit = {},
)
@Composable fun SettingsScreen(padding: PaddingValues, version: String, state: SettingsUiState?, libraryFile: LibraryFileUiState, languages: List<String>, actions: SettingsActions, modifier: Modifier = Modifier)
```

The page keeps its frame (`Column` with `verticalScroll`). `state == null`: only the title; it takes a few hundredths of a second. Rows, in this order; a **choice** opens a `ClipSheet` with a `RadioRow` for each value, applies at once and closes:

| Group | Row, icon | Second line | Tap |
|---|---|---|---|
| Downloads | `set_quality`, `ic_high_quality` | `set_quality_value` with both names, from `settings.qualityFor(site)`: never chosen means 720p and Better, as in S-05 | Sheet with two headings, "YouTube" and "Facebook", and the rows of `qualityRows(site, emptyMap())`. Make `qualityName` in `QualitySheet.kt` `internal` |
| | `set_wifi`, `ic_wifi` | `set_wifi_body` | `GroupSwitch` |
| | `set_gallery`, `ic_photo_library` | `set_gallery_body` | `GroupSwitch` |
| Text | `set_language`, `ic_language` | `set_language_auto`, or `TranscriptLanguages.nameOf(code, locale)` | Sheet, a `LazyColumn`: "Same as the video" (null), then `languages` |
| | `set_groq`, `ic_graphic_eq` | `set_groq_on` or `set_groq_off` by `groqOn` | Off: `onGroq`. On: sheet with `set_groq_replace` (`ic_key`, `onGroq`) and `set_groq_turn_off` (`ic_close`), which asks with `dlg_groq_off_*`, `danger = true` → `onGroqOff` |
| Storage and library | `store_title`, `ic_hard_drive` | `set_storage_value` with `fileSize(video + audio)` | `onStorage` |
| | Export, Import | as now | as now |
| Look | `set_theme`, `ic_dark_mode` | `theme_*` | Sheet, three rows |
| Download engine | first line `set_app_version` with `engine.version`, `ic_download` | see below | none; `endButton`: see below |
| | `set_engine_auto`, `ic_system_update_alt` | `set_engine_auto_body` | `GroupSwitch` |
| About | `set_howto`, `ic_share` | – | `onHowTo` |
| | `set_personal`, `ic_info` | `first_notice` | none |
| | `set_source`, `ic_open_in_new` | – | `onSource` |
| | `set_licences`, `ic_notes` | – | `onLicences` |
| | `app_name`, `ic_info` | `set_app_version` with `version` | none |
| – | `set_wipe`, `ic_delete`, both in `error` | – | `onWipe` |

**The engine's row** (`EngineUiState`). First line: `version == null` → `set_group_engine` instead. The first that fits is the second line, a polite live region:

| State | Second line | Below the words |
|---|---|---|
| `check == CHECKING` | `set_engine_checking` | – ; a 20 dp `LoadingIndicator` at the end |
| `check == UPDATED` | `set_engine_updated` with `version` | **Check now** |
| `check == LATEST` | `set_engine_latest` | **Check now** |
| `check == FAILED` | `set_engine_failed` | **Check now** |
| `cannotStart` | `err_engine_not_ready_title` | **Check now** |
| `version == null` | `set_engine_checking` | – ; the indicator |
| `checkedAt == null` | `set_engine_never` | **Check now** |
| else | `set_engine_checked` with the date (`DateUtils.formatDateTime(context, it, FORMAT_SHOW_DATE or FORMAT_ABBREV_MONTH)`) | **Check now** |

"Check now" is `SmallTonalButton(action_check_now)` in `below`.

**In `ClipTiffinRoot.Settings`:** `LifecycleResumeEffect(model) { model.askVersion(); onPauseOrDispose { } }`. This is the only place that calls it: it starts the engine, so never at the start of the app. `languages = remember(locales) { TranscriptLanguages.offered(phone's locales as language codes, first locale) }` from `LocalConfiguration.current.locales`. `onGroq` → `Sheet.TextHelp(null)` (it begins with the explanation again; that is right for another code too). `onStorage` → `Route.Storage`. `onSource`: `startSafely(ACTION_VIEW, "https://github.com/s96Abrar/cliptiffin/tree/" + BuildConfig.COMMIT)`, without `/tree/…` when `COMMIT` is empty. The other parameters are functions of the model with the same meaning.

`Phase4PicturesTest` and `ShellPicturesTest` call `SettingsScreen`: give them the sample state of step F.

| Test (`SettingsScreenTest`) | Expect |
|---|---|
| `TC-SET-1` each sheet and each switch | The action with the value; the sheet closes; the chosen row is selected |
| `TC-SET-5` every row of the table above | Second line; "Check now" there or not; its tap |
| Groq on | "Turn off" asks; only then `onGroqOff` |
| Quality never chosen | "YouTube 720p, Facebook Better"; in the sheet these two are selected |

## Step D. Delete everything (P9.4)
New: `M/ui/settings/DeleteEverythingDialog.kt`, `T/ui/settings/DeleteEverythingDialogTest.kt`.

```kotlin
@Composable fun DeleteEverythingDialog(asking: Boolean, wipe: WipeUiState, onExport: () -> Unit, onDelete: (evenIfFilesRemain: Boolean) -> Unit, onClose: () -> Unit)
```
`asking` is a `rememberSaveable` flag in `ClipTiffinRoot.Settings`, set by `onWipe`. The first line that fits:

| State | Dialog |
|---|---|
| `Working` | `dlg_wipe_working` with a `LoadingIndicator`, no buttons, `onDismissRequest = {}`. It stays until Android ends the app |
| `FilesRemain(count)` | `dlg_wipe_rest_title`, `dlg_wipe_rest_body`; `action_try_again` → `onDelete(false)`; `dlg_wipe_rest_go` in `error` → `onDelete(true)`; back → `onClose` |
| `asking` | `dlg_wipe_title`; `dlg_wipe_body`, `dlg_wipe_stays`, `dlg_wipe_note`; `TonalButton(dlg_wipe_export)` → `onExport`; the field `dlg_wipe_field`; `dlg_wipe_button`, `danger = true`, on only when the field without spaces at its ends equals `dlg_wipe_word` (exactly, capitals too) → `onDelete(false)` |

**Changed while building:** the question with the field is a `ClipSheet` (`AskWordBody`), not a dialog; the other two stay dialogs. The dialog must scroll with an open keyboard and at 200 % text. The field: `rememberSaveable`, one line, `KeyboardCapitalization.Characters`, no autocorrect. When `wipe` becomes `Working`, set `asking = false`. `onClose` → `asking = false; model.closeWipe()`. `onExport` starts the launcher of the export and leaves the dialog open.

| Test | Expect |
|---|---|
| `TC-SET-4` "delete", "DELET", " DELETE " | Off, off, on |
| `TC-SET-4` `FilesRemain(2)` | "2 files couldn’t be deleted…"; the two buttons give false and true |
| `Working` | No node with a click |
| Export first | `onExport`; the dialog is still there |

## Step E. Licences (P9.5)
New: `M/ui/settings/LicencesScreen.kt`, `T/ui/settings/LicencesScreenTest.kt`; in `AppNav.kt`: `Route.Licences` (object) and `Route.Licence(val name: String)`, both `@Serializable`.

- `LicencesScreen(parts: List<LicencePart>?, onOpen: (String) -> Unit, onBack: () -> Unit)`: back, `set_licences`, a `LazyColumn` of `GroupItem`: `licence_part` with name and version, or the name alone; support = `licence`. Keep the order of the list.
- `LicenceScreen(part: LicencePart?, lines: List<String>?, onProject: () -> Unit, onBack: () -> Unit)`: back, the name, `licence`, `note` when there is one, `PlainButton(licence_open_project)` → `startSafely(ACTION_VIEW, part.url)`, then **each line as an item of the `LazyColumn`** (`bodySmall`, `LayoutDirection.Ltr`): the longest has 1,089 lines. Inside a `SelectionContainer`.
- Root: `licencesViewModel()`; for `Route.Licence`: `LaunchedEffect(route.name) { model.open(route.name) }`, `lines = text?.takeIf { it.first == route.name }?.second`.

| Test | Expect |
|---|---|
| `TC-SET-6` with the real `Licences(context.assets, …)` | Every name of `parts()` can be scrolled to; a tap gives it |
| `TC-SET-6` a part | Its licence, the first line of its text; the button opens its address |

## Step F. `Ready` goes, pictures, walk
1. Delete `M/core/Ready.kt`. In each place `Ready.X` was `true`: keep what stands behind it, and remove branches that can't be reached any more.

| File | Becomes |
|---|---|
| `AndroidQueueNotifier.finished` | the line with `emptyList()` goes |
| `Texts.kt`, `detailsExpected` | `metaState == MetaState.PENDING` |
| `ShareSheet` | `val kinds = ShareKind.entries` |
| `SelectionBar`, `ShowAndSortSheet` | without the `if` |
| `LibraryScreen` | `!low && !selecting`; `if (low)`; `if (row.playable)`; the action without `if` |
| `ErrorTexts.jobActions` | only `CHOOSE_QUALITY` for what isn't video becomes "Try again"; `.distinct()` stays; shorten the comment |
| `ClipTiffinRoot` | `Opening.Read` opens S-04; `onWatch` asks only `row.playable` |
| `ClipScreen` | `kinds` = `JobType.entries`; `plays` = `playable`; `playable = true` in `SlotUi`; `else -> menuFor = type` after `onPlay` goes |
| `ContractsTest`, `TC-CON-1 unfinished parts are hidden` | the test goes together with its object. It is the only test of this phase that is deleted |

   Then `grep -rn 'Ready\.' app/src --include=*.kt` shows only `…UiState.Ready`. Also remove the sentences about `Ready` in the brief (S-11) and in `CLAUDE.md`, if there are any.
2. New `T/ui/Phase9PicturesTest.kt`, in the style of `Phase8PicturesTest`. The sample: `SettingsUiState(Settings(qualityYouTube = P720), EngineUiState("2026.12.12", 0), groqOn = false, StorageUsage(1_800_000_000, 240_000_000, 21_000_000_000))`; put it in `Samples.kt`.

| Name | Looks | Shows |
|---|---|---|
| `storage` | everywhere | S-14: 5 files, one protected, one Bangla title, remove button, switch on |
| `storage-failed`, `storage-empty`, `storage-loading` | light, dark; light; light | The notice; nothing stored; before the files are known |
| `settings` | everywhere, whole page | S-09 |
| `settings-quality`, `settings-language`, `settings-theme`, `settings-groq` | light, dark; `sheet = true` | The sheets; Groq on |
| `settings-engine` | light | The row in all eight states, one below the other |
| `wipe`, `wipe-rest`, `wipe-working` | light, dark, large; light; light | Step D. `wipe` with "DELETE" typed |
| `licences`, `licence` | light, dark, large; light | The list; the text of the Python part |
| `library-offer` | light, dark, large | The card above the list |

3. Pictures that change: the clip page with a full phone, S-09 in `Phase4PicturesTest` and `ShellPicturesTest`. Run `./gradlew verifyRoborazziDebug`, record **only** the classes that failed, and look at each changed one next to the mockup.
4. `A/UiWalkTest.kt`. Where the jobs are inserted (before `walk-10`), also insert a `MediaFileEntity` for `ids[3]` with an invented private address (`file:///…/media/walk.mp4`, 188,000,000 bytes), as the end of `Stored.kt` does; S-14 doesn't open files, so there needs to be none. After `walk-11-settings`: tap `store_title`, wait for `store_largest`, `walk-12-storage`, Back; scroll to `set_theme` and tap, `walk-13-theme`, Back; `set_licences`, wait for "ClipTiffin", `walk-14-licences`, tap the first part, `walk-15-licence`, Back twice; `set_wipe`, wait for `dlg_wipe_stays`, `walk-16-delete-everything`, `compose.goBackPastKeyboard(hasText(dlg_wipe_stays))`. **Never type the word there:** it would end the test's own process. Taps on S-09 need `performScrollTo()` first, also "Export library", "Import library" and "How to save a clip" in the two tests that are there. The number of tests stays 37.

Prove: `./gradlew :app:testDebugUnitTest --tests '*.storage.*' --tests '*.settings.*' --tests '*ClipScreenTest' --tests '*DownloadsScreenTest' --tests '*LibraryScreenTest' --tests '*ContractsTest' --tests '*Phase9PicturesTest'`

## What the device tests do
| Test | Shows |
|---|---|
| `TC_CLN_1_the_daily_worker_removes_real_files` | `CleanupWorker` with the real gallery and the app's own folder, on API 29 and 36: what was watched 8 days ago goes; protected, unwatched and shared today stay; a file that another app has open can be read to its end |
| `TC_SET_4_delete_everything` | Gallery, private folder, a file the library had forgotten, a half-written one, and the Keystore key go; a document the app saved elsewhere stays |

**Android's `clearApplicationUserData()` is in no instrumented test.** It ends every process of the app, and the test runs in one of them, so the runner would report a crash. It is one call, the last one; the installed preview app is where it can be seen (`smoke.py`, and an owner check).

## For the orchestrator: `scripts/smoke.py`
Must change together with step C, otherwise `release-build` fails. After `tap(wait_for(r"Settings\""))`:
1. Wait for `Storage and library`, take `minified-2-settings`.
2. Scroll: `adb shell input swipe 540 1600 540 500 300`, once per second, until `Version 20\d\d` is on the screen (at most 90 s; the engine unpacks first). This is the engine's version (TC-REL-1), and it works in flight mode.
3. TC-SET-4, the real thing: scroll on to `Delete everything`, tap it, tap the field, `adb shell input text DELETE`, tap the button of the dialog, and wait until `pidof` finds nothing (20 s). Start `MainActivity` again: the first run is there (`Start` or `Paste a link instead`), and the crash log is empty.

## Decisions
1. **7 days without any use,** not one hour after the last. The old rule could take a file while another app was still playing it. Play, share, Protect, Undo and a new download count as use.
2. **The file goes first, its row second.** A file that can't be deleted therefore stays in the list, with a notice and "Try again". This answers the question of phase 3 on TC-CLN-3.
3. **A clock that jumped costs one day.** The first run after it only notes the time.
4. **The first automatic run is a day after the switch,** also with "Remove them too". Until then it can be switched off again.
5. **The offer comes once** and is gone with either answer. "Turn on" can still ask about older files; closing that question leaves the rule off, and the switch is on S-14.
6. **A full phone:** removing works without Undo, turning Groq off destroys the key even when the consent can't be written, and a clip still opens. WorkManager would have ended the app at every start; it has a listener now.
7. **"Try again" stays beside "Free up space".** Otherwise a failed job had no way on after the space was made.
8. **Delete everything doesn't go on by itself** after the app was killed on the way. The library shows what is left.
9. **What stays is said before the word is typed:** documents saved elsewhere, and gallery files of an earlier installation, which Android doesn't let the app delete.
10. **Half a document is deleted again.** Where a place can't delete, the owner is told. An earlier file that couldn't even be opened is left alone.
11. **Languages:** only codes that Groq's model knows, the phone's own first.
12. **Android 10 and 11** show the phone's colour for the first moment when the owner chose the other theme; later versions remember it.

## Security, privacy, performance of this phase
| Point | Shown by |
|---|---|
| Only `CleanupPolicy` chooses files; protected, used, queued and just undone ones stay | `CleanupPolicyTest`, `CleanupTest`, `RemovingTest` |
| Delete everything: order, killed half-way, running download, a file in the middle of being written, a full phone | `AppWiperTest`, `CleanupDeviceTest` |
| The Groq code: gone with "Turn off" and with the wipe, also on a full phone | `ServiceKeyStoreTest`, `SettingsViewModelTest`, `CleanupDeviceTest` |
| Nothing that isn't the app's is deleted; what stays is said | `CleanupDeviceTest`; owner check |
| A full phone never ends the app | `FullPhoneTest`, `PhoneFullTest`, `StorageViewModelTest`, `SettingsViewModelTest`, `AppWiperTest` |
| Whole documents or none | `DocumentsTest` |
| Every shipped part has its licence | `checkLicences`, `LicencesTest` |
| Clean-up runs once a day in a worker, never at start; the engine is asked for its version only on S-09 | `CleanupTest`, `SettingsViewModelTest` |
| The lists of files and of hidden files use an index | `QueryPlanTest` |
| The licence texts are read on IO, line by line on the screen | `LicencesTest`; look at S-09 on the emulator |

## For later phases
- **Phase 10:** network capture must show nothing while Delete everything works. `docs/legal/licences.md` lists what couldn't be read from here (hosts that are blocked) and has to be settled before a release.
- Remove the word "phase" from comments that name one, when `Ready` is gone.

## Hand over
`./gradlew check assembleRelease assembleDebugAndroidTest`; push; `check`, `release-build` and `device` green; start `device-extra` once by hand for API 29. Update `traceability.md` (FR-14, FR-18, FR-19, FR-20, FR-23, NFR-LIC-1, NFR-PRIV-1) and `status.md`.

**Owner checks, phase 9** (never ticked by an agent)
- [ ] Preview app: protect one clip, switch on removal after 7 days, look again after a week.
- [ ] Start a long video in VLC from the app, go back and remove its file: VLC goes on or stops, nothing crashes.
- [ ] Settings, Download engine, Check now.
- [ ] Choose the dark theme on a light phone, close the app and open it again.
- [ ] Preview app, when you no longer need what is in it: export first, then Delete everything. Look into the gallery: nothing from ClipTiffin is left but what an earlier installation made.
