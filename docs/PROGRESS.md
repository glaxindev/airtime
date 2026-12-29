# Progress

| Phase | State |
| --- | --- |
| 0. Plan | Approved |
| 1. Playback proof | **Built, waiting for tests on real devices** |
| 2. Foundation | **Built, waiting for approval** |
| 3. Design | Not started |
| 4. TV app | Not started |
| 5. Phone and web | Not started |
| 6. Harden | Not started |
| 7. Release | Not started |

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

- Anything on a real TV, box, phone or remote: **needs device test**. Steps are in `DEVICE_TESTS.md`.
- Android 7 to 13 and Android 15, passthrough to a soundbar, 4K, HDR and long playback.
- Firefox, Edge and Safari.
- Real providers. Everything was tested against the mock one and the public Free channels list.
- The GitHub tests.
