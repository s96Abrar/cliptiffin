# Privacy

ClipTiffin has no account, no server of its own, no ads and no analytics. Nobody behind this project can see what you save. This page says what leaves your phone, to whom, and when.

## What stays on your phone
Links, titles, pictures, what you watched, notes of what is stored, the text of clips, and the files you download. Android's backup is switched off for the app, so none of it is copied to a Google account. Videos and sound that you save to the gallery can be seen by every app that may see your gallery.

A library that you export is an ordinary, readable file. It goes where you put it.

## What leaves your phone
| When | Goes to | What it learns |
|---|---|---|
| You save a YouTube link | YouTube | The link, your internet address, and that something asked for the title and the picture |
| You save a Facebook link | Facebook | The same. Short links are opened to find the clip behind them |
| You ask for a video, sound or captions | The same site and its file servers | The same, and that the clip was fetched |
| The app looks for a newer download engine | GitHub | Your internet address. Nothing about you or your library |
| You agree to use Groq for a clip without captions | Groq | See below |
| You tap Open or Share | The app you choose | What you see on the share sheet |

The app never signs in to a site and never uses the cookies of your browser or of the Facebook and YouTube apps. A site can still link a request to you by your internet address, as with any web page that you open. If you don't want that, use a VPN or don't save the link.

The complete list of hosts is in [`config/allowed-hosts.txt`](config/allowed-hosts.txt), and the tests check it.

## Groq, only if you switch it on
Captions of the site always come first, and then nothing goes to Groq. For a clip without captions the app can send its sound to Groq, which turns it into text. This is off until you paste your own key and agree.

- **Sent:** the sound of that one clip, always under the name `audio.m4a`; its language, when known; your key
- **Not sent:** the video, the title, the link, your library
- The sound copy is removed from the phone right after sending
- The key is encrypted with Android's key store and is never in an export
- What Groq does with the sound is up to Groq and the settings of your own account there: [Groq on your data](https://console.groq.com/docs/your-data)

Don't use it for a clip whose sound nobody else should hear. Paste the text yourself instead.

## Remove everything
Settings → Delete everything removes the library, the files, the text and the key. Files you saved elsewhere, an exported library and gallery files of an earlier installation stay; the app says so first. Removing the app without this leaves all its gallery files in place. What a site or Groq has already received can't be called back from here.

## Permissions
Internet, to reach the sites above. Notifications, for downloads. Running in the background, to finish a download. No contacts, no location, no microphone, no camera.
