# Making a release

## Once: the signing key

The key proves that updates come from you. **If it is lost, nobody can update the app they have. If it leaks, others can make updates in your name.** Keep the file and its password in a password manager and in one other safe place. Never commit them.

This asks for a password, makes the key in `D:/keys` with no personal name in it, and writes `android/keystore.properties`:

```powershell
.\android\new-key.ps1
```

It stops when there is a key already. `-Replace` deletes the old one, after the new one works. Git ignores `android/keystore.properties`, which looks like this:

```properties
storeFile=D:/keys/airtime-release.jks
storePassword=…
keyAlias=airtime
keyPassword=…
```

Without this file, release builds are signed with the debug key and say so. They are for testing only.

## Before the first public release

These cannot be changed later without everybody installing again:

- **Package name:** `airtime.applicationId` in `android/gradle.properties`, now `app.airtime.player`.
- **Signing key.**
- **App name.** See "The name" below.

## Each release

1. Raise `airtime.versionCode` by one, and set `airtime.versionName` in `android/gradle.properties` and `version` in `web/package.json`.
2. Run the tests in `CONTRIBUTING.md`, and what matters from `DEVICE_TESTS.md` on a real TV.
3. Build:

   ```sh
   cd android
   ./gradlew :app-tv:assembleRelease                                              # Website and GitHub
   ./gradlew :app-tv:bundleRelease -Pairtime.includeFreeChannels=false            # Google Play
   ```

   | For | File |
   | --- | --- |
   | Website, GitHub | `app-tv/build/outputs/apk/release/app-tv-release.apk` |
   | Google Play | `app-tv/build/outputs/bundle/release/app-tv-release.aab` |

4. Install the APK over the last release on a TV. Sources and favourites must still be there.
5. On GitHub, make a release with the tag `v1.0.0` and add the APK, named `airtime-tv-v1.0.0.apk`.
6. Point the website's button at it, commit `web/public/airtime-tv.json` and push:

   ```powershell
   cd web
   $env:APK_URL = "https://github.com/glaxindev/airtime/releases/download/v1.0.0/airtime-tv-v1.0.0.apk"; npm run apk
   ```
7. Put it online: [DEPLOY.md](DEPLOY.md).

### With GitHub

`.github/workflows/release.yml` does step 3 when you start it by hand on a tag such as `v1.0.0` (Actions, Release, Run workflow). It makes a **draft** release that only you see until you publish it. It needs four repository secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. The first is the key file as text:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("D:\keys\airtime-release.jks")) | Set-Clipboard
```

It has not run yet.

## Google Play

- Upload the `.aab`. The texts are in `docs/store/listing.md`, the pictures in `docs/screenshots`.
- Turn on the Android TV form factor, and leave phones out. The app declares that it needs a TV.
- Data safety: no data collected, no data shared. Privacy policy: the address of `PRIVACY.md`.
- Players for user-added lists are looked at closely. The Play build has no Free channels, and nothing in the listing may name a channel or provider.
- For review, give Google a source they can use: the pretend provider in `shared/test-streams` on a public address.

## Android's developer check

Google is introducing a check of who made an app, also for apps from outside Google Play ([Google's guide](https://developer.android.com/developer-verification)). What the sources said on 29 December 2026:

- It began on 30 September 2026 in Brazil, Indonesia, Singapore and Thailand, at participating stores. It widens to all countries during 2027.
- It covers certified devices with Android 7 or newer. Nothing we found says how Android TV is treated, so assume it is covered.
- An app from a developer who is not registered can then only be installed through Android's longer "advanced" steps, or by ADB.

**So register your identity, the package name and the key with Google before sending the APK to many people.** A Play Console account with a verified identity covers it. There is also a separate Android Developer Console, and a limited account for hobby projects.

## The name

**There is a likely conflict.** "Airtime" is also the name of a video chat app by Sean Parker's company, for watching things together, on iOS and Android since 2012 ([Wikipedia](https://en.wikipedia.org/wiki/Airtime.com)). That is close to what this app does. We could not see whether the trademark is in force. "Airtame", a screen sharing product, is also on Google Play.

Before publishing under this name, search the trademark registers (USPTO, EUIPO, WIPO) in the classes for software (9) and streaming (38), or ask a lawyer. A different name now costs little. The name is in `app_name` in `strings.xml`, `airtime` in `web/src/app/strings.ts`, `index.html` and `manifest.webmanifest`.
