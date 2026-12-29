// Tries the phone page against the TV app on an emulator, with Chrome in the shape of a phone.
// Usage: node scripts/phone-tv.mjs [folder for screenshots]   (needs the debug TV app installed and the test server running)
import { chromium } from "@playwright/test";
import { execFileSync } from "node:child_process";
import { join } from "node:path";
const out = process.argv[2], root = process.env.ANDROID_HOME ?? join(process.env.LOCALAPPDATA ?? "", "Android", "Sdk");
const adb = (...a) => execFileSync(join(root, "platform-tools", "adb"), a, { encoding: "utf8" });
const key = (...k) => { if (!/ResumedActivity.*app\.airtime\.player/.test(adb("shell", "dumpsys activity activities | grep ResumedActivity"))) throw new Error("Airtime is not in front"); adb("shell", "input", "keyevent", ...k.map(String)); };
const rest = (ms) => new Promise((r) => setTimeout(r, ms)), [OK, DOWN, RIGHT] = [23, 20, 22];

adb("shell", "pm", "clear", "app.airtime.player");
adb("shell", "am", "start", "-n", "app.airtime.player/app.airtime.tv.MainActivity");
await rest(4000);
for (const k of [RIGHT, OK, DOWN, DOWN, DOWN, OK]) { key(k); await rest(k === OK ? 1500 : 400); }
const code = /\w{4}-\w{4}-\w{4}/.exec(adb("exec-out", "uiautomator", "dump", "/dev/tty"))?.[0];
if (!code) throw new Error("The TV shows no code");
adb("forward", "tcp:8123", "tcp:8123");

const b = await chromium.launch({ channel: "chrome" });
try {
  const p = await b.newPage({ viewport: { width: 390, height: 780 }, deviceScaleFactor: 1.5 }), problems = [];
  p.setDefaultTimeout(15000);
  p.on("console", (m) => m.type() === "error" && problems.push(m.text()));
  p.on("pageerror", (e) => problems.push(String(e)));
  const say = (name) => p.getByRole("heading", { name }).waitFor(), shot = (n) => out && p.screenshot({ path: join(out, `phone${n}.png`) });
  const ok = (text, good = true) => { console.log(good ? "ok  " : "FAIL", text); if (!good) process.exitCode = 1; };

  await p.goto("http://127.0.0.1:8123/#" + code);
  await say("What would you like to do?"); await shot(1);
  ok("the code leaves the address bar", !p.url().includes("#"));
  await p.getByRole("button", { name: "Add a source" }).click();
  await p.getByRole("tab", { name: "Link" }).click();
  await p.getByLabel("Name").fill("Kitchen");
  await p.getByLabel("Playlist link").fill("http://10.0.2.2:8090/get.php?username=demo&password=bad");
  await p.getByText("holds a provider login").waitFor(); await shot(2);
  ok("a pasted link becomes a login");
  await p.getByRole("button", { name: "Send to TV" }).click();
  await say("Now confirm on your TV"); await rest(1000); key(OK);
  await p.getByText("The username or password is not right.").waitFor(); await shot(3);
  ok("a wrong password is explained and the form keeps its text", (await p.getByLabel("Username").inputValue()) === "demo");
  await p.getByRole("button", { name: "Back" }).click();
  await p.getByRole("button", { name: "Save a backup" }).click();
  await p.getByLabel("Choose a passphrase").fill("a long secret");
  await p.getByLabel("Type it again").fill("a long secret"); await shot(4);
  await p.getByRole("button", { name: "Save a backup" }).click();
  await say("Now confirm on your TV"); await rest(1000); key(OK);
  await say("Your backup is ready");
  const [file] = await Promise.all([p.waitForEvent("download"), p.getByRole("link", { name: "Save the file" }).click()]);
  ok("a backup arrives as " + file.suggestedFilename());
  const path = await file.path();
  const other = await b.newPage();
  await other.goto("http://127.0.0.1:8123/#" + code);
  await other.getByRole("heading", { name: "This code no longer works" }).waitFor();
  ok("a second phone is refused");
  await p.reload();
  await say("Type the code on your TV"); await shot(5);
  ok("a page without a code asks for it");
  ok("no errors in the page " + problems.filter((x) => !x.includes("410")).join(" "), !problems.some((x) => !x.includes("410")));
  ok("the backup is encrypted", (await import("node:fs")).readFileSync(path, "utf8").includes('"cipher":"AES-256-GCM"'));
} finally { await b.close(); adb("forward", "--remove", "tcp:8123"); }
