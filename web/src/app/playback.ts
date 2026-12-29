import { SourceError, type Episode } from "../core/models";
import { library } from "../library/client";
import type { Group, Shown } from "../library/library";
import { EMPTY, kindOf, PlayerEngine, type PlaybackInfo } from "../player/engine";
import { back, changed, go, route, Store, volume } from "./state";

export interface Playing { sourceId: number; item: Shown; episode?: Episode; next?: Episode; group?: Group; place: number; preview: boolean; needsHeaders?: boolean; empty?: boolean }

export const playing = new Store<Playing | undefined>(undefined);
export const info = new Store<PlaybackInfo>(EMPTY);

/** The app has one video and one connection. Screens only decide where the picture is shown. */
export const video = document.createElement("video");
video.playsInline = true;
video.className = "video";
const engine = new PlayerEngine(video, (i) => void onInfo(i));
export { engine };
video.volume = volume.value;
video.addEventListener("volumechange", () => { if (!playing.value?.preview && !video.muted) volume.set(video.volume); });

let call = 0, checked = false;

async function onInfo(i: PlaybackInfo) {
  const before = info.value.phase, p = playing.value;
  info.set(i);
  if (!p || before === i.phase) return;
  if (i.phase === "playing" && p.item.type === "live") {
    if (!p.preview) void library.addRecent(p.sourceId, p.item).then(changed);
    const url = links[i.link];
    if (links.length > 1 && url) void library.remember(p.sourceId, { lastFormat: url.endsWith(".ts") ? "ts" : "m3u8" });
  }
  if (i.phase === "ended") { await save(true); if (p !== playing.value) return; if (p.next) void playNext(); else if (p.item.type !== "live") back(); }
  if (i.phase === "failed" && !checked && i.failure?.online !== false) {
    // Our own stream has ended, so any stream still counted belongs to another device.
    checked = true;
    const account = await library.checkAccount(p.sourceId).catch(() => undefined);
    if (account && info.value === i) info.set({ ...i, failure: { ...i.failure, ...account } });
  }
}

let links: string[] = [];
async function start(p: Playing, from: number, wait = 0) {
  const mine = ++call;
  checked = false;
  playing.set(p);
  engine.stop();
  video.muted = p.preview;
  if (wait) await new Promise((r) => setTimeout(r, wait));
  if (mine !== call) return;
  try {
    const source = (await library.sources()).find((s) => s.id === p.sourceId);
    const { urls, live, needsHeaders } = await library.playable(p.sourceId, p.episode ?? p.item, source?.lastFormat);
    if (mine !== call) return;
    links = urls;
    if (needsHeaders) playing.set({ ...p, needsHeaders });
    await engine.play({ links: urls.map((url) => ({ url, kind: kindOf(url) })), live }, from);
  } catch (e) {
    if (mine === call) info.set({ ...EMPTY, phase: "failed", failure: { online: e instanceof SourceError && e.problem === "NoInternet" ? false : navigator.onLine } });
  }
}

const same = (p: Playing | undefined, sourceId: number, item: Shown) => p?.sourceId === sourceId && p.item.type === item.type && p.item.id === item.id;
const running = () => !["idle", "failed", "ended"].includes(info.value.phase);

/** Plays a channel beside the list, without sound. */
export function preview(sourceId: number, item: Shown, group: Group, place: number) {
  if (same(playing.value, sourceId, item) && running()) return;
  void start({ sourceId, item, group, place, preview: true }, 0);
}

/** Opens the player. A channel that is already in the preview goes on without a new connection. */
export async function watch(sourceId: number, item: Shown, list?: { group: Group; place: number }, episodeId?: string, fresh = false) {
  const place = list?.place ?? -1, now = playing.value;
  if (now && same(now, sourceId, item) && item.type === "live" && running()) {
    playing.set({ ...now, preview: false, group: list?.group ?? now.group, place: list ? place : now.place });
    video.muted = false;
    void library.addRecent(sourceId, item).then(changed);
    return go("watch", sourceId);
  }
  engine.stop();
  playing.set({ sourceId, item, group: list?.group, place, preview: false });
  go("watch", sourceId);
  if (item.type === "live") return start({ sourceId, item, group: list?.group, place, preview: false }, 0);
  const mine = ++call;
  const s = await library.start(sourceId, item, episodeId).catch(() => undefined);
  if (mine !== call) return;
  const p: Playing = { sourceId, item, episode: s?.episode, next: s?.next, place, preview: false };
  if (item.type === "series" && !s?.episode) return playing.set({ ...p, empty: true });
  return start(p, fresh ? 0 : s?.seconds ?? 0);
}

export async function playNext() {
  const p = playing.value;
  if (!p?.next) return;
  await save();
  const s = await library.start(p.sourceId, p.item, p.next.id);
  void start({ ...p, episode: s.episode, next: s.next }, s.seconds);
}

/** The next or previous channel in the list where watching began. Quick presses open only the last one. */
export async function zap(step: number) {
  const p = playing.value;
  if (!p?.group || p.item.type !== "live") return;
  const { total } = await library.rows(p.sourceId, "live", p.group, 0, 1);
  if (total < 2) return;
  const from = (playing.value ?? p).place;
  const place = (from + step + total) % total;
  const row = (await library.rows(p.sourceId, "live", p.group, place, 1)).rows[0];
  if (row && !row.missing) void start({ ...p, item: row, place }, 0, 220);
}

export function retry() { const p = playing.value; if (p) void start(p, video.currentTime || 0); }

export async function save(ended = false) {
  const p = playing.value;
  if (!p || p.item.type === "live" || !(video.duration > 0)) return;
  await library.saveProgress(p.sourceId, p.item, p.episode?.id ?? "", ended ? video.duration : video.currentTime, video.duration);
}
setInterval(() => { if (info.value.phase === "playing") void save(); }, 10_000);
window.addEventListener("pagehide", () => void save());

/** Leaving the player ends the stream, except for the preview on the Live page. */
export function leave(keepPreview: boolean) {
  const p = playing.value;
  if (!p) return;
  void save().then(changed);
  if (keepPreview && p.item.type === "live" && running()) { video.muted = true; playing.set({ ...p, preview: true }); return; }
  stop();
}
export function stop() { call++; engine.stop(); playing.set(undefined); }

/** A page that is opened again has nothing to play. */
if (route.value.page === "watch") go("home", route.value.id, true);
