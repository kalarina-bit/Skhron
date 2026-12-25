# Contributing to Skhron

Thanks for wanting to help! This guide explains where to contribute, what fits the project and how to send changes.

## Where to contribute

Issues and pull requests go to the repository on [GitHub](https://github.com/kalarina-bit/Skhron).

## Ways to help

- **Report a bug** — use the *Bug report* template.
- **Suggest a feature** — use the *Feature request* template; check [Out of scope](#out-of-scope) first.
- **Fix a translation** — use the *Translation fix* template or send a pull request.
- **Write code** — see [Pull requests](#pull-requests).

Never post real coordinates of places in issues, screenshots or tests.

## Before you start

- **Small changes** (typos, obvious bugs, translation fixes): send a pull request directly.
- **Anything bigger** (new features, UI changes, new dependencies): open an issue first and wait for a go-ahead, so your work isn't wasted.

## Ground rules

- No ads, analytics, trackers or crash reporters.
- No Google Play Services, Firebase or other proprietary libraries.
- The server has no npm dependencies; please keep it that way.
- New dependencies in the app must be open source and justified in the pull request.
- Be respectful in issues and reviews.

## Out of scope

These will not be accepted:

- A shared public database of places — every team runs its own server.
- Anything that helps to mark active military or guarded sites.
- New UI languages (see [Translations](#translations)).

## Translations

Skhron is available in seven languages: English, Russian, Lithuanian, German, Spanish, Chinese and Japanese. Fixes are welcome; new languages are not accepted.

- App strings: `app/src/main/res/values-<lang>/strings.xml` (English is `values/`).
- Store listing: `fastlane/metadata/android/<locale>/`.

If your code adds new strings, add them to `values/strings.xml`. Translations for the other languages are welcome but not required — mention missing ones in the pull request.

## Pull requests

1. Fork the repository and create a branch from `main`.
2. Keep one topic per pull request.
3. Follow the existing Kotlin, Jetpack Compose and TypeScript style; keep comments short and in English; don't reformat unrelated code.
4. Make sure `./gradlew assembleDebug testDebugUnitTest` passes, and `bun test` for server changes.
5. Write short, plain commit messages in English (for example `Fix crash when a photo is missing`).
6. Add screenshots for UI changes.

## Security

Please don't post details of security issues publicly. Open a short issue titled "Security contact" without any details, and the maintainer will reach out privately.

## License

By contributing, you agree that your contribution is licensed under the [GNU General Public License v3.0 only](LICENSE), the same as the rest of the project.
