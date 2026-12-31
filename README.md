<div align="center">

# ClipTiffin

**Pack it now. Watch it later.**

A lunch box for the YouTube and Facebook clips you meant to watch.

[![A phone saves a cooking reel, shows it in a library, stores its video, audio and words, and finds it again by what was said](docs/media/cliptiffin.webp)](docs/media/cliptiffin.mp4)

[Watch it with sound](docs/media/cliptiffin.mp4) · [Get the app](#get-the-app) · [Privacy](PRIVACY.md)

</div>

## “I’ll watch it later.” You never did.
The recipe, the repair, the talk a friend sent you. You saw it while you were busy, and then the feed swallowed it.

Share it to ClipTiffin instead. It is saved in a moment, nothing is downloaded until you ask, and it waits for you in one tidy library.

![The library, a clip, its text, and the library at night](docs/media/screens.png)

## What you can do
- **Save from the app you’re in.** Tap Share in YouTube or Facebook, choose ClipTiffin, carry on scrolling.
- **Know where you stopped.** Every clip is Not watched, Watching or Watched.
- **Pack what you need.** Keep the video, only the sound, or only the words. Then it works on the train, too.
- **Search what was said.** Remember “soak the rice” but not the title? Type it. ClipTiffin looks inside the text of your clips.
- **Send it on.** Share the link, the file or the text to WhatsApp, Facebook or any other app.
- **Keep your phone tidy.** See what takes space, and let ClipTiffin remove files a week after you watched them. What you protect always stays.
- **Take your library with you.** Export it to a file, import it on the next phone.

## No account. No ads. No actual lunch.
Your library stays on your phone. ClipTiffin has no server, no sign-up and no tracking, and it never asks for your YouTube or Facebook password. What does leave your phone, and when, is on one page: [Privacy](PRIVACY.md).

It is free, and its code is open for everyone to read.

## Get the app
> **The first version is 1.0.0-rc.1**, one to try before 1.0.0. You’ll find it under [Releases](https://github.com/s96Abrar/cliptiffin/releases). Is that page still empty? Then it is about to come out: choose **Watch → Custom → Releases** at the top of this page to hear about it.

You’ll need a 64-bit phone with **Android 10 or later**. Then:

1. On your phone, open [Releases](https://github.com/s96Abrar/cliptiffin/releases) and download the file that ends in `.apk`.
2. Open it. Android asks whether your browser may install apps: allow it.
3. Open YouTube or Facebook, tap **Share** on a clip and choose **ClipTiffin**.

Get it only from this page. It isn’t in the Play Store.

## Questions
<details>
<summary><b>Does it download everything I save?</b></summary>

No. Saving keeps the link, the title and the picture. Video, sound and text come only when you ask for them, and large files wait for Wi-Fi unless you decide otherwise.
</details>

<details>
<summary><b>What plays the videos?</b></summary>

The player you already like: VLC or the one on your phone. You can also open the clip in YouTube or Facebook.
</details>

<details>
<summary><b>Where does the text come from?</b></summary>

From the clip’s own captions. If it has none, you can paste the text yourself, or let the service Groq write it down with your own free key. That is off until you switch it on, because it sends the sound of that clip to Groq.
</details>

<details>
<summary><b>How much space does the text take?</b></summary>

Hardly any. The words of a ten-minute clip need about 35 KB, less than one small photo.
</details>

<details>
<summary><b>A download stopped working. What now?</b></summary>

Sites change often. Open **Settings → Download engine → Check now**; that repairs most of it. If not, [tell us](https://github.com/s96Abrar/cliptiffin/issues/new/choose). Everything there is public, so leave out private links.
</details>

<details>
<summary><b>How do I know that a file is really ClipTiffin?</b></summary>

Take it from [Releases](https://github.com/s96Abrar/cliptiffin/releases) here. If you got it elsewhere, compare its signature. Every real version is signed with the certificate that has this SHA-256 fingerprint:

```
5ff4528a1f1e85510bcd7e64bbe9908a130325704f5e879c550c8053552ed4bf
```

On a computer with the Android build tools, `apksigner verify --print-certs` shows the one of your file. Android itself refuses an update with another signature.
</details>

<details>
<summary><b>Can it save private or paid videos?</b></summary>

No, and it won’t. It never signs in to a site.
</details>

---

<sub>For your own use: respect the people who made the clip, copyright, and each site’s terms. ClipTiffin isn’t connected with YouTube, Facebook, WhatsApp, VLC or Groq. The clips in the pictures are made up. Licensed under [GPL-3.0](LICENSE). Found a security problem? [Tell us privately](SECURITY.md).</sub>
