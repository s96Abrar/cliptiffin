# App flow: ClipTiffin v1

Version: 0.2   Status: In review   Owner: Project owner   Last updated: 2026-12-28
Depends on: PRD 0.2, TRD 0.2   Changelog: 0.2 new name; online transcripts replace on-device speech; watching status; storage cleanup; emulator testing · 0.1 first version

## 1. Entry points
| Entry | Goes to | Notes |
|---|---|---|
| Launcher, first time | S-10 | Until `firstRunDone` |
| Launcher | S-01 | |
| Share from another app | S-02 over that app | Works before first run; does not mark it done |
| Queue notification | S-06 | Tap; has a Cancel action |
| "Download finished" notification | S-03 for that clip | |

There is no sign-in, so nothing depends on being signed in.

## 2. Screens
State numbers: 1 empty, 2 loading, 3 error, 4 offline, 5 slow, 6 no results, 7 permission, 8 session expired, 9 validation, 10 success. **State 8 is n/a everywhere**: no accounts.

| ID | Screen | FRs | States |
|---|---|---|---|
| S-01 | Library | FR-05, 06, 18, 24 | 1, 2, 4, 6, 10 |
| S-02 | Save sheet | FR-01, 03, 04, 24 | 2, 3, 4, 9, 10 |
| S-03 | Clip | FR-05, 07…12, 18, 22, 24 | 2, 3, 4, 5, 10 |
| S-04 | Transcript | FR-13, 14 | 2, 3, 6, 10 |
| S-05 | Video quality sheet | FR-08 | 3 |
| S-06 | Downloads | FR-10 | 1, 3, 4, 5, 7, 10 |
| S-07 | Player | FR-15 | 2, 3 |
| S-08 | Search | FR-17 | 1, 2, 6 |
| S-09 | Settings | FR-19, 20 | 2, 3, 4, 5, 7, 10 |
| S-10 | First run | FR-21 | – |
| S-11 | Share out sheet | FR-16 | 3, 10 |
| S-12 | Transcript service sheet | FR-12, 22 | 3, 4, 9, 10 |
| S-13 | Add link sheet | FR-02 | 9, 10 |
| S-14 | Storage | FR-23 | 1, 2, 3, 10 |

## 3. Flows

### F-01 Save from the share menu
```mermaid
flowchart TD
  A[Share in Facebook or YouTube] --> B[Pick ClipTiffin] --> C{Link found?}
  C -- no link --> E1[Sheet: No link in that share]
  C -- other site --> E2[Sheet: Only YouTube and Facebook for now]
  C -- channel, page, playlist --> E3[Sheet: That's a page, not a video]
  C -- yes --> D{Saved before?}
  D -- yes --> G[Move to top. Sheet: Already saved]
  D -- no --> F[Insert clip. Sheet: Saved to watch later]
  F --> H[Fetch details in background]
  F --> K[Closes after 4 s, or tap Done: back to the other app]
  G --> K
  F -- Open --> S3[S-03 Clip]
```
Offline: the same path; the sheet adds "Details will fill in when you're online". Nothing is downloaded here; that is done later from S-03.

### F-02 Resolve a Facebook share link
```mermaid
flowchart TD
  A[Clip needs resolving] --> B{Online?}
  B -- no --> W[Wait for network]
  B -- yes --> C[Follow redirects, Facebook hosts only]
  C --> D{Video link found?}
  D -- yes --> E{Already in library?}
  E -- yes --> F[Merge into the older clip]
  E -- no --> G[Update clip, fetch details]
  D -- no --> H[Mark LOGIN_REQUIRED. Clip still opens in Facebook]
```

### F-03 Download video or audio
```mermaid
flowchart TD
  A[Tap Video or Audio] --> B{Notifications allowed?}
  B -- not asked yet --> P[Ask once, continue either way]
  B --> C[Job queued]
  P --> C
  C --> D{Network suits setting?}
  D -- no --> D1[Waiting for Wi-Fi, with Use mobile data]
  D -- yes --> E{Engine fresh?}
  E -- no --> E1[Update engine] --> F
  E -- yes --> F{Enough space?}
  F -- no --> X1[STORAGE_FULL: Free up space]
  F -- yes --> G[Download with progress]
  G -- connection drops --> G1[Retry up to 3 times, resuming] --> G
  G -- site broke --> G2[Update engine, retry once] --> G
  G -- refused --> X2[Failed: reason and what still works]
  G -- done --> H[Publish file, slot turns yellow]
```

### F-04 Get a transcript
```mermaid
flowchart TD
  A[Tap Text] --> B[Look for captions]
  B -- found --> R[Clean up and store. Text ready]
  B -- none --> L{Over 20 minutes?}
  L -- yes --> P
  L -- no --> D{Key added and agreed?}
  D -- no --> E[S-12: what is sent, to whom, add free key]
  E -- Not now --> P[Offer: paste or import]
  E -- Add key --> G
  D -- yes --> G[Send the sound, delete the temporary file]
  G -- text --> R
  G -- limit reached --> X1[SERVICE_LIMIT: try again at a time]
  G -- key refused --> X2[SERVICE_KEY_REJECTED: Check key]
  G -- no speech --> N[NO_SPEECH]
  P --> I[Paste text or pick a file] --> R
```

### F-05 Come back and watch
S-01 → S-03 → **Watch in YouTube / Facebook**, status becomes Watching → on return, "Finished it?" with **Yes, watched** → Watched. Or play the stored copy in S-07; past 90 % it becomes Watched, with Undo. If neither the app nor a browser can open the link, offer Copy link.

### F-09 Clean up storage
S-06 or S-09 → S-14 → remove one file, or **Remove files from watched clips** → confirmation with number and size → removed, links stay. First time a downloaded clip becomes Watched: "Remove files 7 days after you watch them?" **Turn on** / **No thanks**, asked once.

### F-06 Share out
S-03 or S-04 → S-11 → choose Link, Video, Audio or Text → choose an app. Kinds not stored show "Get it first" and start the job. App missing at the last moment → system menu.

### F-07 Delete
Delete clip → it leaves the list → snackbar with Undo (10 s) → afterwards files are removed too. "Remove video" keeps the clip. If the file was already deleted in the gallery, just clear the slot.

### F-08 Find by words
S-01 search → type two or more characters → results after 200 ms → tap → S-03, or S-04 at the matching line.

## 4. Navigation
Bottom bar: Library, Downloads, Settings. S-03, S-04, S-07, S-08 are pushed on top, without the bar. Sheets close on back. Tab, scroll position, filters and search text survive rotation and process death (`SavedStateHandle`).

## 5. Edge cases
| Case | Behaviour |
|---|---|
| Same link shared twice in a second | One clip (unique key) |
| Two shares at once | Both saved |
| Phone restarts mid-download | Resumes when the queue next runs |
| File removed in the gallery | Slot empties when next checked; clip stays |
| Reinstall | Library returns only if Android backup was on; old files stay in the gallery but are no longer linked |
| Live video | "Live now. Try again after it ends" |
| Very long title, emoji, right-to-left text | Shown fully on S-03; file name shortened safely |
| Post deleted by its author | Stored copies keep working |
| Delete a clip while it downloads | Job cancelled first |
| Clean-up is due while a file is playing or just shared | Skipped until the next day |
| Share a watched clip into the app again | Moves to the top, stays Watched; the sheet offers "Watch again" |
| Clock or time zone changes | Dates shown in local time; order unaffected by zone |

## 6. Analytics
None. The app collects nothing.
