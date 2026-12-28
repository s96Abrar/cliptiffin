# Licences

Version: 0.2   Last updated: 2026-12-28. Practical reading, not legal advice.

## The app: GPL-3.0
The download library, `youtubedl-android`, is GPL-3.0, so an app that contains it must be GPL-3.0 when it is **given to anyone else**.

| What you do | What the licence asks |
|---|---|
| Use it only yourself | Nothing. The source may stay private |
| Give the APK to a friend, or publish it | Offer them the matching source under GPL-3.0, with its notices |
| Share videos, links or text *made with* the app | Nothing. The licence covers the app, not its output |

`LICENSE` is in place from the first commit, so sharing later needs no relicensing.

**Public or private repository?** Public is recommended: GitHub's standard build machines, which will run the emulator, are free for public repositories; private ones get a limited allowance. Nothing secret is in the repository either way. The trade-off is that a public downloader project can receive a takedown request. Private is fine if you prefer it; tests then use up the allowance.

## What ships inside the app
| Part | Licence | Works with GPL-3.0 |
|---|---|---|
| youtubedl-android 0.18.1 | GPL-3.0 | Yes, and sets the app's licence |
| yt-dlp (script release) | Unlicense; contains meriyah (ISC) and astring (MIT) | Yes |
| QuickJS | MIT | Yes |
| Python 3.12 and its libraries (OpenSSL 3, SQLite, readline, zlib and others) | PSF, Apache-2.0, public domain, GPL-3.0, permissive | Yes |
| AndroidX, Compose, Room, WorkManager, Media3 | Apache-2.0 | Yes |
| Kotlin, coroutines, serialization, OkHttp, Coil | Apache-2.0 | Yes |
| Jackson, Commons IO, Commons Compress (used by youtubedl-android) | Apache-2.0 | Yes |
| Schibsted Grotesk font | SIL OFL 1.1 | Yes, bundled with its licence file |

Checked in each project's licence file or package data, except the individual libraries inside the Python bundle, which IP-24 must list one by one.

## Test tools only, never shipped
JUnit 4 (EPL-1.0), Robolectric (MIT), Roborazzi, Turbine, Truth (Apache-2.0). EPL-1.0 and GPL don't mix in one program, so JUnit must stay a test dependency.

## Online services
| Service | Cost | Notes |
|---|---|---|
| Groq | Free allowance, your own key | Its terms apply to you. Read what it does with uploaded sound before agreeing |
| GitHub | Free for public repositories | |

## Content
A software licence gives no rights to other people's videos. YouTube's and Facebook's terms restrict downloading, and sending someone a *file* is distributing a copy, while sending a *link* is not. The app therefore puts Link first when sharing.
