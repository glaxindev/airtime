// Puts the TV app beside the website, for the "Download for TV" button.
// With APK_URL set, the button leads to that address and no copy is made.
// Usage: node scripts/apk.mjs [path to the APK]     Without a path it takes the release build from ../android.
import { createHash } from "node:crypto";
import { copyFileSync, readFileSync, rmSync, writeFileSync } from "node:fs";
const from = process.argv[2] ?? "../android/app-tv/build/outputs/apk/release/app-tv-release.apk";
const bytes = readFileSync(from), version = /^airtime\.versionName=(.+)$/m.exec(readFileSync("../android/gradle.properties", "utf8"))[1].trim();
if (process.env.APK_URL) rmSync("public/airtime-tv.apk", { force: true }); else copyFileSync(from, "public/airtime-tv.apk");
writeFileSync("public/airtime-tv.json", JSON.stringify({ file: process.env.APK_URL ?? "/airtime-tv.apk", version, bytes: bytes.length, sha256: createHash("sha256").update(bytes).digest("hex") }) + "\n");
console.log(`Airtime ${version}, ${(bytes.length / 1e6).toFixed(1)} MB`);
