// Makes every test clip from generated pictures and tones. Needs ffmpeg on the PATH.
// Usage: node generate.mjs [--force]
import { spawn } from "node:child_process";
import { existsSync, mkdirSync, statSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const force = process.argv.includes("--force");
mkdirSync(join(here, "bundle", "clips"), { recursive: true });
mkdirSync(join(here, "loops"), { recursive: true });

const FONT = "../fonts/Figtree-SemiBold.ttf"; // relative: a Windows drive colon breaks drawtext
const FPS = 25;

// A dark picture with a sweeping bar, a running clock and the clip's name, so frozen or skipping video is obvious.
function picture(label, seconds, size = "1280x720") {
  const text = (t, y, s, c) => `drawtext=fontfile=${FONT}:text='${t}':x=80:y=${y}:fontsize=${s}:fontcolor=${c}`;
  return ["-f", "lavfi", "-t", String(seconds), "-i",
    `color=c=0x0B0C0E:s=${size}:r=${FPS},drawbox=x=0:y=ih-24:w=iw:h=24:color=0x1F2226:t=fill,` +
    `${text(label, 220, 56, "0xF4F5F6")},${text("%{pts\\:hms}", 310, 96, "0x7AA5FF")},` +
    `${text("|", 640, 60, "0x2563FF").replace("x=80", "x=mod(t*160\\,w)")}`];
}
// Six tones, one per speaker, so a missing channel can be heard.
const surround = (s) => ["-f", "lavfi", "-t", String(s), "-i",
  "aevalsrc='0.12*sin(2*PI*330*t)|0.12*sin(2*PI*392*t)|0.12*sin(2*PI*262*t)|0.2*sin(2*PI*55*t)|0.08*sin(2*PI*523*t)|0.08*sin(2*PI*659*t)':c=5.1:s=48000"];
const stereo = (s, hz = 330) => ["-f", "lavfi", "-t", String(s), "-i", `aevalsrc='0.12*sin(2*PI*${hz}*t)*(1+sin(PI*t))/2':c=stereo:s=48000`];

const h264 = ["-c:v", "libx264", "-preset", "veryfast", "-profile:v", "high", "-pix_fmt", "yuv420p", "-g", "50", "-bf", "2", "-b:v", "700k", "-maxrate", "900k", "-bufsize", "1800k"];
const aac = ["-c:a", "aac", "-b:a", "96k"];
const S = 20;

const srt = (words) => words.map((w, i) => `${i + 1}\n00:00:${String(i * 4 + 1).padStart(2, "0")},000 --> 00:00:${String(i * 4 + 4).padStart(2, "0")},000\n${w}\n`).join("\n");
writeFileSync(join(here, "loops", "en.srt"), srt(["The harbor lights come on.", "Something good is always on.", "Read this from your sofa.", "Third line, still in sync.", "Last line."]));
writeFileSync(join(here, "loops", "es.srt"), srt(["Se encienden las luces.", "Siempre hay algo bueno.", "Lee esto desde el sofá.", "Seguimos en sincronía.", "Última línea."]));

const jobs = [
  ["bundle/clips/mpeg2-mp2.ts", [...picture("MPEG-2 + MP2", S), ...stereo(S), "-c:v", "mpeg2video", "-b:v", "2500k", "-pix_fmt", "yuv420p", "-g", "15", "-c:a", "mp2", "-b:a", "192k"]],
  ["bundle/clips/h264-aac.ts", [...picture("H.264 + AAC", S), ...stereo(S), ...h264, ...aac]],
  ["bundle/clips/h264-ac3.ts", [...picture("H.264 + AC-3 5.1", S), ...surround(S), ...h264, "-c:a", "ac3", "-b:a", "384k"]],
  ["bundle/clips/h264-eac3.ts", [...picture("H.264 + E-AC-3 5.1", S), ...surround(S), ...h264, "-c:a", "eac3", "-b:a", "256k"]],
  ["bundle/clips/h264-dts.mkv", [...picture("H.264 + DTS 5.1", S), ...surround(S), ...h264, "-c:a", "dca", "-strict", "-2", "-b:a", "768k"]],
  ["bundle/clips/h264-truehd.mkv", [...picture("H.264 + TrueHD 5.1", S), ...surround(S), ...h264, "-c:a", "truehd", "-strict", "-2"]],
  ["bundle/clips/hevc-aac.ts", [...picture("HEVC + AAC", S), ...stereo(S), "-c:v", "libx265", "-preset", "veryfast", "-pix_fmt", "yuv420p", "-tag:v", "hvc1", "-x265-params", "log-level=error:keyint=50", "-b:v", "600k", ...aac]],
  ["bundle/clips/av1-aac.mp4", [...picture("AV1 + AAC", S), ...stereo(S), "-c:v", "libsvtav1", "-preset", "10", "-pix_fmt", "yuv420p", "-g", "50", "-b:v", "500k", ...aac, "-movflags", "+faststart"]],
  ["bundle/clips/vp9-opus.webm", [...picture("VP9 + Opus", S), ...stereo(S), "-c:v", "libvpx-vp9", "-deadline", "realtime", "-cpu-used", "8", "-pix_fmt", "yuv420p", "-b:v", "600k", "-c:a", "libopus", "-b:a", "96k"]],
  ["bundle/clips/subtitles.mkv", [...picture("Two languages", S), ...stereo(S, 330), ...stereo(S, 494), "-i", "loops/en.srt", "-i", "loops/es.srt",
    "-map", "0:v", "-map", "1:a", "-map", "2:a", "-map", "3:s", "-map", "4:s", ...h264, ...aac, "-c:s:0", "srt", "-c:s:1", "ass",
    "-metadata:s:a:0", "language=eng", "-metadata:s:a:1", "language=spa", "-metadata:s:s:0", "language=eng", "-metadata:s:s:1", "language=spa"]],
  // Sources the server repeats for ever as live channels. The clock restarts each time they repeat.
  ["loops/harbor.mkv", [...picture("Harbor One", 60), ...stereo(60, 262), ...h264, ...aac]],
  ["loops/lantern.mkv", [...picture("Lantern News", 60), ...stereo(60, 440), ...h264, "-c:a", "libmp3lame", "-b:a", "128k"]],
  ["loops/northlight.mkv", [...picture("Northlight", 60), ...stereo(60, 523), ...h264, ...aac]],
  ["loops/surround.mkv", [...picture("Harbor One Surround", 60), ...surround(60), ...h264, "-c:a", "ac3", "-b:a", "384k"]],
];

function run([out, args]) {
  if (!force && existsSync(join(here, out))) return Promise.resolve(`kept    ${out}`);
  return new Promise((resolve, reject) => {
    const p = spawn("ffmpeg", ["-hide_banner", "-loglevel", "error", "-nostdin", "-y", ...args, out], { cwd: here, stdio: ["ignore", "inherit", "pipe"] });
    let err = "";
    p.stderr.on("data", (d) => (err += d));
    p.on("error", reject);
    p.on("close", (c) => (c === 0 ? resolve(`created ${out} ${(statSync(join(here, out)).size / 1e6).toFixed(1)} MB`) : reject(new Error(`${out}: ${err.trim()}`))));
  });
}

const queue = [...jobs];
let failed = false;
await Promise.all(Array.from({ length: 3 }, async () => {
  for (let j; (j = queue.shift()); ) {
    try { console.log(await run(j)); } catch (e) { failed = true; console.error(e.message); }
  }
}));
process.exit(failed ? 1 : 0);
