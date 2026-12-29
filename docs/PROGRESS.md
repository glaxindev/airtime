# Progress

| Phase | State |
| --- | --- |
| 0. Plan | Approved |
| 1. Playback proof | **Built, waiting for tests on real devices** |
| 2. Foundation | Not started |
| 3. Design | Not started |
| 4. TV app | Not started |
| 5. Phone and web | Not started |
| 6. Harden | Not started |
| 7. Release | Not started |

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

- Anything on a real TV, box or remote. Steps are in `DEVICE_TESTS.md`.
- Android 7 to 15, 32-bit devices, passthrough to a soundbar, 4K, HDR and long playback.
- What happens when the network drops and returns, or when a live stream ends early. Reconnecting is Phase 2 work.
- Firefox, Edge and Safari.
- Android library licences.
- The Android versions of the TCL TV and the TV box.
