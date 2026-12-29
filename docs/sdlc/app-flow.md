# App flow: ClipTiffin v1

Version: 0.3   Status: In review   Owner: Project owner   Last updated: 2026-12-28
Depends on: PRD 0.3, TRD 0.3, Design brief 0.3
Changelog: 0.3 Finished card, Continue row, several clips, rename, export and import, share-when-ready, launcher shortcut, new download flow · 0.2 new name; online transcripts replace on-device speech; watching status; storage cleanup; emulator testing · 0.1 first version

Looks, sizes and every text are in the design brief. This file says where things lead.

## 1. Entry points
| Entry | Goes to | Notes |
|---|---|---|
| Launcher, first time | S-10 | Until `firstRunDone` |
| Launcher | S-01 | |
| Share from another app | S-02 over that app | Works before first run; does not mark it done |
| Hold the app icon, "Save copied link" | S-02 | Reads the clipboard once. No link in it: "No link copied. Copy one, then try again." |
| Progress notification | S-06 | Has a Cancel action |
| "Video ready" notification | S-03 for that clip | Has Play or Read, and Share |
| "Needs you" notification | S-06 | Never for a job that waits for an engine update |

There is no sign-in, so nothing depends on being signed in.

## 2. Screens
State numbers: 1 empty, 2 loading, 3 error, 4 offline, 5 slow, 6 no results, 7 permission, 8 session expired, 9 validation, 10 success. **State 8 does not apply anywhere**: no accounts.

| ID | Screen | FRs | States |
|---|---|---|---|
| S-01 | Library | FR-05, 06, 07, 18, 24, 27 | 1, 2, 3, 4, 6, 10 |
| S-02 | Save sheet | FR-01, 03, 04, 24, 25 | 2, 3, 4, 9, 10 |
| S-03 | Clip | FR-05, 07…12, 18, 22, 23, 24, 25 | 2, 3, 4, 5, 10 |
| S-04 | Transcript | FR-13, 14 | 2, 3, 6, 10 |
| S-05 | Video quality sheet | FR-08 | 2 |
| S-06 | Downloads | FR-10, 19 | 1, 3, 4, 5, 7, 10 |
| S-07 | (gone: there is no player in the app; files open in the phone's player) | – | – |
| S-08 | Search | FR-17 | 1, 2, 6 |
| S-09 | Settings | FR-19, 20, 26 | 2, 3, 4, 9, 10 |
| S-10 | First run | FR-21 | – |
| S-11 | Share sheet | FR-16 | 3, 10 |
| S-12 | Text help sheet | FR-12, 22 | 2, 3, 4, 9, 10 |
| S-13 | Add a link sheet | FR-02 | 9, 10 |
| S-14 | Storage | FR-23 | 1, 2, 3, 10 |

## 3. Flows

### F-01 Save from the share menu
```mermaid
flowchart TD
  A[Share in Facebook or YouTube] --> B[Pick ClipTiffin] --> C{Link found?}
  C -- no link --> E1[Sheet: No link in that share]
  C -- other site --> E2[Sheet: Only YouTube and Facebook for now]
  C -- channel, page, playlist --> E3[Sheet: That's a page, not a video]
  C -- yes --> D{In the library?}
  D -- yes --> G[Move to top. Sheet: Already saved]
  D -- deleted a moment ago --> F2[Bring it back with its files. Sheet: Saved]
  D -- no --> F[Insert clip. Sheet: Saved]
  F --> H[Fetch details in background; the sheet fills in]
  F -- Rename or Add a name --> N[Edit in place, Save name]
  F --> K[Closes after about 4 s, a tap outside, or Done: back to the other app]
  G --> K
  F2 --> K
  F -- Open --> S3[S-03 Clip]
```
- The sheet says "Saved" only after the database has the link. If saving fails: "Couldn't save this link".
- Words shared with the link are shown as the title until the real one arrives.
- Offline: the same path. Nothing is downloaded here; that happens later, from S-01 or S-03.
- "Save copied link" and S-13 lead to the same sheet.

### F-02 Get details and resolve a Facebook share link
```mermaid
flowchart TD
  A[Clip without full details] --> B{Online?}
  B -- no --> W[Wait for network]
  B -- yes --> R{Share link?}
  R -- yes --> C[Follow redirects, Facebook hosts only]
  C -- video found, already in library --> F[Merge into the older clip]
  C -- video found --> D
  C -- real sign-in page --> H[LOGIN_REQUIRED. Still opens in Facebook. Check again]
  C -- anything else --> L[Try again later, up to 3 times]
  R -- no --> D{YouTube?}
  D -- yes --> O[Title and picture from YouTube's oEmbed] --> E
  D -- no --> E[Length, sizes and the rest from the engine]
  E -- failed --> L
```
Failed details are tried again when the app opens online, when the library is pulled down, after an engine update, and from "Try details again" or "Check again" on S-03.

### F-03 Download video or audio
```mermaid
flowchart TD
  A[Tap Video or Audio] --> Q{First video for this site?}
  Q -- yes --> S5[S-05: choose quality, Use this every time] --> C
  Q -- no --> C[Job queued. Waiting shows within 100 ms]
  C --> P{Notifications asked before?}
  P -- no --> P1[Ask once; the download goes on either way]
  C --> D{Network allowed?}
  D -- no --> D1[Waiting for Wi-Fi, with Use mobile data for this item]
  D -- yes --> F{Enough space?}
  F -- no --> X1[STORAGE_FULL: Free up space]
  F -- yes --> E[Engine ready and fresh] --> G[Download with progress]
  G -- connection drops --> G1[Wait 30, 60, 120 s; others go on; continue where it stopped] --> G
  G -- site changed --> G2[Update engine, one more try] --> G
  G2 -- still broken --> X3[EXTRACTOR_OUTDATED: under Next, waiting for an update]
  X3 -- new engine installed, or Check now finds one --> C
  G -- refused --> X2[Needs you: reason and what still works]
  G -- done --> H[File in the gallery, compartment turns yellow]
```
A job that waits for an engine update is stored as `FAILED` with `EXTRACTOR_OUTDATED`. S-06 shows it under **Next** as "Video, waiting for an update" with **Check now**, never under Needs you. It is queued again by itself as soon as a new engine is installed.

### F-04 Get the text
```mermaid
flowchart TD
  A[Tap Text] --> B[Finding text: captions, on any network]
  B -- found --> R[Clean up and store. Text ready]
  B -- none --> L{Over 20 minutes?}
  L -- yes --> P
  L -- no --> D{Groq set up and agreed?}
  D -- no --> E[S-12 step A: what it is]
  E -- Not now --> Z[Nothing happens]
  E -- Paste the text myself --> P
  E -- Set up Groq --> E2[Step B: Open Groq, copy the code, Paste, code is checked] --> E3[Agree and get text] --> N
  D -- yes --> N{Network allowed for sound?}
  N -- no --> N1[Waiting for Wi-Fi] --> N
  N -- yes --> G[Send the sound as audio.m4a, delete the temporary file]
  G -- text --> R
  G -- limit reached --> X1[SERVICE_LIMIT: try again after a time]
  G -- code refused --> X2[SERVICE_KEY_REJECTED: Check code]
  G -- no speech --> N2[NO_SPEECH: Paste text]
  P[Add text: paste, or pick a file] --> R
```
- Consent is given by tapping **Agree and get text**, and by nothing else in this flow. From Settings the button says **Agree and turn on**.
- Before that tap only the code itself is sent, to check it, after **Paste**.
- Leaving at step B is fine: the Text compartment says "Finish setup" and opens step B again, also after a restart.

### F-05 Watch and finish
- **From S-01:** tap the picture: the stored copy opens in the phone's player, otherwise YouTube or Facebook opens.
- **From S-03:** the main button is Play when a copy is stored, with "Watch in {site}" below it; otherwise "Watch in {site}".
- Opening makes the clip Watching. It then sits in the **Continue** row at the top of Not watched.
- Coming back after 20 s or more: the **Finished card** names the clip. **Watched** → Watched, with Undo. **Not yet** → stays Watching. It waits up to 7 days and survives a restart.
- No app can play the file → a message that names VLC. File gone → "This file is gone", **Get it again**.
- Nothing can open the link → offer Copy link.

### F-06 Share out
S-01, S-03, S-04 or a notification → S-11 → choose Link (default), Video, Audio or Text → choose WhatsApp, Facebook, Copy or More.
- Sizes are shown for files. Over 100 MB a hint says WhatsApp may refuse the video. That limit is a placeholder until TC-LIVE-3.
- A kind that isn't stored: "Get video, then share" → sheet closes → download → "Video ready", **Share**.
- App missing at the last moment → system menu.

### F-07 Delete and remove
- **Delete clip, no stored files:** it leaves the list at once, "Clip deleted", Undo for 10 s.
- **Delete clip with stored files:** ask first: "Its files are removed too, also from your gallery. That frees 188 MB." → **Delete clip** → Undo for 10 s. Deleting a clip always deletes its files; there is no other option.
- **Remove one file** (S-03, S-14): gone at once, Undo for 10 s; the clip stays. A Protected one asks first.
- A file deleted in the gallery: the compartment becomes empty when next looked at.

### F-08 Find by words
S-01 search → two or more characters → results after 200 ms, each saying where it was found → tap → S-04 at the matching line, or S-03.

### F-09 Clean up storage
S-09 or "Free up space" → S-14 → remove one file, or **Remove files from watched clips** → confirm count and size → removed, links stay.
- Switching on "Remove files 7 days after watching" asks what to do with files that already qualify: **Remove them too** or **Only from now on**.
- After the first downloaded clip becomes Watched, S-01 offers that switch once.
- Protected files are always skipped.

### F-10 Several clips
S-01 → long press a row → tap more → Get video, Get audio, Watched, Delete, or More. Get video uses the quality in Settings (720p and Better if none was chosen) and never asks. One message says how many were added and how many were already here. Watched and Delete have Undo for the whole group.

### F-11 Move the library
- **Export:** S-09 → Export library → choose where to save → "84 clips exported".
- **Import:** S-09 → Import library → choose a file → how many were added, updated and skipped → pictures fill in when online. A bad file changes nothing.
- From the preview app to the release app: export in one, import in the other. They sit side by side.

### F-12 Delete everything
S-09 → Delete everything → offer to export first → type DELETE → downloads stop, gallery files go, all app storage is cleared, the app closes. If gallery files remain, the app says how many and offers **Try again** or **Delete the rest**.

## 4. Navigation
Three destinations: Library, Downloads, Settings, in a bar, or a rail in landscape. S-03, S-04, S-08 and S-14 are pushed on top, without the bar. Sheets close on back. Tab, scroll position, filters, search text, selection and an open sheet survive rotation and process death (`SavedStateHandle`).

## 5. Edge cases
| Case | Behaviour |
|---|---|
| Same link shared twice in a second | One clip |
| Two shares at once | Both saved |
| Link shared again just after deleting the clip | The clip comes back with its files |
| Phone restarts mid-download | Continues when the queue next runs |
| App killed again and again by the same download | After 5 times it fails and the next one runs |
| Text asked for while a video waits for Wi-Fi | Captions run at once |
| Wi-Fi drops during a download with Wi-Fi only on | The download pauses and continues on Wi-Fi |
| Site changed; five downloads failed | All five wait under Next and start again by themselves after an engine update |
| An engine update is broken | The earlier engine comes back by itself |
| Hotel or café sign-in page instead of Facebook | Not taken for "sign-in needed"; tried again later |
| Reinstall or new phone | Import the exported file. Old gallery files stay but are no longer linked |
| Live video | "This is live right now. You can download it after it ends." |
| Very long title, emoji, right-to-left text | Shown fully on S-03; file name shortened safely |
| Post deleted by its author | Stored copies keep working |
| Delete a clip while it downloads | The job is cancelled first |
| Clean-up is due while a file is playing or was just shared | Skipped until the next day |
| Share a watched clip into the app again | Moves to the top, stays Watched; "Watch again" |
| Clock or time zone changes | Dates in local time; order unaffected by zone; clean-up never acts on a future date |

## 6. Analytics
None. The app collects nothing.
