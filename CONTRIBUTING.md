# Contributing

Thank you for helping. For anything larger than a fix, open an issue first.

## Rules

- No channel lists, provider names, provider links or broadcaster logos. Samples use invented names and our own pictures.
- Never put a login, playlist address or key in an issue, a commit or a test.
- Both apps have the same features, order and words. Change both, or say in the pull request what is missing.
- Texts are in `android/app-tv/src/main/res/values/strings.xml` and `web/src/app/strings.ts`. Use short, plain sentences.
- Colours and sizes come from `shared/tokens/tokens.json`. After a change, run `node shared/tokens/generate.mjs`.
- The parsers, the name cleaning, the retry rules and the backup format exist twice, in Kotlin and TypeScript. Both are tested against `shared/fixtures`.
- New libraries need a licence that fits GPL-3.0, and a line in `THIRD_PARTY.md`.

## Where things are

| Folder | Contents |
| --- | --- |
| `android/app-tv` | The TV app's screens |
| `android/core-*` | Design, library, database, network and player |
| `android/decoder-ffmpeg` | FFmpeg sound decoders, and how they are built |
| `android/check` | Test streams and the device report. In test builds only |
| `web` | The website |
| `shared/phone` | The page a phone opens to set up a TV |
| `shared/test-streams` | A pretend provider for tests |

## Tests

```sh
# A pretend provider with invented channels. The first command needs FFmpeg and is needed once.
node shared/test-streams/generate.mjs
node shared/test-streams/server.mjs

cd web
npm test             # Parsers, library, backup
npm run test:e2e     # In real Chrome, with its own servers

cd android
./gradlew test                                # Without a device
./gradlew :app-tv:connectedDebugAndroidTest   # Drives the TV app by remote. Needs a TV emulator and the pretend provider
```

Say in the pull request what you ran and on which device. "Not tested on a real TV" is a fine answer.
