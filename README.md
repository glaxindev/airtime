<div align="center">

<img src="web/public/airtime-tile.svg" width="84" alt="">

# Airtime

A calm, free player for your own live TV, movies and series, on Android TV and in the browser.

[![Tests](https://github.com/glaxindev/airtime/actions/workflows/tests.yml/badge.svg?branch=main)](https://github.com/glaxindev/airtime/actions/workflows/tests.yml)
[![Release](https://img.shields.io/github/v/release/glaxindev/airtime?color=2563ff)](https://github.com/glaxindev/airtime/releases/latest)
[![Licence](https://img.shields.io/github/license/glaxindev/airtime?color=2563ff)](LICENSE)

**[Open the website](https://airtime.umair.sh)** · **[Download for TV](https://github.com/glaxindev/airtime/releases/latest)**

![Home on Android TV](docs/screenshots/tv-home.webp)

</div>

Airtime plays the sources you already have. It has no account and no ads, and it comes with no channels from paid providers. The TV app sends no statistics. The website counts visits without cookies, and never your sources or what you watch: see [Privacy](PRIVACY.md).

## Features

- **Your sources:** an Xtream login, an M3U link or an M3U file. A built-in card holds public channels from the [Free-TV project](https://github.com/Free-TV/IPTV).
- **Live TV:** categories, a programme guide, and a small preview that plays when you rest on a channel.
- **Movies and series:** details, continue watching, next episode, and marks for what you have seen.
- **Search and favourites** across channels, movies and series.
- **Your order:** hide, pin and move categories, hide channels, and accept new channels before they appear.
- **Setup by phone:** scan the code on the TV and type in your phone's browser. No phone app is needed.
- **Backup:** one file, protected by a passphrase, that both apps can open.

| Live on Android TV | Movies in the browser |
| --- | --- |
| ![Live on Android TV](docs/screenshots/tv-live.webp) | ![Movies in the browser](docs/screenshots/web-movies.webp) |

## Install

**Android TV and Google TV** (Android 7 or newer)

1. Download the APK from the [latest release](https://github.com/glaxindev/airtime/releases/latest).
2. Copy it to the TV, for example on a USB stick.
3. Open it with a file manager on the TV, and allow that app to install apps when Android asks.

**Browser:** open [the website](https://airtime.umair.sh). Chrome and Edge can also install it as an app.

> [!NOTE]
> Browsers only let an `https://` website load `https://` sources, and the provider must allow other websites. Many providers do not. Use the TV app for those, or [run the website on your own computer](docs/DEPLOY.md#on-your-own-computer).

## What it plays

| | Android TV | Browser |
| --- | --- | --- |
| Streams | HLS, MPEG-TS, MP4, MKV, DASH, RTSP | HLS, MPEG-TS, MP4 |
| Picture | H.264, HEVC, AV1, VP9, MPEG-2, as far as the device can | H.264, and HEVC, AV1, VP9 where the browser can |
| Sound | AAC, MP3, MP2, AC-3, E-AC-3, DTS, TrueHD | AAC, MP3, and AC-3, E-AC-3 where the browser can |

Stalker portals, recording and casting are not supported.

## Build it yourself

The website needs Node.js 24:

```sh
cd web
npm ci
npm run dev          # http://localhost:5173
```

The TV app needs Java 17 or newer and the Android SDK:

```sh
cd android
./gradlew :app-tv:installDebug
```

| Folder | Contents |
| --- | --- |
| `android` | The TV app: Kotlin, Jetpack Compose, Media3 |
| `web` | The website: TypeScript, React, Vite |
| `shared` | Colours and sizes, test cases, the phone setup page and a pretend provider for tests |
| `docs` | Guides, decisions and screenshots |

## More

- [Contributing](CONTRIBUTING.md), with the tests and the rules
- [Putting the website online](docs/DEPLOY.md) and [making a release](docs/RELEASE.md)
- [Privacy](PRIVACY.md) and [security](SECURITY.md)
- [Decisions](docs/DECISIONS.md) behind the design and the code

## Licence

[GPL-3.0](LICENSE). Parts made by others are listed in [THIRD_PARTY.md](THIRD_PARTY.md). All names and pictures in the screenshots are invented.
