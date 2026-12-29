# Licences

Version: 0.4   Last updated: 2026-12-29. Practical reading, not legal advice.
Changelog: 0.4 the list of parts is made from what is really shipped, with every library of the Python bundle · 0.3 certificate list, yt-dlp key, icons and new test tools added; how to hand over the source · 0.2 first complete list

## The app: GPL-3.0
The download library, `youtubedl-android`, is GPL-3.0, so an app that contains it must be GPL-3.0 when it is **given to anyone else**.

| What you do | What the licence asks |
|---|---|
| Use it only yourself | Nothing. The source may stay private |
| Give the APK to anyone else, also a preview build, or publish it | Give them the matching source under GPL-3.0, with its notices. How: `docs/release/release-plan.md` §12 |
| Share videos, links or text *made with* the app | Nothing. The licence covers the app, not its output |

`LICENSE` is in place from the first commit, so sharing later needs no relicensing.

**Public or private repository?** Public is recommended: GitHub's standard build machines, which will run the emulator, are free for public repositories; private ones get a limited allowance. Nothing secret is in the repository either way. The trade-off is that a public downloader project can receive a takedown request. Private is fine if you prefer it; tests then use up the allowance.

## What ships inside the app
This table and the list the app shows are written by `gradlew updateLicences`, from `config/licences.json`. Every build compares that file with what Gradle really ships: each module of the release app, each library and Python package inside the bundle of `youtubedl-android`, and each font, icon and asset. Anything without an entry fails the check, and so does an entry for something that is gone. The app itself is a part of the list, because it shows its own licence too.

<!-- parts: written by scripts/licences.py -->
| Part | Licence | Where from |
|---|---|---|
| ClipTiffin | GPL-3.0 | https://github.com/s96Abrar/cliptiffin |
| youtubedl-android 0.18.1 | GPL-3.0 | https://github.com/JunkFood02/youtubedl-android |
| yt-dlp 2025.11.12 | Unlicense. The engine that came with the app. A newer one replaces it on the phone. | https://github.com/yt-dlp/yt-dlp |
| meriyah 6.1.4 | ISC | https://github.com/meriyah/meriyah |
| astring 1.9.0 | MIT | https://github.com/davidbonnet/astring |
| Python 3.12.11 | PSF-2.0 | https://github.com/python/cpython |
| mutagen 1.47.0 | GPL-2.0-or-later | https://github.com/quodlibet/mutagen |
| PyCryptodomex 3.23.0 | BSD-2-Clause, public domain | https://github.com/Legrandin/pycryptodome |
| QuickJS 2025-04-26 | MIT | https://github.com/bellard/quickjs |
| OpenSSL 3.5.2 | Apache-2.0 | https://github.com/openssl/openssl |
| SQLite 3.50.4 | Public domain | https://www.sqlite.org |
| GNU Readline 8.3 | GPL-3.0-or-later | https://tiswww.case.edu/php/chet/readline/rltop.html |
| GNU dbm 1.26 | GPL-3.0-or-later | https://www.gnu.org.ua/software/gdbm/ |
| ncurses 6.5 | MIT-style | https://invisible-island.net/ncurses/ |
| bzip2 1.0.8 | BSD-style | https://gitlab.com/bzip2/bzip2 |
| XZ Utils (liblzma) 5.8.1 | 0BSD | https://github.com/tukaani-project/xz |
| zlib 1.3.1 | Zlib | https://github.com/madler/zlib |
| Expat 2.7.3 | MIT | https://github.com/libexpat/libexpat |
| libffi | MIT | https://github.com/libffi/libffi |
| LLVM libc++ | Apache-2.0 with LLVM exception | https://github.com/llvm/llvm-project |
| libandroid-support | Apache-2.0, MIT | https://github.com/termux/libandroid-support |
| libandroid-posix-semaphore 0.1 | MIT | https://github.com/termux/termux-packages |
| libcrypt 0.2 | BSD-2-Clause | https://github.com/termux/termux-packages |
| Mozilla’s certificate list | MPL-2.0. Unchanged. The app has its own copy and the engine another one. | https://github.com/certifi/python-certifi |
| Protocol Buffers | BSD-3-Clause. Inside AndroidX DataStore. | https://github.com/protocolbuffers/protobuf |
| AndroidX and Jetpack Compose | Apache-2.0 | https://github.com/androidx/androidx |
| Compose Multiplatform | Apache-2.0 | https://github.com/JetBrains/compose-multiplatform |
| Kotlin, coroutines and serialization | Apache-2.0 | https://github.com/JetBrains/kotlin |
| ThreeTen backport | BSD-3-Clause. Small parts of it, inside Kotlin. | https://github.com/ThreeTen/threetenbp |
| Boost | BSL-1.0. Small parts of it, inside Kotlin. | https://github.com/boostorg/boost |
| JetBrains annotations 23.0.0 | Apache-2.0 | https://github.com/JetBrains/java-annotations |
| OkHttp and Okio | Apache-2.0 | https://github.com/square/okhttp |
| Public Suffix List | MPL-2.0. Unchanged, inside OkHttp. | https://github.com/publicsuffix/list |
| Coil 3.7.0 | Apache-2.0 | https://github.com/coil-kt/coil |
| Accompanist 0.37.3 | Apache-2.0 | https://github.com/google/accompanist |
| Guava (ListenableFuture) 1.0 | Apache-2.0 | https://github.com/google/guava |
| JSpecify 1.0.0 | Apache-2.0 | https://github.com/jspecify/jspecify |
| Jackson 2.11.1 | Apache-2.0 | https://github.com/FasterXML/jackson |
| Apache Commons IO 2.5 | Apache-2.0 | https://github.com/apache/commons-io |
| Apache Commons Compress 1.12 | Apache-2.0 | https://github.com/apache/commons-compress |
| Schibsted Grotesk | OFL-1.1 | https://github.com/schibsted/schibsted-grotesk |
| Material Symbols | Apache-2.0 | https://github.com/google/material-design-icons |
<!-- end of parts -->

All of them may be used in a GPL-3.0 app. Two things are worth knowing:

- **mutagen** (GPL-2.0 or later), **GNU Readline** and **GNU dbm** (GPL-3.0 or later) come with the Python bundle. The app is GPL-3.0 already, so they ask for nothing more: the matching source and the notices.
- The number of yt-dlp's public signing key in `ReleaseVerifier.kt` comes from yt-dlp too.

**A new version of `youtubedl-android`** brings other versions of these libraries. The check then fails until somebody has looked: read the versions in the new bundle, correct `config/licences.json` and `checkedVersion` in it, and run `gradlew updateLicences`. The engine is updated on the phone; a newer yt-dlp keeps the same licence, which P10.4 checks again.

**How it was checked (2026-12-29).** AndroidX, Kotlin and the other modules: the licence in each module's own POM file, and for Commons IO, Commons Compress and Guava's `listenablefuture`, whose POM names only a parent, the licence in the jar or the project. The bundle: the file names and versions in it, the recipes of Termux, which built it, and the licence file of each project. Not everything could be reached:

| Not reached | What was used instead |
|---|---|
| `packages.termux.dev`, the packages the bundle was made from | Termux's recipes, in their present state. The versions come from the bundle itself |
| `ftp.gnu.org`, `git.savannah.gnu.org` for Readline and dbm | The licence line in the source files of a mirror, and two packaging recipes. All say GPL-3.0 or later |
| `www.openssl.org`, `sqlite.org`, `sourceware.org` | The projects' own mirrors on GitHub and GitLab |

Two small facts stay open: the exact version of **libffi** and **libc++** can't be read from the files, and the licence file that Termux keeps for **libcrypt** has its year and its name left blank. The list says so by naming no version and showing the file as it is.

The app shows the list, with every licence text, under Settings → Licences (TC-SET-6).

## Test tools only, never shipped
JUnit 4 (EPL-1.0), Robolectric (MIT), Roborazzi, Turbine, Truth, Kover, AndroidX Test, MockWebServer and okhttp-tls (Apache-2.0). EPL-1.0 and GPL don't mix in one program, so JUnit must stay a test dependency.

## Online services
| Service | Cost | Notes |
|---|---|---|
| Groq | Free allowance, your own key | Its terms apply to you. Read what it does with uploaded sound before agreeing |
| GitHub | Free for public repositories | |

## Content
A software licence gives no rights to other people's videos. YouTube's and Facebook's terms restrict downloading, and sending someone a *file* is distributing a copy, while sending a *link* is not. The app therefore puts Link first when sharing.
