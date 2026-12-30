# What only you can check

For a real phone, 64-bit, Android 10 or later. Each block takes about 10 minutes of your time; some run on by themselves. Do them in any order, but block 1 first. Tick a line when it was right. If something is wrong, write one sentence under it and carry on.

**Never write a private link, a title or the Groq code into this file:** the repository is public.

## 1. Install (once)
- [ ] GitHub → Actions → **Preview APK** → Run workflow on `main`. Download the zip on the phone and install it (release plan §4 and §5).
- [ ] The app is called "ClipTiffin Preview". Settings, at the bottom, shows a version.
- [ ] GitHub → Settings: `main` is protected (pull request, `check`, `release-build`, `device`), Dependabot security updates and secret scanning are on.

## 2. Save links
- [ ] Share three videos from the YouTube app and three from Facebook to ClipTiffin. "Saved" comes at once, also when the app wasn't open.
- [ ] Count the taps from the video to "Saved" in both apps: YouTube ___, Facebook ___.
- [ ] The steps shown at the first start match what the two apps show.
- [ ] Titles, pictures and lengths appear within seconds.
- [ ] Five Facebook links made with **Share → Copy link**: how many get a title? ___ of 5.

## 3. Download
- [ ] Get a YouTube video, a Facebook reel and an audio file. Turn the screen off meanwhile.
- [ ] During a download the lock screen shows no title.
- [ ] Switch Wi-Fi off in the middle of a download, wait a minute, switch it on: it goes on by itself.
- [ ] All three play from the phone's gallery or music app.

## 4. Play
- [ ] Tap **Play** on a video and on an audio file: Android asks for the app. Choose VLC, then **Always**.
- [ ] Come back to ClipTiffin: it asks whether you have finished watching.
- [ ] Play a long video in VLC, go back, remove its file in ClipTiffin: nothing crashes.
- [ ] Drag the back gesture slowly on a clip page: the picture follows your finger into its row, the page fades away before the list comes, and a quick swipe is over at once.

## 5. Share
- [ ] Send a link, a video and a text from ClipTiffin to WhatsApp and to Facebook. They arrive and open.
- [ ] Send bigger and bigger videos to WhatsApp. It refuses from about ___ MB. (The app warns at 100 MB, a guess until you know.)

## 6. Text
- [ ] Get the text of five clips with captions and five without. Every one with speech gets a text.
- [ ] What is left of the free allowance on Groq's page afterwards: ___.
- [ ] Both Groq pages open from the setup sheet. Its words about your sound match Groq's data terms.
- [ ] Tap a line of a YouTube clip's text: YouTube opens at that second.
- [ ] Select and copy a few Bangla words.

On a computer, one clip in each language you use: `python3 scripts/groq_try.py sound.m4a`, for Bangla with `--language bn`.
- [ ] Quality, by language: ___

## 7. With your eyes closed
Switch on TalkBack.
- [ ] Share a link to ClipTiffin and hear that it was saved.
- [ ] Get a text, read a line of it, open YouTube from there.
- [ ] Share a clip.

## 8. Speed
Best with many clips.
- [ ] Close the app completely and open it: the library is there within about 1½ seconds.
- [ ] Scroll the library quickly, also during a download: smooth.
- [ ] Search: results come while you type.

## 9. Settings
- [ ] Settings → Download engine → **Check now** gives an answer.
- [ ] Choose the theme your phone doesn't use, close the app, open it: no flash of the other one.
- [ ] Protect one downloaded clip, mark two as watched, switch on **Remove files 7 days after watching**. A week later: the protected one is there, the other two files are gone, all three links are still in the library. Date you switched it on: ___

## 10. The big try (an evening, mostly waiting)
- [ ] Ten public YouTube and ten public Facebook links: video for some, audio for others, one Short, one long video. Worked: YouTube ___ of 10, Facebook ___ of 10. Nine of ten each is the goal.

## 11. Last
- [ ] Export the library to Downloads. Then **Delete everything**. The gallery has nothing from ClipTiffin except what an earlier installation made. Import the file: the library is back.
- [ ] Decide whether you want a real release. If yes: release plan §7. After it, move the library from the preview app to the real one (release plan §6).
