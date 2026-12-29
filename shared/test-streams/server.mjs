// Local test server: endless live channels, clips with range support, a connection counter and a mock Xtream provider.
// Usage: node server.mjs [port]      Needs ffmpeg on the PATH and clips from generate.mjs.
import { spawn } from "node:child_process";
import { createReadStream, mkdirSync, readdirSync, rmSync, statSync } from "node:fs";
import { createServer } from "node:http";
import { networkInterfaces } from "node:os";
import { dirname, join, normalize, sep } from "node:path";
import { fileURLToPath } from "node:url";
import { ACCOUNTS, handleXtream, lapsed, moments } from "./xtream.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const port = Number(process.argv[2] ?? 8090);
const CHANNELS = { harbor: "harbor.mkv", lantern: "lantern.mkv", surround: "surround.mkv" };
const TYPES = { ".m3u8": "application/vnd.apple.mpegurl", ".ts": "video/mp2t", ".mp4": "video/mp4", ".mkv": "video/x-matroska", ".webm": "video/webm", ".json": "application/json", ".jpg": "image/jpeg" };

// Live MPEG-TS connections. Real accounts often allow one, so "mostAtOnce" must stay at 1.
const stats = { open: 0, mostAtOnce: 0, total: 0, log: [] };
const playing = new Set();
let failNext = 0; // set by /control?fail=N to test retries

const hlsDir = join(here, "loops", `hls-${port}`); // One for each running server
rmSync(hlsDir, { recursive: true, force: true });
mkdirSync(hlsDir, { recursive: true });
const loop = (file, out) => spawn("ffmpeg", ["-hide_banner", "-loglevel", "error", "-nostdin", "-re", "-stream_loop", "-1", "-i", join(here, "loops", file), "-c", "copy", ...out], { stdio: ["ignore", "pipe", "inherit"], cwd: hlsDir });
const hls = loop("northlight.mkv", ["-f", "hls", "-hls_time", "2", "-hls_list_size", "6", "-hls_flags", "delete_segments+omit_endlist", "index.m3u8"]);

function sendFile(req, res, root, name) {
  const path = normalize(join(root, name));
  if (!path.startsWith(root + sep)) return void res.writeHead(403).end();
  let size;
  try { size = statSync(path).size; } catch { return void res.writeHead(404).end(); }
  const type = TYPES[path.slice(path.lastIndexOf("."))] ?? "application/octet-stream";
  const range = /^bytes=(\d+)-(\d*)$/.exec(req.headers.range ?? "");
  const start = range ? Number(range[1]) : 0;
  const end = range && range[2] ? Math.min(Number(range[2]), size - 1) : size - 1;
  if (start >= size) return void res.writeHead(416, { "Content-Range": `bytes */${size}` }).end();
  res.writeHead(range ? 206 : 200, {
    "Content-Type": type, "Content-Length": end - start + 1, "Accept-Ranges": "bytes",
    ...(range && { "Content-Range": `bytes ${start}-${end}/${size}` }), ...(type.includes("mpegurl") && { "Cache-Control": "no-store" }),
  });
  if (req.method === "HEAD") return void res.end();
  createReadStream(path, { start, end }).on("error", () => res.destroy()).pipe(res);
}

const server = createServer((req, res) => {
  const url = new URL(req.url, "http://local");
  res.setHeader("Access-Control-Allow-Origin", "*");
  res.setHeader("Access-Control-Allow-Headers", "Range");
  res.setHeader("Access-Control-Expose-Headers", "Content-Range, Content-Length");
  if (req.method === "OPTIONS") return void res.writeHead(204).end();
  if (url.pathname === "/stats") return void res.setHeader("Content-Type", "application/json").end(JSON.stringify(stats));
  if (url.pathname === "/control") {
    if (url.searchParams.has("fail")) failNext = Number(url.searchParams.get("fail"));
    if (url.searchParams.has("drop")) for (const hangUp of [...playing]) hangUp(); // The server ends every live stream.
    if (url.searchParams.has("reset")) Object.assign(stats, { mostAtOnce: stats.open, total: 0, log: [] });
    return void res.end(`failNext=${failNext}\n`);
  }
  if (url.pathname === "/player_api.php" || url.pathname === "/get.php") return handleXtream(req, res, url);
  // /live/USER/PASS/ID.ts plays one of the loops; movies and episodes play a clip.
  const xtream = /^\/(live|movie|series)\/([^/]+)\/([^/]+)\/(\d+)\.(\w+)$/.exec(url.pathname);
  if (xtream) {
    const [, kind, user, pass, id, ext] = xtream;
    const account = ACCOUNTS[decodeURIComponent(user)];
    if (!account || decodeURIComponent(pass) !== (account.password ?? "demo")) return void res.writeHead(403).end();
    if (account.active && account.active >= (account.max ?? 1)) return void res.writeHead(403).end(); // Every stream is taken.
    if (account.lapsing) { if (!lapsed(user)) moments[user] = Date.now(); return void res.writeHead(403).end(); }
    if (kind !== "live") return sendFile(req, res, join(here, "bundle", "clips"), ext === "mkv" ? "subtitles.mkv" : "av1-aac.mp4");
    if (ext === "m3u8") return void res.writeHead(302, { Location: "/live/northlight/index.m3u8" }).end();
    url.pathname = `/live/${Object.keys(CHANNELS)[Number(id) % 3]}.ts`;
  }
  const live = /^\/live\/(\w+)\.ts$/.exec(url.pathname);
  if (live && CHANNELS[live[1]]) {
    if (failNext > 0) { failNext--; stats.log.push(`${live[1]} refused`); return void res.writeHead(503).end(); }
    const ff = loop(CHANNELS[live[1]], ["-f", "mpegts", "-mpegts_flags", "resend_headers", "pipe:1"]);
    stats.open++; stats.total++; stats.mostAtOnce = Math.max(stats.mostAtOnce, stats.open); stats.log.push(`${live[1]} open`);
    res.writeHead(200, { "Content-Type": "video/mp2t", "Cache-Control": "no-store" });
    ff.stdout.pipe(res);
    let closed = false;
    const hangUp = () => { ff.stdout.unpipe(res); res.end(); };
    playing.add(hangUp);
    const close = () => { if (closed) return; closed = true; playing.delete(hangUp); stats.open--; stats.log.push(`${live[1]} closed`); ff.kill(); res.destroy(); };
    res.on("close", close); ff.on("close", close);
    return;
  }
  if (url.pathname.startsWith("/live/northlight/")) return sendFile(req, res, hlsDir, url.pathname.slice("/live/northlight/".length));
  if (url.pathname.startsWith("/art/")) return sendFile(req, res, join(here, "..", "..", "docs", "design", "art"), url.pathname.slice(5));
  if (url.pathname.startsWith("/clips/")) return sendFile(req, res, join(here, "bundle", "clips"), url.pathname.slice(7));
  res.writeHead(404).end();
});
server.listen(port, "0.0.0.0", () => {
  console.log(`Ready on http://localhost:${port}  (${readdirSync(join(here, "bundle", "clips")).length} clips)`);
  for (const list of Object.values(networkInterfaces())) for (const a of list ?? []) if (a.family === "IPv4" && !a.internal) console.log(`On your network: http://${a.address}:${port}`);
});
for (const s of ["SIGINT", "SIGTERM"]) process.on(s, () => { hls.kill(); process.exit(0); });
process.on("exit", () => hls.kill());
