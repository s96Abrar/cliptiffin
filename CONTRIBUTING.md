# Contributing

Thank you for looking in. ClipTiffin is a personal project, so an answer can take a while, and an idea that doesn't fit the [plan](docs/sdlc/PRD.md) may be turned down. For anything bigger than a small fix, open an issue before you write code.

Please be kind: the [code of conduct](CODE_OF_CONDUCT.md) applies everywhere here. Security problems go to the [private form](SECURITY.md), never into an issue.

## Report a problem
Use the forms under [Issues](https://github.com/s96Abrar/cliptiffin/issues/new/choose). Everything there is public: leave out private links, names from your library and your transcript key.

If one site stopped working, try Settings → Download engine → Check now first. Most of these are repaired by an engine update, without a new app.

## Find your way
| | |
|---|---|
| Where the project stands | [status](docs/lifecycle/status.md) |
| What the app does and why | [requirements](docs/sdlc/PRD.md), [technical design](docs/sdlc/TRD.md) |
| How it looks and speaks | [design brief](docs/sdlc/design-brief.md) |
| How it is tested | [test plan](docs/testing/test-plan.md) |
| Try a preview, make a release | [release plan](docs/release/release-plan.md) |
| Why GPL-3.0 | [licences](docs/legal/licences.md) |

The README is for people who use the app. Keep technical things here.

## Build and test
You need JDK 21 and the Android SDK.

```bash
./gradlew check
```

This is what a pull request must pass: lint, tests, screenshots, coverage and the repository's own checks. It never contacts a video site. More commands are in [CLAUDE.md](CLAUDE.md#commands), which holds the rules for people as well as for agents.

## Send a change
1. One subject per pull request, from a branch of your fork.
2. Write the test first. A bug fix starts with a test that shows the bug.
3. Never change a fixture, delete a test or loosen an assertion to get green.
4. If a screenshot changes, run `./gradlew recordRoborazziDebug`, look at each picture, and say in the pull request why it changed.
5. No new library, host or permission without an issue first. A new host is the owner's decision, because the app promises where it talks to.
6. Text in the app goes into `strings.xml`, colours and sizes come from the theme.

Pull requests are merged with a merge commit once every check is green. No tags and no releases: only the owner makes those.

### What won't be added
A player or play controls, accounts, sign-in to a video site, cookies from a browser, analytics, ads, getting around paid, private or protected videos.

## Dependencies
Dependabot proposes newer versions of the actions once a week. For libraries it proposes security fixes only; ordinary updates are chosen by hand, because each one needs new checksums:

```bash
./gradlew --write-verification-metadata sha256 help
```

Check that the new lines in `gradle/verification-metadata.xml` belong to the update and nothing else.

## Licence
ClipTiffin is [GPL-3.0](LICENSE). By sending a change you agree that it is published under the same licence and that you have the right to give it. Name the source of anything you didn't write yourself.
