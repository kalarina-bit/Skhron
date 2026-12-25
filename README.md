<p align="center">
  <img src="assets/icon-rounded.png" width="104" alt="Skhron icon">
</p>

<h1 align="center">Skhron: Urban Exploration Map</h1>

<p align="center">
  <b>Mark bunkers, tunnels, drains and abandoned factories, and share them only with your team</b><br>
  <sub>An Android app and a server you host yourself. Works underground, without a connection.</sub>
</p>

<p align="center">
  <a href="https://github.com/kalarina-bit/Skhron/releases/latest"><img src="assets/badges/release.svg" alt="Latest release"></a>
  <a href="LICENSE"><img src="assets/badges/license.svg" alt="License: GPL-3.0"></a>
</p>

<p align="center">
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/kalarina-bit/Skhron"><img src="assets/badge_obtainium.png" height="52" alt="Get it on Obtainium"></a>
  <a href="https://github.com/kalarina-bit/Skhron/releases/latest"><img src="assets/badge_github.png" height="52" alt="Get it on GitHub"></a>
</p>

<p align="center">
  <img src="assets/screenshots/1-off-the-map-left.png" width="160" alt="Places that aren't on the map"><img src="assets/screenshots/2-off-the-map-right.png" width="160" alt="Home screen">
  <img src="assets/screenshots/3-find-places-nearby.png" width="160" alt="Find places nearby">
  <img src="assets/screenshots/4-mark-every-detail.png" width="160" alt="Mark every detail">
</p>

## Features

- **15 kinds of places** with access, danger level, hazards, photos and reports from your team.
- **You choose who sees a place** — only you, members of the server or everyone.
- **Offline first** — add places underground, they are sent once you are back online. Map areas can be downloaded in advance.
- **Tell someone** — share where you are going and when you will be back.
- **Four maps** — light, night, detailed and terrain, with clusters, search and filters.
- **GPX export** for your navigator.
- **Private by design** — your own server, no ads, no analytics, no Google Play Services. GPS data is removed from photos twice, on the phone and on the server.
- **Seven languages** — English, Russian, Lithuanian, German, Spanish, Chinese and Japanese, picked from the device.

## Server

Docker Engine 25+ with Compose:

```sh
cd server
cp .env.example .env
sed -i "s/^DB_PASSWORD=.*/DB_PASSWORD=$(openssl rand -hex 24)/" .env
docker compose up -d --build
```

Then open the app, enter the address of your server and register **right away**: the first user becomes the admin. Everyone else needs a one-time code from *Profile → Invite*.

| `.env` | Default | |
|---|---|---|
| `DB_PASSWORD` | — | letters and digits only |
| `PORT` | `8790` | `127.0.0.1:8790` if the reverse proxy runs on the same host |
| `SERVER_NAME` | `Skhron` | name shown in the app |
| `REGISTRATION` | `invite` | `open`, `invite` or `closed` |
| `GUEST_READ` | `false` | show places marked *Everyone* without an account |
| `TRUST_PROXY` | `false` | `true` behind nginx or NPMplus |

To reach it from the internet, put it behind HTTPS and allow request bodies of 10 MB (`client_max_body_size 10m`).

<details>
<summary>Backup</summary>

```sh
docker compose exec -T db pg_dump -U skhron skhron > skhron.sql
docker compose cp api:/photos ./photos
```

</details>

## Build

JDK 17+ and Android SDK 36:

```sh
./gradlew assembleRelease -Pserver=https://skhron.example.org
```

`-Pserver` sets the default server and is optional. Release builds are unsigned. Never commit keystores.

<details>
<summary>Tests</summary>

Both suites that talk to a server need an empty database:

```sh
./gradlew testDebugUnitTest
SKHRON_API=http://localhost:8790 ./gradlew testDebugUnitTest
cd server && API=http://localhost:8790 bun test
```

Screenshots of every screen in every language end up in `app/build/screens`.

</details>

<details>
<summary>Releasing</summary>

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Add `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt`.
3. Tag the commit as `v<versionName>` and upload the signed APKs to the release.

</details>

## Stay safe

Abandoned places can kill. Don't go alone, check for gas, and get permission where it is needed. Don't mark active military or guarded sites.

## Contributing

Bug reports, ideas, translation fixes and pull requests are welcome in the [issue tracker](https://github.com/kalarina-bit/Skhron/issues). Please read [CONTRIBUTING.md](CONTRIBUTING.md) first. Ideas and feedback can also go to [cuken107@proton.me](mailto:cuken107@proton.me).

## Support

Skhron is free and ad-free. If you'd like to, you can [support the project](https://buy.stripe.com/00wcN48ak8ZHgdIghof7i00).

## License

App: [GPL-3.0-only](LICENSE). Server: [AGPL-3.0-only](server/LICENSE). Icons: [Solar](https://www.figma.com/community/file/1166831539721848736) by 480 Design (CC BY 4.0). Fonts: Inter and Cormorant Garamond (OFL 1.1). Maps: © OpenStreetMap contributors, OpenFreeMap, OpenTopoMap. See [licenses](licenses).
