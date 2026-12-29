# Phase 2 test report: Design system

Date: 2026-12-29. Branch `phase-2-design-system`, commit `f258639` plus the fixes below.

## What ran
| Run | Result |
|---|---|
| `clean check --no-build-cache`, before any change | Passed. 111 JVM tests, 0 failed |
| `check assemblePreview assembleDebugAndroidTest`, after the fixes | Passed. 113 JVM tests, 0 failed |
| TC-CI-1: `stored` changed in `LightClipColors`, `verifyRoborazziDebug` | Failed as it should, with comparison pictures. Change undone |
| All 94 reference pictures, compared with the mockups and the brief | Looked at, in combined sheets |
| Compose compiler report, release | No unstable parameter in a UI component; the unstable ones are activity, navigation and dispatcher classes, and one `File` |
| Colours in the pictures (notice body, compartment support, working support, row details, failed reason, support on yellow) | The brief's foreground colours are in the pixels; the pairs give 5.8 to 10 : 1 |
| Preview APK contents | `assets/licences/ofl.txt` is in it; its copyright line matches the font's own name table |
| GitHub jobs | On `f258639`, before the fixes: `check`, `release-build` and `device` (Android 16 emulator) succeeded; the start screens of the debug and the minified build were looked at. The merge needs all three green again on the last commit |

## Cases
| Case | Result |
|---|---|
| TC-A11Y-1, TC-UI-3, TC-ERR-2 | Passed |
| TC-UI-1, TC-A11Y-2, TC-A11Y-3, TC-A11Y-5, TC-A11Y-6 | Passed for the components and the shell of this phase. Whole screens come later |
| TC-UI-4 | Passed on the JVM |
| TC-LIB-4 | Passed for tab and open sheet. Filters, sort and scroll don't exist yet |
| TC-CI-1 | Proven, see above |
| TC-UI-2 | Not run here: needs the emulator, and the screens don't exist yet |

## Defects
| # | Severity | Defect | State |
|---|---|---|---|
| 1 | Medium | `QuestionCard` set its title as content description by default, so TalkBack did not read the body of the clean-up offer, which says files also leave the gallery | Fixed. `QuestionCardTest` |
| 2 | Low | A row for `BOT_CHECK`, `RATE_LIMITED` or `SERVICE_LIMIT` said "Video failed, Try after" with no time. It now says the error's title | Fixed. `ClipRowItemTest` |
| 3 | Low | No picture showed "working, no percentage yet": the gallery gave those compartments 62 % | Fixed. Gallery and the four `component-tiffin-working-*` pictures |
| 4 | Low | With stacked compartments, the edge line of the 6 % starting fill runs through the kind icon (`component-tiffin-working-large_text`) | Open. Cosmetic; needs a look on a phone |
| 5 | Low | 57 literal `dp` or `sp` values in UI code outside `ui/theme`, against CLAUDE.md rule 10. `check_forbidden.py` does not look for `dp` | Open. Move to tokens, or change the rule |
| 6 | Low | `EmptyState` marks title and body together as a heading, so TalkBack reads the body as part of it | Open |

## Notes for later phases
- **Licences:** only the font's licence is bundled. The Material Symbols (Apache-2.0) and library notices, the GPL-3.0 text and the Licences screen are still to come (TC-SET-6). Settle this before an APK goes to anyone else.
- **Landscape (P4.4):** in `sample-library-landscape-*` the title, search, filters and Continue row leave only the start of the first clip in view. The header must scroll away with the list.
- **TalkBack (P4.4):** the picture in a row is hidden from TalkBack, so "Play" has to be in the row's actions, which are still empty.
- The sheet handle stands at the start side in `component-sheet-*` only because the gallery places it by itself; `sample-sheet` shows it centred.

## Not tested
- Anything on a device or emulator: TalkBack speech and order, hold-a-tab tooltip, motion, haptics, edge to edge, the shared picture (there is no second screen), blur below Android 12.
- Long-word pseudolocale: long titles and right-to-left only.
- At 200 % text a length of one hour or more on a narrow portrait picture may meet the play disc; no sample has one.

## Owner checks (not ticked)
- [ ] Look at the screenshots, first the `sample-*` ones. Say what doesn't feel right.
