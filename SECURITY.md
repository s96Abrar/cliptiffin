# Security

## Report a problem
Use the [private report form](https://github.com/s96Abrar/cliptiffin/security/advisories/new) (Security → Report a vulnerability). Please don't open a public issue for it.

Helpful: what an attacker needs, what they get, the steps, the app version (Settings → About) and the Android version. Leave out real links from your library and your own keys.

This is a personal project without a team on call. You get an answer as soon as someone reads it, and credit in the notes of the fix if you want it. There is no reward money.

## Versions that get fixes
Only the newest one. There is no release yet: preview apps are for testing and are signed with a key that is public on purpose, so **anyone can sign one**. Take a preview only from this repository's own workflow.

## What counts
- Another app or a shared link makes ClipTiffin open, send, overwrite or delete something it shouldn't
- The transcript key, the library or a file leaves the phone without the owner asking
- A request goes to a host that isn't in [`config/allowed-hosts.txt`](config/allowed-hosts.txt)
- The download engine is replaced by a version that yt-dlp didn't sign
- A workflow in this repository can be made to run someone else's code with rights it shouldn't have

Doesn't count: a video that no longer downloads because a site changed (open an issue), a phone that is rooted or already taken over, and problems inside yt-dlp itself ([report them there](https://github.com/yt-dlp/yt-dlp/security)).

## What is already done
- No account, no server of ours, no analytics; what leaves the phone is listed in [PRIVACY.md](PRIVACY.md)
- Engine updates: signature and hash checked on the phone, and a new version waits three days
- Dependencies pinned with checksums (`gradle/verification-metadata.xml`), actions pinned to a commit, workflows with read-only rights
- GitHub watches for secrets in commits and refuses a push that holds one
- The reviews of each phase are in [`docs/testing/reports/`](docs/testing/reports/)
