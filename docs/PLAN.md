# Airtime: Phase 0 plan

> **Changed since this plan was approved:** there is no phone app, and the design is the one in `docs/design/prototype.html`. See `DECISIONS.md`, 27 and 28.

Checked on 29 December 2026. `airtime-build-prompt.md` is the source of truth ("the brief"). The project plan PDF fills gaps only.

Nothing has been built yet. Everything under "Checked" was measured or read during Phase 0. Everything else is a plan.

## 1. Checked

### This computer

| Item | Result |
| --- | --- |
| CPU, memory | i7-9850H, 32 GB (20 GB free) |
| Disk | C: 18.6 GB free, D: 89.7 GB free |
| Android Studio | 2026.2.1, with its own JDK 25 |
| Android SDK | Platform 37.0, build tools 37.0.0, NDK 27.1, CMake 3.31 |
| Emulator | 37.2.12, hardware acceleration works. One phone emulator, **no TV emulator** |
| Web | Node 26.15, npm 11.16, pnpm |
| Other | Git, GitHub CLI (signed in), ffmpeg, Docker (stopped), WSL Ubuntu |

Still to download for Phase 1: SDK platform 37.1 and a TV system image. New emulators will live on D:, because C: is short of space.

### Libraries

Read from Google Maven, Maven Central, npm and the packages themselves.

| Android | Version | Lowest Android |
| --- | --- | --- |
| Android Gradle Plugin / Gradle | 9.5.3 / 9.9.4 | |
| Kotlin / KSP / coroutines | 2.5.0 / 2.3.16 / 1.11.0 | |
| Compose BOM (UI 1.13.1, Material 3 1.5.0) | 2026.12.00 | **24** |
| TV Material | 1.1.0 | 23 |
| Media3 | 1.11.2 | 23 |
| Room | 2.8.5 | 23 |
| OkHttp / Ktor | 5.5.1 / 3.6.3 | 21 / not stated |
| Paging | 3.5.3 | 23 |
| DataStore / Navigation 3 | 1.3.0 / 1.2.2 | **24** |
| WorkManager / Coil | 2.12.0 / 3.7.0 | **24** |

So the lowest version is **Android 7.0 (API 24)**. The brief asks for API 23 "or the lowest version current libraries allow". Five current libraries, including Compose, need 24. Supporting Android 6 would mean holding all five back.

| Web | Version |
| --- | --- |
| React / TypeScript / Vite | 19.3.1 / 7.1.2 / 8.4.6 |
| Tailwind CSS / Base UI / shadcn | 4.3.5 / 1.10.0 / 4.24.1 |
| Motion / Lucide / TanStack Virtual | 15.0.3 / 1.96.0 / 3.15.5 |
| Dexie / hls.js / mpegts.js | 4.4.7 / 1.7.5 / 1.8.2 |
| Playwright / Vitest | 1.66.1 / 5.1.2 |
| noble ciphers / noble hashes | 2.5.0 / 2.5.1 |

The web licences are MIT, ISC, Apache-2.0 or OFL. Android licences still need a full check; a CI step will do it in Phase 2. That these versions build together is proved in Phase 1, not here.

### Free channels list

Downloaded once and counted. It is not in the repository.

| Item | Count |
| --- | --- |
| Entries / links | 2,202 / 2,196 |
| Categories | 97 |
| YouTube links, to skip | 127 |
| Plain HTTP links, blocked on the secure website unless HTTPS also works | 372 |
| RTMP links, not a supported format | 2 |

- The list allows other websites to read it, so the web app can load it without a server.
- At least 6 entries have no matching link, so the parser must handle that.
- The repository states no licence. This supports the brief's rule: load it at run time, never copy it.

### Test streams

Apple's HLS examples (TS and fMP4), the Mux HLS test stream and a Google-hosted MP4 all answered. The three HLS streams also allow other websites to read them; the MP4 does not say so. A stable public **live MPEG-TS** stream was not found. I will generate one with ffmpeg from invented test video and serve it locally.

## 2. What the references mean for the design

`HomePage UI.jpg` is an Apple TV home screen. We take its principles, not its parts.

| Take | Do not take |
| --- | --- |
| One large picture fills the screen | The floating pill navigation and its shape |
| Text sits low and left, with two actions | Apple's font, icons and logos |
| The first row is fully visible and the next one peeks in | Any artwork in the picture |
| Rows away from focus are dimmed | |

An IPTV library is messier than Apple's: logos are small, artwork is often missing, and names look like `UK| NEWS HD`. So the design must look good with **no artwork at all**. Every direction in Phase 3 will be shown with good artwork and with none.

Gaps in the brief's design rules, with my fix:

| Gap | Fix |
| --- | --- |
| A white focus ring disappears on the light theme | Light theme gets a dark ring with a white gap. Dark theme is unchanged |
| White text on `live` red is 3.08:1, below AA | Dark text on red (6.36:1), or a red dot beside normal text |
| `brand` blue on dark is 3.3 to 4.0:1, too low for small text | Use it for fills and large shapes only; `brand-text` for small text, as the brief says |
| Muted text on a selected blue row is 2.06:1 | Text on blue is always white |
| Left and Right are defined for live TV only | In movies and episodes they seek back and forward |

## 3. How it fits together

```text
/shared   tokens.json, sample data, parser test cases, backup format
/android  app-tv, app-phone
          core: model, database, network, player, pairing, design
/web      React app, import worker, IndexedDB, player loaded on demand
/docs     plan, decisions, progress, device tests
```

- **One set of test cases.** Kotlin and TypeScript parsers read the same files in `/shared` and must give the same answers.
- **One player contract.** Both platforms use the same states, retry rules and help reasons. It accepts an extra subtitle track at run time and keeps audio processing behind an interface.
- **Imports switch versions.** New rows carry a new version number. One small write makes it live. A failed refresh deletes only its own rows.
- **Logins never reach logs.** One redaction function covers addresses, stream paths and errors, and has its own tests.

## 4. Risks

| # | Risk | What I will do | Settled in |
| --- | --- | --- | --- |
| 1 | **Surround sound decoder.** Media3's FFmpeg module must match Media3. The trusted prebuilt package (Jellyfin) stops at 1.9.0, from December 2025. We use 1.11.2 | Compile it from Media3's own script in Docker, since Windows is not supported. Record checksum and licence. Fallback: the Jellyfin package with Media3 held at 1.9.0. I inspected it: it includes AC-3, E-AC-3, DTS, TrueHD and MP2, and supports 16 KB pages | Phase 1 |
| 2 | **The website will not play many providers.** Browsers block plain HTTP and servers without cross-site access | Try HTTPS first, check during setup, say what will not work, offer the Android app | Phases 1, 5 |
| 3 | **Cheap TV boxes misreport what they can decode** | Hidden diagnostics screen, then tests on your two devices | Phase 1 gate |
| 4 | **Speed targets on 2 GB.** An emulator on this PC cannot prove them | Measure release builds on your box; report misses | Phases 4, 6 |
| 5 | **Focus loss in long lists** | Stable item keys, saved focus, a D-pad test for every TV screen | Phases 3, 4 |
| 6 | **Android 17 asks permission for local network access**, including incoming connections, for apps that target it | Ask only when phone setup starts or a source is on the home network; manual entry if refused | Phase 4 |
| 7 | **Google Play TV rules:** 64-bit and 16 KB pages since 1 August 2026 | Build both from day one; test on Google's 16 KB TV emulator | Phases 1, 6 |
| 8 | **Store removal** of IPTV players | Play build ships without Free channels; GitHub APK is the second route | Phase 7 |
| 9 | **Your TV box may run Android 6**, common on older boxes | You check the version now. If it is 6.0, we hold five libraries back | Before Phase 1 |
| 10 | **Developer verification** starts worldwide in 2027 for phones and tablets | You register early; I cannot do this for you | Before Phase 7 |

## 5. Phases and what you will see at each gate

| Phase | You get | You do |
| --- | --- | --- |
| 1. Playback proof | TV app and web page playing HLS and MPEG-TS, decoder and remote-key screen, surround sound decoder, install steps. Android Studio opened with the project | Test on the TCL TV and the box |
| 2. Foundation | Tokens, database, parsers, mock Xtream server, 500 and 50,000 item libraries, automated tests | Review results |
| 3. Design | Three directions side by side, then Sources, Home, Live and Player on TV, phone and web | Choose a direction, then approve |
| 4. TV app | Every TV screen, remote rules, phone setup | Test with your remote |
| 5. Phone and web | The same screens and features | Test on your phone and browser |
| 6. Harden | Long playback, bad networks, old Android, security, measurements, comparison with three players | Install the three players on your box |
| 7. Release | README, policies, store text, signed build workflow | Approve anything public |

Your later request to open Android Studio and use its emulator is scheduled for Phase 1, when there is a project to open.

## 6. Skills

They live in `.claude/skills`, for this project only. Installing copied files only. I read frontend-design, the main Oil UI file and the five TV skills in full, and looked through Oil UI's scripts for anything that goes online or starts programs. For the official Vercel and Android collections I checked only which scripts they contain; I will read each one before first use.

| Skill | Status | Scripts it contains |
| --- | --- | --- |
| Oil UI | Installed with your command. An older copy in your user folder was left alone | Screenshot, comparison-page and media tools. An update check contacts `ui.oiloil.org`; I will keep it off. An image tool can call a paid service; I will not use it |
| Anthropic frontend-design | Already present as a plugin, same text as the official version | None |
| Vercel | 3 of its skills: React performance, composition, web guidelines. Deployment and token skills skipped | None |
| Official Android | 9 of 46 skills, such as Compose performance, Navigation 3 and testing. Installed with `npx skills`, because `/plugin` is a command only you can type | One local Python report tool for app size |
| Android TV (community) | 5 of 7: games and home-screen discovery skipped as out of scope | None |

The community TV skill shows older sample code, including the old media session API and TV Material 1.0.0. Official guidance wins where they differ.

## 7. Sources

- [Media3 releases](https://developer.android.com/jetpack/androidx/releases/media3) and [FFmpeg module](https://github.com/androidx/media/blob/release/libraries/decoder_ffmpeg/README.md)
- [Jellyfin prebuilt decoder](https://github.com/jellyfin/jellyfin-androidx-media/releases)
- [Local network permission](https://developer.android.com/privacy-and-security/local-network-permission)
- [64-bit and 16 KB rules for TV](https://android-developers.googleblog.com/2025/08/64-bit-app-compatibility-for-google-tv-android-tv.html)
- [Play target API levels](https://developer.android.com/google/play/requirements/target-sdk)
- [Developer verification](https://developer.android.com/developer-verification)
- [TV publishing: one package name](https://developer.android.com/training/tv/publishing/distribute)
- [Restoring focus in Compose](https://developer.android.com/develop/ui/compose/touch-input/focus/focus-restoration)
- [Chrome and insecure media](https://chromium.googlesource.com/chromium/src/+/master/docs/security/autoupgrade-mixed.md)
- [Free-TV/IPTV](https://github.com/Free-TV/IPTV)
