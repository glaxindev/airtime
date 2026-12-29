<<<<<<< HEAD
# Airtime

A free player for your own live TV, movies and series. It runs on Android TV and in the browser.

![Home on Android TV](docs/screenshots/tv-home.webp)

Airtime comes with no channels from paid providers. You add a source you already have, and Airtime shows it in a calm way. There is no account, no advertising and no tracking.

## What it does

- **Sources:** an Xtream login, an M3U link, or an M3U file. A built-in card holds public channels from the [Free-TV project](https://github.com/Free-TV/IPTV).
- **Home, Live, Movies, Series and Search,** the same on both apps, with favourites, recent channels and a programme guide.
- **Continue watching,** next episode, and marks for what you have seen.
- **Your order:** hide, pin and move categories, hide channels, and let new channels wait until you accept them.
- **Setup by phone:** scan the code on the TV, and type in your phone's browser. No phone app is needed.
- **Backup:** one file, protected by a passphrase, that both apps can open.

| | Android TV | Browser |
| --- | --- | --- |
| Streams | HLS, MPEG-TS, MP4, MKV, DASH, RTSP | HLS, MPEG-TS, MP4 |
| Picture | H.264, HEVC, AV1, VP9, MPEG-2, as far as the device can | H.264, and HEVC, AV1, VP9 where the browser can |
| Sound | AAC, MP3, MP2, AC-3, E-AC-3, DTS, TrueHD | AAC, MP3, and AC-3, E-AC-3 where the browser can |

Not supported: Stalker portals, recording, casting.

## Get it

- **Android TV and Google TV, Android 7 or newer:** open the website and choose **Install App**, or take the APK from this repository's releases. The page explains the steps.
- **Browser:** open the website. Chrome and Edge can install it as an app.

A website on `https://` can only load `https://` sources, because browsers block the rest. Many providers offer plain `http://` only. Use the TV app for those, or [run the website on your own computer](docs/DEPLOY.md#on-your-own-computer).

## Build it

You need Node.js 24, and Java 17 or newer with the Android SDK for the TV app.

```sh
cd web
npm ci
npm run dev          # http://localhost:5173
```

```sh
cd android
./gradlew :app-tv:installDebug
```

[Contributing](CONTRIBUTING.md) · [Putting the website online](docs/DEPLOY.md) · [Making a release](docs/RELEASE.md) · [Privacy](PRIVACY.md) · [Security](SECURITY.md) · [Decisions](docs/DECISIONS.md)

## Licence

[GPL-3.0](LICENSE). Parts made by others are listed in [THIRD_PARTY.md](THIRD_PARTY.md). All names and pictures in the screenshots are invented.
=======
# airtime
The official repository for Airtime IPTV app and website.
>>>>>>> origin/main
