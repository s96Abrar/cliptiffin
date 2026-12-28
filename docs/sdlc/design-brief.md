# UI/UX design brief: ClipTiffin v1

Version: 0.2   Status: In review   Owner: Project owner   Last updated: 2026-12-28
Depends on: PRD 0.2, App flow 0.2   Changelog: 0.2 new name; online transcripts replace on-device speech; watching status; storage cleanup; emulator testing · 0.1 first version
Visual reference: [mockups.html](../design/mockups.html) · [mockups.png](../design/mockups.png)

## 1. Objective
One hand, often on the move, usually mid-scroll in another app. Success feels like putting something in a pocket: instant, and certain it will be there.

## 2. Guidelines
Android 10+, Material 3 with Compose, edge to edge. WCAG 2.2 AA. Where a mockup and this text disagree, **this text wins**.

Deviation from Material: a fixed brand palette by default rather than wallpaper colours, because yellow *means* something here (stored). Wallpaper colours are an option in Settings; the slots stay yellow.

## 3. Principles
1. **Saving is finished before you look.** Confirm; don't ask. Not a form with a Save button.
2. **Show what I have.** Three slots, everywhere. Not a "download status" screen to go and check.
3. **One main action per screen.** Watching comes before downloading.
4. **Say what still works.** Every failure names what you can still do. Never just "Something went wrong".

## 4. The signature: three slots
Every clip has the same three slots in the same order: **video, audio, text**.

| State | Look | TalkBack |
|---|---|---|
| Not kept | Dashed `outline` border, no fill | "Video, not kept" |
| Queued | Solid border, clock badge | "Video, waiting" |
| Working | Solid border, yellow fill rising with progress | "Video, 62 percent" |
| Kept | Yellow fill, solid `action` border | "Video, on this phone" |
| Failed | `error` border, exclamation badge | "Video, failed" |

Small slots on S-01 are status only, not buttons; the whole row is one target. Large slots on S-03 are buttons. Shape, border and icon carry the state; colour never does alone.

## 5. Tokens
Contrast measured on 2026-12-28.

| Role (M3 slot) | Light | Dark | Contrast |
|---|---|---|---|
| background | `#F4F5F7` | `#101216` | |
| surface (surfaceContainerLowest / Low) | `#FFFFFF` | `#191C22` | |
| surface-2 (surfaceContainerHigh) | `#E8EAEE` | `#262A33` | |
| ink (onSurface) | `#17191E` | `#ECEEF2` | 16.1 / 16.1 on background |
| ink-2 (onSurfaceVariant) | `#545A65` | `#A9B0BC` | 5.8 / 6.6 at worst, on surface-2 |
| line (outlineVariant) | `#CDD1D9` | `#333843` | decoration only |
| control border (outline) | `#757B87` | `#8B93A1` | 3.9 / 5.5 at worst |
| tag (primaryContainer) | `#FFC83D` | `#FFC83D` | |
| on tag (onPrimaryContainer) | `#2A1F00` | `#2A1F00` | 10.5 |
| action (primary) | `#6E5000` | `#FFC83D` | 6.9 / 11.0 at worst |
| error | `#B3261E` | `#FFB4AB` | 5.4 / 8.2 at worst |
| error container | `#FBE4E1` | `#4A1F1B` | |

**Yellow on the light background is only 1.4:1.** So yellow is always a fill *behind* dark content, never text, a line or an icon in the light theme.

| Type | Size / line | Weight | M3 style |
|---|---|---|---|
| Screen title | 28 / 34 | 700 | headlineMedium |
| Clip title, large | 22 / 28 | 700 | titleLarge |
| Sheet title | 20 / 26 | 700 | titleLarge at 20 sp |
| Row title | 16 / 21 | 600 | titleMedium |
| Transcript | 16 / 24 | 400 | bodyLarge |
| Body | 14 / 20 | 400 | bodyMedium |
| Supporting | 13 / 18 | 400 | bodySmall |

Font: **Schibsted Grotesk** (SIL Open Font Licence), bundled, not downloaded. Scripts it lacks, such as Bangla and Arabic, use the system's Noto fonts; line heights are minimums so tall scripts are not clipped. Times use tabular figures.

- Spacing: 4 dp grid; screen edge 16, sheet edge 20.
- Corners: small slot 8, thumbnail 12, large slot 16, player 20, sheet 28, buttons fully round.
- Depth by surface tone; no shadows.
- Motion: slot fill follows progress; when finished, one 300 ms settle. Sheet and screen changes use Material defaults. With animations turned off, everything is instant.
- Haptics: a light confirm when a clip is saved and when a slot fills on screen.

## 6. Words
Plain, short, present tense. Buttons say what happens: "Free up space", not "OK". Don't use: extract, engine, job, queue, ASR, subtitles. Say: get, Downloads, text or transcript. The exception is Settings → Download engine.

### Error messages (`ErrorCode` → strings)
| Code | Title | Body | Action |
|---|---|---|---|
| NO_LINK | No link in that share | Share a video from YouTube or Facebook | Close |
| UNSUPPORTED_SITE | Only YouTube and Facebook for now | This link is from another site | Close |
| NOT_A_VIDEO | That's a page, not a video | Open the video, then share it | Close |
| OFFLINE | You're offline | This continues when you're connected | Try now |
| LOGIN_REQUIRED | {Site} wants a sign-in for this one | ClipTiffin can't copy posts that need an account. Your saved link still opens in {Site} | Watch in {Site} |
| PRIVATE_OR_REMOVED | This video isn't available | It's private or was taken down | Watch in {Site} |
| AGE_RESTRICTED | {Site} limits this by age | It needs a sign-in, so it can't be copied | Watch in {Site} |
| GEO_BLOCKED | Not available in your country | {Site} blocks this video where you are | Watch in {Site} |
| BOT_CHECK | YouTube is checking for robots | This usually passes. Try again in an hour | Try again |
| RATE_LIMITED | Too many requests | {Site} asked us to slow down. Try again later | Try again |
| LIVE_NOT_SUPPORTED | This is live | Try again after it ends | Watch in {Site} |
| FORMAT_UNAVAILABLE | That quality isn't available | Choose another one | Choose quality |
| EXTRACTOR_OUTDATED | {Site} changed something | ClipTiffin needs an update for this site. We checked and there isn't one yet | Try again |
| STORAGE_FULL | Not enough space | Needs {size} | Free up space |
| MERGE_FAILED | Couldn't put the video together | Try a lower quality | Choose quality |
| SERVICE_KEY_NEEDED | No captions on this one | A free service can write it down, or you can paste the text | Set up, Paste text |
| SERVICE_KEY_REJECTED | The key wasn't accepted | It may have been removed or mistyped | Check key |
| SERVICE_LIMIT | Free limit reached | Try again at {time}, or paste the text | Try again |
| TOO_LONG | Too long for the free service | It takes clips up to 20 minutes. You can paste the text instead | Paste text |
| BAD_FILE | Couldn't read that file | Use a .txt, .srt or .vtt file up to 2 MB | Choose another |
| NO_SPEECH | No speech found | There may only be music | Close |
| TRANSCRIBE_FAILED | Couldn't write this one down | Close other apps and try again | Try again |
| CANCELLED | Cancelled | – | Try again |
| UNKNOWN | That didn't work | {Site} gave an answer we don't recognise | Try again, Copy details |

`NEVER` errors never show a retry.

## 7. Screens and their states

**S-01 Library.** Title and Add (+); search; Not watched / Watching / Watched / All, with a Filter icon; list. Row: thumbnail 96×120, title (2 lines), site and author, when saved, slots, and a thin progress line on the thumbnail while Watching. Swipe right marks watched, swipe left deletes; both also sit in the row's long-press menu.
- *Empty, first use:* "Nothing saved yet", "In Facebook or YouTube, tap Share and pick ClipTiffin", button **Paste a link**.
- *Empty, all watched:* "All caught up", button **See watched**.
- *Empty by filter:* "No clips match", button **Clear filters**.
- *Loading:* three grey rows, only if over 300 ms.
- *Offline:* nothing changes; new clips show their link and "Details when online".
- *Success:* "Marked as watched", **Undo**.

**S-02 Save sheet.** Small and quick: thumbnail, "Saved" or "Already saved", title, status. **Open** and **Done**. No download buttons. Closes after 4 s, but stays while touched, when TalkBack is on, or when there is an error.
- *Already watched:* "Already saved, watched" with **Watch again**.
- *Offline:* a line under the title: "Details will fill in when you're online".
- *Rejected:* title and body from §6, only **Close**.

**S-03 Clip.** Thumbnail (tap plays if stored), title in full, site and author, **Watch in {Site}**, "On this phone" with three large slots, then status as three choices: **Not watched / Watching / Watched**. Menu: Copy link, Add or replace text, Remove video, Remove audio, Remove text, Delete clip.
- *Slot tap:* Video opens S-05 when not kept, S-07 when kept. Audio starts at once, or plays. Text starts at once, or opens S-04. Working opens a small menu with Cancel.
- *Error:* a panel under the title with §6 text. Slots that can't work are hidden for `NEVER` errors.
- *Slow:* after 20 s without progress: "Still working. {Site} is slow right now".

**S-04 Transcript.** Title, language and where the text came from; lines with times; bar with **Copy all** and **Share**. Menu: Hide times, Save as .txt, Save as .srt, Replace text. Long press selects. Search highlights matches with next and previous.
- *From the service:* note at the top: "Written down by a service. Expect some mistakes". *Imported:* "Added by you".
- *No match:* "No '{word}' in this transcript".

**S-05 Video quality.** YouTube: Best (1080p), 720p, 480p, Data saver. Facebook: Better, Smaller. Size shown when known. "Remember this" switch. Button **Get video**.

**S-06 Downloads.** Groups: Now, Next, Needs you, Done today. Empty groups are hidden.
- *Empty:* "No downloads yet", "Open a clip and tap Video, Audio or Text".
- *Waiting for Wi-Fi:* **Use mobile data** for this item.
- *Notifications refused:* one dismissible line: "Turn on notifications to see progress outside the app", **Settings**.

**S-07 Player.** Full screen, controls fade after 3 s, back 10 s, forward 10 s, speed 0.75–2×. Text button opens S-04 at the current line. Broken or missing file: "This file is gone", **Get it again**.

**S-08 Search.** Keyboard opens at once. Before typing: the last five searches. *No results:* "Nothing for '{word}'", "Only clips with text can be searched by what was said".

**S-09 Settings.** Downloads (quality, Wi-Fi only, show in gallery) · Text (language, transcript key) · Look (theme, wallpaper colours) · Storage (opens S-14) · Download engine (version, last checked, Check now) · About (licences, source, personal-use note) · Delete everything (type DELETE to confirm).

**S-10 First run.** As drawn. **Start**, and **Paste a link instead**.

**S-11 Share out.** Link / Video / Audio / Text, then WhatsApp, Facebook, Copy, More. Uses the real icons of installed apps. One line explains what the other person receives. Transcript text goes to WhatsApp; Facebook is offered for links and files only.

**S-12 Transcript service.** Title "No captions on this one". "Groq can write it down for free. It receives the sound of this clip, nothing else about you. You need a free key from their site." Steps with **Open Groq**, a key field with Paste, **Save and get text**; below, **Paste text or pick a file**. The key is checked on Save; an error sits under the field. Once set, shown in Settings as dots with Replace and Remove.

**S-14 Storage.** Total used, split into video and audio. Switch: "Remove files 7 days after watching". Button **Remove files from watched clips** with count and size. List, largest first: thumbnail, title, size, status, **Keep** pin and Remove.
- *Empty:* "Nothing downloaded", "Links take almost no space".
- *Success:* "Freed 212 MB. Your links are still here".

**S-13 Add link.** One field with **Paste**, button **Save**. Checked on Save. Error sits under the field and the text stays.

## 8. Accessibility
Targets ≥ 48 dp. Each library row is one TalkBack item with custom actions for the swipes. Screen titles are headings. Progress is announced at start, each 25 % and end. At 200 % text, three large slots stack vertically and rows grow. Right-to-left mirrors the layout but not the player's controls.

## 9. Design recheck
Skills used: [android-mobile-frontend-design](https://github.com/krutikJain/android-agent-skills/blob/main/skills/android-mobile-frontend-design/SKILL.md), [android-ux](https://github.com/rcosteira79/android-skills/blob/main/plugins/android-skills/skills/android-ux/SKILL.md) (Material audit), and `ui-states-audit` from your repository in design mode.

| Found in the first draft | Rule broken | Changed to |
|---|---|---|
| "Add link" button floated over the last clip's slots | Nothing obscured; one dominant element | A + beside the title; sharing is the main way in |
| Yellow tab underline at 1.4:1 | 3:1 for interface parts | Dark underline and bold label |
| Kept slots had no border in light theme | State must not rest on colour | Solid dark border against dashed |
| "Not enough space" showed a retry arrow | An error offers a fix that works | **Free up space** |
| Save sheet offered three downloads you said you won't use there (0.2) | One main action | Only confirms; downloads live on the clip |
| Error panel had "Copy details" for a known problem | One clear way forward | Kept for UNKNOWN only |

| Material audit | Score | Note |
|---|---|---|
| Colour, type, shape, surfaces | Pass | Tokens only in code; CI greps for literals |
| Components, navigation | Pass | Three labelled destinations |
| Layout | Partial | Tablets get a 640 dp centred column, not a two-pane layout. Accepted for v1 |
| Motion, theming | Pass on paper | Confirm on a device |
| Accessibility | Pass on paper | TC-A11Y tests confirm |
