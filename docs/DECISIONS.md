# Decisions

Newest last. "Reversible" says how hard a later change would be.

| # | Date | Decision | Why | Reversible |
| --- | --- | --- | --- | --- |
| 1 | 2026-12-29 | Support Android 7.0 (API 24) and up | Read from the packages: current Compose, Navigation 3, DataStore, WorkManager and Coil all need 24. The brief allows "the lowest version current libraries allow". Reconsider only if the owner's TV box runs Android 6 | Medium: going lower means older libraries |
| 2 | 2026-12-29 | Compile against SDK 37.1 and target 37 | The implicit local network grant for older targets is temporary, and the brief asks us to handle the permission | Easy |
| 3 | 2026-12-29 | Compile the Media3 FFmpeg module ourselves, in Docker, for Media3 1.11.2 | The Jellyfin prebuilt package stops at Media3 1.9.0. Google's script does not support Windows | Easy until release |
| 4 | 2026-12-29 | *Replaced by 27.* Use one package name for the TV and phone apps, as separate builds with different version codes | Google strongly recommends it, and it gives one store listing | **Hard after the first store release** |
| 5 | 2026-12-29 | Keep the app name and package name in one build setting. The final package name is chosen before Phase 7 | The brief asks for both to be easy to change | Easy until release |
| 6 | 2026-12-29 | Use AES-256-GCM for phone setup and backups: built into Android, `@noble/ciphers` on the web and the setup page | The brief needs a small audited library where browser crypto is missing. One format for every app. Passphrase hashing is chosen in Phase 2 after timing it on slow hardware | Easy until release |
| 7 | 2026-12-29 | Use Room 2.8.5, not Room 3 | Room 2 is established and fits our needs. Room 3 is recent, and we need nothing from it | Medium |
| 8 | 2026-12-29 | *Replaced by 45.* Light theme uses a dark focus ring with a white gap | The white ring in the brief cannot be seen on a light background | Easy |
| 9 | 2026-12-29 | Text on `live` red is dark, never white. Text on `brand` blue is always white | Measured contrast: 3.08:1 for white on red, 2.06:1 for muted grey on blue | Easy |
| 10 | 2026-12-29 | In movies and episodes, Left and Right seek | The brief defines these keys only for live TV | Easy |
| 11 | 2026-12-29 | *Replaced by 28.* Drop the plan's "ambient background" taken from artwork | The brief wins: artwork and one blue carry colour, everything else is neutral | Easy |
| 12 | 2026-12-29 | Keep the PDF plan, the Apple TV picture, the brief and the logo zip out of Git | The picture holds other companies' artwork and the plan holds a personal name. The repository will be public. Logo files are added unpacked where they are used | Easy |
| 13 | 2026-12-29 | Install skills in this project only, and only the relevant ones | Fewer unrelated instructions. Deployment and token skills are not needed | Easy |
| 14 | 2026-12-29 | Build FFmpeg n6.0.1 as LGPL 2.1 or later, sound decoders only, and commit the three compiled files with checksums | Media3 1.11.2 names this FFmpeg version. Committing them means nobody needs Docker to build the app. `android/decoder-ffmpeg/README.md` explains how to rebuild | Easy |
| 15 | 2026-12-29 | Wait for the old stream's connection to end before opening the next | Many providers allow one stream at a time. Measured on the test server: never more than one open | Easy |
| 16 | 2026-12-29 | Turn off Media3's own retries for single streams and for 4xx answers | The brief asks for two retries. Together they made far more | Easy |
| 17 | 2026-12-29 | *Replaced by 52.* Phase 1 release builds are signed with the debug key | The real key is made in Phase 7. A test build must be uninstalled before the final app can be installed | Easy until release |
| 18 | 2026-12-29 | Keep the two Gradle settings Android Studio added: parallel sync, and Java 25 for builds | Everyone builds with the same Java version. Gradle downloads it if it is missing | Easy |
| 19 | 2026-12-29 | Write the parsers, name cleaning, retry rules and backup format twice, in Kotlin and TypeScript, and test both against the same files in `shared/fixtures` | The brief asks for native Android and a small web app. Shared test cases keep them equal | Medium |
| 20 | 2026-12-29 | Import into a new library, then switch to it in one step | A failed refresh keeps the old library, and readers never see a mix | Medium |
| 21 | 2026-12-29 | Backups use AES-256-GCM with a key from PBKDF2-HMAC-SHA256, 600,000 rounds | Built into Android and browsers, so no extra library. A backup made on the web opens in the Android code. Time it on a real TV before release | Easy until release |
| 22 | 2026-12-29 | On the web, one worker does all database work. Item names stay in its memory for search | The page never waited more than about 0.14 s during a 50,000 item import, and searches take about 0.02 s | Easy |
| 23 | 2026-12-29 | The web tries the HTTPS address first, on the given port and then on the normal one, and says so when neither works | A secure page cannot load plain HTTP. The app never suggests lowering browser security | Easy |
| 24 | 2026-12-29 | When a hardware video decoder crashes, use the next decoder on the device | Found on the phone emulator, where every H.264 stream failed | Easy |
| 25 | 2026-12-29 | *Changed by 38 and 51.* Keep the test screens in one Android module, `check`, used by both apps | They are temporary. Phases 4 and 5 replace them, and the module can then be deleted | Easy |
| 26 | 2026-12-29 | Free channels are a build setting: `airtime.includeFreeChannels` on Android and `VITE_INCLUDE_FREE_CHANNELS` on the web | On for the website and GitHub, off for Google Play, as the brief asks | Easy |
| 27 | 2026-12-29 | Web and Android TV only. No phone app. A phone sets up the TV through its own browser, by QR code | The owner asked for it. The web app also works on a phone screen | Medium |
| 28 | 2026-12-29 | The design in `docs/design/prototype.html` overrides section 10 of the brief: Inter, glass panels, blurred pictures from artwork, a white focused item, and blue only for progress, switches and Launch | Approved by the owner on 29 December 2026 | Medium |
| 29 | 2026-12-29 | Glass on the TV is a copy of the picture that is blurred once, not live blur | Live blur needs Android 12 and is slow on cheap boxes | Easy |
| 30 | 2026-12-29 | Our own TV components and screen stack, without tv-material or Navigation 3 | The approved look differs from Material in nearly every part, and focus must return to an exact place | Medium |
| 31 | 2026-12-29 | The TV layout is always 960 by 540 units, whatever density the TV reports | The screens look the same on every TV | Easy |
| 32 | 2026-12-29 | Refresh a source when it opens and is more than 12 hours old. No background work | Less to go wrong, and no use of the provider while nobody watches | Easy |
| 33 | 2026-12-29 | The Live preview has no sound and uses the player's own connection. Opening the channel makes the same picture larger | No second stream, and no wait. It can be turned off | Easy |
| 34 | 2026-12-29 | Lines in long TV lists are identified by position, not by item | An item arrives a moment after its line. Changing the identity then removed the focused line, and focus jumped to the menu | Easy |
| 35 | 2026-12-29 | TV tests drive the real app by what it announces to accessibility services | They test what a user gets, and also check the spoken labels | Easy |
| 36 | 2026-12-29 | Phone setup uses plain HTTP on the home network, with the contents encrypted by a key from the code on the TV. Unused codes end after 5 minutes, a connected phone after 15. One phone per code | A TV cannot have a trusted certificate. **Known limit:** someone already controlling the home network could change the page itself before it reaches the phone | Medium |
| 37 | 2026-12-29 | TV backups go through the phone page, not a file on the TV | Many TVs have no file picker | Easy |
| 38 | 2026-12-29 | *Replaced by 51.* Test screens stay reachable for now: the `check` module on the TV, `#check` on the web, loaded only when opened | Useful for tests on real devices. Remove them before release | Easy |
| 39 | 2026-12-29 | The web uses CSS for all movement, not the Motion library | It covers everything in the design and keeps the first load small | Easy |
| 40 | 2026-12-29 | Web addresses hold only the page and a source number | Logins never reach the browser history | Easy |
| 41 | 2026-12-29 | On the web, a playlist file is kept in the browser database, and the channel preview shows only on wide windows | A browser cannot open the file again by itself. A small window has no room for the preview | Easy |
| 42 | 2026-12-29 | *Replaced by 45.* The web has a light theme. The player is always dark. The TV is dark only | The approved design is dark. A light page is easier to read on a computer in daylight | Easy |
| 43 | 2026-12-29 | Leave out two unused desktop-debugger classes when shrinking the TV app | The phone setup server looks for them, and Android does not have them. Without the rule the release build fails | Easy |
| 44 | 2026-12-29 | Chrome tests run on the finished build, not the development server | It is what users get. React's development version paused about 200 ms during a large import, the finished one 35 ms | Easy |
| 45 | 2026-12-29 | Dark only, on both apps. No theme switch | The owner asked for it | Easy |
| 46 | 2026-12-29 | Only content scrolls on the web: rows sideways, lists and long pages up and down. No scroll bars. The page itself never moves | The owner asked for it. Before, the Right key moved the whole page | Easy |
| 47 | 2026-12-29 | Sources shows one tile for each way to add one: Xtream login, M3U link, M3U file, and on the TV Use your phone | The choices were hidden behind one Add button | Easy |
| 48 | 2026-12-29 | The pictures behind the pages are part of both apps, one for each page: summit for Home, harbor for Movies, city for Series, dunes for Search, ferry for Sources and Settings | They came from the test provider, so real sources had none. The order is the owner's choice | Easy |
| 49 | 2026-12-29 | Install App page with a direct APK download. The site shows version, size and SHA-256, read from a file made with the APK | The owner asked for it. Everybody can check the file | Easy |
| 50 | 2026-12-29 | A content security policy in finished web builds, and a service worker that keeps the app itself for offline use. Lists and streams are never kept by it | A page that holds logins should run only its own scripts | Easy |
| 51 | 2026-12-29 | Test screens only in debug builds of the TV app, and only with `VITE_INCLUDE_CHECKS=true` on the web | The brief wants them gone from releases, yet they are needed for tests on real TVs | Easy |
| 52 | 2026-12-29 | Release builds use the owner's key from `android/keystore.properties` or the environment. Without one they use the debug key and say so | The key must never be in Git, and everybody must be able to build | **Hard after the first release:** the key cannot change |
| 53 | 2026-12-29 | The TV app requires a TV (`leanback`) | There is no phone app. Phones no longer see it in Google Play | Easy |
| 54 | 2026-12-29 | A title counts as started after 10 seconds | A look at a film should not put it under Continue watching | Easy |
| 55 | 2026-12-29 | Channel logos stand on a grey plate that is lighter in the middle | Logos come in black and in white. Black ones could not be seen | Easy |
| 56 | 2026-12-29 | Restoring a backup in the Google Play build leaves out Free channels | That build must not have them in any way | Easy |
| 57 | 2026-12-29 | GitHub makes a **draft** release for a version tag. Nothing is published without a person | The owner approves everything public | Easy |
| 58 | 2026-12-29 | Everything in Free channels is live TV. Home, Movies and Series use a title's wide picture when the provider has one, and otherwise the page's own | Some public channels have addresses that end like a film. A logo or poster is too narrow for a whole page | Easy |
| 59 | 2026-12-29 | The web Sources page is one row of cards, like the TV app. The list of formats, the file checksum and texts that repeat a title are gone. Credits stay under Settings, About | The owner found the pages too full | Easy |
| 60 | 2026-12-29 | In Live, a channel plays at the side after about half a second of rest, on the TV by focus and on the web also by mouse, with the loading bars until the picture comes. A click opens it. It goes on behind the menu of hold OK. It stays without sound | The owner asked for it. The short wait keeps quick browsing from opening a connection for every channel | Easy |
| 61 | 2026-12-29 | The blue buttons have no glow | The owner asked for it | Easy |
| 62 | 2026-12-29 | The website goes on Vercel. The APK is not in git, so the button leads to the GitHub release, and `web/public/airtime-tv.json` names it | Vercel builds from git. An app file in git makes every copy of the project larger for good | Easy |
| 63 | 2026-12-29 | The release workflow is started by hand on a tag | Without its secrets it would fail on every new tag | Easy |
| 64 | 2026-12-29 | The website counts visits with Vercel Web Analytics and Speed Insights. Only the name of the page is sent, and only from copies built by Vercel. The TV app has none | The owner asked for it. The address also holds the source and the title, which stay private | Easy |
