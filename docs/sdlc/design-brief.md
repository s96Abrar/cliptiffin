# UI/UX design brief: ClipTiffin v1

Version: 0.3   Status: In review   Owner: Project owner   Last updated: 2026-12-28
Depends on: PRD 0.3, TRD 0.3, App flow 0.3   Rulings: [critique-review.md](../lifecycle/critique-review.md)
Changelog: 0.3 connected tiffin box; yellow only for stored things; full colour roles; motion; every text written out; new states, multi-select, continue row, protect, rename, export and import · 0.2 new name; online transcripts; watching status; storage cleanup · 0.1 first version
Visual reference: [mockups.html](../design/mockups.html) · [mockups.png](../design/mockups.png)

**How to use this file.** Where a mockup and this text disagree, this text wins. For data, signatures and rules the TRD wins. Every sentence the user can read is in §8 with its `strings.xml` key. Copy it exactly. If a text is missing, stop and ask; do not write one.

## 1. Objective
One hand, often on the move, usually mid-scroll in another app. Success feels like putting something in a pocket: instant, and certain it will be there.

## 2. Principles
1. **Saving is finished before you look.** The app confirms, it doesn't ask.
2. **Yellow means "on this phone".** Nothing else is yellow. Everything else is ink on calm greys.
3. **One main action per screen.** Watching comes before downloading.
4. **Pictures lead.** People find a clip by its picture, so pictures are large, whole and edge to edge.
5. **Say what still works.** Every problem offers something that will work now, or says when it will.

Platform: Android 10+, Material 3 1.5.0 with Compose, edge to edge, WCAG 2.2 AA. The palette is fixed. Wallpaper colours are v1.1.

## 3. The signature: the tiffin box
On the clip screen, video, audio and text are three compartments of **one connected container**, always in that order. In lists, a clip shows a small pill for each thing it has, and nothing for what it doesn't.

### 3.1 `TiffinBox` (S-03)
| Part | Value |
|---|---|
| Container | Full width less 16 dp each side; min height 128 dp; `surfaceContainerHigh`; padding 4 dp; corner 28 dp |
| Compartments | Three, `weight(1f)`, 3 dp apart. Outer corners 24 dp, inner corners 8 dp. Whole compartment is one button |
| Inside | Padding 14 start, 14 top, 12 end, 12 bottom. Top row: kind icon 24 dp at start, state icon 20 dp at end. Bottom: name `titleMedium`, support `bodySmall` |
| Pressed | `weight` 1f → 1.12f with `fastSpatialSpec()` |
| `fontScale` ≥ 1.5 | Compartments stack: three rows, min height 72 dp, 3 dp apart, outer corners 24 dp at the top of the first and bottom of the last. Fill rises from the start edge instead |

| State | Background | Name, support | State icon | Tap |
|---|---|---|---|---|
| Empty | `raised` | "Video" / "Get 720p" | `download`, `onSurfaceVariant` | Starts at once (Video: S-05 the first time per site) |
| Waiting | `raised` | "Audio" / "Waiting", "Waiting for Wi-Fi", "Waiting for internet" | `schedule`, `onSurfaceVariant` | Menu: Use mobile data (if waiting for Wi-Fi), Cancel |
| Working, no percentage yet | `raised`, 6 % fill | "Text" / "Finding text" | `close`, `onSurface` | Menu: Change quality (video), Cancel |
| Working | `workingFill` rising from the bottom to the percentage, with a 2 dp `tertiary` line at its edge, over `raised` | "62%" in `titleLarge` / "Video", `workingSupport` | `close`, `onSurface` | Same |
| Stored | `stored` | "Video" / "Play"; "Text" / "Read". `onStored`, support `storedSupport` | `check_circle` filled, `storedSupport` | Plays, or opens S-04 |
| Failed | `raised`, 2 dp `error` border | "Video" / the short reason from §7 | `error`, `error` | Opens the error panel's action |
| Set-up unfinished (text) | `raised` | "Text" / "Finish setup" | `key`, `onSurfaceVariant` | S-12 step B |
| Can't be had | `raised` | "Video" / "Not available" in `onSurfaceVariant` | `block`, `onSurfaceVariant` | None. Not a button |

Long press on a stored compartment opens a menu: Play or Read, Share, Remove. Long press on an empty Video compartment opens S-05. State is never colour alone: the icon and the support text change too.

Heading above the box, `titleMedium`: "Put on this phone" when nothing is stored, else "On this phone". Until the first compartment is ever used, one line under it: "Tap a box to put it on your phone".

### 3.2 `StoredPill` (S-01)
Height 28 dp, corner 14 dp, padding 8 start and 12 end, icon 18 dp, 5 dp gap, `labelMedium`. Status only, not a button; the row is the target.

| State | Look |
|---|---|
| Stored | `stored` fill, `onStored`; "Video", "Audio" or "Text" |
| Working | `workingFill` from the start edge to the percentage over `raised`, 1 dp `tertiary` border, `onSurface`; "Video 62%" |
| Failed | 1.5 dp `error` border, `error` text, `error` icon; "Video failed" |
| Waiting, empty | No pill |

Pills wrap to a second line rather than shrink.

### 3.3 Where yellow may appear
Stored compartments and pills · Play buttons that use the phone's copy · highlighted words from text that is stored · the video part of the storage bar · the working line and wave (dark theme) · the app icon. **Nowhere else**, including the switch, selected pills, navigation, snackbars and buttons.

## 4. Colour
Use `lightColorScheme(...)` and `darkColorScheme(...)` with **every** parameter below, so nothing falls back to Material's purple.

| Role | Light | Dark | Used for |
|---|---|---|---|
| primary | `#17191E` | `#ECEEF2` | Main buttons, selected pills, switch on |
| onPrimary | `#F4F5F7` | `#17191E` | |
| primaryContainer | `#FFC83D` | `#FFC83D` | Stored. Through `stored` only |
| onPrimaryContainer | `#2A1F00` | `#2A1F00` | |
| inversePrimary | `#FFFFFF` | `#101216` | Snackbar action text |
| secondary | `#545A65` | `#A9B0BC` | |
| onSecondary | `#FFFFFF` | `#17191E` | |
| secondaryContainer | `#E8EAEE` | `#262A33` | Tonal buttons, navigation pill |
| onSecondaryContainer | `#17191E` | `#ECEEF2` | |
| tertiary | `#6E5000` | `#FFC83D` | Working line and wave only |
| onTertiary | `#FFFFFF` | `#2A1F00` | |
| tertiaryContainer | `#FFE9AD` | `#4D3D12` | Same as `workingFill` |
| onTertiaryContainer | `#4D3B00` | `#FFE9AD` | |
| error | `#B3261E` | `#FFB4AB` | |
| onError | `#FFFFFF` | `#4A1F1B` | |
| errorContainer | `#FBE4E1` | `#4A1F1B` | Buttons that remove files |
| onErrorContainer | `#5F1410` | `#FFDAD6` | |
| background, surface | `#F4F5F7` | `#101216` | Page |
| onBackground, onSurface | `#17191E` | `#ECEEF2` | Text, icons |
| surfaceVariant | `#E8EAEE` | `#262A33` | |
| onSurfaceVariant | `#545A65` | `#A9B0BC` | Second-line text |
| surfaceTint | `#F4F5F7` | `#101216` | Off. Tonal elevation is always 0 |
| inverseSurface | `#17191E` | `#ECEEF2` | Snackbar |
| inverseOnSurface | `#F4F5F7` | `#17191E` | |
| outline | `#757B87` | `#8B93A1` | Field and switch borders, sheet handle |
| outlineVariant | `#CDD1D9` | `#333843` | Decoration only |
| scrim | `#000000` | `#000000` | With the opacities below |
| surfaceBright | `#FFFFFF` | `#30353F` | |
| surfaceDim | `#DFE2E8` | `#0B0D10` | |
| surfaceContainerLowest | `#FFFFFF` | `#0B0D10` | |
| surfaceContainerLow | `#FAFBFC` | `#191C22` | |
| surfaceContainer | `#EFF1F4` | `#1E2128` | Menus |
| surfaceContainerHigh | `#E8EAEE` | `#262A33` | Tiffin tray, pills, finished card, dialogs |
| surfaceContainerHighest | `#DFE2E8` | `#30353F` | Switch off, progress track |
| primaryFixed / primaryFixedDim | `#FFC83D` / `#F0B72A` | same | Not used |
| onPrimaryFixed / onPrimaryFixedVariant | `#2A1F00` / `#4D3B00` | same | Not used |
| secondaryFixed / secondaryFixedDim | `#E8EAEE` / `#CDD1D9` | same | Not used |
| onSecondaryFixed / onSecondaryFixedVariant | `#17191E` / `#545A65` | same | Not used |
| tertiaryFixed / tertiaryFixedDim | `#FFE9AD` / `#FFC83D` | same | Not used |
| onTertiaryFixed / onTertiaryFixedVariant | `#2A1F00` / `#4D3B00` | same | Not used |

**`LocalClipColors`**, a second small set of colours, kept out of `ColorScheme` so v1.1 wallpaper colours can never change what yellow means:

| Token | Light | Dark | Used for |
|---|---|---|---|
| stored / onStored | `#FFC83D` / `#2A1F00` | same | §3.3 |
| storedSupport | `#4D3B00` | `#4D3B00` | Second line on yellow |
| workingFill | `#FFE9AD` | `#4D3D12` | Working |
| workingSupport | `#4D3B00` | `#D3D7DE` | Second line while working |
| workingEdge | `#6E5000` | `#FFC83D` | Line and wave |
| raised | `#FFFFFF` | `#191C22` | Search field, cards of the library, list groups, sheets, empty compartments |
| bar | `#FFFFFF` 72 % | `#262A33` 72 % | Over the blurred page, in the floating bar |
| barSolid | `#FFFFFF` 96 % | `#262A33` 96 % | The floating bar before Android 12L, which has no blur that follows the page |
| snackbarAction | `#363A43` | `#D3D7DE` | Behind the snackbar action |
| storageAudio | `#6E5000` | `#8A6C1A` | Audio part of the storage bar |
| onPicture | `#FFFFFF` | `#FFFFFF` | Text and icons on pictures |
| pictureChip | `#101216` at 80 % | same | Length, play disc |
| pictureButton | `#101216` at 60 % | same | Round buttons on the hero |

Scrims, black: S-02 20 %, every other sheet and dialog 40 %.

Component notes:
- Don't use FloatingActionButton, the *contained* LoadingIndicator, vibrant toolbars or list avatars: they take `primaryContainer` and would turn yellow. The switch has no icon in its thumb.
- Set these explicitly: `ShortNavigationBar(containerColor = raised)`, `ModalBottomSheet(containerColor = raised, scrimColor = black at 40 %)`, `SegmentedListItem` colours with container `raised`.
- **Test:** build both schemes and assert that no role is purple (hue 240–330° with saturation over 10 %). Don't compare with Material's defaults directly: white, black and `#B3261E` are legitimately the same.

### 4.1 Contrast, computed 2026-12-28
WCAG 2 formula from the values above, rounded down. Half-transparent colours are blended first. TC-A11Y-1 asserts the **Needed** column, not the measured figures.

| Foreground | Background | Light | Dark | Needed |
|---|---|---|---|---|
| onSurface | background, surface | 16.11 | 16.13 | 4.5 |
| onSurface | raised | 17.58 | 14.69 | 4.5 |
| onSurface | surfaceContainerLow | 16.97 | 14.69 | 4.5 |
| onSurface | surfaceContainer | 15.54 | 13.87 | 4.5 |
| onSurface | surfaceContainerHigh | 14.59 | 12.37 | 4.5 |
| onSurface | surfaceContainerHighest | 13.54 | 10.59 | 4.5 |
| onSurfaceVariant | background, surface | 6.35 | 8.59 | 4.5 |
| onSurfaceVariant | raised | 6.93 | 7.82 | 4.5 |
| onSurfaceVariant | surfaceContainerLow | 6.69 | 7.82 | 4.5 |
| onSurfaceVariant | surfaceContainer | 6.13 | 7.38 | 4.5 |
| onSurfaceVariant | surfaceContainerHigh | 5.75 | 6.58 | 4.5 |
| onSurfaceVariant | surfaceContainerHighest | 5.34 | 5.63 | 4.5 |
| onPrimary | primary | 16.11 | 15.13 | 4.5 |
| onPrimaryContainer | primaryContainer | 10.49 | 10.49 | 4.5 |
| storedSupport | primaryContainer | 6.99 | 6.99 | 4.5 |
| onSecondary | secondary | 6.93 | 8.05 | 4.5 |
| onSecondaryContainer | secondaryContainer | 14.59 | 12.37 | 4.5 |
| onTertiary | tertiary | 7.47 | 10.49 | 4.5 |
| onTertiaryContainer | tertiaryContainer | 9.02 | 8.79 | 4.5 |
| onError | error | 6.53 | 8.22 | 4.5 |
| onErrorContainer | errorContainer | 10.84 | 10.81 | 4.5 |
| error | background, surface | 5.99 | 11.04 | 4.5 |
| error | raised | 6.53 | 10.05 | 4.5 |
| error | surfaceContainer | 5.77 | 9.48 | 4.5 |
| error | surfaceContainerHigh | 5.42 | 8.46 | 4.5 |
| onSurface | workingFill | 14.66 | 9.07 | 4.5 |
| workingSupport | workingFill | 9.02 | 7.30 | 4.5 |
| workingSupport | raised | 10.81 | 11.81 | 4.5 |
| tertiary | workingFill | 6.23 | 6.81 | 3 |
| tertiary | raised | 7.47 | 11.03 | 3 |
| tertiary | surfaceContainerHigh | 6.20 | 9.29 | 3 |
| tertiary | background, surface | 6.84 | 12.12 | 3 |
| inverseOnSurface | inverseSurface | 16.11 | 15.13 | 4.5 |
| inversePrimary | inverseSurface | 17.58 | 16.13 | 4.5 |
| inversePrimary | snackbarAction | 11.39 | 12.98 | 4.5 |
| outline | background, surface | 3.89 | 6.05 | 3 |
| outline | raised | 4.25 | 5.51 | 3 |
| outline | surfaceContainerHigh | 3.52 | 4.64 | 3 |
| outline | surfaceContainerHighest | 3.27 | 3.97 | 3 |
| primary | background, surface | 16.11 | 16.13 | 3 |
| primary | raised | 17.58 | 14.69 | 3 |
| primary | surfaceContainerHigh | 14.59 | 12.37 | 3 |
| error | raised | 6.53 | 10.05 | 3 |
| primaryContainer | storageAudio | 4.83 | 3.20 | 3 |
| storageAudio | raised | 7.47 | 3.44 | 3 |
| onPrimary at 80 % (counts, second line) | primary | 10.61 | 8.44 | 4.5 |
| onSurfaceVariant | S-03 tint, worst picture | 4.84 | 6.19 | 4.5 |
| White text or icon | `#101216` at 80 % on a white picture | 10.15 | 10.15 | 4.5 |
| White icon | `#101216` at 60 % on a white picture (hero buttons) | 4.90 | 4.90 | 3 |
| White status bar text, 28 dp down | hero gradient on a white picture | 4.53 | 4.53 | 4.5 |
| Yellow progress | black at 60 % on a white picture | 3.71 | 3.71 | 3 |

- Yellow on the light page is 1.42:1, so yellow is only ever a fill behind dark content, never text, an icon or a line in the light theme.
- The tray, tonal buttons and list groups differ little from the page (1.1 to 1.2:1). That is allowed because each control is recognisable by its label or icon alone.

## 5. Type, shape, space, icons

### 5.1 Type
**Schibsted Grotesk** variable (weights 400–700, SIL Open Font Licence), bundled in `res/font`. Bangla, Arabic and other scripts fall back to the phone's Noto fonts.

| Style | Size / line sp | Weight | Used for |
|---|---|---|---|
| displayLarge, displayMedium | 44 / 52 | 700 | Total on S-14 |
| displaySmall | 40 / 46 | 700 | S-10 headline |
| headlineLarge | 32 / 40 | 700 | Library, Downloads, Settings |
| headlineMedium | 28 / 36 | 700 | – |
| headlineSmall | 24 / 32 | 700 | Clip title on S-03 |
| titleLarge | 22 / 28 | 700 | Sheet titles, transcript title, percentage in a compartment |
| titleMedium | 16 / 22 | 600 | Row titles, section headings, list item titles |
| titleSmall | 14 / 20 | 600 | Group headings, continue cards, status choices |
| bodyLarge | 16 / 26 | 400 | Transcript, sheet text, fields |
| bodyMedium | 14 / 20 | 400 | Body, second lines |
| bodySmall | 13 / 18 | 400 | Row details, compartment support |
| labelLarge | 15 / 20 | 600 | Buttons (16 / 22 in 56 dp buttons) |
| labelMedium | 13 / 18 | 600 | Pills, app names |
| labelSmall | 12 / 16 | 500, 700 when selected | Navigation labels, length chip |

Emphasised variants use the same values. Rules for **every** style:
```kotlin
lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None, LineHeightStyle.Mode.Minimum)
platformStyle = PlatformTextStyle(includeFontPadding = false)
letterSpacing = 0.sp
textDirection = TextDirection.Content
```
- `Mode.Minimum` lets Bangla (natural line 1.325 em) push a line taller instead of clipping its vowel signs.
- Tighter spacing (−0.5 sp) only on displaySmall, displayLarge and headlineLarge, and only when the text is all Latin.
- **Don't turn on tabular figures.** In this font they also widen the full stop, comma and colon ("1 . 2 GB"). To stop a changing percentage from jumping, give its text a minimum width.
- Mixed scripts: wrap titles, authors and file names in `BidiFormatter.getInstance().unicodeWrap()` before they go into a sentence. Times are always wrapped left to right.

### 5.2 Shape
| Token | dp | Used for |
|---|---|---|
| extraSmall | 4 | Inner corners of list groups |
| small | 8 | Inner corners of the tiffin box and choice groups, small pictures |
| medium | 12 | Pictures in rows |
| large | 16 | Fields, snackbar, continue cards |
| largeIncreased | 20 | List groups, finished card, poster |
| extraLarge | 28 | Sheets, tiffin box, hero bottom corners, dialogs |
| full | – | Buttons, pills, search field, icon buttons |

No shadows. Depth comes from surface tone. Pictures have a 1 dp inner border, `onSurface` at 8 %.

### 5.3 Space
4 dp grid. Screen edge 16; sheet edge 20; text beside a heading or group is inset another 4. Between cards on S-01 8; inside list items 14 × 16; between groups 20; heading to its group 8; between stacked buttons 8. Lists end with 24 dp plus the bottom inset.

### 5.4 Icons
Material Symbols **Rounded**, weight 400, grade 0, optical size 24, downloaded as vector drawables named `ic_<symbol>`; no icon library. "Filled" means the FILL 1 version, named `ic_<symbol>_filled`.

| Use | Symbol | Use | Symbol |
|---|---|---|---|
| Video, Audio, Text | `movie`, `graphic_eq`, `notes` | Get | `download` |
| Stored, Waiting, Failed | `check_circle` filled, `schedule`, `error` | Cancel, close, clear | `close` |
| Not available | `block` | Finish setup | `key` |
| Play | `play_arrow` filled | Open in another app | `open_in_new` |
| Library | `video_library`, filled when selected | Downloads | `download` |
| Settings | `settings`, filled when selected | Add | `add` |
| Search | `search` | Filter and sort | `filter_list` |
| Back | `arrow_back`, mirrored in RTL | Menu, More | `more_vert`, `more_horiz` |
| Share | `share` | Copy, Paste | `content_copy`, `content_paste` |
| Rename | `edit` | Delete, remove | `delete` |
| Protect, Protected | `lock`, `lock` filled | Watched, done | `check` |
| Link, No link | `link`, `link_off` | Offline | `cloud_off` |
| Try again | `refresh` | Previous, next match | `keyboard_arrow_up`, `keyboard_arrow_down` |
| Quality | `high_quality` | Wi-Fi only | `wifi` |
| Gallery | `photo_library` | Language | `language` |
| Storage | `hard_drive` | Export, Import | `upload_file`, `file_open` |
| Theme | `dark_mode` | Download engine | `system_update_alt` |
| About | `info` | Placeholder picture | `smart_display` |
| Like, Comment (drawings in S-10 only) | `favorite`, `chat_bubble` | | |

**App icon:** a tiffin carrier: rounded lid, three stacked tins under an arched handle, white on `#17191E`, the top tin `#FFC83D`. Themed icon: the same shape in one colour.

## 6. Motion, haptics, components

### 6.1 Motion
`MaterialExpressiveTheme(motionScheme = MotionScheme.expressive())`. In code use `MaterialTheme.motionScheme`; the numbers are for reference. Spatial default: damping 0.8, stiffness 380. Spatial fast: 0.6, 800. Effects default: 1.0, 1600.

"Reduced" applies when the phone's animator duration scale is 0. Read it once into `LocalReducedMotion`.

| What | Spec | Reduced |
|---|---|---|
| Row → S-03 and back | `SharedTransitionLayout`; `sharedElement("thumb-<clipId>")`, 250 ms, `FastOutSlowInEasing`. Never a spring: the old page stays until it has settled, most of a second. Other content as in "Every other navigation" | Instant change |
| Predictive back | The same shared element follows the finger, and the same fades: set both `predictivePop…Transition` on `NavHost`, whose defaults shrink the page and leave it solid over the list. The page is gone at most 0.3 s after the finger lets go. No `BackHandler` where nothing is intercepted | System default |
| Between tabs | Fade 120 ms | Instant |
| Every other navigation | Out 90 ms, then in 150 ms, so the two never show at once; set on `NavHost`. Its default is a slow 700 ms | Instant |
| Sheet | Material default with the expressive scheme | Instant |
| S-02 check | Tick path drawn in 250 ms, `FastOutSlowInEasing` | Drawn complete |
| Details arrive (S-02, S-01, S-03) | Crossfade 200 ms in place, `Modifier.animateContentSize(fastSpatialSpec())` | Instant |
| Compartment pressed | `weight` 1 → 1.12, `fastSpatialSpec()` | None |
| Tapping an empty compartment | Shows Waiting within 100 ms, before network or permission questions | Same |
| Working fill | `animateFloatAsState`, `defaultSpatialSpec()` clamped to 0–1 | Jumps |
| **Something is stored** (the one flourish) | Fill reaches 100 %; colour to `stored` 150 ms; inner corners 8 → 20 → 8 dp, `fastSpatialSpec()`; icon scale 1 → 1.15 → 1 | Colour and icon change at once |
| Download progress | `LinearWavyProgressIndicator`, 4 dp stroke; indeterminate until the first percentage | `amplitude = { 0f }` |
| Status choice, share choice | `ToggleButton` shape change (built in) | Instant |
| Row leaves or enters a list | `Modifier.animateItem()` | Instant |
| Finished card | Expand and fade with `defaultSpatialSpec()` | Instant |
| First load | Skeleton rows appear only after 300 ms; no shimmer | Same |

### 6.2 Haptics
`LocalHapticFeedback`, `HapticFeedbackType`. All stay on with reduced motion.

| When | Type |
|---|---|
| Link saved, on the database commit | `Confirm` |
| Something is stored while its screen is visible | `Confirm` |
| Save refused, code not accepted | `Reject` |
| Row swipe passes its threshold | `GestureThresholdActivate` |
| Switch | `ToggleOn`, `ToggleOff` |
| Long press starts selection or a menu | `LongPress` |

### 6.3 Components
| Component | Spec and states |
|---|---|
| `MainButton` | Min height 56 dp, full width, corner full, `titleMedium`, icon 20 dp. *Ink*: `primary`. *Stored*: `stored`. Pressed: 10 % state layer. Disabled: `onSurface` at 12 % with text at 38 %. Text wraps to two lines, never a fixed height. `InkButton` is the same at 48 dp, for the answer "yes" beside a text button |
| `TonalButton`, `TextButton` | Min height 48 dp, `labelLarge`. Tonal: `secondaryContainer`. Text button: `onSurface`, no container; in code it is `PlainButton`, because Material has a `TextButton` too. Small tonal (inside list items): 40 dp high with a 48 dp target |
| `RemoveButton` | Min height 64 dp, corner 20, `errorContainer`, icon and two lines of text at the start |
| `ClipPicture` | `ContentScale.Crop`. In a frame of the other shape, a picture is shown whole on its own blurred copy (`Modifier.blur(14.dp)`, black 40 %). Below Android 12, use the clip's average colour instead of the blur. **States:** loading and missing = `surfaceContainerHigh` tile with `smart_display` 24 dp and the site's name in `labelSmall`, `onSurfaceVariant`. Never an empty grey box |
| Length chip | Bottom end, 6 dp in; `pictureChip`, `labelSmall` 600, corner 6, padding 6 |
| Play disc | 32 dp, bottom start, 6 dp in; `pictureChip` with a 20 dp `play_arrow`. Only when the video or audio is stored |
| `ClipRow` | A card, `raised`, corner 20. **All cards are equally high:** three lines of title, two small lines and a line of pills, at the phone's text size. Picture 124 dp wide over the full height, also for a landscape picture. Title at the top (up to 3 lines); author, "Site, saved when" or "Opened in …" and the pills at the lower edge. When the pills don't fit side by side, they lose their words and keep their symbols. From 150 % text: picture 16:9 above the words, title up to 4 lines, and the card is as high as its words need. Picture and card are separate touch targets. **States:** normal, details pending, no details, selected (24 dp check disc top start of the picture, `surfaceContainerHighest`), swiping |
| `SearchField` | 52 dp, full, `raised`, `bodyLarge` |
| `StatusPill` | 40 dp high in a 48 dp target, 16 dp padding, `titleSmall`. Off `surfaceContainerHigh`; on `primary`. Count in the same colour at 80 % |
| `ChoiceGroup` | Connected `ToggleButton`s, 48 dp, 2 dp apart, inner corners 8, outer 24; selected is `primary` and fully round. `fontScale` ≥ 1.3, or a label that doesn't fit: full-width radio rows, 56 dp |
| `ListGroup` | `SegmentedListItem`s 2 dp apart on `raised`, outer corners 20, inner 4, min height 64 |
| Navigation | `ShortNavigationBar` in a `FloatingBar`: 64 dp high, fully round, at most 480 dp wide, 16 dp from the sides and 8 dp above the inset. The page runs on behind it and shows through, blurred by 20 dp under `bar`; edge 1 dp, soft shadow outside only. Below it the page fades to `background`, and nothing there can be tapped. Three items, icon above label, all in `onSurface`, because grey would be hard to read over a dark picture. Selected: filled icon, bold label, `secondaryContainer` pill |
| `Notice` | Neutral message on S-03: `surfaceContainerHigh`, corner 20, padding 16, title `titleMedium`, body `bodyMedium`, text buttons below. Never red |
| Snackbar | `inverseSurface`, corner 16, action in a 40 dp pill of `snackbarAction`. 4 s; with Undo 10 s. Use `calculateRecommendedTimeoutMillis`. Sits 8 dp above the navigation bar |
| Sheet | `ModalBottomSheet`, `raised`, max width 640 dp, content scrolls, buttons stay above the keyboard (`imePadding`) |
| Dialog | `surfaceContainerHigh`, corner 28. The button that removes something is a `TextButton` in `error`; Cancel comes first |
| Menu | `surfaceContainer`, corner 16, 48 dp items |
| Text field | Outlined, corner 16, 2 dp `outline`, `primary` when focused, `error` with text below when wrong |
| Skeleton | Three card shapes in `surfaceContainerHigh`, no animation |

## 7. Errors
Keys: `err_<code in lower case>_title`, `_body`, `_short`. `%1$s` is the site's name unless noted. The short form is the compartment's second line and the TalkBack reason. Buttons use the action keys in §8.1.

| Code | Title | Body | Short | Actions |
|---|---|---|---|---|
| NO_LINK | No link in that share | Share a video from YouTube or Facebook. | – | Close |
| UNSUPPORTED_SITE | Only YouTube and Facebook for now | This link is from another site. | – | Close |
| NOT_A_VIDEO | That’s a page, not a video | Open the video, then share it. | – | Close |
| OFFLINE | You’re offline | This carries on by itself when you’re connected. | Waiting for internet | Try now |
| LOGIN_REQUIRED | Can’t be downloaded | %1$s only shows this to people who are signed in. You can still watch it in %1$s. | Needs a sign-in | Check again |
| PRIVATE_OR_REMOVED | Video no longer available | It was removed or made private. | Not available | Check in %1$s, Delete clip |
| AGE_RESTRICTED | Can’t be downloaded | %1$s limits this video by age and asks for a sign-in. You can still watch it in %1$s. | Limited by age | None |
| GEO_BLOCKED | Blocked in your country | %1$s doesn’t show this video where you are. The link stays saved. | Blocked here | None |
| BOT_CHECK | %1$s is slowing us down | Try again after %2$s. | Try after %2$s | Try again, enabled at that time |
| RATE_LIMITED | Too many requests | %1$s asked us to slow down. Try again after %2$s. | Try after %2$s | Try again, enabled at that time |
| LIVE_NOT_SUPPORTED | This is live right now | You can download it after it ends. | Live now | Try again |
| FORMAT_UNAVAILABLE | That quality isn’t available | Choose another one. | Choose quality | Choose quality |
| EXTRACTOR_OUTDATED | %1$s changed something | Downloads from %1$s are paused until an update arrives. ClipTiffin checks every day and then carries on by itself. Watching still works. | Waiting for update | Check now, Watch in %1$s |
| ENGINE_NOT_READY | Downloads can’t start | Part of the app didn’t open. Restart ClipTiffin and try again. Watching still works. | Can’t start | Try again |
| STORAGE_FULL | Not enough space | Free up %1$s more to download this. (`%1$s` = size) | Not enough space | Free up space, Try again |
| MERGE_FAILED | Couldn’t save the video | A lower quality usually works. | Couldn’t save | Choose quality |
| SERVICE_KEY_NEEDED | This video has no captions | Groq, a free online service, can listen and write it down. You need a free account, set up once. | Finish setup | S-12 step A |
| SERVICE_KEY_REJECTED | Groq didn’t accept your code | It may have been removed. Create a new one and paste it. | Check Groq code | Check code, Paste text |
| SERVICE_LIMIT | Free limit reached for now | Try again after %1$s, or paste the text. (`%1$s` = time) | Try after %1$s | Try again, enabled at that time; Paste text |
| TOO_LONG | Too long for Groq | It takes clips up to 20 minutes. You can paste the text instead. | Too long | Paste text |
| NO_SPEECH | No speech found | There may only be music. You can still paste text. | No speech found | Paste text |
| TRANSCRIBE_FAILED | Couldn’t write this one down | The service didn’t answer. Try again, or paste the text. | Didn’t work | Try again, Paste text |
| BAD_FILE | Couldn’t read that file | Use a .txt, .srt or .vtt file up to 2 MB. | – | Choose another |
| BAD_LIBRARY_FILE | Couldn’t read that library | Nothing was changed. Choose a file you exported from ClipTiffin. If it comes from a newer version, update the app first. | – | Choose another |
| DELETE_FAILED | Couldn’t remove every file | Some files are still on your phone. Try again. | – | Try again |
| CANCELLED | Cancelled | – (no panel, no body) | Get again | The compartment goes back to Empty |
| UNKNOWN | That didn’t work | Your link is safe. Try again, or watch it in %1$s. | Didn’t work | Try again, Copy details |

Extra texts:

| Key | Text | When |
|---|---|---|
| `err_outdated_auto_off` | Downloads from %1$s need an update. Check for one now. Watching still works. | Body of EXTRACTOR_OUTDATED when "Update automatically" is off |
| `err_outdated_check_failed` | Couldn’t check for an update. ClipTiffin tries again later. | The update check itself failed |
| `err_storage_full_unknown` | Free up some space to download this. | Missing size unknown |

Rules:
- One `Notice` at a time on S-03, **below** the Watch button, neutral, never red. Red appears only on the failed compartment or pill.
- If only the *details* failed, show no notice unless the code is LOGIN_REQUIRED, PRIVATE_OR_REMOVED, AGE_RESTRICTED or GEO_BLOCKED. Watching still works, so nobody needs an alarm.
- With those four codes, Video and Audio become "Not available". Text stays usable and opens the Add text sheet.
- A wrong "sign-in" answer must never lock a clip: **Check again** clears the error, resolves the link and fetches details afresh.
- **Try again** with a time is disabled until then (`retryAtMs`); its label stays the same because the body gives the time.
- "Copy details" copies the redacted engine message and shows "Details copied".

## 8. Every text
Curly apostrophes (’) need no escaping in XML. `%1$s` and `%1$d` are filled in as described. Sizes come from `Formatter.formatShortFileSize`, clock times from the phone's 12/24-hour setting.

### 8.1 Common
| Key | Text |
|---|---|
| `app_name` | ClipTiffin |
| `site_youtube`, `site_facebook` | YouTube, Facebook |
| `nav_library`, `nav_downloads`, `nav_settings` | Library, Downloads, Settings |
| `kind_link`, `kind_video`, `kind_audio`, `kind_text` | Link, Video, Audio, Text |
| `status_not_watched`, `status_watching`, `status_watched` | Not watched, Watching, Watched |
| `action_open`, `action_done`, `action_close`, `action_cancel`, `action_undo` | Open, Done, Close, Cancel, Undo |
| `action_not_now`, `action_no_thanks`, `action_turn_on` | Not now, No thanks, Turn on |
| `action_try_again`, `action_try_now`, `action_check_again`, `action_check_now` | Try again, Try now, Check again, Check now |
| `action_watch_in`, `action_check_in` | Watch in %1$s, Check in %1$s |
| `action_play`, `action_read` | Play, Read |
| `action_share`, `action_copy`, `action_copy_link`, `action_copy_all`, `action_copy_details` | Share, Copy, Copy link, Copy all, Copy details |
| `action_paste`, `action_paste_text`, `action_choose_another` | Paste, Paste text, Choose another |
| `action_rename`, `action_add_name`, `action_save` | Rename, Add a name, Save |
| `action_get_video`, `action_get_audio`, `action_get_text` | Get video, Get audio, Get text |
| `action_choose_quality` | Choose quality |
| `action_use_mobile_data`, `action_free_up_space`, `action_check_code` | Use mobile data, Free up space, Check code |
| `action_remove_file`, `action_protect`, `action_unprotect`, `action_open_clip` | Remove file, Protect, Stop protecting, Open clip |
| `action_delete_clip`, `action_see_downloads` | Delete clip, See |
| `meta_site_when` | %1$s, %2$s (site, then one of the next five) |
| `saved_just_now`, `saved_today`, `saved_yesterday` | saved just now, saved today, saved yesterday |
| `saved_weekday` | saved %1$s (weekday name, 2 to 6 days ago) |
| `saved_date` | saved %1$s (medium date) |
| `meta_opened_elsewhere` | Opened in another app (a stored clip) |
| `meta_opened_in` | Opened in %1$s |
| `snack_details_copied`, `snack_link_copied`, `snack_text_copied` | Details copied, Link copied, Text copied |

Android 13 and later shows its own confirmation when something is copied; show ours only below that.

### 8.2 Saving: S-02, S-13, launcher shortcut
| Key | Text |
|---|---|
| `save_done` | Saved |
| `save_already` | Already saved |
| `save_already_body` | It’s at the top of your library now |
| `save_already_watched` | Already saved, and you’ve watched it |
| `save_watch_again` | Watch again |
| `save_first_ever` | Find it any time in ClipTiffin |
| `save_pending` | Getting the title… |
| `save_offline` | The title and picture come when you’re online |
| `save_no_details` | The title isn’t available. You can add a name |
| `title_pending_youtube`, `title_pending_facebook` | YouTube video, Facebook reel |
| `title_fallback` | %1$s, %2$s (pending title, then short weekday and time: "Facebook reel, Mon 14:32") |
| `save_name_label` | Name |
| `save_name_button` | Save name |
| `save_failed_title`, `save_failed_body` | Couldn’t save this link; Your phone may be full. Free some space, then share it again. |
| `add_title` | Add a link |
| `add_label` | YouTube or Facebook link |
| `add_empty` | Paste or type a link first |
| `shortcut_save_copied` | Save copied link |
| `shortcut_nothing_copied` | No link copied. Copy one, then try again. |

### 8.3 First run: S-10 and the empty library
| Key | Text |
|---|---|
| `first_title` | Pack it now.\nWatch it later. |
| `first_step1_youtube` | Tap **Share** under a video |
| `first_step2_youtube` | Tap **More** at the end of the row |
| `first_step3` | Pick **ClipTiffin** |
| `first_tip` | Can’t see it? Scroll the list. On many phones you can press and hold ClipTiffin and choose **Pin**. |
| `first_open_youtube`, `first_open_facebook` | Open YouTube, Open Facebook |
| `first_paste` | Paste a link instead |
| `first_start` | Start (only when neither app is installed) |
| `first_notice` | Copies are for your own use. Respect the people who made the video, and each site’s rules. |

SP-2 (owner check, phase 4) checks the wording of steps 1 and 2 in both apps. If they differ, show the text of the app most of the steps apply to, YouTube first.

### 8.4 Library: S-01
| Key | Text |
|---|---|
| `lib_title` | Library |
| `lib_search_hint` | Search titles and text |
| `lib_tab_all` | All |
| `lib_continue` | Continue |
| `pill_working` | %1$s %2$s (kind, percentage) |
| `pill_failed` | %1$s failed |
| `lib_details_offline` | Details when you’re online |
| `lib_empty_title` | Nothing saved yet |
| `lib_empty_body` | Save a video from YouTube or Facebook in three taps. |
| `lib_caught_up_title`, `lib_caught_up_button` | All caught up, See watched |
| `lib_empty_watching` | Clips you’ve started show up here |
| `lib_empty_watched` | Clips you’ve finished show up here |
| `lib_no_match_title`, `lib_no_match_button` | No clips match, Clear filters |
| `lib_refreshed_failed` | Couldn’t get the details. Your links are safe. |
| `finished_title` | Finished watching? |
| `finished_yes`, `finished_no` | Watched, Not yet |
| `snack_marked_watched`, `snack_marked_not_watched`, `snack_marked_watching` | Marked as watched, Marked as not watched, Marked as watching |
| `swipe_watched`, `swipe_delete` | Watched, Delete |
| `filter_title` | Show and sort |
| `sort_heading`; `sort_newest`, `sort_oldest`, `sort_shortest` | Sort; Newest first, Oldest first, Shortest first |
| `filter_site_heading`; `filter_any` | Site; Any |
| `filter_stored_heading`; `filter_nothing_stored` | On this phone; Nothing yet |
| `filter_length_heading`; `filter_short` | Length; Under 3 minutes |
| `filter_clear` | Clear all |
| `filter_show` (plurals) | one: Show %1$d clip. other: Show %1$d clips |
| `filter_show_none` | No clips match |

### 8.5 Several clips at once
| Key | Text |
|---|---|
| `select_count` (plurals) | one: %1$d selected. other: %1$d selected |
| `select_all` | Select all |
| `select_done` | Stop selecting |
| `select_watched` | Watched |
| `select_delete` | Delete |
| `snack_videos_added` (plurals) | one: %1$d video added to downloads. other: %1$d videos added to downloads |
| `snack_audio_added` (plurals) | one: Audio from %1$d clip added to downloads. other: Audio from %1$d clips added to downloads |
| `snack_already_here` (plurals) | one: %1$d is already on this phone. other: %1$d are already on this phone |
| `snack_nothing_to_get` | Everything you picked is already on this phone |
| `snack_n_watched` (plurals) | one: %1$d clip marked as watched. other: %1$d clips marked as watched |
| `snack_n_deleted` (plurals) | one: Clip deleted. other: %1$d clips deleted |

### 8.6 Clip: S-03 and S-05
| Key | Text |
|---|---|
| `clip_put_here`, `clip_on_phone` | Put on this phone, On this phone |
| `clip_box_hint` | Tap a box to put it on your phone |
| `slot_get_quality` | Get %1$s ("720p") |
| `slot_get_video` | Get video (Facebook) |
| `slot_play`, `slot_read` | Play, Read |
| `slot_waiting`, `slot_waiting_wifi`, `slot_waiting_internet` | Waiting, Waiting for Wi-Fi, Waiting for internet |
| `slot_starting`, `slot_finishing` | Starting, Almost done |
| `slot_finding_text`, `slot_writing` | Finding text, Writing it down |
| `slot_finish_setup`, `slot_not_available` | Finish setup, Not available |
| `clip_slow` | Still working. %1$s is slow right now. |
| `clip_protect`, `clip_protect_body` | Protect from clean-up, Never removed automatically |
| `clip_status_heading` | Watching (TalkBack only) |
| `clip_no_app` | Nothing on this phone can open the link |
| `clip_try_details` | Try details again |
| `clip_remove_video`, `clip_remove_audio` | Remove video, %1$s; Remove audio, %1$s (size) |
| `clip_remove_text`, `clip_add_text`, `clip_replace_text` | Remove text, Add text, Replace text |
| `rename_title`, `rename_original` | Rename, Use the original name |
| `snack_quality_lower` | %1$s isn’t available. Got %2$s instead. |
| `snack_ready_video`, `snack_ready_audio`, `snack_ready_text` | Video ready, Audio ready, Text ready |
| `quality_title` | Video quality |
| `quality_best`, `quality_720`, `quality_480`, `quality_saver` | Best (1080p), 720p, 480p, Data saver (360p) |
| `quality_better`, `quality_smaller` | Better, Smaller |
| `quality_short_1080`, `quality_short_360` | 1080p, 360p (short form of Best and Data saver, for "Get 1080p" in the box) |
| `quality_about` | About %1$s (size) |
| `quality_remember`, `quality_remember_body` | Use this every time, You can change it in Settings |

### 8.7 Text: S-04, S-12
| Key | Text |
|---|---|
| `text_source_captions` | %1$s, from the video’s own captions (language) |
| `text_source_auto` | %1$s, from automatic captions. Expect some mistakes. |
| `text_source_groq` | %1$s, written down by Groq. Expect some mistakes. |
| `text_source_added` | Added by you |
| `text_language_unknown` | Language not known |
| `text_hide_times`, `text_show_times` | Hide times, Show times |
| `text_save_txt`, `text_save_srt` | Save as .txt, Save as .srt |
| `text_find_hint` | Find in this text |
| `text_find_count` | %1$d of %2$d |
| `text_find_none` | No “%1$s” in this text |
| `snack_text_saved` | Text saved |
| `text_too_long_copy` | Too long to copy. Tap Share to send it as a file. (over 100,000 characters) |
| `text_gone`, `text_gone_button` | This text isn’t here any more, Get text |
| `help_a_title` | This video has no captions |
| `help_a_body` | Groq, a free online service, can listen and write it down. You need a free account, set up once. |
| `help_a_setup`, `help_a_paste` | Set up Groq, Paste the text myself |
| `help_b_title` | Get your Groq code |
| `help_b_step1` | Sign in at Groq. A Google account works. |
| `help_b_open` | Open Groq |
| `help_b_step2` | Tap **Create API Key**, give it any name, then **Copy**. It is shown only once. |
| `help_b_step3` | Come back here and tap **Paste**. |
| `help_b_label` | Groq code (starts with gsk_) |
| `help_b_checking`, `help_b_works` | Checking…, Code works |
| `help_b_bad_format` | That doesn’t look like a Groq code. It starts with gsk_ |
| `help_b_rejected` | Groq didn’t accept this code. Create a new one and paste it again. |
| `help_b_offline` | Couldn’t reach Groq. Check your connection and paste the code again. |
| **`help_b_consent`** | Groq receives the sound of each clip you ask it to write down, linked to your Groq account. ClipTiffin won’t ask again. You can turn this off in Settings. |
| `help_b_terms` | Groq’s data terms |
| `help_b_agree_get` | Agree and get text |
| `help_b_agree_settings` | Agree and turn on (opened from Settings) |
| `addtext_title` | Add text |
| `addtext_body` | Paste text you copied, or pick a .txt, .srt or .vtt file. |
| `addtext_label`, `addtext_pick`, `addtext_save` | Text, Pick a file, Save text |
| `addtext_empty` | Paste or type some text first |

### 8.8 Downloads and notifications
| Key | Text |
|---|---|
| `dl_now`, `dl_next`, `dl_needs_you`, `dl_done_today` | Now, Next, Needs you, Done today |
| `dl_line_working` | %1$s, %2$s (kind, then the percentage or a `slot_…` text in lower case) |
| `dl_waiting_turn`, `dl_waiting_wifi`, `dl_waiting_internet` | %1$s, waiting its turn; %1$s, waiting for Wi-Fi; %1$s, waiting for internet |
| `dl_waiting_update` | %1$s, waiting for an update |
| `dl_line_done` | %1$s, %2$s (kind, size) |
| `dl_empty_title`, `dl_empty_body` | No downloads yet; Open a clip and tap Video, Audio or Text. |
| `dl_notif_off`, `dl_notif_settings` | Turn on notifications to see progress outside the app; Settings |
| `snack_cancelled` | Download cancelled |
| `notif_ch_progress`, `notif_ch_ready`, `notif_ch_attention` | Downloads in progress, Finished downloads, Downloads that need you |
| `notif_video_title`, `notif_audio_title`, `notif_text_title` | Getting the video, Getting the audio, Getting the text |
| `notif_more_waiting` (plurals) | one: %1$d more waiting. other: %1$d more waiting |
| `notif_preparing` | Getting ready |
| `notif_ready_n` (plurals) | one: %1$d download ready. other: %1$d downloads ready |
| `notif_attention_n` (plurals) | one: %1$d download needs you. other: %1$d downloads need you |
| `notif_lockscreen` | Download in progress |

Notifications: small icon is the tiffin carrier. *Progress* (low importance, silent): title from the kind, text the clip title, sub-text "62%" and how many wait, **Cancel**. *Finished* (default importance, only when the app isn't on screen): "Video ready", clip title, **Play** or **Read**, **Share**; several are grouped. *Needs you*: the error title from §7, clip title; opens S-06. The lock screen never shows a clip title: `notif_lockscreen` while downloading, "1 download ready" (`notif_ready_n`) and `notif_attention_n` afterwards. The permission is asked by Android's own dialog at the first download, once; the download starts whatever the answer is.

### 8.9 Share: S-11
| Key | Text |
|---|---|
| `share_title` | Share |
| `share_link_sub` | Works everywhere |
| `share_not_here` | Not on this phone |
| `share_text_ready` | Ready |
| `share_whatsapp`, `share_facebook`, `share_more` | WhatsApp, Facebook, More |
| `share_explain_link` | Sends the title and the %1$s link. |
| `share_explain_video` | Sends the video file, %1$s. |
| `share_explain_audio` | Sends the sound file, %1$s. |
| `share_explain_text` | Sends the text of this clip. |
| `share_large` | WhatsApp may refuse large videos. The link always works. |
| `share_get_video`, `share_get_audio`, `share_get_text` | Get video, then share; Get audio, then share; Get text, then share |

### 8.10 Storage, protecting and removing: S-14
| Key | Text |
|---|---|
| `store_title` | Storage |
| `store_video`, `store_audio` | Video %1$s, Audio %1$s |
| `store_text` | Text, about %1$s |
| `store_free` | %1$s free on this phone |
| `store_bulk` (plurals) | one: Remove files from %1$d watched clip. other: Remove files from %1$d watched clips |
| `store_bulk_frees` | Frees %1$s |
| `store_auto`, `store_auto_body` | Remove files 7 days after watching; Protected files are never removed |
| `store_largest` | Largest first |
| `store_row` | %1$s, %2$s, %3$s (size, kind in lower case, status in lower case) |
| `store_empty_title`, `store_empty_body` | Nothing downloaded; Links take almost no space. |
| `snack_removed` | Removed %1$s. The link is still here. |
| `snack_removed_many` | Removed %1$s. The links are still here. (after the button for watched clips) |
| `snack_protected`, `snack_unprotected` | Protected from clean-up, No longer protected |
| `offer_title` | Tidy up after watching? |
| `offer_body` | ClipTiffin can remove downloaded video and audio 7 days after you watch them, also from your gallery. Links and text stay. |

### 8.11 Confirmations
Shown as dialogs. The first button is always Cancel.

| Keys | Title | Body | Button |
|---|---|---|---|
| `dlg_bulk_*` (plurals) | one: Remove %1$d file? other: Remove %1$d files? | Frees %1$s, also from your gallery. Links and text stay. Protected files are skipped. | Remove |
| `dlg_protected_*` | Remove a protected file? | You protected this one. It takes %1$s. | Remove |
| `dlg_auto_*` (plurals) | Turn on automatic clean-up? | one: %1$d file (%2$s) was watched over 7 days ago. other: %1$d files (%2$s) were watched over 7 days ago. | **Remove them too** (`dlg_auto_all`), **Only from now on** (`dlg_auto_new`) |
| `dlg_delete_clip_*` | Delete this clip? | Its files are removed too, also from your gallery. That frees %1$s. | Delete clip |
| `dlg_delete_n_*` (plurals) | one: Delete %1$d clip? other: Delete %1$d clips? | Their files are removed too, also from your gallery. That frees %1$s. | Delete |
| `dlg_delete_protected` | – | Some of these files are protected. (added to the body when true) | – |
| `dlg_remove_text_*` | Remove the text? | You can get it or paste it again later. | Remove |
| `dlg_replace_text_*` | Replace the text? | The text that is here now will be gone. | Replace |
| `dlg_groq_off_*` | Turn off Groq? | Your code is removed from this phone. Text you already have stays. | Turn off |
| `dlg_wipe_*` | Delete everything? | This removes all clips, text and settings, and every file ClipTiffin downloaded, also from your gallery. It can’t be undone. | Delete everything |
| `dlg_wipe_field`, `dlg_wipe_word` | Type %1$s to confirm | DELETE | The button works only when the field matches |
| `dlg_wipe_stays` | – | Files you saved somewhere else stay, and so do files from an earlier installation of ClipTiffin. (second paragraph) | – |
| `dlg_wipe_export`, `dlg_wipe_note` | Export library first | ClipTiffin closes when it’s done. | |
| `dlg_export_*` | Export your library | One file with your links, names, status and text. Videos, audio, pictures and your Groq code are not in it. | Choose where to save |
| `dlg_import_*` | Import a library | Adds the clips from a file you exported. Nothing here is removed. | Choose a file |
| `dlg_wipe_rest_*` (plurals) | Some files are still here | one: %1$d file couldn’t be deleted from your gallery. other: %1$d files couldn’t be deleted from your gallery. | **Try again**, **Delete the rest** (`dlg_wipe_rest_go`) |
| `dlg_wipe_working` | Deleting… | (no buttons, can’t be closed) | – |
| `snack_wipe_refused` | – | Your files are deleted. To delete the rest, clear ClipTiffin’s storage in your phone’s settings. (a message) | – |

Deleting a clip with **no** stored files needs no dialog, only "Clip deleted" with Undo. Undo is offered after the dialog too, and brings the files back.

### 8.12 Settings: S-09
| Key | Text |
|---|---|
| `set_group_downloads`, `set_group_text`, `set_group_library`, `set_group_look`, `set_group_engine`, `set_group_about` | Downloads, Text, Storage and library, Look, Download engine, About |
| `set_quality`, `set_quality_value` | Video quality; YouTube %1$s, Facebook %2$s |
| `set_wifi`, `set_wifi_body` | Video and audio only on Wi-Fi; Text and details always load |
| `set_gallery`, `set_gallery_body` | Show files in the gallery; Applies to new downloads |
| `set_language`, `set_language_auto` | Preferred language, Same as the video |
| `set_groq`, `set_groq_off`, `set_groq_on` | Groq; Off. Writes down videos without captions; On. Sends sound when you ask for text |
| `set_groq_replace`, `set_groq_turn_off` | Use another code, Turn off |
| `set_storage_value` | %1$s used |
| `set_export`, `set_export_body` | Export library; Links, names, status and text |
| `set_import`, `set_import_body` | Import library; From a ClipTiffin file |
| `snack_exported` (plurals) | one: %1$d clip exported. other: %1$d clips exported |
| `snack_export_failed` | Couldn’t save the file there. Choose another place. |
| `snack_export_partly` | Only part of the file was saved. Delete it, then choose another place. (only where the app can’t delete it itself) |
| `snack_not_stored` | That couldn’t be saved. Your phone may be full. |
| `import_reading` | Reading the file… |
| `snack_imported` (plurals) | one: %1$d clip added. other: %1$d clips added |
| `snack_import_updated` (plurals) | one: %1$d clip updated. other: %1$d clips updated |
| `snack_import_skipped` (plurals) | one: %1$d link couldn’t be used. other: %1$d links couldn’t be used |
| `import_nothing_new` | You already have all of these clips |
| `set_theme`; `theme_system`, `theme_light`, `theme_dark` | Theme; Same as the phone, Light, Dark |
| `set_app_version` | Version %1$s (also the first line of the row for the engine) |
| `set_engine_checked` | Checked %1$s (a date) |
| `set_engine_never` | Not checked yet |
| `set_engine_auto`, `set_engine_auto_body` | Update automatically; New versions are used 3 days after release |
| `set_engine_checking`, `set_engine_latest`, `set_engine_updated` | Checking…, You have the latest version, Updated to %1$s |
| `set_engine_failed` | Couldn’t update. Everything works as before. |
| `set_howto` | How to save a clip |
| `set_personal`, `set_licences` | Personal use, Licences. No row for the source code (owner, 2026-12-30): the app's own entry under Licences opens the project's page, which the GPL needs. Under Personal use: `first_notice` |
| `licence_part`, `licence_open_project` | %1$s %2$s (name and version of a part); Open the project’s page |
| `set_wipe` | Delete everything |

### 8.13 Opening a stored file
| Key | Text |
|---|---|
| `file_gone`, `file_get_again` | This file is gone, Get it again |
| `play_no_app` | No app on this phone can play this. VLC is one that can. |

### 8.14 Search: S-08
| Key | Text |
|---|---|
| `search_recent`, `search_clear_recent` | Recent searches, Clear |
| `search_count` (plurals) | one: %1$d clip. other: %1$d clips |
| `search_in_text`, `search_in_title`, `search_in_author` | In the text at %1$s, In the title, In the author’s name |
| `search_in_text_no_time` | In the text |
| `search_none_title`, `search_none_body` | Nothing for “%1$s”; What was said can only be found in clips that have text. |
| `search_prompt` | Find a clip by its title, or by something that was said |

## 9. Screens
Sizes are for a 412 dp wide phone. All screens: edge to edge, `contentPadding` from the safe drawing area, lists run behind the gesture bar.

### S-01 Library
Order from the top: title `headlineLarge` with **Add** (48 dp) at the end → search field → status pills with the filter button pinned at the end → finished card, if any → **Continue** row → clips. Title and search scroll away (`enterAlwaysScrollBehavior`); the pills stay.

- **Pills:** Not watched, Watching, Watched, All. Horizontal scroll with a 28 dp fade before the filter button. The first two show counts. The selected pill scrolls into view.
- **Continue** (Not watched tab only, hidden when empty): up to five Watching clips, newest activity first. Cards 160 dp wide, up to 240 with the text size, `raised`, corner 16, 12 dp apart: picture 16:9, title on two lines, then "Opened in another app" (when stored) or "Opened in Facebook". Tapping the picture plays or opens; tapping the text opens S-03.
- **Row:** tapping the picture plays the stored copy, else opens the original app. Tapping elsewhere opens S-03. Swipe towards the end marks watched, towards the start deletes; both with Undo. Swipe background `surfaceContainerHigh` with icon and word, threshold 35 % of the width.
- **Filter button:** opens "Show and sort". When something is set, the button shows a count badge (`primary`), and removable chips appear under the pills. Sorting shows a chip only when it isn't Newest first.
- **Pull down** tries missing details again. The app also does this by itself when it opens online.

| State | What shows |
|---|---|
| Loading | Nothing for 300 ms, then three grey cards |
| New clip, details pending | Site tile; as title the words that came with the link, else "Facebook reel"; "Getting the title…". Fades to the real thing |
| Details not available | Site tile, the words that came with the link, else `title_fallback`. **Rename** is first in the menu |
| Offline | No banner. New clips say "Details when you’re online" |
| Empty, first use | "Nothing saved yet", the three steps from S-10, **Open YouTube** (ink) or **Paste a link**, whichever works |
| Empty, all watched | "All caught up", **See watched** |
| Empty tab, no filter set | `lib_empty_watching` or `lib_empty_watched` |
| Empty because of a filter | `lib_no_match_title`, **Clear filters** |
| Finished card | `surfaceContainerHigh`, corner 20, padding 16: picture 48 dp, "Finished watching?", clip title on one line, **Watched** (ink) and **Not yet** (text), both 48 dp. First list item on every tab. Asked only after 20 s or more away; stays until answered, up to 7 days, and survives a restart. After Watched: "Marked as watched", Undo |
| Clean-up offer | Same card shape, once, after the first downloaded clip becomes Watched: `offer_title`, `offer_body`, **Turn on**, **No thanks** |

**Selecting several.** Long press selects a row and opens selection; more taps add rows. The title row becomes close, "3 selected", **Select all**. A bar of the same kind replaces the navigation bar: Get video, Get audio, Watched, Delete, More, each icon over label. More: Copy link, Share and Rename, only with one clip selected. Back or close ends it. **Get video** uses the quality in Settings (720p and Better if none was chosen yet) and never asks. Then: "5 videos added to downloads", **See**; if some were there already, add `snack_already_here` as a second sentence.

### S-02 Save sheet
Opens over the other app with a 20 % scrim, so the feed stays in view. Content: 32 dp ink circle with the tick being drawn, "Saved" in `titleLarge` → 18 dp → picture 80 dp wide (80 × 45 or 80 × 100), title (2 lines), author, site → 22 dp → **Rename** or **Add a name** at the start, **Done** (text) and **Open** (tonal) at the end.

- The first tap outside closes it. It closes by itself after `LocalAccessibilityManager.current.calculateRecommendedTimeoutMillis(4000, containsIcons = true, containsText = true, containsControls = true)`. The timer restarts when details arrive.
- **Rename** turns the title into a text field in place, opens the keyboard, and shows only **Save name**. The timer stops for good. A name typed here is never replaced by fetched details.
- "Saved" shows only after the database has the link. Nothing before that says saved.

| State | What shows |
|---|---|
| Details pending | Site tile; the words that came with the link, else "Facebook reel"; "Getting the title…" |
| Offline | "The title and picture come when you’re online" |
| Details refused | "The title isn’t available. You can add a name" |
| First save ever | Adds "Find it any time in ClipTiffin" |
| Already saved | "Already saved", `save_already_body`; same buttons |
| Already watched | "Already saved, and you’ve watched it"; **Watch again** instead of Open |
| Refused | `link_off` in a `surfaceContainerHigh` circle, title and body from §7, only **Close**. Doesn't close by itself |
| Couldn't save | `save_failed_*`, only **Close**. Doesn't close by itself |

### S-03 Clip
**Hero**, full width behind the status bar, bottom corners 28 dp, light status bar icons:
- *Landscape picture:* 16:9 (232 dp high). *Portrait:* height `min(42 % of the window, 400 dp)`; the whole picture at 9:16 with corner 20, centred, 16 dp above the bottom edge, on its own copy filled and blurred 24 dp under 40 % black.
- Top gradient black 70 % → 0 over 120 dp. Back, Share and Menu: 48 dp targets, 40 dp `pictureButton` circles.
- Tapping the hero does what the main button does. Length chip bottom end, 16 dp in.
- Below the hero, the page starts with the picture's average colour at 12 % and fades to `background` over 160 dp. It begins 28 dp higher, behind the hero's round corners.

**Below**, 20 dp from the hero, 16 dp from the edges: title `headlineSmall` in full → author → "YouTube, saved yesterday" → 20 dp → main button → notice, if any → 24 dp → heading and `TiffinBox` → Protect row, when video or audio is stored → 24 dp → status choice.

| Clip | Main button | Second button |
|---|---|---|
| Nothing to play | **Watch in YouTube**, ink | – |
| Video or audio stored | **Play**, yellow | **Watch in YouTube**, tonal |

- **Video** starts at once at the saved quality. S-05 opens only on the first video ever for each site, on long press, or from Change quality.
- **Protect** switch: on protects every stored file of this clip. It shows on only when all of them are protected.
- **Finished card:** while it is waiting for this clip, it replaces the status choice.
- **Menu:** Rename · Copy link · Add text or Replace text · Remove video, 188 MB · Remove audio, 17 MB · Remove text · Try details again (if missing) · Delete clip. Only what applies is shown.

| State | What shows |
|---|---|
| Opening | The picture and title are already known from the row; no spinner |
| Details pending or missing | Site tile as the hero (232 dp), title as on S-01 |
| Offline | Main button unchanged. Tapped compartments wait: "Waiting for internet" |
| Slow | No progress for 20 s: `clip_slow` under the box |
| Error | `Notice` from §7 |
| Can't open the link | Snackbar `clip_no_app`, **Copy link** |
| Clip deleted meanwhile | Goes back to S-01 |

### S-04 Transcript
Bar: back, find, menu. Header: title `titleLarge`, source line, and a 96 × 54 picture at the end that does the same as Play or Watch on S-03. Lines: `bodyLarge`, 16 dp apart, with the time in a 50 × 26 dp `surfaceContainerHigh` pill. Bottom: **Copy all** (tonal) and **Share** (ink), 56 dp, over a 40 dp fade.

- **Tappable lines:** YouTube → opens the link with `&t=<seconds>s`, also when the file is on this phone: the app that plays the file can't be told where to begin. Facebook → not tappable: time as plain text without a pill, no ripple. Nothing here plays inside the app.
- Long press selects text. Menu: Hide times · Save as .txt · Save as .srt · Replace text · Remove text. No times in the source: hide times, Save as .srt and the pills.
- **Find:** field in the bar, "3 of 7", previous and next. Matches in `stored`; the current one also has a 2 dp `onSurface` outline.
- *Loading:* skeleton lines after 300 ms. *No match:* `text_find_none` under the field. *Text removed meanwhile:* `text_gone`, **Get text**.

### S-05 Video quality
Sheet: title, radio rows of 56 dp with "About 188 MB" under those that are known, "Use this every time" switch (on), **Get video**. Facebook shows Better and Smaller. Qualities the video doesn't have are left out. *Details not here yet:* all choices, no sizes.

### S-06 Downloads
Title, then `ListGroup`s: Now, Next, Needs you, Done today. Empty groups are hidden. Row: picture 56 dp corner 12, title on one line, status line, then cancel (`close`, 48 dp). Now adds the wavy progress; Next adds **Use mobile data** when waiting for Wi-Fi; Needs you shows the error title in `error`, the body, and one tonal button from §7. Tapping a row opens S-03.

| State | What shows |
|---|---|
| Empty | `download` 48 dp in `onSurfaceVariant`, `dl_empty_title`, `dl_empty_body` |
| Offline | Rows say "waiting for internet". No banner |
| Slow | `clip_slow` as a second line |
| Site changed (EXTRACTOR_OUTDATED) | Under Next, not Needs you, because it carries on by itself: "Video, waiting for an update", with **Check now** |
| Notifications off | One dismissible row at the top, **Settings** |
| Cancelled | Row leaves; "Download cancelled", Undo queues it again |
| `close` under Needs you | Row leaves and the clip's box is empty again. No Undo: it would start the download again |

S-07 (the player) is gone: files open in the phone's player. The other screens keep their numbers.

### S-08 Search
Field with back and clear; the keyboard opens at once. Results after two characters and 200 ms, as a `ListGroup`: picture 88 dp wide, title, where it was found, and up to three lines of text around the match. Matches in **text** get the yellow highlight; matches in a title or author get a 2 dp underline. Tapping opens S-04 at the line, or S-03. *Before typing:* `search_prompt`, or the last five searches. *Searching:* old results stay until new ones arrive. *No results:* §8.14.

### S-09 Settings
Groups in this order: Downloads, Text, Storage and library, Look, Download engine, About, then **Delete everything** alone in `error`. The second line of a row is its current value. Choices open a sheet of 56 dp radio rows and apply at once. Quality has a part for each site. Checking the engine shows a 20 dp `LoadingIndicator` in the row; the result replaces the second line. *Offline:* Check now shows `set_engine_failed`.
- **Export:** `dlg_export_*` → the phone's file picker → "84 clips exported".
- **Import:** `dlg_import_*` → file picker → `import_reading` in the row → one snackbar with the added, updated and skipped sentences that aren't zero, or `import_nothing_new`. A bad file: BAD_LIBRARY_FILE as a dialog.
- **Delete everything:** `dlg_wipe_*` with the field, as a sheet like everything where something is typed: button in `error`, **Cancel** under it; then, only if files remain, `dlg_wipe_rest_*`.

### S-10 First run
Icon 52 dp, headline `displaySmall`, the three steps as a `ListGroup` with a 128 × 72 dp drawing of the real control, the tip, then **Open YouTube** (ink), **Open Facebook** (tonal), **Paste a link instead** (text), and the personal-use notice. Show only installed apps; the first one shown is ink. If neither is installed: **Start**. Any of these buttons ends the first run. The page scrolls if it doesn't fit; the buttons then scroll with it.

### S-11 Share
Title; the four kinds in a 2 × 2 `ChoiceGroup` (min height 68 dp, 3 dp apart, outer corners 24, inner 8), each with its size or state; Link chosen first; one line saying what is sent; then WhatsApp, Facebook, Copy, More as 56 dp circles with the real app icons.
- Selected: `primary`, fully round, `check` instead of the kind icon.
- **Kind not on the phone:** the apps are replaced by one ink button, "Get video, then share". It closes the sheet and starts the download. When ready: snackbar "Video ready", **Share**, or a notification if the app isn't on screen.
- Video over 100 MB: add `share_large`. TC-LIVE-3 may change the limit.
- WhatsApp Business has its own circle, with the name Android gives it. Copy is there for the link and the text only; a file can't be copied. Text can go to WhatsApp, Copy and More. Facebook is hidden for text. WhatsApp and Facebook are hidden when not installed.

### S-12 Text help
**Step A** and **Step B** as drawn; §8.7 has every text. If the owner leaves during step B, the sheet opens at step B next time, also after a restart, and the Text compartment says "Finish setup".

| Step B state | Field | Buttons |
|---|---|---|
| Start | Empty | **Open Groq** ink; **Paste** in the field; **Agree and get text** disabled |
| Back, clipboard has text | Empty | **Open Groq** tonal; **Paste** becomes a small ink button. The clipboard is not read before the tap |
| Checking | Code as dots with its last 4 characters, 20 dp `LoadingIndicator` | Disabled |
| Works | `check_circle`, "Code works" | **Agree and get text** ink |
| Wrong shape, not accepted, Groq not reached | Red border and text below | Paste again |

The consent text and the link to Groq's terms are always directly above **Agree and get text**. Nothing is sent before that tap, except the code itself for its check, after Paste. Open Groq → `https://console.groq.com/keys`. Terms → `https://console.groq.com/docs/your-data`. Check both at build time.

**Add text** (from "Paste the text myself", the menu, or a clip that can't be downloaded): title, `addtext_body`, a field of at least 160 dp with **Paste**, **Pick a file** (tonal), **Save text** (ink). Errors under the field.

### S-13 Add a link
Sheet: title, field with **Paste**, **Save** (ink). Checked on Save; an error from §7 appears under the field and the text stays. After saving, the sheet shows S-02's content.

### S-14 Storage
Back; "Storage" and the total in `displayLarge`; a 12 dp bar split into video (`stored`) and audio (`storageAudio`), 2 dp apart, smallest part at least 4 dp; the same figures as text, "Video" and "Audio" each with an 8 dp dot of its colour before it (decorative); "Text, about 1.3 MB" without a dot, because it is too small for the bar and isn't in the total, and only when there is text; free space. With nothing downloaded, the text's line stands below the empty state. Then the remove button, the 7-day switch, and "Largest first".
- **Row:** picture 56 dp wide (above 1.3× text its placeholder shows only the icon), title on one line, "188 MB, video, watched", with a filled 16 dp lock before the size when protected; menu: Protect or Stop protecting · Remove file · Open clip. Tapping the row opens S-03.
- **Remove file:** at once, with "Removed 188 MB. The link is still here" and Undo for 10 s. The total changes at once. Protected files ask first.
- **Couldn’t remove:** `Notice` with DELETE_FAILED above the list; those rows come back.
- **Remove button:** hidden when it would free nothing. Always confirms.
- **Switch on:** if files already qualify, `dlg_auto_*` asks what to do with them.
- *Loading:* the total as soon as it is known; rows after 300 ms as skeletons. *Empty:* `store_empty_*` under the title, and no total, bar or button. The switch is there only when it is on, so that it can be switched off. *A file was already gone:* its row just leaves.

## 10. Size and shape of the window
| Window | Change |
|---|---|
| Height < 480 dp (landscape phone) or width ≥ 600 dp | `NavigationRail`, 80 dp, at the start; no bottom bar |
| Height < 480 dp | S-01 title, search and Add share one row. Pills stay |
| Width ≥ 600 dp | S-01, S-06, S-08, S-14 use `LazyVerticalGrid(GridCells.Adaptive(320.dp))`; S-06 and S-14 at most 1000 dp wide, 8 dp between the cards, one column from 150 % text. S-04, S-09, S-10 are a centred column, at most 640 dp |
| S-03, width > height | Two columns: hero 45 % (all corners 28, inset 16), the rest scrolls in 55 % |
| Sheets | At most 640 dp wide, at most 90 % of the height, content scrolls, buttons stay; the three of S-12 scroll too on a phone on its side from 150 % text |
| Camera cut-out | Rows and controls keep clear of it; pictures and lists run under it |

## 11. Accessibility
- Touch targets at least 48 dp. Screen titles and group headings are marked as headings.
- **Large text.** From 1.3: status and share choices become full-width radio rows. From 1.5: tiffin compartments and the finished card's buttons stack, S-01 pictures go above the text, titles may use 4 lines, buttons in pairs stack. Navigation labels stop growing at 1.3; pressing and holding shows them large. At 2.0 nothing is cut off; everything scrolls.
- **Right to left.** Layout and the back arrow mirror. Times don't.
- **Never colour alone:** see §3.

### 11.1 TalkBack
| Where | Key | Text |
|---|---|---|
| Row, parts joined with a full stop; leave out what doesn't exist | – | "{title}. {author}. {site}, {saved when}. 18 minutes. Video on this phone. Text on this phone" |
| Row part | `a11y_stored`, `a11y_working`, `a11y_failed` | %1$s on this phone; %1$s, %2$d percent; %1$s failed, %2$s |
| Row, details pending | `a11y_details_pending` | Getting the title |
| Row actions | – | `action_play` or `action_watch_in`; `a11y_mark_watched` "Mark as watched"; `a11y_mark_not_watched` "Mark as not watched"; `action_share`; `a11y_select` "Select"; `action_delete_clip` |
| Compartment | `a11y_slot_empty`, `a11y_slot_waiting`, `a11y_slot_blocked` | %1$s, not on this phone; %1$s, waiting; %1$s, not available |
| Compartment, stored or failed | – | `a11y_stored`, `a11y_failed` |
| Compartment, tap action | – | `slot_get_quality`, `action_get_audio`, `action_play`, `action_read`, `action_cancel`. For working: `a11y_slot_menu` "Show options" |
| Tiffin box | `a11y_box` | What’s on this phone |
| Finished card, announced once, politely | `a11y_finished` | Finished watching %1$s? |
| Error on a compartment, politely | `a11y_failed` | "Video failed, not enough space" |
| Something is stored, politely | `a11y_stored` | "Video on this phone" |
| Progress | `a11y_working` | At the start, 25, 50, 75 percent and the end only |
| Save sheet, on opening | `a11y_saved` | Saved. %1$s |
| Transcript line action | `a11y_open_from` | Open YouTube at %1$s |
| Times | `a11y_hours`, `a11y_minutes`, `a11y_seconds` (plurals) | %1$d hour/hours, %1$d minute/minutes, %1$d second/seconds. Never "zero colon eleven" |
| Icon buttons | `a11y_back`, `a11y_add`, `a11y_menu`, `a11y_filter`, `a11y_clear`, `a11y_cancel_job`, `a11y_dismiss_job` | Back; Add a link; More options; Show and sort; Clear; Cancel %1$s; Take %1$s off the list |
| Filter with something set | `a11y_filter_on` (plurals) | Show and sort, %1$d filter on / %1$d filters on |
| Filter chip | `a11y_remove_filter` | Remove filter: %1$s |
| Find | `a11y_find`, `a11y_previous`, `a11y_next` | Find in this text; Previous match; Next match |
| Status pill | `a11y_tab_count` (plurals) | %1$s, %2$d clip / %1$s, %2$d clips |
| Storage bar | – | Not read; the text below says the same |

## 12. Decisions that differ from a proposal in the critique
| Proposal | Here | Why |
|---|---|---|
| UX-3 yellow snackbar action (`inversePrimary`) | White or black on a tonal pill | Undo has nothing to do with stored files; yellow keeps one meaning |
| UX-3, UX-9 highlight every search match | Yellow only for matches in stored text; titles are underlined | Same |
| UX-4 hero gradient 50 % over 96 dp | 70 % over 120 dp | Status bar text on a white picture was 3.98:1 at most; now 4.53:1 |
| UX-7 play disc at 60 % | 80 %, bottom start | Clearer over pictures with text; the middle of the picture stays free |
| UX-7 row menu on long press, USR-7 selection on long press | Long press selects; Share, Rename and Copy link are under More | One gesture can't do both |
| UX-8 bar of video, audio and free | Video and audio; free space as text | On a phone with 38 GB free, 1.2 GB would be a sliver |
| UX-3 test "no role equals Material's default" | Test for purple hues | White, black and the error red are the same by design |
| USR-1 one-line note | Not in v1 | The PRD has it for v1.1 (FR-32) |
| USR-8 "Delete clip only" | One button, with the size, and Undo | The PRD and TRD remove a clip's files with it |
| 0.2 dashed empty slots | White wells in one tray | Dashes were the busiest thing on the screen |

## 13. Where the screens get their facts
Names are from TRD §5.

| On screen | From |
|---|---|
| Starting, percentage, Almost done | `JobStage` FETCHING, DOWNLOADING, FINISHING. For text: FETCHING "Finding text", TRANSCRIBING "Writing it down" |
| Waiting for Wi-Fi, for internet, its turn | `DownloadItem.waitingForWifi`; else `NetworkState.OFFLINE`; else its turn |
| "Not available" compartment | Not a `SlotStatus`. Shown for EMPTY video and audio when `metaError` is LOGIN_REQUIRED, PRIVATE_OR_REMOVED, AGE_RESTRICTED or GEO_BLOCKED |
| "Finish setup" | `ClipUiState.Ready.finishSetup` |
| Try after, Free up | `AppError.retryAtMs`, `AppError.bytesNeeded` |
| First video tap per site opens S-05 | `qualityYouTube`, `qualityFacebook` are null. "Use this every time" off leaves them null |
| Page tint, blur replacement, picture shape | `averageColor`, `thumbWidth`, `thumbHeight` |
| Length chip | `durationMs`; no chip while it is null |
| Protect on S-03 | `setProtected` for each stored file of the clip |

## 14. Material check
| Area | Result |
|---|---|
| Colour, type, shape | Every role set; tokens only in code; CI looks for literals |
| Components | Material 3 1.5.0 parts, checked in its source. `LoadingIndicator` and `ModalBottomSheet` need an opt-in; the others don't |
| Navigation | Three labelled destinations; bar or rail by window size |
| Layout | Grid on wide windows, two columns on S-03 in landscape. No two-pane library in v1 |
| Motion, theming | On paper; tune on a device |
| Accessibility | Contrast computed (§4.1); the rest is confirmed by TC-A11Y tests and an owner check with TalkBack |
