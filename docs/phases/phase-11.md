# Phase 11: Cards, floating bar, caching, ready for a release

Branch `phase-11-cards-bar-release`. Asked for by the owner after trying the preview of phase 10. **Nothing is released:** no tag, no release key.

| Step | What | Proved by |
|---|---|---|
| P11.1 | The bar at the bottom floats and shows the page behind it, blurred. Same for the bar while selecting. `ui/nav/FloatingBar.kt`, no new library | TC-UI-7, pictures `library-*`, `shell-*` |
| P11.2 | Clips are cards of one height with one kind of picture frame, titles on up to three lines. Continue cards wrap to two | TC-UI-6, pictures `library-*`, `component-rows*`, `component-continue*` |
| P11.3 | Gradle's downloads and builds are cached on GitHub for every kind of job | The jobs' logs and times |
| P11.4 | `version.txt`, changelog and release plan for 1.0.0-rc.1 | `verify_release.sh` stops only at the missing certificate of the owner's key |
| P11.5 | README for people who use the app, with a launch video made from the app's own screens (asked for by the owner). What contributors need moved to `CONTRIBUTING.md` | Every link opens; every claim checked against the app |
| P11.6 | The Storage page names the size of the text (asked for by the owner, in its own pull request) | TC-SET-3, pictures `storage*` |

## Why it is built like this
- **Blur.** The page is drawn into a `GraphicsLayer`; the bar draws that layer again, moved into place, with a `BlurEffect`. Before Android 12L a copy of a layer doesn't follow what moves inside the original, so there the bar is nearly solid instead.
- **Contrast.** Whatever lies behind, the bar's words keep 4.5 to 1 (ThemeTest). That is why its unselected items aren't grey.
- **Equal cards.** The height comes from the type sizes, not from a number, so it stays right at 130 % text. From 150 % on a fixed height would cut words off or leave holes, so there it follows the words.
- **What isn't cached.** The preview app and the release: people install them, so nothing comes from an earlier run. The Android packages: fetching them takes as long as unpacking a cache. A pull request uses what `main` saved but never saves itself, so it can't put anything into a later build.
- **Size of the text.** It is in the database, and Android's SQLite can't tell what one table takes. So it is worked out from the length of the lines, and a test holds that against a real database. The page says "about".
