// Plays every test stream on a connected Android device and prints what the app reports.
// Usage: node check-device.mjs [--phone] [stream ids...]     Needs the app installed and adb connected.
// With more than one device, set ANDROID_SERIAL.
import { execFileSync } from "node:child_process";
import { readFileSync } from "node:fs";
import { join } from "node:path";

const sdk = process.env.ANDROID_HOME ?? join(process.env.LOCALAPPDATA ?? "", "Android/Sdk");
const adb = (...args) => execFileSync(join(sdk, "platform-tools", "adb"), args, { encoding: "utf8", timeout: 20_000, stdio: ["ignore", "pipe", "ignore"] });
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
const { streams } = JSON.parse(readFileSync(new URL("../shared/test-streams/bundle/streams.json", import.meta.url), "utf8"));
const app = process.argv.includes("--phone") ? "phone" : "tv";
const only = process.argv.slice(2).filter((a) => a !== "--phone");
let failed = 0;

for (const s of streams.filter((s) => !only.length || only.includes(s.id))) {
  adb("shell", "am", "start", "-n", `app.airtime.player/app.airtime.${app}.MainActivity`, "--es", "stream", s.id);
  let texts = [];
  for (let i = 0; i < 6; i++) {
    await wait(i ? 1000 : 2000);
    texts = [...adb("exec-out", "uiautomator", "dump", "/dev/tty").matchAll(/text="([^"]+)"/g)].map((m) => m[1]);
    if (texts.includes("Playing")) break;
  }
  const value = (label) => texts[texts.indexOf(label) + 1] ?? "?";
  const ok = texts.includes("Playing") && value("Picture") !== "None" && value("Sound") !== "None" && !texts.includes("Cannot play");
  if (!ok) failed++;
  console.log(`${ok ? "ok  " : "FAIL"} ${s.id.padEnd(18)} ${value("Picture")} | ${value("Sound")} | ${value("Start time")} | ${value("Health")}`);
}
console.log(failed ? `${failed} failed` : "All played");
process.exit(failed ? 1 : 0);
