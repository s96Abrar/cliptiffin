# Phase 8 build sheet: Transcripts and search

Branch `phase-8-transcripts`. Needs phases 1 to 7. Read `CLAUDE.md`, then this file step by step. **There is no player in this app:** Play opens VLC or the phone's own one. Rules are in TRD §9, looks and texts in the brief (S-04, S-08, S-12, §8.7, §8.14) and `docs/design/mockups.png`; this sheet doesn't repeat them.

`M` = `app/src/main/java/app/cliptiffin`, `T` = `app/src/test/java/app/cliptiffin`, `A` = `app/src/androidTest/java/app/cliptiffin`.

## 0. Before the first step

**Everything that thinks is finished and tested. Don't rewrite it.** You write four screens on top of it and connect them: steps A to F.

| Finished | Files |
|---|---|
| Captions, export, import | `M/transcript/`: `CaptionParser`, `TranscriptExporter`, `TranscriptImporter`, `Segments` |
| Getting the text in the queue | `TranscriptJob`, `JobRunner.write`, `JobDao.setNeedsMedia`, `StartupRecovery` |
| Key and Groq | `ServiceKeyStore`, `KeyCipher`, `KeystoreCipher`, `TranscriptService`, `GroqTranscriptService`, `scripts/groq_try.py` |
| Marked words | `Highlights`; `M/ui/components/MarkedText.kt` |
| Logic of the screens | `M/ui/transcript/`: `TranscriptViewModel`, `ServiceViewModel`, `AddTextViewModel`; `M/ui/search/SearchViewModel`. All four are in `AppContainer` (`transcriptViewModel`, `serviceViewModel`, `addTextViewModel`, `searchViewModel`) |
| The list of lines | `M/ui/transcript/TranscriptLines.kt` |
| Sharing a text | `ShareOut`, `ShareViewModel` |
| Read and Share in a notification | `AndroidQueueNotifier`, `MainActivity`, `ClipTiffinRoot` (`Opening.Read`) |
| Clip page | `ClipViewModel`: `finishSetup`, `removeText` |
| Test doubles | `FakeCipher`, `FakeTranscriptService`; `Rig.reader`, `Rig.serviceSheet`, `Rig.addText`, `Rig.searchPage` |
| Device tests | `KeystoreCipherTest` (3), `MediaJoinerTest` (one more), `TextFlowTest` (2, **they need your screens**). `config/min-device-tests.txt` is 35 |

**Not proven:** nothing ran on an emulator, and nobody has asked the real Groq. Its limits, and whether it takes `bn`, are owner check SP-3.

**Traps**
- **The code of the owner** is only in `ServiceViewModel`. No screen gets more than `ending` (4 characters). Never use `rememberSaveable`, a log, a message or a content description for what was pasted. The field of step B is `readOnly`: nothing is typed there, so no keyboard learns it.
- No test pastes a code on a phone: that would ask the real Groq. On the JVM the fake answers. A made-up code looks like `gsk_not_a_real_key`; `check_forbidden.py` refuses anything that looks like a real one.
- The pasted **text** is in `AddTextViewModel.field`, not in `rememberSaveable`: a long one there closes the app.
- A ViewModel of a sheet needs `rememberViewModelStoreOwner()`, as `Sheet.Share` in `ClipTiffinRoot` does. Without it the next clip gets the old sheet.
- Places to mark come from `Highlights` and nowhere else. Never cut a text by hand with `take` or `substring`: Bangla and Arabic letters break.
- Yellow (`Mark.STORED`) only for words from a text. In a title or a name: `Mark.UNDERLINE`.
- `matchesLooks(…, sheet = true)` for what goes into a sheet.
- A test that reads a state waits for exactly that state: `state.first { … }` or `until { … }`, never a plain read after a tap.
- Icons with a name are found by `contentDescription`, texts by `hasText`.
- This sheet was written while the player was being taken out of phase 7. In `ClipScreen`, `ClipTiffinRoot` and `DownloadsScreen` only the names count, and Play and Watch stay as you find them. If something named here is gone, stop and ask.
- All texts exist in `strings.xml`. No new text, no new library.
- **Don't change:** anything in the table above, unless a test shows a mistake; then stop and say so. `scripts/smoke.py` and `run_device_tests.sh` belong to the orchestrator.

## Every place that `Ready.TEXT` switches on

| Place | What appears | Who |
|---|---|---|
| `LibraryScreen` (search field; button in a low window) | Search | finished; the screen is step D |
| `ShareSheet`, `Kinds` | Text as fourth kind | finished; look at the pictures |
| `AndroidQueueNotifier.finished` | Read and Share | finished |
| `ClipTiffinRoot`, `Opening.Read` | Opens S-04 | finished; the route is step C |
| `ClipScreen`, `ClipBox` | Third box; Add text, Replace text, Remove text in the menu | step E |
| `ClipScreen`, `Details` | Notice of a failed text | step E |
| `DownloadsScreen`, `RowAction` | Finish setup, Check code, Paste text | step E |
| `ContractsTest`, `TC-CON-1` | Third value becomes `true` | step F |

Need no switch: the filter "Text" (S-01) and the pill are there since phase 4 and stay empty without a text; `DownloadNews` and the progress notification know texts already. The bar for several clips has no "Get text": the brief doesn't ask for it.

`Ready` stays `false` until step F, so tests of the clip page and the library that need it run only then. Do E and F in one go.

## Step A. Text help, S-12 (P8.6)
New: `M/ui/transcript/TextHelpSheet.kt`, `T/ui/transcript/TextHelpSheetTest.kt`.

```kotlin
@Immutable
class TextHelpActions(
    val onSetUp: () -> Unit = {}, val onPasteText: (() -> Unit)? = null, val onOpenGroq: () -> Unit = {}, val onTerms: () -> Unit = {},
    val onPasteCode: () -> Unit = {}, val onAgree: () -> Unit = {}, val onClose: () -> Unit = {},
)
@Composable fun TextHelpSheet(state: ServiceUiState, fromSettings: Boolean, actions: TextHelpActions)     // ClipSheet around the body
@Composable internal fun TextHelpBody(state: ServiceUiState, fromSettings: Boolean, actions: TextHelpActions)  // for the pictures
```

**Step A** (`Explain`): the two tiles and the arrow of the mockup (`ic_graphic_eq` → `ic_notes`, 56 dp, `surfaceContainerHigh`, `clearAndSetSemantics {}`), `help_a_title`, `help_a_body`. Buttons: `MainButton(help_a_setup)`, `TonalButton(help_a_paste, large = true)` only when `onPasteText != null`, `PlainButton(action_not_now)` closes.

**Step B** (`EnterKey`): `help_b_title`; three steps with a 32 dp number circle; under step 1 the button `help_b_open` (`ic_open_in_new`). `help_b_step2` and `help_b_step3` hold `<b>`: read them with `AnnotatedString.fromHtml(stringResource(…))`. Then the field, `help_b_consent` (`bodyMedium`), `PlainButton(help_b_terms)`, and **directly under these two** `MainButton(if (fromSettings) help_b_agree_settings else help_b_agree_get)`. The sheet scrolls; consent and button scroll together.

The field: `OutlinedTextField(value, {}, readOnly = true, singleLine = true, label = help_b_label, trailingIcon = Paste)`. `value`: empty, or `"gsk_" + "•".repeat(12) + ending` when `ending` isn't empty.

| `check` | Open Groq | Paste | Below the field | Agree |
|---|---|---|---|---|
| `EMPTY`, `opened` false | `InkButton` | `PlainButton` | – | off |
| `EMPTY`, `opened` and `clipboardHasText` | `TonalButton` | small `InkButton` | – | off |
| `CHECKING` | `TonalButton` | off | 20 dp `LoadingIndicator`, `help_b_checking` | off |
| `WORKS` | `TonalButton` | `PlainButton` | `ic_check_circle_filled`, `help_b_works` | **on** |
| `WRONG_FORMAT` | as `EMPTY` | `PlainButton` | red, `help_b_bad_format` | off |
| `REJECTED` | as `EMPTY` | `PlainButton` | red, `help_b_rejected` | off |
| `NOT_REACHED` | as `EMPTY` | `PlainButton` | red, `help_b_offline` | off |

`isError` for the last three. The line below the field is a polite live region.

**In `ClipTiffinRoot.Sheets`,** `is Sheet.TextHelp`:
```kotlin
val owner = rememberViewModelStoreOwner()
val model = viewModel<ServiceViewModel>(owner, factory = viewModelFactory { app, saved -> app.serviceViewModel(sheet.clipId, saved) })
```
- `state == Done` → `LaunchedEffect(state) { nav.closeSheet() }`. It may be `Done` at once: Groq was set up meanwhile, and the text is asked for again.
- `onOpenGroq`: `model.opened()`, then `context.startSafely(Intent(Intent.ACTION_VIEW, "https://console.groq.com/keys".toUri()))`. Terms: `https://console.groq.com/docs/your-data`. Two `private const val` in this file. Both are an owner check: they can't be opened here.
- Paste: `pastedText(context)?.let(model::paste)`. This is the only place that reads the clipboard.
- Whether it has text, without reading it: in `LifecycleResumeEffect` and when `LocalWindowInfo.current.isWindowFocused` becomes true: `model.clipboard(clipboard.primaryClipDescription?.hasMimeType("text/*") == true)`.
- `onPasteText`: `sheet.clipId?.let { id -> { nav.open(Sheet.AddText(id)) } }`.

| Test (`T/ui/transcript/TextHelpSheetTest.kt`, with `TextHelpBody`) | Expect |
|---|---|
| `TC-TRN-8` every row of the table | The text below the field; Agree on only at `WORKS` |
| `TC-TRN-8` from Settings | "Agree and turn on"; no "Paste the text myself" in step A |
| `TC-TRN-2` `WORKS` with `ending = "7Q2x"` | The field ends with it; no node says `gsk_not` |
| Order | The top of the consent is above Agree, and nothing with a click is between the terms and Agree |

## Step B. Add text (P8.6)
New: `M/ui/transcript/AddTextSheet.kt`, `T/ui/transcript/AddTextSheetTest.kt`.

`AddTextSheet(field: TextFieldState, state: AddTextUiState, onPaste, onPick, onSave, onEdited, onReplace: (Boolean) -> Unit, onClose)` with `AddTextBody` inside `ClipSheet`. Copy the frame of `AddLinkSheet` and `AddLinkBody` (`SheetBody`, buttons with the keyboard open).

- `addtext_title`, `addtext_body`, `OutlinedTextField(state = field, …)` at least 160 dp high, at most 40 % of the window (it scrolls inside), label `addtext_label`, `inputTransformation = InputTransformation.maxLength(AddTextViewModel.MOST_TYPED)`, trailing `PlainButton(action_paste)`.
- `LaunchedEffect(field) { snapshotFlow { field.text.length }.drop(1).collect { onEdited() } }`.
- Under the field: `EMPTY` → `addtext_empty`; `BAD_FILE` → `err_bad_file_title` + ". " + `err_bad_file_body`.
- Buttons: `MainButton(addtext_save, enabled = !state.reading)`, `TonalButton(addtext_pick, icon = ic_file_open, large = true)`.
- `state.askReplace` → `ConfirmDialog(dlg_replace_text_title, dlg_replace_text_body, dlg_replace_text_button, …)`.

**In `Sheets`,** `is Sheet.AddText`, with an owner of its own: paste is `pastedText(context, AddTextViewModel.MOST_TYPED + 1)?.let(model::paste)` (one more than allowed, so a text that is too long is refused and not cut). The picker is `rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument())` with `arrayOf("text/*", "application/x-subrip", "application/octet-stream")`; the content is checked, not the kind. The file's name: `OpenableColumns.DISPLAY_NAME` through `contentResolver.query`, inside `withContext(container.dispatchers.io)`, null when that fails; then `model.pick(uri, name, nav::closeSheet)`. `save` and `answerReplace` also take `nav::closeSheet`.

| Test | Expect |
|---|---|
| Empty, bad file | The text under the field |
| `askReplace` | "Replace the text?"; Replace calls `onReplace(true)`, Cancel `onReplace(false)` |

## Step C. The reader, S-04 (P8.7)
New: `M/ui/transcript/TranscriptScreen.kt`, `T/ui/transcript/TranscriptScreenTest.kt`.

```kotlin
@Immutable
class TranscriptActions(
    val onBack: () -> Unit = {}, val onLine: (Segment) -> Unit = {}, val onPicture: () -> Unit = {}, val onFind: (String) -> Unit = {}, val onMove: (Int) -> Unit = {},
    val onTimes: () -> Unit = {}, val onSave: (srt: Boolean) -> Unit = {}, val onReplace: () -> Unit = {}, val onRemove: () -> Unit = {},
    val onCopy: () -> Unit = {}, val onShare: () -> Unit = {}, val onGetText: () -> Unit = {},
)
@Composable fun TranscriptScreen(state: TranscriptUiState, actions: TranscriptActions, modifier: Modifier = Modifier)
```

1. **Bar** (64 dp, not a Material app bar): back, space, find (`ic_search`, `a11y_find`), menu. While finding: back (ends finding and calls `onFind("")`), a text field without a border (`text_find_hint`, focus at once), `text_find_count` with `currentMatch + 1` and `matches.size`, `ic_keyboard_arrow_up` (`a11y_previous`, `onMove(-1)`), `ic_keyboard_arrow_down` (`a11y_next`, `onMove(1)`). Whether it is finding: `rememberSaveable`. A `BackHandler` ends finding first. The field's text: `rememberSaveable`; each change calls `onFind`. With `LargeText.stacks` count and arrows go on a second line.
   Query not blank and `matches` empty → `text_find_none` under the bar, politely announced.
2. **List:** `TranscriptLines(state, actions.onLine, padding = …) { Header(…) }`. Give it padding at the end for the two buttons and the fade, `Sizes.maxContent` as width, centred. Don't build a list of your own and don't scroll it: it opens at its line and follows the matches by itself.
3. **Header:** `clipTitle(row)` as heading (`titleLarge`), the source line, and at the end `ClipPicture(row.picture(), …)` 96 × 54 dp, tappable → `onPicture`. With `LargeText.stacks` the picture goes above. Source line by `transcript.source`: `text_source_captions`, `text_source_auto`, `text_source_groq` with the language's name, or `text_source_added`. The name: `Locale.forLanguageTag(language).getDisplayName(the phone's first locale)` with a capital first letter; null or a name equal to the code → `text_language_unknown`.
4. **Menu:** Hide times or Show times · Save as .txt · Save as .srt · Replace text · Remove text (danger). `hasTimes` false: no times and no .srt. Remove asks first: `ConfirmDialog(dlg_remove_text_…, danger = true)`.
5. **Bottom:** a 40 dp fade to `background`, then `TonalButton(action_copy_all, icon = ic_content_copy, large = true)` and `MainButton(action_share, icon = ic_share)` side by side, stacked with `LargeText.stacks`, above the navigation bar.
6. `Loading`: bar only, and after 300 ms six grey lines (`surfaceContainerHigh`, no movement). `Missing`: `EmptyState(text_gone)` with `MainButton(text_gone_button)`. `Gone`: nothing; `ClipTiffinRoot` leaves, as `Clip` does with `ClipUiState.Gone`.

**In `ClipTiffinRoot`:** `screen<Route.Transcript> { … }` with `app.transcriptViewModel(route.clipId, route.atMs, route.line, saved)`. `id` = `container.movedClips.current(route.clipId)`.
- `onLine` (called for YouTube only; `TranscriptLines` makes no other line tappable), in a scope: `model.openOutside(line.startMs)`; null or `!context.startSafely(it)` → `model.notOpened()` and the message `clip_no_app`. Also when the file is stored: the app that plays a file can't be told where to begin.
- `onPicture`: exactly what the picture of the clip page does, stored or not. Read `ClipTiffinRoot.Clip` and call the same function; if it is private to that page, move it out, don't copy it.
- `onCopy`: in a scope `model.copyAll()?.let { … }`: `ClipData.newPlainText(null, it)`, and `snack_text_copied` below Android 13, as `copyLink` does. Null: the ViewModel has said why.
- `onSave`: two `CreateDocument` launchers, `"text/plain"` and `"application/x-subrip"`, started with `model.suggestedName(srt)`; result → `model.saveAs(it, srt)`.
- `onReplace` → `Sheet.AddText(id)`; `onShare` → `Sheet.Share(id, ShareKind.TEXT)`; `onGetText` → `model.getAgain(); nav.back()`.

| Test (`TranscriptScreenTest`) | Expect |
|---|---|
| `TC-RDR-1` menu with and without times | With: 5 lines. Without: Save as .txt, Replace, Remove |
| `TC-RDR-1` find | Typing calls `onFind`; "2 of 7" for `currentMatch = 1`; back calls `onFind("")` and shows the first bar |
| No match | `text_find_none` |
| Remove | Asks; only the red button calls `onRemove` |
| `Missing` | "Get text" calls `onGetText` |
| Source line | One case for each of the four sources, and for language null |

Copying a **selection** is Android's own: press long, drag, Copy. `TranscriptLines` has the `SelectionContainer`. Look at it once on the emulator.

## Step D. Search, S-08 (P8.8)
New: `M/ui/search/SearchScreen.kt`, `T/ui/search/SearchScreenTest.kt`.

`SearchScreen(state: SearchUiState, onType: (String) -> Unit, onOpen: (SearchHit) -> Unit, onClearRecent: () -> Unit, onBack: () -> Unit)`

1. **Field** as in the mockup: 52 dp, `Corners.full`, `raised`; back inside at the start, `ic_close` (`a11y_clear`) at the end when there is text. `BasicTextField` with one line, `ImeAction.Search`, focus and keyboard at once (`FocusRequester` in `LaunchedEffect(Unit)`; not again after coming back: `rememberSaveable` flag). Its text is `rememberSaveable`, starts with `state.query`, and each change calls `onType`.
2. **`hits == null`:** no recent searches → `search_prompt` centred; else `GroupHeading(search_recent)` with `PlainButton(search_clear_recent)` and one `GroupItem` per search. A tap sets the field and calls `onType`.
3. **`hits` empty** and `!searching`: `search_none_title` with `hitsFor`, `search_none_body`.
4. **Hits:** `search_count`, then a `LazyColumn`, key `hit.row.id`, `Sizes.choiceGap` apart, corners as `GroupItem`. Each is one clickable `Row` (`raised`): `ClipPicture` 88 dp wide, title, where, text.
   - Title: `foundIn == TITLE` → `MarkedText(title, Highlights.ofWords(title, state.hitsFor), Mark.UNDERLINE, titleSmall, maxLines = 2)`, else plain. Author found → the author's line in the same way.
   - Where: `search_in_title`, `search_in_author`, or for a text `search_in_text` with `clockText(startMs)` of the matching line, `search_in_text_no_time` when that is below 0. The matching line is `hit.lines[if (hit.segmentIndex == 0) 0 else 1]`.
   - Text: `val shown = remember(hit, state.hitsFor) { Highlights.around(hit, state.hitsFor) }`, `MarkedText(shown.text, shown.places, Mark.STORED, bodyMedium, maxLines = 3)`.
   - Always `hitsFor`, never `query`: old results stay while the owner types.
5. **Root:** `screen<Route.Search>` with `searchViewModel(saved)`; `onOpen = { nav.open(model.open(it)) }`; `LifecycleStartEffect(model) { model.refresh(); onStopOrDispose { } }`.

| Test (`SearchScreenTest`) | Expect |
|---|---|
| `TC-SRCH-1` one hit of each kind | The three "where" texts, "In the text at 0:14" included; a tap gives that hit |
| `TC-SRCH-1` text without times | "In the text" |
| Nothing found | Title with the words of `hitsFor` |
| Recent | A tap on one calls `onType` with it |

## Step E. The clip page, downloads (P8.6, P8.7)
Files: `M/ui/clip/ClipScreen.kt`, `M/ui/downloads/DownloadsScreen.kt`, `M/ui/ClipTiffinRoot.kt`.

1. `ClipActions` gets, **at the end**: `val onRead: () -> Unit = {}`, `val onTextHelp: () -> Unit = {}`, `val onAddText: () -> Unit = {}`, `val onRemoveText: () -> Unit = {}`. In `ClipTiffinRoot.Clip`: `Route.Transcript(id)`, `Sheet.TextHelp(id)`, `Sheet.AddText(id)`, `model::removeText`, each with `container.movedClips.current(id)`.
2. One list for the page: `private val kinds = if (Ready.TEXT) JobType.entries else listOf(JobType.VIDEO, JobType.AUDIO)`. Use it for `failed` in `Details` and for `buttons` and `slots` in `ClipBox`.
3. `SlotUi`: `playable = if (type == JobType.TRANSCRIPT) Ready.TEXT else Ready.WATCH_AND_SHARE`; `finishSetup = ready.finishSetup`. `clip.hasTranscript` also counts for `stored` (the heading "On this phone").
4. Tap on the text box: `STORED` → `onRead()`. `EMPTY` → `onGet(TRANSCRIPT)`, but `onAddText()` when `blocked` (brief §7: a clip that can't be downloaded keeps its text box, and its tap opens Add text). `FAILED` → its first button, as now. Long press on an empty text box: nothing (`onChooseQuality` is for video only).
5. Menu of a stored text box: Read (`ic_notes`), Share (`onShare(ShareKind.TEXT)`), Remove text. **`kindOf` and `shareKindOf` in this file take everything that isn't video for audio.** Give `shareKindOf` a `when` with all three, and never call `kindOf` or `onRemove` for a text.
6. Menu at the top, after Copy link: `clip_add_text` or `clip_replace_text` (`ic_content_paste`) → `onAddText()`; with a text also `clip_remove_text` (`ic_delete`). Both "Remove text" ask first with the dialog of step C, so make that dialog an `internal` composable in `TranscriptScreen.kt`.
7. `jobButtons`: `SET_UP_TEXT`, `CHECK_CODE` → `actions.onTextHelp`; `PASTE_TEXT` → `actions.onAddText`. The sheet finds out by itself whether it shows step A, step B, or just asks again.
8. `DownloadsActions` gets `onTextHelp` and `onAddText` (`(clipId: Long) -> Unit = {}`, at the end); `RowAction` gets the same three actions. In the root they open the sheets over the list.

| Test | Expect |
|---|---|
| `ClipScreenTest`: tap on the text box, stored, empty, blocked | `onRead`, `onGet(TRANSCRIPT)`, `onAddText` |
| `ClipScreenTest`: failed with each of `SERVICE_KEY_NEEDED`, `SERVICE_KEY_REJECTED`, `NO_SPEECH`, `SERVICE_LIMIT` | `onTextHelp`, `onTextHelp`, `onAddText`, nothing before its time |
| `ClipScreenTest`: long press on the stored box, Remove text | Asks, then `onRemoveText`; `onRemove` is never called |
| `ClipScreenTest`: `finishSetup = true` | The box says "Finish setup", and its tap is `onTextHelp` |
| `DownloadsScreenTest`: a failed text | "Finish setup" gives the clip's id |

## Step F. Switch it on, pictures, walk (P8.7, P8.8)
1. `M/core/Ready.kt`: `TEXT = true`. `T/ContractsTest.kt`, `TC-CON-1`: `true, true, true, false`.
2. In `AndroidQueueNotifierTest`, add to `TC-SHR-5`: a finished `TRANSCRIPT` has "Read", "Share"; the first opens `MainActivity.reading`.
3. New `T/ui/Phase8PicturesTest.kt`, in the style of `Phase7PicturesTest`:

| Name | Looks | Shows |
|---|---|---|
| `help-a`; `help-b-start`, `-back`, `-checking`, `-works`, `-format`, `-rejected`, `-offline` | everywhere for `help-a` and `help-b-works`, light and dark for the rest; `sheet = true` | S-12, one for each row |
| `add-text`, `add-text-error` | everywhere; light | Add text |
| `reader`, `reader-find`, `reader-gone` | everywhere; light, dark, large; light | S-04 with 8 lines, one in Bangla, one in Arabic |
| `search`, `search-recent`, `search-none` | everywhere; light, dark; light | S-08: a hit in a text, a title, an author; one of them Bangla |

4. Pictures that change: the clip page and the box with three compartments, the library with the search field, and the share sheet with four kinds. Run `./gradlew verifyRoborazziDebug`, record **only** the classes that failed (`:app:recordRoborazziDebug --tests …`), and look at each changed one next to the mockup.
5. `A/UiWalkTest.kt`. In the library after `walk-05`: tap the search field, wait for `search_prompt`, `walk-05b-search`, `compose.goBackPastKeyboard(hasText(search_prompt))`. On the clip page after `walk-07c-share`: menu, "Add text", wait for `addtext_title`, `walk-07d-add-text`, `compose.goBackPastKeyboard(hasText(addtext_title))`. S-04 and S-12 are photographed by `TextFlowTest`. The number of tests stays 37.

Prove: `./gradlew :app:testDebugUnitTest --tests '*.transcript.*' --tests '*.search.*' --tests '*ClipScreenTest' --tests '*DownloadsScreenTest' --tests '*ContractsTest' --tests '*AndroidQueueNotifierTest'`

## What the device tests do
| Test | Shows |
|---|---|
| `TC_TRN_7` (3) | Real Keystore: saved, replaced, removed; in no file of the app in plain text; lost or changed → not set, and it can be set again |
| `TC_TRN_1_the_sound_of_a_stored_video` | Sound copied from a gallery file and from a private one |
| `TC_SRCH_1_from_a_spoken_word…` | Bangla word → result → S-04 at line 300 of 400 → Back to the results. It never taps the line: that would open YouTube |
| `TC_TRN_8_step_B…` | Failed text → step A → step B → Back → "Finish setup", also after Android made the page again |

`TextFlowTest` finds things by their texts, so a result and a line must keep their words as text (no `contentDescription` over them). It opens no other app; keep that.

## Decisions
1. **Captions first, always,** on any network. Several asks for one clip cost nothing at Groq. A refusal of the site ("sign in", "slow down") is shown as such and doesn't send the sound instead.
2. **Languages on "Same as the video":** the phone's first three, then English, then any other human-made one. Groq gets no language then and finds it out.
3. **Too long is said before the key is asked for:** nobody should set up Groq for a clip it can't take.
4. **A sent request is never repeated by the app.** Cut off after everything was sent: "Couldn't write this one down", and the owner decides. It may have been counted already (SP-3).
5. **A text is never overwritten** by a job, only by the owner after a question.
6. **The code can't be opened any more** (new phone, Keystore lost): it counts as not set, and S-12 starts again.
7. **After Android closed the app** during step B the code has to be pasted again. It is never written down before the tap on Agree.
8. **Agree asks for this clip only.** Other clips that wait for Groq start with one tap each.
9. **Copy all** stops at 100,000 characters, sharing as text at 50,000 (then a file). Shared text has no times; copied and saved text has them when they are shown.
10. **A line opens YouTube at its second, or nothing.** Facebook has no address with a time, and no time is promised for a file that another app plays.
11. **Marks change only the colour behind and of the letters.** Another weight would break joined letters.

## Security, privacy, performance of this phase
| Point | Shown by |
|---|---|
| The code: sealed with the Keystore, in no file, state, message or saved instance; its own file, never in an export; backups are off | `KeystoreCipherTest`, `ServiceKeyStoreTest`, `ServiceViewModelTest`, `GroqTranscriptServiceTest`, `checkManifest` |
| The code goes in one header to one host; no redirects; a false certificate gets nothing | `GroqTranscriptServiceTest` |
| Nothing is sent before Agree but the check after Paste | `TranscriptJobTest`, `ServiceViewModelTest` (`TC-TRN-2`) |
| Sound is called `audio.m4a`; no title, id or link | `TC-TRN-1` |
| The temporary sound goes: success, error, cancel, lost Wi-Fi, killed app | `TranscriptJobTest` |
| Groq's own words are never shown or logged | `TC-TRN-3` |
| Huge and hostile caption files, imports and answers | `CaptionParserTest`, `TranscriptFilesTest`, `GroqTranscriptServiceTest`, `AddTextViewModelTest` |
| Read and Share only through the door that isn't exported | `MainActivityTest`, `TC-SEC-4` |
| A long text goes as one file that only the chosen app may read; deleted after a day | `ShareOutTest`, `TC-SHR-3` |
| 50,000 lines open at once; search in 2,000 clips with text: under 0.1 s on a computer | `TranscriptLinesTest`, `TranscriptViewModelTest`, `SearchSpeedTest` |

## For later phases
- **Phase 9, Settings:** language → `transcriptLanguage`. Groq on → `Sheet.TextHelp(null)`. Off → first `consentedService = NONE`, then `serviceKeys.clear()`. "Delete everything" clears the key and the Keystore entry too.

## Hand over
`./gradlew check assembleRelease assembleDebugAndroidTest`; push; `check`, `release-build` and `device` green. Update `traceability.md` (FR-11 to FR-14, FR-16, FR-17, FR-22) and `status.md`.

**Owner checks, phase 8** (never ticked by an agent)
- [ ] SP-3: `python3 scripts/groq_try.py sound.m4a` on your own computer, with one clip in each language you use; again with `--language bn` for Bangla. `--show` prints the text. Note the quality, and any limit that Groq names, in `status.md`; never the code.
- [ ] TC-LIVE-2: 5 clips with captions, 5 without; note what is left of the free allowance.
- [ ] Both Groq pages open from the sheet: the one for codes and the data terms. Read the terms and compare them with the consent text.
- [ ] Select a few words of a Bangla text in S-04 and copy them.
- [ ] Tap a line of a YouTube clip: YouTube opens at that second.
- [ ] TalkBack: get a text, read a line, open YouTube from it.
