# Market analysis: ClipTiffin

Version: 0.2   Status: In review   Last updated: 2026-12-28

## How to read the evidence

| Mark | Meaning |
|---|---|
| **A** | Read directly in this research (project README, source code or official docs) |
| **B** | Search-result summary only. Google Play and app websites were blocked from the research environment, so the listing itself was not opened |
| – | Not mentioned in what was read. This does **not** prove the feature is missing |

No install counts or ratings are quoted, because none could be checked.

## 1. Answer first

No single app found does your whole flow: *share a Facebook or YouTube link in → keep it as a watch-later library → get the video, audio or transcript → share it out again*. The market splits into three groups that each do one third of it.

| Group | Does well | Leaves out |
|---|---|---|
| Downloaders (YTDLnis, Seal) | Video, audio, formats, queues | Watch-later library, readable transcripts |
| Reel organisers (ReelSave, Reel Organizer, Ordo, Reel Cache, Reel Library) | Share in, collections | Mostly keep links or summaries; full transcripts not mentioned |
| Transcript apps (Transcribe Studio, FB Transcript, Reel Transcribe) | Text out | Library of clips, video download |

**The gap is the combination, not any single feature.** YTDLnis is a better pure downloader than v1 will be, and v1 should not try to beat it on formats.

## 2. Closest apps

| App | What it is | Evidence |
|---|---|---|
| [YTDLnis](https://github.com/deniscerri/ytdlnis) | Open-source yt-dlp downloader, very active (last commit 2026-12-27, v1.9.2) | A |
| [Seal](https://github.com/JunkFood02/Seal) | Open-source yt-dlp downloader with a clean Material design; v2 is in alpha | A |
| [Transcribe Studio](https://github.com/sandilyapoorv/transcribe-studio) | Student project: YouTube link or local file → `.txt`, on the phone | A |
| [Reel Transcribe](https://github.com/ffelixq/reel-trasncribe) | Share a link → transcript, through a paid cloud API | A |
| [FB Transcript](https://play.google.com/store/apps/details?id=com.facebooktotranscript.app&hl=en) | Facebook video → text, using a service | B |
| [ReelSave](https://getreelsave.com/en/) | Saves reels by share sheet; pulls out recipes, places, key points | B |
| [Reel Organizer](https://play.google.com/store/apps/details?id=com.maheshgnayak.reelorganizer&hl=en-US) | Saved links with notes; Instagram, YouTube, TikTok, Facebook | B |
| [Reelpin](https://play.google.com/store/apps/details?id=com.chetanjain.reelpin) | Shared links → summaries, facts, action items | B |
| [Ordo](https://www.producthunt.com/products/ordo) | AI sorting of saved reels; links only | B |

## 3. Feature comparison

✓ stated · – not mentioned · ✗ stated as not done

| Feature | YTDLnis | Seal | Transcribe Studio | Reel Transcribe | ReelSave | Reel Organizer | Reelpin | **ClipTiffin v1** |
|---|---|---|---|---|---|---|---|---|
| Share a link into the app | ✓ | – | ✓ | ✓ | ✓ | – | ✓ | **✓** |
| Facebook | ✓ via yt-dlp | ✓ via yt-dlp | – | ✓ | – | ✓ | – | **✓** |
| YouTube | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | – | **✓** |
| Watch-later library | – | – | – | – | ✓ | ✓ | – | **✓** |
| Not watched / watching / watched | – | – | – | – | – | – | – | **✓** |
| Open in the original app | – | – | – | – | – | – | – | **✓** |
| Download video | ✓ | ✓ | ✗ | – | – | – | – | **✓** |
| Download audio | ✓ | ✓ | ✗ | – | – | – | – | **✓** |
| Readable transcript | Embeds subtitles | Embeds subtitles | ✓ | ✓ | – | – | Summary | **✓** |
| Transcript when there are no captions | – | – | ✓ on phone | ✓ paid service | – | – | – | **✓ free service, own key** |
| Search inside transcripts | – | – | ✓ one at a time | – | – | – | – | **✓ whole library** |
| Works without an account or server | ✓ | ✓ | ✓ | ✗ | – | – | – | **✓** |
| Automatic clean-up of watched files | – | – | – | – | – | – | – | **✓** |
| Collections | – | – | – | – | ✓ | – | – | v1.1 |
| Notes | – | – | – | – | – | ✓ | – | v1.1 |
| Schedule, playlists, cutting, SponsorBlock | ✓ | Playlists | ✗ | – | – | – | – | Not planned / later |

## 4. Nice-to-have features worth taking

Sorted by value for *your* flow against the effort to build.

| Feature | Seen in | Verdict | Why |
|---|---|---|---|
| Save without opening the app | YTDLnis, ReelSave | **v1** | The sharing moment decides whether the app gets used |
| Update the download engine inside the app | YTDLnis, Seal | **v1** | Sites change often; without this, downloads die within weeks |
| Duplicate detection | YTDLnis | **v1** | The same reel gets shared twice |
| Pause, resume, retry | YTDLnis | **v1** (cancel, resume, retry) | Mobile networks drop |
| Reminders ("watch tonight") | none found | **v1.1** | Turns a pile of saved clips into something you watch |
| Collections | ReelSave | **v1.1** | Useful once the library passes about 50 clips |
| Notes | Reel Organizer | **v1.1** | Cheap to add |
| Backup and restore | YTDLnis | **v1.1** | There is no cloud account, so a lost phone loses the library |
| Instagram, TikTok | most | **v1.2** | The engine already supports them; each site needs its own testing |
| Summary, recipe or place extraction | Reelpin, ReelSave | **Later** | Needs a paid AI API or a large on-device model |
| Sign-in for private posts | YTDLnis | **Later** | Means storing login cookies: a real security burden |
| Schedules, cutting, SponsorBlock | YTDLnis | **No** | Power-downloader territory, already served well |

## 5. Constraints found in the market

**Google Play is not a realistic home for this app.** Google removed FrostWire twice, citing YouTube terms ([TorrentFreak](https://torrentfreak.com/google-removes-frostwire-bittorrent-app-from-play-store-150408/)), and thirty music and video download apps were removed after industry requests ([TorrentFreak](https://torrentfreak.com/riaa-ramps-up-efforts-to-remove-music-download-apps-from-google-play-230929/)). The Play policy text itself could not be opened here; read it before any store decision. YTDLnis and Seal are distributed through GitHub and F-Droid.

**Installing outside Play is changing.** Official [developer verification](https://developer.android.com/developer-verification) timeline:

- Since 30 Sept 2026 it applies to participating *stores* in Brazil, Indonesia, Singapore and Thailand.
- Directly sideloaded APKs are ["not yet"](https://developer.android.com/developer-verification/guides/faq) covered. Global expansion is listed as "2027 and beyond".
- A free [limited distribution account](https://developer.android.com/developer-verification/guides/limited-distribution) covers up to 50 authorised devices with no government ID. Installing by ADB is unaffected.

**Terms of service.** YouTube and Facebook restrict downloading outside the features they offer, and most clips are someone else's copyright. The app is designed for personal use, and the first-run screen says so.

**Sites fight downloaders.** yt-dlp has needed a [JavaScript runtime for YouTube](https://github.com/yt-dlp/yt-dlp/issues/14404) since November 2025. Expect breakage; the design treats it as normal (TRD §8).

## 6. Transcript services compared (2026-12-28)

Question: can an online platform replace on-device speech recognition, for free? **Yes.**

| Option | Free allowance | Needs | Facebook | Verdict |
|---|---|---|---|---|
| The video's own captions, through the download engine | No limit | Nothing | Only if the post has captions; the reel tested had none | **First choice.** Tested on a real YouTube video |
| [Groq](https://luciqa.com/blog/groq-free-tier-rate-limits/) speech to text (Whisper large) | About 30 min of audio an hour, 2 h a day (B) | Free key; the app sends the sound | Yes, any sound file | **Second choice** |
| [Supadata](https://supadata.ai/pricing) | 100 credits a month; about 2 per minute without captions (B) | Free key; sends only the link | Yes (B); its [Python client](https://github.com/supadata-ai/py) doesn't list Facebook | v1.1 alternative: simplest, but only about 50 minutes a month |
| Free transcript websites | Varies | Copying by hand | Several | Supported through **paste or import**. Automating them would break without warning and usually breaks their terms |

Allowances marked B come from search summaries that disagreed with each other; the newest and lowest figures are used. Confirm them in your own account. Checked in Groq's [official client](https://github.com/groq/groq-python): the address, accepted `m4a` and `mp4` files, and the language list, which includes Bangla, Hindi, Urdu and Arabic.
