# Decisions

Newest last. "Reversible" says how hard a later change would be.

| # | Date | Decision | Why | Reversible |
| --- | --- | --- | --- | --- |
| 1 | 2026-12-29 | Support Android 7.0 (API 24) and up | Read from the packages: current Compose, Navigation 3, DataStore, WorkManager and Coil all need 24. The brief allows "the lowest version current libraries allow". Reconsider only if the owner's TV box runs Android 6 | Medium: going lower means older libraries |
| 2 | 2026-12-29 | Compile against SDK 37.1 and target 37 | The implicit local network grant for older targets is temporary, and the brief asks us to handle the permission | Easy |
| 3 | 2026-12-29 | Compile the Media3 FFmpeg module ourselves, in Docker, for Media3 1.11.2 | The Jellyfin prebuilt package stops at Media3 1.9.0. Google's script does not support Windows | Easy until release |
| 4 | 2026-12-29 | Use one package name for the TV and phone apps, as separate builds with different version codes | Google strongly recommends it, and it gives one store listing | **Hard after the first store release** |
| 5 | 2026-12-29 | Keep the app name and package name in one build setting. The final package name is chosen before Phase 7 | The brief asks for both to be easy to change | Easy until release |
| 6 | 2026-12-29 | Use AES-256-GCM for phone setup and backups: built into Android, `@noble/ciphers` on the web and the setup page | The brief needs a small audited library where browser crypto is missing. One format for all three apps. Passphrase hashing is chosen in Phase 2 after timing it on slow hardware | Easy until release |
| 7 | 2026-12-29 | Use Room 2.8.5, not Room 3 | Room 2 is established and fits our needs. Room 3 is recent, and we need nothing from it | Medium |
| 8 | 2026-12-29 | Light theme uses a dark focus ring with a white gap | The white ring in the brief cannot be seen on a light background | Easy |
| 9 | 2026-12-29 | Text on `live` red is dark, never white. Text on `brand` blue is always white | Measured contrast: 3.08:1 for white on red, 2.06:1 for muted grey on blue | Easy |
| 10 | 2026-12-29 | In movies and episodes, Left and Right seek | The brief defines these keys only for live TV | Easy |
| 11 | 2026-12-29 | Drop the plan's "ambient background" taken from artwork | The brief wins: artwork and one blue carry colour, everything else is neutral | Easy |
| 12 | 2026-12-29 | Keep the PDF plan, the Apple TV picture, the brief and the logo zip out of Git | The picture holds other companies' artwork and the plan holds a personal name. The repository will be public. Logo files are added unpacked where they are used | Easy |
| 13 | 2026-12-29 | Install skills in this project only, and only the relevant ones | Fewer unrelated instructions. Deployment and token skills are not needed | Easy |
| 14 | 2026-12-29 | Build FFmpeg n6.0.1 as LGPL 2.1 or later, sound decoders only, and commit the three compiled files with checksums | Media3 1.11.2 names this FFmpeg version. Committing them means nobody needs Docker to build the app. `android/decoder-ffmpeg/README.md` explains how to rebuild | Easy |
| 15 | 2026-12-29 | Wait for the old stream's connection to end before opening the next | Many providers allow one stream at a time. Measured on the test server: never more than one open | Easy |
| 16 | 2026-12-29 | Turn off Media3's own retries for single streams and for 4xx answers | The brief asks for two retries. Together they made far more | Easy |
| 17 | 2026-12-29 | Phase 1 release builds are signed with the debug key | The real key is made in Phase 7. A test build must be uninstalled before the final app can be installed | Easy until release |
| 18 | 2026-12-29 | Keep the two Gradle settings Android Studio added: parallel sync, and Java 25 for builds | Everyone builds with the same Java version. Gradle downloads it if it is missing | Easy |
| 19 | 2026-12-29 | Write the parsers, name cleaning, retry rules and backup format twice, in Kotlin and TypeScript, and test both against the same files in `shared/fixtures` | The brief asks for native Android and a small web app. Shared test cases keep them equal | Medium |
| 20 | 2026-12-29 | Import into a new library, then switch to it in one step | A failed refresh keeps the old library, and readers never see a mix | Medium |
| 21 | 2026-12-29 | Backups use AES-256-GCM with a key from PBKDF2-HMAC-SHA256, 600,000 rounds | Built into Android and browsers, so no extra library. A backup made on the web opens in the Android code. Time it on a real TV before release | Easy until release |
| 22 | 2026-12-29 | On the web, one worker does all database work. Item names stay in its memory for search | The page never waited more than about 0.14 s during a 50,000 item import, and searches take about 0.02 s | Easy |
| 23 | 2026-12-29 | The web tries the HTTPS address first, on the given port and then on the normal one, and says so when neither works | A secure page cannot load plain HTTP. The app never suggests lowering browser security | Easy |
| 24 | 2026-12-29 | When a hardware video decoder crashes, use the next decoder on the device | Found on the phone emulator, where every H.264 stream failed | Easy |
| 25 | 2026-12-29 | Keep the test screens in one Android module, `check`, used by both apps | They are temporary. Phases 4 and 5 replace them, and the module can then be deleted | Easy |
| 26 | 2026-12-29 | Free channels are a build setting: `airtime.includeFreeChannels` on Android and `VITE_INCLUDE_FREE_CHANNELS` on the web | On for the website and GitHub, off for Google Play, as the brief asks | Easy |
