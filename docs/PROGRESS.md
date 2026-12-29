# Progress

| Phase | State |
| --- | --- |
| 0. Plan | Approved |
| 1. Playback proof | Built, **waiting for tests on real devices** |
| 2. Foundation | Approved |
| 3. Design | Approved |
| 4. TV app | Built, **waiting for tests on a real TV** |
| 5. Web | Built, waiting for approval |
| 6. Harden | Done as far as emulators allow. See "Not verified yet" |
| 7. Release | Version 1.0.0 is built and signed with the final key. **Not published yet.** Open: a real TV |

## Before the first release, 29 December 2026

- Web Sources in one row like the TV app, less text on Sources, Add source, Install App, Live and Settings, and no glow on the blue buttons.
- Live: resting on a channel plays it at the side with loading bars, on both apps. Seen with real public channels in Chrome, and with the pretend provider on the TV emulator.
- Fixed: on the web, cards did not blur the picture behind them.
- Version 1.0.0. The release APK is signed with a new key that holds no personal name (`android/new-key.ps1`). The name Airtime stays.
- The website is ready for Vercel (`web/vercel.json`). Its download button leads to the GitHub release. The 21 TV tests, 89 web unit tests and 43 browser tests pass.

## Phases 5, 6 and 7, 29 December 2026

**Web, new:** Movies, Series, categories, details with episodes, Search, Settings, managing categories and channels, new channels, editing a source, encrypted backup, opening the last source, Install App with the APK download, installing the site as an app, opening without internet.

**Both, changed after the owner's review:** dark only, one tile for each kind of source, the agreed picture on every page, no scroll bars and no sideways scrolling on the web.

**Phone setup** was already web based and stays so: the code on the TV opens a page in the phone's browser, which the TV itself serves on the home network. There is no phone app.

**Release:** README, privacy policy, security policy, contribution guide, deployment and release guides, store texts, screenshots with invented content, signed APK and Play bundle, a GitHub workflow that makes a draft release.

### Measured, release builds on the development computer

| | Target | TV emulator, Android 16 | Chrome |
| --- | --- | --- | --- |
| Cold start | 2 s | 0.21 to 0.31 s. On Android 7: 0.56 to 0.96 s | 0.2 s |
| Memory with 50,000 items | 200 MB | 164 MB | 24 MB of script memory (Phase 4) |
| Memory after 12 minutes of live TV | 200 MB | 141 MB, steady (debug build) | not measured |
| Late frames while moving | | 0 to 6% | |
| First load | 200 KB | | 158 KB |
| App size | | 9.2 MB APK, 12 MB Play bundle | |

Import, first channels and search did not change. Their numbers are below, under Phase 2 and Phases 3 and 4.

### Tests

- TV: 21 tests drive the app by remote keys on Android 16. All pass.
- The first 15 of them also pass on Android 7.0, the oldest version supported.
- Web: 89 unit tests and 43 Chrome tests pass on the finished build with its security policy. One checks every page for accessibility faults that a tool can find.
- The phone page was opened from a running TV app at 360 and 320 pixels wide.
- The signed APK and Play bundle were built with a throwaway key. The release has no test screens and no test server address.

### Tried for the first time on the TV, all working

An account that expires while watching, refused accounts, a provider with damaged data, a slow one, one that redirects, sound and subtitle choice, the question before opening another player, and the tray for new channels.

### Security review

- No logging in either app. Certificate errors always stop a connection. No text from a provider is ever treated as page code.
- `npm audit` finds nothing for the website or the phone page.
- The TV app has one entry point for other apps, its start screen, and takes nothing from them in a release.
- Accepted: plain HTTP sources, logins stored in the browser, and the phone page over plain HTTP. `SECURITY.md` explains each one.

### Found by testing and fixed

- Web: the Right key moved the whole page. Text ran under the logo while scrolling. Black channel logos could not be seen.
- TV: "Type on the TV" on the phone screen went back to Sources, not to the form.
- Phone page: buttons used the wrong font and size.
- Both: Free channels showed a few TV channels as movies, and a playlist's logo filled the whole Movies background.

### Known limits

- When a server does not answer at all, the TV app takes about a minute to say so. It shows that it is loading, and goes on by itself when the server returns.
- The phone page uses the phone's own font, not Inter.

## Phases 3 and 4, 29 December 2026

The phone app is gone. The approved design is in `docs/design/prototype.html`, and both apps now use it.

**TV:** Sources, adding and editing a source, setup by phone, Home, Live with preview, Movies, Series, details, Search, the player with Playback help, Settings, categories, hidden and new channels, and encrypted backup.

**Web:** Sources, adding a source (login, link or file), Home, Live with preview, the player with Playback help, continue watching, favourites, light theme.

### Measured, release builds on the development computer

| | Target | TV emulator, Android 16 | Chrome |
| --- | --- | --- | --- |
| Cold start | 2 s | 0.32 to 0.50 s | 0.2 s |
| Channel change | 2 s | not timed | 0.3 s, local streams |
| First channels | 5 s | 0.3 s (Phase 2) | 0.3 s |
| Memory with 50,000 items | 200 MB | 136 to 147 MB | 24 MB of script memory |
| Search over 50,000 | 200 ms | 4 ms (Phase 2) | 107 ms, 60 of them waiting for typing to stop |
| First load | 200 KB | | 149.7 KB |
| Movement | 60 frames a second | **42 to 54, below target** | 60 |

The TV app needs about 10 to 12 ms for a frame, inside the 16.7 ms available, yet the emulator shows fewer frames. An earlier run the same day gave 50 to 60. Only a real TV can settle this: **needs device test**.

### Tests

- TV: 15 tests on the emulator drive the whole app with remote keys and check focus and Back on every main screen. All pass, also `livePlayerAndBack` with the emulator slowed down. 33 unit tests and 8 library tests pass.
- The phone page passed 8 checks in Chrome against the **release** build of the TV app.
- Web: 88 unit tests and 31 Chrome tests pass, on the finished build.
- The GitHub tests include the new ones, but **have never run**. TV tests need an emulator and run only on a computer.

### Found by testing and fixed

- TV: choosing a category and pressing Right at once could send focus to the menu, because the list looked empty for a moment.
- TV: returning from Settings could land on the current tab, not on the Settings button.
- TV: the first letter typed quickly was lost.
- TV: category counts included hidden channels. The next episode started without showing its name.
- TV: the release build failed after phone setup was added.
- Web: pressing Launch right after adding a source could jump back to Sources (7 times out of 12 before, 0 of 12 after).
- Web: channels with Dolby sound were called offline. Now it says the browser cannot play the format.

### Known limits

- Not tried on the TV yet: Playback help for an expired account, "Open in another player", changing subtitles or quality in the new player, the New channels tray, TalkBack, and the local network question of Android 17.
- Without a certificate the phone page uses plain HTTP. What you type is encrypted, but someone already controlling your home network could change the page itself.
- The browser stores logins without strong protection. The Add source page says so.

### Licences

New on the web: Base UI, TanStack Virtual (MIT), Lucide (ISC). New on the TV: Ktor, Coil and ZXing (Apache 2.0). Inter (OFL 1.1) replaces Figtree. All fit GPL-3.0.

## Phase 2, 29 December 2026

Built: the phone app, colour and size tokens made from one file, address and playlist parsers, the encrypted Android database, the browser database, import, search, reconnecting, and a mock provider with made-up libraries of 500 and 50,000 items.

### Measured

| | TV, Android 16 | TV, Android 14 (32-bit) | Phone, Android 17 | Chrome |
| --- | --- | --- | --- | --- |
| Build | release | release | release | development server |
| 50,000 items saved (target 60 s) | 14.1 s | 8.6 s | 8.3 s | 4.5 s |
| First rows shown (target 5 s) | 0.3 s | 0.3 s | 0.7 s | 0.2 s |
| Search over 50,000 (target 200 ms) | 4 ms | 4 ms | 27 ms (debug) | 9 to 78 ms |
| Memory after import (target 200 MB) | 96 MB | 64 MB | 41 MB | not measured |
| Test streams that play | 17 of 17 | 17 of 17 | 16 of 17 | 9 of 9 supported |

All of these are emulators on a fast computer reading from a server on the same computer. A real TV will be slower. One search in the debug TV app, the first after opening, took 220 ms.

### Tests

- Android: 28 unit tests, and 8 database and import tests that ran on the Android 16 TV and the Android 17 phone.
- Web: 86 unit tests and 21 Chrome tests. First load is 73.5 KB of the 200 KB limit.
- `.github/workflows/tests.yml` runs the unit tests, release builds and Chrome tests. **It has never run**, because the repository is not on GitHub yet. It leaves out the tests that need an Android emulator.

### Found by testing and fixed

- Phone: the hardware H.264 decoder crashed, so nothing played. The app now moves on to the next decoder.
- TV: Up and Down were trapped inside a text field.
- One damaged record in a provider's list lost everything after it.
- Leaving a screen did not stop its download.

### Known limits

- The phone emulator plays MPEG-2 channels with sound but no picture, because it has no MPEG-2 decoder. Many real phones are likely the same. Decide in Phase 5 whether to add one.
- The web cannot play MPEG-2, DTS, TrueHD, MKV or RTSP, and a secure page cannot load plain HTTP.
- The browser keeps logins unencrypted. The warning about shared computers belongs on the setup screen in Phase 5. Until then the web test page only saves the mock provider's login.
- On Android 17, without the local network permission a server at home answers with "timed out". The test screens ask for the permission. The setup screens in Phases 4 and 5 must ask too, and explain a refusal.
- Favourites, progress, recents, hidden items and category choices have tables but no screens yet. Backup has its format and encryption but no screen.

### Licences

Airtime is GPL-3.0 (`LICENSE`). Everything shipped with it is compatible: Android libraries are Apache 2.0, web libraries are Apache 2.0 or MIT, FFmpeg is LGPL 2.1 or later, and Figtree is OFL 1.1.

## Phase 1, 29 December 2026

Built: a TV test app, a web test page, a shared Android player, our own FFmpeg sound decoder, and a local test server with made-up channels.

Checked on the Google TV emulator (Android 16, 2 GB memory, 16 KB pages), with the shrunk release build:

- All 17 streams play: 3 public HLS, 4 local live, 10 formats (`node android/check-device.mjs`).
- AC-3, E-AC-3, DTS, TrueHD and MP2 decode through FFmpeg. Everything else uses the device's decoders.
- Checked with the debug build of the same code: six fast channel changes never open two connections, Home and Back release the stream, two refusals then playing, a clear failure after exactly three requests, audio and subtitle switching, diagnostics, the remote test.

Checked in Chrome (`npm run test:e2e` in `web`): 15 tests. In the last full run 13 passed and the two Apple streams timed out on a slow connection. Both passed when run again. The tests cover 9 streams, connections, retries, unsupported formats, arrow keys and a 360 px phone. First load is about 72 KB of the 200 KB limit.

Problems found by testing and fixed:

- Two connections overlapped for a moment when changing channel, in both apps. Android now cancels the old one and waits for it to end. On the web, mpegts.js delayed its stop in Chrome, so we use our own loader and wait 150 ms. The web test failed 5 times out of 5 before and passed 8 out of 8 after.
- Media3's own retries multiplied ours, sending at least 8 requests to a server that refused.
- A focused button could show no white ring just after a screen opened.
- On Android 16, Back arrives both as a key and as an event.

## Phase 0, 29 December 2026

- Read the brief, the plan, the reference picture and the logo files. Checked the computer, library versions and the Free channels list. Results are in `PLAN.md`.

## Not verified yet

- **Anything on a real TV, box or remote: needs device test.** Steps are in `DEVICE_TESTS.md`. This includes movement at 60 frames a second, 4K, HDR, Dolby sound to a soundbar, and hours of playback.
- **Real Xtream and M3U providers.** Everything was tested against the pretend one and the public Free channels list.
- The comparison with three other players that the brief asks for. It needs them installed on one real device. Steps are in `DEVICE_TESTS.md`.
- TalkBack on the TV, read aloud. The spoken labels are tested, listening to them is not.
- The local network question of Android 17 on a TV.
- Opening a film in another player that is really installed.
- Android 8 to 13 and 15. Android 7, 14 and 16 were used.
- Firefox, Edge and Safari.
- The website on a public address, and both GitHub workflows. They have never run.
- Whether the name "Airtime" is free to use. See `RELEASE.md`.
