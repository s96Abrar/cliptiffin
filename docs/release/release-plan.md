# Release plan: ClipTiffin

Version: 0.4   Status: In review   Last updated: 2026-12-30
Changelog: 0.4 version 1.0.0-rc.1 prepared; 0.3 first version

**What is out** stands on the [Releases page](https://github.com/s96Abrar/cliptiffin/releases). Before the first tag there is nothing there. The tag workflow stays inactive until the owner adds the key (§7). Until then only the preview app exists.

**Prepared for 1.0.0-rc.1:** `version.txt`, the changelog, the workflow and its rehearsal. **Left for the owner:** §7 once, then §9 from step 3 on.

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
   - **Required reviewers:** yourself. Leave "Prevent self-review" off, or you can't approve your own tag.
   - **Deployment branches and tags:** Selected; add a rule for tags: `v*`.
5. In that environment, not in the repository's secrets, add:

   | Secret | Value |
   |---|---|
   | `RELEASE_KEY_BASE64` | Output of `base64 -w0 release.p12` (on a Mac: `base64 -i release.p12`) |
   | `RELEASE_KEY_PASSWORD` | The password |

6. **Settings → Rules → Rulesets → New tag ruleset**: pattern `v*`, switch on "Restrict creations", "Restrict updates", "Restrict deletions" and "Block force pushes". **Bypass list → Add bypass → Repository admin → Always allow.** With an empty list nobody may make such a tag, not even you, and the push of the tag is refused.
7. On the environment's page add the variable `RELEASE_READY` = `yes`. This makes the workflow active.

Required reviewers need a public repository, or a paid plan for a private one. Without them, do not add the key; sign on your own computer instead with `scripts/rehearse_release.sh --key <file>`, which asks for the password.

## 8. How the release workflow works
`release.yml` starts only for a tag `v*`.

| Job | Does | Has the key |
|---|---|---|
| `verify` | The tag is on `main`; tag, `version.txt` and changelog agree; `check`, `release-build` and `device` were green for this commit; the certificate list is at most 90 days old; `config/release-certificate.txt` is there | No |
| `build` | Builds the unsigned APK without a restored cache | No |
| `sign` | Runs in the environment `release`, after your approval. Reads `RELEASE_READY`; without `yes` it stops with "Release key not set up". Signs with `apksigner`, checks the fingerprint, writes `SHA256SUMS`, makes a **draft** release with the APK, the sums and the mapping file | Yes |

You look at the draft and publish it yourself. No other workflow can use the environment.

## 9. Steps for 1.0
1. The owner checks of all phases are ticked in `status.md`.
2. Done in phase 11: `version.txt` is `1.0.0-rc.1`, and `docs/release/CHANGELOG.md` has its entry. `config/release-certificate.txt` has the fingerprint that the owner gave on 2026-12-31.
3. Wait until `check`, `release-build` and `device` are green for the newest commit on `main`, about 20 minutes after the merge; `verify` refuses the tag before that. Then tag it, on your computer:
   ```bash
   git switch main && git pull
   git tag -a v1.0.0-rc.1 -m "ClipTiffin 1.0.0-rc.1"
   git push origin v1.0.0-rc.1
   ```
4. Open the run on the Actions page, look at `verify` and `build`, then **Review deployments → Approve**.
5. Mark the draft as a **pre-release** and publish it. Install it. Move your library over (§6). Use it for a week.
6. A fault: fix it on `main`, then `v1.0.0-rc.2`. Never move a tag that was pushed.
7. No fault: a pull request with `1.0.0`, then tag `v1.0.0`, approve, publish.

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
- [ ] The draft's APK is signed with the right fingerprint: `apksigner verify --print-certs`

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
