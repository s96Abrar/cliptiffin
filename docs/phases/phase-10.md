# Phase 10 build sheet: Hardening

Branch `phase-10-hardening`. Needs phases 1 to 9. **Nothing is released:** no tag, no release, no real key. No player.

`M` = `app/src/main/java/app/cliptiffin`, `T` = `app/src/test/java/app/cliptiffin`, `A` = `app/src/androidTest/java/app/cliptiffin`.

## 0. Before the first step
**Finished:** the security review with its fixes (P10.4, `docs/testing/reports/phase-10-security.md`), the rules for the minified build (`app/proguard-rules.pro`), the owner's page `docs/testing/owner-checks.md`. Don't change them.

| Group | Steps | Proved by |
|---|---|---|
| A. Screens and small faults | A1 to A8 (P10.1) | `./gradlew check`, alone |
| B. The minified app on an emulator | B1 to B4 (P10.2, P10.3) | the `device` job, then `device-extra` |
| C. Update and rehearsal | C1 to C4 (P10.5, P10.6) | `device-extra`, started by hand |

The groups don't depend on each other, except that C uses `smoke.py` as B leaves it. Without an emulator B and C can only be compiled, linted (`shellcheck` where it is installed, `bash -n`, `python3 -m py_compile`) and read; say so in your report.

**Traps**
- A picture that changes: record **only** its test class (`./gradlew :app:recordRoborazziDebug --tests '*Phase9PicturesTest'`) and look at each changed file. A picture that changes without a reason in this sheet is a fault: stop.
- `check_workflows.py`: `${{ inputs.… }}` and `github.ref…` never in `run:` or `script:`, only through `env:`.
- No live site is ever reached by CI. B1 is built so that a mistake in it fails instead of reaching one: the block is set **before** the network comes on.

---
## Group A: Screens and small faults

### A1. Nothing scrolls behind the clock
`M/ui/nav/AppNav.kt`, `Tabs`: inside `SaveableStateProvider(shown)`, after `content(shown)`, in the same `Box`:
```kotlin
// A list scrolls up behind the clock. Its words must not be read through it.
Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(MaterialTheme.colorScheme.background))
```
The clip page draws its picture behind the clock on purpose; the other pushed screens keep clear by themselves. No picture changes: they have no clock. In `A/UiWalkTest.kt` take `savePhoneScreenshot("walk-11b-settings-scrolled")` where Settings has been scrolled for the first time.

### A2. Storage page
`M/ui/storage/StorageScreen.kt`
1. `Figures`: the line for video only with `videoBytes > 0`, the line for audio only with `audioBytes > 0` (use the names in the file). "… free on this phone" always. Same for the parts of the bar.
2. The `GroupSwitch` moves into `private fun LazyGridScope.automatic(…)` and is also shown when `files.isEmpty() && state.rule != CleanupRule.OFF`, under the empty state. With the rule off an empty page stays as it is.
3. `docs/sdlc/design-brief.md`, S-14 *Empty*: "…, and no total, bar or button. The switch is there only when it is on, so that it can be switched off."

Tests in `T/ui/storage/StorageScreenTest.kt`: `TC-CLN-1 no audio, no word about audio`; `TC-CLN-1 the switch can be switched off with nothing stored`; `… and is not offered when it is off`. New picture `storage-empty-on`, light only.

### A3. Library at 200 %
`M/ui/library/LibraryScreen.kt`, `Pills`: the count covers the filter icon. TalkBack hears the number from the button, so the small one needn't grow. Wrap the `Badge` in
```kotlin
val density = LocalDensity.current
CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1f))) { Badge(…) }
```
Changes `library-filtered-large_text` only. The icon must be recognisable next to the count.

### A4. The line through the icon
`M/ui/components/TiffinBox.kt`, `compartmentBackground`, the stacked branch: draw the edge only when `part > STARTING_FILL && part < 1f`. Before the first percentage the pale fill alone says "started". Changes `component-tiffin-working-large_text` and nothing at 62 %.

### A5. Downloads on a wide screen
`M/ui/downloads/DownloadsScreen.kt`: `LazyColumn` becomes `LazyVerticalGrid` as in `StorageScreen.kt` (`wide`, `GridCells.Adaptive(320.dp)`, `Sizes.maxContent`, centred). Move `WIDE_FROM`, `FILE_COLUMN` and `FullLine` to `M/ui/components/WideGrid.kt` and use them in both. Title, hint, empty state and headings span the line; so does every row while `wide` is false. Rows of one group side by side: pass `index = 0, count = 1` to `JobRow` when `wide`, so each is a card with four round corners, and `Sizes.choiceGap` between them comes from the grid; not wide, everything looks as before and no existing picture changes. Keep the keys. **As built:** two columns never fit in 640 dp, on Storage neither. Side by side the list may be 1000 dp wide with 8 dp between the cards, on both pages; with text from 150 % it stays one column. New picture `storage-wide`. New picture `downloads-wide` (`@Config(qualifiers = "w840dp-h900dp-land")`, light).

### A6. Missing pictures (TC-UI-1, TC-A11Y-2, 3, 5)
Every screen in light, dark, `large_text` and `rtl`; every screen once in landscape at 200 %, where most breaks. Use the helpers that are there; for landscape `@Config(qualifiers = "+land")` and `listOf(Look.LARGE_TEXT)`.

| Screen | Add |
|---|---|
| S-02 save sheet (`Phase4PicturesTest.overlay`) | `save-done-large_text`, `save-done-rtl`, `save-landscape-large_text`: give `overlay` two parameters, `fontScale` and `rtl`, and the same `DeviceConfigurationOverride` as in `ScreenshotMatrix.kt` |
| S-13 add a link | `add-link` in all four; there is none yet |
| Rename, `licence`, `help-b-start` | `large_text`, `rtl` |
| `settings-theme`, `settings-quality`, `share-video` | `large_text` |
| `wipe` | `rtl` |
| S-01, S-03 | `library-landscape`, `clip-landscape`: add `large_text` |
| S-04, S-05, S-06, S-08, S-09, S-10, S-11, S-12, S-14 | `reader`, `quality-sizes`, `downloads-now`, `search`, `settings`, `first-run`, `share-link`, `help-a`, `storage`, each `-landscape-large_text` |

Look at each. Cut-off words, two things on top of each other, an arrow that points the wrong way in `rtl`, or a sheet whose button can't be reached (it must scroll) is a fault. Mend what takes a few lines; write the rest in your report. A sheet's picture shows its content, not the window: whether it scrolls is a test with `performScrollTo` on the last button at `w640dp-h360dp-land`, for S-02, S-05, S-11 and S-12.

Touch targets, TalkBack texts and "no movement" have tests since phase 2 (`grep -rn "TC-A11Y\|TC-UI-4" app/src/test`). Add only what a screen lacks.

### A7. Texts nobody uses
`app/build.gradle.kts`: remove `disable += "UnusedResources"` and its comment. Lint then names nine; all are leftovers. Delete from `strings.xml`: `a11y_protected`, `action_change_quality`, `action_remove`, `err_outdated_checked`, `first_step1_facebook`, `first_step2_facebook`, `notif_waiting_title`, `share_explain_text_file`; the file `res/drawable/ic_cloud_off.xml`; and the same keys from the tables of the design brief. Other languages don't exist. If lint names more, look whether the brief wants it shown before you delete it.

### A8. Small faults of the logic
Test first, each.

| Fault | Change |
|---|---|
| *As built, for the next line:* a shifted `now` would count a file removed 30 s ago as "from the future" | Both purge functions take `undoMs` as a second parameter |
| With a longer "time to take action" in Android, the tidy-up of a fresh start could delete a file while its Undo shows | `StartupRecovery` gets a last parameter `private val undoMs: () -> Long = { UNDO_MS }`; in `run()`: `val gone = now - (undoMs() - UNDO_MS).coerceAtLeast(0)`, used in `media.purgeRemoved(gone)` and `clips.purgeDeleted(gone)` only. `AppContainer` passes `{ messages.undoMs }`. `StartupRecoveryTest`: 60 s; removed 30 s ago stays, 61 s ago goes. TRD §7.8: one sentence |
| Daily clean-up stops after three days on a full phone | `Cleanup.run`: put the write into `private suspend fun note(now: Long): Boolean` (false on `IOException`). After `removeForGood`: `if (!noted) note(now)`, because there is room now. `CleanupTest`: the write fails once, a file goes, the date is stored |
| A clock that was set back delays the details of a clip | `ClipDao.retryAllDetails` gets `now: Long`; `AND (meta_checked_at IS NULL OR meta_checked_at <= :checkedBefore OR meta_checked_at > :now)`. `ClipRepositoryTest` |

**Looked at and left as it is.** Copy this list into the phase report.
- *Another quality puts a job at the back of the queue:* it is a new request, and with one download at a time the order seldom matters.
- *Undo gives "Watched" a new date:* the file is then kept seven days longer, never shorter. A change would touch TRD §5.
- *A phone that stays full and has nothing to remove* still can't note the date; the button on the storage page works.
- *About 57 sizes stand in screens instead of the theme:* moving them changes no pixel and risks some. Rule from now on, in `agent-rules.md`: "A size that two files need goes to `ui/theme`; one that belongs to a single component may stand there with a name."
- *`TC-SRCH-3` failed once:* the test tool reports an exception of an **earlier** test's left-over coroutine in the next test. The culprit was not named then. CI keeps `check-reports` of a red run; its "Suppressed" lines name the class. Mend it when that happens, never by running the test again.
- Bengali and Arabic marks after a link, and a name or port in a link, were fixed in P10.4.

**Prove group A:** `./gradlew check`.

---
## Group B: The minified app on an emulator
All in Python, without new libraries; everything runs against the minified app, because that is where the critical fault of phase 9 was. No `androidTest` against the minified build: it would need the app's classes unshortened, and so test another app.

### B1. `scripts/smoke.py`: a download that finds no internet
Today's test is in flight mode. There a job only waits: the engine never starts for a download. So the phone goes online, but **no packet of the app leaves it**; only its questions to the name server do. Every emulator image we use lets `adb root` do this.

Order: everything of today up to "Version 20dd" in flight mode; then B1, B2, B3; `delete_everything` stays last.

```python
def root(*command: str) -> str:
    adb("root", check=False)
    adb("wait-for-device")
    return adb("shell", *command)


def fence(package: str) -> None:
    """From now on the app can ask for names, and reach nothing. Set before flight mode ends, so no site is ever contacted."""
    uid = re.search(r"uid:(\d+)", adb("shell", "pm", "list", "packages", "-U", package))[1]
    for tool in ("iptables", "ip6tables"):
        root(tool, "-w", "-I", "OUTPUT", "-m", "owner", "--uid-owner", uid, "!", "-o", "lo", "-j", "REJECT")
        root(tool, "-w", "-I", "OUTPUT", "-m", "owner", "--uid-owner", uid, "-p", "udp", "--dport", "53", "-j", "ACCEPT")
    rules = root("iptables", "-S", "OUTPUT") + root("ip6tables", "-S", "OUTPUT")
    if len(re.findall(rf"--uid-owner {uid}\b.*REJECT", rules)) != 2:
        raise SystemExit("FAIL: the app is not fenced in, so it must not go online")
```
`pm list packages -U app.cliptiffin` also lists `.preview` and `.debug`: take the line whose name is exactly the package. In `finally`: the same four rules with `-D` and `check=False`, after flight mode is on again. On the emulator all this is gone with it.

Then:
1. `pm grant <package> android.permission.POST_NOTIFICATIONS` (`check=False`: Android 10 has no such permission).
2. `fence(package)`, then flight mode off; wait up to 90 s until `dumpsys connectivity` has `VALIDATED`.
3. Library, open the clip, tap `Audio, not on this phone`. Audio, because the first video asks for a quality.
4. Wait for `Audio, \d+ percent` (150 s): the job runs. `dumpsys notification` names the package. Picture `minified-5-running`.
5. Then wait for `Audio, waiting` (150 s), and fail at once on `Audio failed`: "waiting" means that Python and yt-dlp ran and answered "connection refused", which only an engine that works can say. A broken one ends in "failed".
6. The app's process is still there and the crash log is empty.

### B2. The rest of the app, minified
| Step | How |
|---|---|
| Text by hand | Clip page, scroll to `Add text`, tap, tap the `EditText`, `input text wash%sthe%sricepudding`, `Save text`. Wait for `Text on this phone` or the reader, whichever the app shows |
| Search | Library, `Search titles and text`, type `ricepudding`, wait for a node that contains `the ricepudding`. This is the index of the minified build |
| Export | Settings, `Export library`, `Choose where to save`, in Android's own window tap `(?i:save)"`, wait for `1 clip exported`. `adb shell cat /sdcard/Download/cliptiffin-library-*` holds `"cliptiffin-library"` and `ricepudding`; delete that file |
| Theme and restart | Settings, `Theme`, `Dark`; `am force-stop`; start. Then compare a pixel: `adb exec-out screencap` without `-p` gives width, height, format (and from Android 9 a colour space) as little-endian integers, then four bytes a pixel. The pixel at 3 % from the left in the middle of the height has R+G+B under 200 |

Put what is common, the search for the `EditText` for example, into one function; `delete_everything` has it already.

### B3. No unexpected host, nothing in the log (TC-SEC-5, TC-SEC-6)
New `scripts/check_hosts.py`, with `--self-test` and `scripts/tests/hosts.json` like the other checks, added to `check` in `app/build.gradle.kts` with `repoCheck`.
- `names(text)`: from the output of `tcpdump`, every name after `A? ` or `AAAA? `, without the last dot, in lower case.
- `unexpected(names, allowed, own)`: those that no entry of `config/allowed-hosts.txt` allows (`*.x` allows every subdomain, not `x`) and that are not in `own`.
- Self-test: `rr1.sn-abc.googlevideo.com` allowed; `googlevideo.com.evil.example`, `api.groq.com.example` and `firebaselogging.googleapis.com` not.

In `smoke.py`, in B1 between `fence` and going online: `root("sh", "-c", "'nohup tcpdump -i any -n -l udp port 53 > /data/local/tmp/names.txt 2>/dev/null &'")`, and `settings put global private_dns_mode off`. After B1: read the file, delete it, run the check.
- `own` is what an Android without Google's apps asks for by itself: `connectivitycheck.gstatic.com`, `www.google.com`, `time.android.com`, `play.googleapis.com`. Complete names only, never a whole domain.
- The other images are full of Google's own apps, so the check counts **only with the image `default`** (device-extra, Android 10). Everywhere else print the number of names, no more. `run_device_tests.sh` tells which image it is through `EMULATOR_TARGET`, set as `env:` in the composite action.
- With `default` it must also find `www.youtube.com`: a recording that heard nothing proves nothing. No `tcpdump` on that image is a failure with these words, not a pass.
- Names are printed only when they are unexpected.

The log: after B2, `logcat -d` of `main`, `system` and `crash` must contain neither `dQw4w9WgXcQ` nor `ricepudding`. On a hit print the tag of the line only.

**What this proves:** which hosts the app and its engine turn to first, for saving, details, picture, engine update and download, with the real app and without reaching one. **What it doesn't:** where yt-dlp goes after a site has answered, an address without a name, and Groq, which needs a code. The first hop of everything the app itself fetches after an answer is checked in the code before each request (report of P10.4). It replaces `network-capture.yml`, `check_capture.py` and `QuietLogTest`; plan, TRD §12.2, release plan §10 and the test plan already say so.

### B4. Speed: `scripts/perf.py` (TC-PERF-2, TC-PERF-3)
Runs after `smoke.py` in `run_device_tests.sh`, only when `DEVICE_JOB` is `rehearsal` (C1). Flight mode. Imports the helpers of `smoke.py`.
1. Write a library of 1,000 invented clips, each with 40 lines of text, in the format of `docs/testing/fixtures/library-import.json` (ids `perf0000001` and so on; `NOT_WATCHED`; `durationMs` set; words from a list of 200). Push it to `/sdcard/Download/cliptiffin-library-perf.json`; `content call --uri content://media --method scan_volume --arg external_primary`.
2. In the app: Settings, `Import library`, `Choose a file`, tap that name, wait for `1,000 clips added` (120 s).
3. Cold start ten times: `am force-stop`, `am start -W`, `TotalTime`.
4. `dumpsys gfxinfo <package> reset`; in the library 20 quick swipes; `Janky frames: n (p%)`.
5. Write `perf-minified.txt` next to the pictures: median and worst start, the share of slow frames.

**Reported, never a reason to fail:** an emulator without a graphics card says little about a phone. Over 3 s for a start or over 30 % slow frames: look for a reason in the code first. TC-PERF-1 is measured by `ShareFlowTest` (`perf-share.txt`), searching by `SearchSpeedTest`, which runs on a computer; on a phone the owner judges it (owner checks, block 8). No new module, no `PerformanceTest.kt`.

**Prove group B:** `python3 -m py_compile scripts/*.py`, `./gradlew check`; after the push the job `device`; then `device-extra` by hand on this branch. If `device` takes over 25 minutes, move B2 behind `DEVICE_JOB=rehearsal`.

---
## Group C: Update and rehearsal

### C1. One more job in `device-extra.yml`
Job `rehearsal`: API 36, `google_apis`, 45 minutes, `fetch-depth: 0`. Before the emulator starts it builds three apps into `build/rehearsal/`:

| File | From |
|---|---|
| `old.apk` | `scripts/build_old_preview.sh`: `old=$(git rev-parse origin/main)`; if that is `HEAD`, `old=$(git rev-parse HEAD^1)`. `git worktree add "$RUNNER_TEMP/old" "$old"`, there `./gradlew :app:assemblePreview -PsmokeAbi=x86_64` |
| `new.apk` | `./gradlew :app:assemblePreview -PsmokeAbi=x86_64` |
| `release-unsigned.apk` | `./gradlew :app:assembleRelease -PsmokeAbi=x86_64` |

For the last one, in `app/build.gradle.kts`, `release`: `abiFilters += previewAbi` instead of `"arm64-v8a"` (rename it to `phoneAbi`; correct the comment). It stays arm64 without the property, and `check_release_apk.sh` refuses anything else.

Then the composite action with `env: DEVICE_JOB: rehearsal`. First lines of `run_device_tests.sh` after `started` was written: `if [ "${DEVICE_JOB:-tests}" = rehearsal ]; then exec scripts/run_rehearsal.sh; fi`. That script runs C2, C3 and B4 one after the other, all of them even when one fails, and fails in the end if any did.

**As built:** one script, `scripts/build_rehearsal.sh`, builds all three. `run_rehearsal.sh` calls `perf.py`; `run_device_tests.sh` hands over before its own tests. The parts that `smoke.py`, `perf.py` and `upgrade_test.py` share stand in `smoke.py`. The fence is checked again once the phone is online.

### C2. `scripts/upgrade_test.py` (TC-REL-2, fault 1 of the security report)
Flight mode; helpers of `smoke.py`.
1. Install `old.apk`, share the link, "Saved", end the first run, theme `Dark`, add a text as in B2.
2. Open Settings, tap `Theme` so that its sheet is open, `KEYCODE_HOME`, wait 5 s. The state that Android now keeps holds names of classes.
3. `adb install -r new.apk`. The `versionCode` in `dumpsys package` is higher than before.
4. Start the app. No crash; Settings or the library is there; the clip, its text and the dark theme are kept; `ricepudding` is found.

Main has no `-keepnames` before this branch is merged, so there the old app's names are still short and step 4 could close the app once. Ask `git show <old>:app/proguard-rules.pro`; without `keepnames enum` do step 2 from the library with everything closed, and print that the open sheet wasn't tried. After the merge it is tried every night by itself. TC-MIG-1 stays the JVM test: there is only one schema.

### C3. `scripts/rehearse_release.sh`
`rehearse_release.sh <unsigned.apk> <signed.apk> [--key <file.p12>]`; sources `apk_tools.sh`; `set -euo pipefail`; `umask 077`.
```bash
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
if [ -z "$key" ]; then
  # A key for these minutes only. It never leaves the folder, and the folder goes when the script ends.
  REHEARSAL_PASSWORD=$(openssl rand -hex 24); export REHEARSAL_PASSWORD
  key="$work/throwaway.p12"; alias=throwaway
  keytool -genkeypair -storetype PKCS12 -keystore "$key" -alias "$alias" -keyalg RSA -keysize 3072 -validity 2 \
    -dname "CN=ClipTiffin rehearsal" -storepass:env REHEARSAL_PASSWORD
  pass=(--ks-pass env:REHEARSAL_PASSWORD)
else
  alias=cliptiffin; pass=()   # apksigner asks for the password itself
fi
```
Then: `id` is `app.cliptiffin`; the input has no signature yet; `zipalign -c -P 16 4`; `apksigner sign --ks "$key" --ks-type PKCS12 --ks-key-alias "$alias" "${pass[@]}" --out "$out" "$in"`; `apksigner verify --print-certs`; its SHA-256 is **not** `$preview_certificate`; print it; write `SHA256SUMS` next to the result. Nothing of the key or the password is printed or uploaded; the signed APK of a rehearsal isn't uploaded either.

`run_rehearsal.sh`: sign `release-unsigned.apk`, then `python3 scripts/smoke.py <signed> app.cliptiffin …`, with the preview app of C2 still installed: both side by side, and the real release build goes through all of group B. Last: `[ ! -e "$RUNNER_TEMP"/*.p12 ]` and `git tag` prints nothing (TC-REL-3 is `check_release_apk.sh` in CI).

### C4. `.github/workflows/release.yml`, written and never started
```yaml
name: Release

# Starts only for a tag, and only the owner makes one. Without the owner's key it stops (release plan sections 7 and 8).
on:
  push:
    tags: ["v*"]

permissions:
  contents: read

concurrency:
  group: release
  cancel-in-progress: false

jobs:
  verify:
    runs-on: ubuntu-latest
    timeout-minutes: 10
    permissions:
      contents: read
      checks: read
    steps:
      - # checkout as in ci.yml, fetch-depth 0
      - name: The tag, the version, the changelog and the checks of this commit
        env:
          TAG: ${{ github.ref_name }}
          GH_TOKEN: ${{ github.token }}
        run: scripts/verify_release.sh

  build:
    needs: verify
    runs-on: ubuntu-latest
    timeout-minutes: 30
    steps:
      - # checkout; gradle-setup with cache: "off", as in preview-apk.yml
      - run: ./gradlew :app:assembleRelease :app:checkManifest
      - run: scripts/check_release_apk.sh app/build/outputs/apk/release/app-release-unsigned.apk 36700160
      - # upload-artifact, name: unsigned, the APK and app/build/outputs/mapping/release/mapping.txt, 7 days

  sign:
    needs: build
    runs-on: ubuntu-latest
    timeout-minutes: 15
    environment: release
    permissions:
      contents: write # makes the draft
      actions: read # fetches the unsigned app
    steps:
      - name: Is the owner's key there?
        env:
          READY: ${{ vars.RELEASE_READY }}
        run: |
          [ "$READY" = yes ] || { echo "::error::Release key not set up"; exit 1; }
      - # checkout, persist-credentials false
      - name: Sign and draft
        env:
          TAG: ${{ github.ref_name }}
          GH_TOKEN: ${{ github.token }}
          RELEASE_KEY_BASE64: ${{ secrets.RELEASE_KEY_BASE64 }}
          RELEASE_KEY_PASSWORD: ${{ secrets.RELEASE_KEY_PASSWORD }}
        run: scripts/sign_release.sh
```
- `verify_release.sh`: `$GITHUB_SHA` is an ancestor of `origin/main`; `$TAG` is `v` + `version.txt`; `docs/release/CHANGELOG.md` has a line `## <version>`; `check_cacert.py --release`; `config/release-certificate.txt` exists; `gh api "repos/$GITHUB_REPOSITORY/commits/$GITHUB_SHA/check-runs" --paginate` shows `check`, `release-build` and `device` with `success`.
- `sign_release.sh`: `gh run download "$GITHUB_RUN_ID" -n unsigned`; the key into `mktemp -d` with the same `trap`; signing through `rehearse_release.sh`, which for this takes the password from `RELEASE_KEY_PASSWORD` when it is set; the certificate equals `config/release-certificate.txt`; `gh release create "$TAG" --draft --verify-tag --title … --notes-file …` with the APK, `SHA256SUMS` and the mapping. Never published by a script.
- `config/release-certificate.txt` **isn't made now.** Release plan §7, after step 2, gets: "Put this fingerprint, 64 characters in lower case without colons, into `config/release-certificate.txt` with the pull request of the first release." It is public.
- `check_workflows.py`, for `release.yml` only: `secrets.` may stand only in a job with `environment: release`; that job has no `gradlew`; every `uses:` starts with `actions/` or `./`. A bad example for each in `scripts/tests/workflows.json`; give a case an optional `"file"`.
- `docs/release/CHANGELOG.md`: a heading and "Nothing released yet."

`verify_release.sh` can be tried here with `TAG=v0.10.0`: it must stop at the changelog.

**Prove group C:** `./gradlew check`, `bash -n` for each script. **Don't run `rehearse_release.sh` here:** the throwaway key is made and thrown away only inside the CI run. After the push `device-extra` by hand on this branch: all three jobs green. Afterwards `git tag` and the list of releases are empty.

---
## Hand over
`./gradlew check assembleRelease assembleDebugAndroidTest`; `check`, `release-build`, `device` green, and `device-extra` once. The tester writes `docs/testing/reports/phase-10.md` with the numbers of B4. Update `traceability.md` (NFR-A11Y-1, NFR-L10N-1, NFR-UX-1, NFR-PERF-1, NFR-PRIV-1, NFR-SEC-1, NFR-SEC-2, NFR-REL-1) and `status.md`.

**Owner checks:** `docs/testing/owner-checks.md`, for all phases on one page. Never ticked by an agent.
