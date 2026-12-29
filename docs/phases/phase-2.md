# Phase 2 build sheet: Design system

Plan 0.3, prepared 2026-12-28. Branch `phase-2-design`, started from `main` **after phase 1 is merged**. Read with `docs/sdlc/implementation-plan.md` (Phase 2) and the design brief §3 to §7, §10, §11.

The code, texts, icons, font, tests and pictures of this phase are already in the branch. They were built and tested together on top of phase 1: `./gradlew check` was green with the edits below. Your work is to connect them, prove each step and note the results. **Don't tidy, rename or rewrite the finished files.** If a command gives another result than the one written here, stop and report the command and its output.

## 0. How to work
1. Do P2.1 to P2.6 in this order. One commit per step, `P2.1: Theme` and so on. A step's files are listed with it: `git add` those and nothing else. If git has nothing to commit for a step, write "no change" in the pull request and go on.
2. Do **all** edits under P2.1 before the first build. Until then the project can't be green.
3. After each step run its **Verify** commands, then `./gradlew check`, then commit.

### Files of phase 1 that this phase replaces
If a merge asks, take **this** branch's version of all five, whole:
`ui/theme/Theme.kt`, `MainActivity.kt`, `res/values/strings.xml`, `res/values/colors.xml`, `res/drawable/ic_launcher_foreground.xml`.
Everything else from phase 1 stays as it is on `main`, except the edits in P2.1.

### Traps
- **`testDebugUnitTest` never compares pictures.** `check` and `verifyRoborazziDebug` do.
- **Never run `recordRoborazziDebug` to get a red picture green.** Record only after a change you were asked for, look at every changed picture, and name them in the commit.
- **Pictures stand still:** `matchesLooks` uses `reducedMotion = true`, so the wavy progress line is a straight line in them. That is right.
- **Dialogs fill the whole width in the test pictures.** On a phone Android leaves a margin. Don't "fix" it.
- **`TextStyle` already sets the side of the text.** Don't pass `TextAlign.Start`: it follows the words, so an English title in an Arabic layout would stand on the wrong side.
- **Read a percentage only while drawing.** Pass `progress` on as a function. `progress(type)` inside a composable makes the whole list compose again at every percent, and `TiffinBoxTest` fails.
- **Yellow** (`clipColors.stored`) is only for something stored on this phone.
- **No new texts.** A missing text goes into the brief first. Ask.
- No `@Preview` functions: `ui/components/Gallery.kt` in the tests shows every state, and its pictures are checked.

---
## P2.1 Theme
**In the branch:** `ui/theme/Color.kt`, `Type.kt`, `Shape.kt`, `Motion.kt`, `Spacing.kt`, `Theme.kt`; `app/src/main/res/font/schibsted_grotesk.ttf`, `app/src/main/assets/licences/ofl.txt`; `config/compose-stability.conf`; `T/ui/theme/ThemeTest.kt`. (`T` is `app/src/test/java/app/cliptiffin`.)

What later phases use:

| Name | For |
|---|---|
| `ClipTiffinTheme(darkTheme, reducedMotion, content)` | Around every activity. Both have the phone's setting as default |
| `MaterialTheme.clipColors` | `stored`, `raised`, `workingFill`, `pictureChip` and the other colours Material has no role for |
| `Spacing`, `Sizes`, `Corners`, `Durations`, `LargeText.stacks` | Every size, shape and duration. Add one here if the brief has it and it is missing |
| `LocalReducedMotion.current` | For an animation of your own. Material's own follow the theme |
| `TextStyle.tightFor(text)`, `TextStyle.strong()` | The three largest styles; a bold label |

**Edit 1, `app/build.gradle.kts`.** Directly above the line `android {`:
```kotlin
composeCompiler {
    // Lists and the data classes of core and data never change once made. Compose can't see that by itself.
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("config/compose-stability.conf"))
}

```
and directly below `testImplementation(libs.compose.ui.test.junit4)`:
```kotlin
    testImplementation(libs.compose.ui.test.junit4.accessibility)
```
The library is in TRD §2.1 already.

**Edit 2, `gradle/verification-metadata.xml`. Do this one last,** after edits 3 to 6. The JVM tests now bring two libraries that only the emulator tests had. Run:
```bash
./gradlew --write-verification-metadata sha256 check assembleDebug assemblePreview assembleRelease assembleDebugAndroidTest
git diff gradle/verification-metadata.xml
```
The difference must be only these additions, with exactly these hashes. Anything else: stop.

| File | SHA-256 |
|---|---|
| `androidx.test:rules:1.4.0` `.aar` | `01401cd7d1185530f6081ce503ce611d18d8a483ea15599a16c39f15b2f8e7d8` |
| `androidx.test:rules:1.4.0` `.pom` | `01545f7b65d7e6255df4601257ac89854fedbe72e5df8ddd642c7de5fcdfc197` |
| `org.checkerframework:checker-qual:3.22.1` `.jar` | `8dfb8247a3b90da2c12cba6d92cb4cc1a0919996aa8c171680862cfbf2307a93` |
| `org.checkerframework:checker-qual:3.22.1` `.module` | `66f563d8a2a1ee395a1283992fd646347f42054d071592d1f477523816e397fa` |

**Edit 3, the placeholder goes**, because the navigation takes its place:
```bash
git rm -r app/src/main/java/app/cliptiffin/ui/placeholder app/src/test/java/app/cliptiffin/ui/placeholder
git rm app/src/test/snapshots/placeholder-light.png app/src/test/snapshots/placeholder-dark.png
```

**Edit 4, `app/src/main/AndroidManifest.xml`.** In the `<activity>` of `.MainActivity`, so that sheets move above the keyboard:
```xml
            android:exported="true"
            android:windowSoftInputMode="adjustResize">
```

**Edit 5, `app/src/androidTest/java/app/cliptiffin/MainActivityTest.kt`.** Three lines:

| Old | New |
|---|---|
| `fun appStartsAndShowsItsName()` | `fun appStartsAndShowsTheLibrary()` |
| `onNodeWithText("ClipTiffin")` | `onNodeWithText("Nothing saved yet")` |
| `saveDeviceScreenshot("placeholder")` | `saveDeviceScreenshot("library")` |

**Edit 6, `T/ContractsTest.kt`.** Add the imports `app.cliptiffin.data.ClipRow`, `app.cliptiffin.data.Slot`, `app.cliptiffin.data.SlotStatus` and this test:
```kotlin
    @Test
    fun `TC-CON-1 a library row and its slots`() {
        val slot = Slot(JobType.VIDEO, SlotStatus.STORED, jobId = 3, error = null, sizeBytes = 9)
        val row = ClipRow(
            id = 1, platform = Platform.YOUTUBE, title = "Title", author = null, durationMs = 60_000, thumbPath = null,
            thumbWidth = null, thumbHeight = null, averageColor = null, metaState = MetaState.OK, savedAt = 5,
            watchState = WatchState.WATCHING, positionMs = 7, slots = listOf(slot),
        )

        assertThat(row.slots.single()).isEqualTo(slot)
        assertThat(SlotStatus.entries.map { it.name }).containsExactly("EMPTY", "QUEUED", "WORKING", "STORED", "FAILED").inOrder()
    }
```

**Verify**
| Command | Expected |
|---|---|
| `./gradlew :app:testDebugUnitTest --tests '*ThemeTest*'` | 2 tests green: TC-A11Y-1 (every pair of brief §4.1, both schemes) and TC-UI-3 (no role with a hue of 240 to 330° and a saturation over 10 %) |
| `./gradlew check assembleDebugAndroidTest assemblePreview` | `BUILD SUCCESSFUL` |

Commit also `gradle/verification-metadata.xml`, `ContractsTest.kt`, `MainActivity.kt`, `ui/nav/` and the other files the build needs if they aren't committed yet.

## P2.2 Icons and texts
**In the branch:** 53 vector files `res/drawable/ic_*.xml` and the launcher icon; `res/values/strings.xml` with every key of brief §7, §8 and §11.1; `ui/theme/ErrorTexts.kt`; `T/ui/theme/ErrorTextsTest.kt`.

- `ErrorCode.texts()` gives title, body, short form and buttons, in one `when` without `else`. `errorTitle`, `errorBody`, `errorShort` and `ErrorAction.text(site)` fill in site, time and size.
- Bold parts are written `&lt;b>…&lt;/b>`. Show those texts with `AnnotatedString.fromHtml(stringResource(…))`.
- There is no `ic_download_filled`: Google's filled and outlined drawings are the same.
- Lint's `UnusedResources` stays off until P10.1; most texts have no screen yet.

**Verify**
| Command | Expected |
|---|---|
| `./gradlew :app:testDebugUnitTest --tests '*ErrorTextsTest*'` | 3 tests green, all TC-ERR-2 |
| `./gradlew :app:lintDebug` | `BUILD SUCCESSFUL`; no missing plural |

## P2.3 Buttons, choices, sheets, messages
**In the branch,** in `ui/components/`. All take plain values and callbacks.

| File | Holds |
|---|---|
| `Buttons.kt` | `MainButton(stored = …)`, `InkButton`, `TonalButton`, `SmallTonalButton`, `PlainButton(danger = …)` (the brief's text button), `RemoveButton`, `ClipIconButton` |
| `ChoiceGroup.kt` | `ChoiceGroup`, which turns into `RadioRow`s from 130 % text |
| `ListGroup.kt` | `GroupHeading`, `ListGroup`, `GroupItem`, `GroupSwitch` |
| `ClipSheet.kt` | `ClipSheet` (the window), `SheetBody` (title, scrolling content, buttons above the keyboard) |
| `Notice.kt`, `EmptyState.kt`, `ConfirmDialog.kt`, `ClipSnackbar.kt` | The error panel, empty screens, questions, snackbar |
| `ScreenTitle.kt`, `SearchField.kt`, `StatusPills.kt` | Screen heading; `SearchButton`, which opens search; `StatusPill` and `FadingRow` |
| `Texts.kt` | `siteName`, `kindName`, `kindIcon`, `clipTitle`, `clockText`, `spokenTime`, `savedText`, `wrapped` |

**Verify:** `./gradlew :app:testDebugUnitTest --tests '*ComponentGalleryTest*' --tests '*.TextsTest'` → 63 tests green. The gallery has 15 parts, and for each one:

| Test | Case |
|---|---|
| looks as approved | TC-UI-1, TC-A11Y-5: light, dark, 200 % text, right-to-left |
| everything to tap is 48 dp | TC-A11Y-2 |
| passes Android's accessibility checks | TC-A11Y-2 |
| nothing is cut off at 200 percent | TC-A11Y-3, Bangla title included |

A later component gets an `item("name") { … }` in `T/ui/components/Gallery.kt` and is then tested in all four ways.

## P2.4 Clip row, pills, tiffin box, status control
**In the branch,** in `ui/components/`: `ClipPicture.kt`, `ClipRowItem.kt`, `MediaPills.kt`, `TiffinBox.kt`, `StatusControl.kt`, `ContinueCard.kt`, `FinishedCard.kt` (with `QuestionCard`, also for the clean-up offer), `ClipProgress.kt`, `LiveText.kt`. `data/ClipRow.kt` holds `SlotStatus`, `Slot` and `ClipRow` of TRD §5, because the components draw them; **P3.6 adds to that file, it doesn't make a new one.**

How screens use them:
```kotlin
TiffinBox(
    slots: List<SlotUi>,              // video, audio, text; SlotUi adds quality, reason for waiting, stage …
    progress: (JobType) -> Int?,      // the same function every time, for example viewModel::percentOf
    onTap: (JobType) -> Unit,
    onHold: (JobType) -> Unit,
    menu: @Composable (JobType) -> Unit = {},   // a DropdownMenu, opens at its compartment
)
ClipRowItem(row, meta, onPicture, onOpen, onHold, progress = …, selected = …, actions = …)
```
- In a `LazyColumn` use `key = { it.id }`. The row brings its own margins: no `contentPadding` at the sides, no `spacedBy`.
- `meta` is the last line, ready made: "YouTube, saved yesterday" or "Stopped at 7:58".
- `actions` are the row's TalkBack actions (brief §11.1). P4.4 fills them.
- `ClipPicture` takes a file path and lets Coil decode at the size shown.

**Verify:** `./gradlew :app:testDebugUnitTest --tests '*TiffinBoxTest*' --tests '*ClipRowItemTest*'` → 12 tests green:

| Test | Case |
|---|---|
| each state is said as in the brief; the four row tests | TC-A11Y-6 |
| a new percentage composes nothing; … composes no list row | Performance rule of this phase: 23 new percentages, 0 changes |
| being stored ends the same with and without motion | TC-UI-4, compared pixel by pixel |
| the picture plays, the rest opens, holding selects; tap and hold; not a button | Touch |

## P2.5 Navigation shell
**In the branch:** `ui/nav/Routes.kt` (`Tab`, `Route`, `Sheet`), `ui/nav/AppNav.kt`, `ui/nav/SharedPicture.kt`, `MainActivity.kt`, `ui/library/LibraryScreen.kt`, `ui/downloads/DownloadsScreen.kt`, `ui/settings/SettingsScreen.kt` (shows the version, so a tester can still tell the build); `T/ui/nav/AppNavTest.kt`, `T/ui/nav/ShellPicturesTest.kt`, `T/MainActivityTest.kt`.

- `AppNavState`: `open(route)`, `open(sheet)`, `closeSheet()`, `openTab(tab)`, `back()`, `snackbars`. The tabs live inside `Route.Home`; everything else is pushed above it, without the bar.
- **A pushed screen is added in `MainActivity`:** `screens = { screen<Route.Clip> { entry -> ClipScreen(entry.toRoute<Route.Clip>().clipId) } }`. Opening a route that isn't added yet crashes, so add the screen in the step that adds the button.
- **A sheet is added in `sheetContent`:** `when (sheet) { is Sheet.Quality -> … }`, each inside `ClipSheet(onClose = state::closeSheet)`. A sheet is saved state, not a route, so it comes back after process death.
- The `padding` a tab gets belongs in its list's `contentPadding`, so that rows run behind the bar.
- `Modifier.sharedPicture(clipId, shape)` goes on the picture in the row and on the clip screen (P4.6). It compiles, but has **not** been seen moving, because there is no second screen yet. P4.6 must look at it on the emulator.
- Rail instead of bar: height under 480 dp or width from 600 dp. Labels stop growing at 130 %; above that, holding a tab shows its name in full size.

**Verify:** `./gradlew :app:testDebugUnitTest --tests '*AppNavTest*' --tests '*ShellPicturesTest*' --tests '*.MainActivityTest'` → 12 tests green: TC-LIB-4 (tab and open sheet), TC-UI-1 (bar, rail, 130 %), TC-UI-4 (animator scale 0), back as in app flow §4.

## P2.6 Screenshot rules and long texts
**In the branch:** `T/ScreenshotMatrix.kt` (`Look`, `matchesLooks`), `T/ui/Samples.kt` (invented clips; long, Bangla and Arabic titles), `T/ui/SampleScreens.kt`, `T/ui/SampleScreensTest.kt`, `app/src/test/resources/pictures/` (drawings from the mockups, no real video), 94 pictures in `app/src/test/snapshots/`.

- `compose.matchesLooks("name") { … }` makes and compares the four pictures. Key screens pass `Look.entries`, which adds 130 %.
- Call `Samples.loadPicturesAtOnce()` in `@Before` when a picture of a clip is shown.
- `sample-*.png` put the parts together as in the mockups, so the owner can judge the look now. P4.4, P4.6 and P6.7 delete each one when the real screen has its own pictures.

**Prove TC-CI-1** and write the result into the pull request:
1. In `ui/theme/Color.kt`, in `LightClipColors`, change `stored = Color(0xFFFFC83D)` to `Color(0xFFFFD060)`.
2. `./gradlew check` → `BUILD FAILED`; among others `ComponentGalleryTest > [tiffin-stored] > … looks as approved` fails, and `app/build/outputs/roborazzi/` holds the `_compare.png` files.
3. Change it back. `./gradlew check` → `BUILD SUCCESSFUL`. `git status --short` shows no changed picture.

**Verify**
| Command | Expected |
|---|---|
| `./gradlew check assembleDebugAndroidTest assemblePreview assembleRelease` | `BUILD SUCCESSFUL`; 111 tests on the computer |
| `ls app/src/test/snapshots \| wc -l` | 94 |
| Push; `check`, `release-build`, `device` | Green. `ui-screens` holds `library.png` |

---
## Security, privacy, performance
| Point | How it is checked |
|---|---|
| All words come from `strings.xml`; no colours, sizes or corner shapes outside `ui/theme` | `check_forbidden.py`, part of `check` |
| Text of a site can't change our markup: only our own texts go through `fromHtml` | Reviewer: `grep -rn fromHtml app/src/main` finds nothing yet |
| Sample titles, people and pictures are invented; nothing is logged | Reviewer reads `Samples.kt`; `check_forbidden.py` |
| No new permission, component or network call | `check_manifest.py`, part of `check` |
| No new library in the app; one test library, already in the TRD | `git diff` of the verification file, Edit 2 |
| Progress never composes a screen or a list row | `TiffinBoxTest`, two tests |
| Blurred backdrop only from Android 12; the average colour below | Code in `ClipPicture.kt`. **Not** seen on Android 10 or 11 yet |

## What the tester looks at
- Every picture in `app/src/test/snapshots/` beside `docs/design/mockups.png`. Known differences that are right: no status bar, straight progress line, `sample-clip-*` without the buttons on the picture and the Protect row, which come with S-03.
- On the emulator: tap through the tabs, turn the phone, switch animations off, 200 % text, hold a tab.
- No file of this phase differs from the prepared one except the edits of P2.1.

## Owner check
Only the owner ticks it; it is in `docs/lifecycle/status.md`.
- [ ] Look at the screenshots in the pull request, first the `sample-*` ones. Say what doesn't feel right.
