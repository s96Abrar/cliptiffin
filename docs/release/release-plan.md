# Release plan: ClipTiffin

Version: 0.5   Status: In review   Last updated: 2026-12-31
Changelog: 0.5 a release needs only the owner's approval; 0.4 version 1.0.0-rc.1 prepared; 0.3 first version

**What is out** stands on the [Releases page](https://github.com/s96Abrar/cliptiffin/releases). The first was 1.0.0-rc.1 on 2026-12-31.

**A release in one line:** a pull request with a new number in `version.txt` is merged, and you approve once (§9).

## 1. The three apps
| Build | Application id | Name on the phone | Signed with | For |
|---|---|---|---|---|
| Debug | `app.cliptiffin.debug` | ClipTiffin Debug | Android's debug key | Developing, device tests |
| Preview | `app.cliptiffin.preview` | ClipTiffin Preview | The preview key, in the repository | Trying the app on a phone |
| Release | `app.cliptiffin` | ClipTiffin | The owner's key, never in the repository | Real use, from 1.0 |

All three can be installed side by side. Each has its own library.

## 2. Version numbers
- **`versionName`** is the text in `version.txt`, for example `0.4.0`. The preparer of phase N sets it to `0.N.0`. For a release it equals the tag without the `v`.
- **`versionCode`** is the number of commits: `git rev-list --count HEAD`. Merges to `main` only add commits, so it always rises there. Android refuses to install a lower number over a higher one.
- A preview built from a branch can have a higher number than a later one from `main`. If Android then says "App not installed", export the library, remove the preview app, install the new one, and import.
- Never rewrite the history of `main`. The number could fall.
- CI must check out the full history (`fetch-depth: 0`). Without git or with a shortened history the build stops and says so.

## 3. The preview key
`config/preview.p12` is in the repository, with its password in `app/build.gradle.kts`. That is on purpose.

**Why it is safe.** It signs only `app.cliptiffin.preview`. It gives no access to GitHub, Groq or anything else, and it can't sign the release app.

**Why it is needed.** Every preview has the same signature, so a new one installs over the old one and keeps the library.

**Its limits.** Anyone can sign an app with this key. So:
- Install previews only from this repository's own Actions page.
- Don't pass previews on as the real app.
- Never use this key for `app.cliptiffin`.

Made once, in step P1.1:
```bash
keytool -genkeypair -storetype PKCS12 -keystore config/preview.p12 \
  -alias preview -storepass cliptiffin-preview -keypass cliptiffin-preview \
  -keyalg RSA -keysize 3072 -validity 36500 -dname "CN=ClipTiffin Preview"
```

## 4. Build a preview on GitHub
You need to be signed in to GitHub with write access to the repository. The workflow appears after phase 1 is merged into `main`.

**On a computer**
1. Open the repository on github.com. Click **Actions**.
2. On the left click **Preview APK**.
3. Click **Run workflow**. Choose the branch: `main`, or the branch of the phase you want to try. You may write a note; everyone can read it. Click the green **Run workflow**.
4. Wait until the run has a green tick, about 10 minutes. Open it.
5. At the bottom, under **Artifacts**, click `cliptiffin-preview-…`. A zip is downloaded.

**On a phone**
1. Open the repository in the **browser** (Chrome), not in the GitHub app. Sign in.
2. Continue with steps 1 to 5 above. If a button is missing, choose **Desktop site** in the browser's menu.

Zips are kept for 30 days. After that, run the workflow again.

## 5. Install it on the phone
The phone must be 64-bit with Android 10 or later.
1. In the **Files** app open **Downloads** and tap the zip. Tap **Extract**. It holds the APK, `SHA256SUMS.txt`, the licences and `INSTALL.txt`, a short form of this section.
2. Tap the `.apk` file.
3. The first time, Android asks to allow installing from this app. Tap **Settings**, switch on **Allow from this source**, go back.
4. Tap **Install**. If Play Protect warns about an unknown developer, choose **More details**, then **Install anyway**. That warning is normal for apps from outside Play.
5. Open **ClipTiffin Preview**.
6. Switch "Allow from this source" off again if you like.

To check the file on a computer: `sha256sum cliptiffin-preview-*.apk` must give the number in the text file.

"App not installed" means a lower version number (§2) or an app with another signature is already there.

## 6. Move the library to another app or phone
Works from phase 4, for example from the preview to the release app.
1. In the old app: **Settings → Export library**. Choose a folder, such as Downloads.
2. New phone: copy that file over.
3. In the new app: **Settings → Import library**. Choose the file.
4. Pictures fill in when the phone is online.

Not moved: videos and audio, settings, and the Groq code. Files in the gallery stay there, but the new app doesn't know them. Keep the old app until you have looked through the new one. Android's own backup is off, so without an export an uninstalled library is gone.

---
## 7. Only for a real release: the owner's key
Do this once, on your own computer, when you decide to release. Not in a cloud session, not in CI.

1. Make the key. Choose a long password when asked; it isn't shown.
   ```bash
   mkdir -p ~/cliptiffin-key && cd ~/cliptiffin-key
   keytool -genkeypair -storetype PKCS12 -keystore release.p12 -alias cliptiffin \
     -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=ClipTiffin"
   ```
2. Note its fingerprint. It is in `README.md` too, so others can check the app.
   ```bash
   keytool -list -v -keystore release.p12 -alias cliptiffin | grep SHA256
   ```
   Put this fingerprint, 64 characters in lower case without colons, into `config/release-certificate.txt` with the pull request of the first release. It is public. This prints it in that form:
   ```bash
   keytool -list -v -keystore release.p12 -alias cliptiffin | sed -n 's/.*SHA256: //p' | head -1 | tr -d ':' | tr 'A-F' 'a-f'
   ```
3. Keep two copies of `release.p12` and the password, in two places, for example a password manager and a USB stick. **If the key is lost, the installed app can never be updated.** Everyone must then export, remove, install and import.
4. On GitHub: **Settings → Environments → New environment**, name `release`.
   - **Required reviewers:** yourself. Leave "Prevent self-review" off, or you can't approve your own release.
   - **Deployment branches and tags:** Selected; add a rule for branches: `main`. No rule for tags.
5. In that environment, not in the repository's secrets, add:

   | Secret | Value |
   |---|---|
   | `RELEASE_KEY_BASE64` | Output of `base64 -w0 release.p12` (on a Mac: `base64 -i release.p12`) |
   | `RELEASE_KEY_PASSWORD` | The password |

6. **Settings → Rules → Rulesets → New tag ruleset**: pattern `v*`, switch on "Restrict updates", "Restrict deletions" and "Block force pushes", with an empty bypass list: a version that is out can't be changed by anyone. Leave "Restrict creations" **off**, because the workflow makes the tag. A tag starts nothing.
7. On the environment's page add the variable `RELEASE_READY` = `yes`. This makes the workflow active.

Required reviewers need a public repository, or a paid plan for a private one. Without them, do not add the key; sign on your own computer instead with `scripts/rehearse_release.sh --key <file>`, which asks for the password.

## 8. How the release workflow works
`release.yml` starts when a new number in `version.txt` reaches `main`. It can also be started by hand: **Actions → Release → Run workflow**, branch `main`.

| Job | Does | Has the key |
|---|---|---|
| `verify` | The version isn't out yet and the changelog describes it; `config/release-certificate.txt` is there; the certificate list is at most 90 days old; the commit is on `main`. Then it waits until `check`, `release-build` and `device` are green for this commit, at most an hour | No |
| `build` | Builds the unsigned APK without a restored cache. Shows the version and its changelog on the page of the run | No |
| `sign` | Runs in the environment `release`, **after your approval**. Reads `RELEASE_READY`; without `yes` it stops with "Release key not set up". Signs with `apksigner`, checks the fingerprint, writes `SHA256SUMS`, then makes the tag and publishes the release with the APK, the sums and the mapping file | Yes |

A version with a hyphen, such as `1.0.0-rc.2`, becomes a pre-release. One without becomes the latest release. No other workflow can use the environment.

**Your approval is the only gate, and what comes after it is public at once.** So keep yourself as the required reviewer.

## 9. Steps for a release
1. A pull request with the new number in `version.txt` and its part in `docs/release/CHANGELOG.md`. Merge it.
2. After about 25 minutes GitHub asks you for a review, by e-mail and on the page of the run. Go through §10, then **Review deployments → release → Approve and deploy**. A few minutes later it is out.
3. Not now? **Reject**, or leave it: after 30 days it ends by itself. Nothing was signed or published. Start it again by hand when you want it.
4. A job failed? Open it, the last line says why. Correct it and choose **Re-run failed jobs**.
5. A fault in the app: fix it on `main` with the next number, `1.0.0-rc.2`. A version that is out is never replaced.

1.0.0 followed 1.0.0-rc.1 on the same day, at the owner's wish and with one small repair. After a larger change, use a release candidate for a week first.

## 10. Checklist for each release
- [ ] All JVM, CI and Emulator tests are green on this commit
- [ ] Device tests also green on API 29 and with 16 KB pages
- [ ] Live spike run on this commit
- [ ] TC-LIVE-1 to TC-LIVE-4, TC-REL-2 and TC-REL-4 done
- [ ] No open Blocker in `status.md`
- [ ] `licences.md` and the licences page list every shipped part
- [ ] Certificate list at most 90 days old
- [ ] Changelog in plain words, with known limits
- [ ] The source of this commit is reachable for everyone who gets the APK (§12)
- [ ] After it is out: it installs over the version before

## 11. When a release is bad
Android can't go back to a lower version without removing the app, and removing it deletes the library.
1. Edit the bad release on GitHub: mark it as pre-release and write "Don't install, use …" at the top.
2. Undo the change on `main` with `git revert`, raise the version (`1.0.1`), and release. This is the normal way back: a **newer** version with the old behaviour.
3. Only if the app doesn't start: export is impossible, so remove and install anew. Say so in the notes.

A database change is never undone. A revert keeps the newer schema and its migration.

| Other trouble | Do |
|---|---|
| YouTube or Facebook changed something | No release needed: the engine updates itself. Settings → Download engine → Check now |
| A new engine doesn't start | Nothing: the app goes back to the last one by itself |
| The release key may have leaked | Remove both secrets and `RELEASE_READY` at once. Write a warning in `README.md`. A new key means a new app id, and export and import for everyone |
| The certificate list has a bad entry | New list in `assets/cacert.pem`, new release |

## 12. Handing the app to others
The app contains GPL-3.0 code. If you use it only yourself, you owe nothing. As soon as you give an APK to anyone, also a preview, give them the source too.

**Public repository.** Enough: the release page links the tag, and the app links the project under Settings → Licences. Keep the tag as long as the APK is offered.

**Private repository.** Send the source with the APK:
```bash
git archive --format=zip --prefix=cliptiffin-1.0.0/ -o cliptiffin-1.0.0-source.zip v1.0.0
```
For a preview, use its commit instead of the tag. The archive must hold `LICENSE`, the build files and `gradle/verification-metadata.xml`. It has no git history, so it is built with `-PversionCode=<number of that version>`. Don't send the release key; the licence doesn't ask for it.

The person who gets it may change it and pass it on under the same licence. The sources of the bundled parts are listed in `docs/legal/licences.md`.
