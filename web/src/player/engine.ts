import type Hls from "hls.js";
import type Mpegts from "mpegts.js";
import { nextAttempt, type Failure } from "../core/playback";
import { securePage } from "../library/http";
import { createTsLoader } from "./tsLoader";

export type Phase = "idle" | "loading" | "playing" | "paused" | "buffering" | "retrying" | "ended" | "failed";

/** What is playing and how. Contains no addresses, so it is safe to show. */
export interface PlaybackInfo {
  phase: Phase;
  startMs?: number;
  engine?: string;
  size?: string;
  quality?: string;
  dropped: number;
  stalls: number;
  retries: number;
  error?: string;
  /** Which link is playing, so the app can start with it next time. */
  link: number;
  failure?: Failure;
  /** What can be chosen in this stream. Empty when there is no choice. -1 stands for automatic quality, and for no subtitles. */
  qualities: Choice[]; chosenQuality: number;
  sounds: Choice[]; chosenSound: number;
  subtitles: Choice[]; chosenSubtitle: number;
}
export interface Choice { id: number; name: string }

export type Kind = "hls" | "ts" | "native";
/** The same stream in one or more formats, best first. */
export interface Media { links: { url: string; kind: Kind }[]; live: boolean }

/** Which player opens it. "native" means the browser's own. */
export function kindOf(url: string): Kind {
  const path = new URL(url).pathname;
  return path.endsWith(".m3u8") ? "hls" : path.endsWith(".ts") ? "ts" : "native";
}

export const EMPTY: PlaybackInfo = { phase: "idle", dropped: 0, stalls: 0, retries: 0, link: 0, qualities: [], chosenQuality: -1, sounds: [], chosenSound: 0, subtitles: [], chosenSubtitle: -1 };
/** After steady play a stream gets its full set of retries again. */
const STEADY_MS = 10_000;
/** Browsers do not say when a connection has really gone, so give the old one a moment to close. */
const CLOSE_WAIT_MS = 150;

/** One reusable player on one video element. The previous stream is always stopped before the next one opens. */
export class PlayerEngine {
  private hls?: Hls;
  private ts?: Mpegts.Player;
  private tsEnd = new AbortController();
  private run = 0; // Changes on every play or stop, so late callbacks from an old stream are ignored.
  private requestedAt = 0;
  private retryTimer?: number;
  private connected = false;
  private closedAt = -Infinity;
  private media?: Media;
  private tries = 0;
  private playingSince?: number;
  private holdTimer?: number;
  private info: PlaybackInfo = EMPTY;
  private readonly off = new AbortController();

  constructor(private readonly video: HTMLVideoElement, private readonly onChange: (info: PlaybackInfo) => void) {
    const on = (name: string, fn: () => void) => video.addEventListener(name, fn, { signal: this.off.signal });
    on("playing", () => {
      if (!this.active || this.holdTimer) return;
      this.playingSince ??= performance.now();
      this.set({ phase: "playing", error: undefined });
    });
    on("pause", () => this.active && !video.ended && this.set({ phase: "paused" }));
    on("ended", () => {
      if (!this.active) return;
      if (this.media?.live) this.recover("STREAM_ENDED", {}); else this.set({ phase: "ended" }); // A live channel has no end, so the server hung up.
    });
    // Starts again by itself when the internet returns.
    window.addEventListener("online", () => { if (this.info.phase === "failed" && this.info.failure?.online === false && this.media) void this.play(this.media); }, { signal: this.off.signal });
    on("resize", () => this.active && this.set({ size: `${video.videoWidth}x${video.videoHeight}` }));
    on("waiting", () => {
      if (this.active && this.info.phase === "playing") {
        this.set({ phase: "buffering", stalls: this.info.stalls + 1 });
        if (this.media?.live) this.hold();
      }
    });
    on("timeupdate", () => {
      const dropped = video.getVideoPlaybackQuality?.().droppedVideoFrames ?? 0;
      if (this.active && dropped !== this.info.dropped) this.set({ dropped });
    });
    on("error", () => {
      if (this.active && !this.hls && !this.ts) {
        // A file in a container that browsers do not open fails the same way as a missing file, so its name decides.
        const path = this.media ? new URL(this.media.links[this.info.link]!.url).pathname : "";
        this.recover(video.error?.code === 4 ? "NOT_OPENED" : "MEDIA_ERROR", { format: video.error?.code === 4 && /\.(mkv|avi|wmv|flv|mpe?g|divx|vob)$/i.test(path) });
      }
    });
  }

  private get active() { return !["idle", "failed", "retrying"].includes(this.info.phase); }
  private set(change: Partial<PlaybackInfo>) {
    this.info = { ...this.info, ...change };
    this.onChange(this.info);
  }

  async play(media: Media, from = 0) {
    this.stop();
    this.media = media;
    this.tries = 0;
    this.requestedAt = performance.now();
    this.set({ phase: "loading" });
    const run = this.run;
    const wait = this.closedAt + CLOSE_WAIT_MS - performance.now();
    if (wait > 0) await new Promise((done) => setTimeout(done, wait));
    if (run === this.run) await this.open(from);
  }

  /** Waits for a little more after each stall, so a weak connection stops stuttering. */
  private hold() {
    const { video } = this;
    const needed = Math.min(3 * this.info.stalls, 5);
    const until = performance.now() + 10_000;
    video.playbackRate = 0;
    clearInterval(this.holdTimer);
    this.holdTimer = window.setInterval(() => {
      const ahead = video.buffered.length ? video.buffered.end(video.buffered.length - 1) - video.currentTime : 0;
      if (ahead < needed && performance.now() < until) return;
      this.release();
      if (this.active && !video.paused && ahead > 0) this.set({ phase: "playing" });
    }, 200);
  }
  private release() {
    clearInterval(this.holdTimer);
    this.holdTimer = undefined;
    this.video.playbackRate = 1;
  }

  /** Two more tries, then the other format, then an explanation. */
  private recover(reason: string, failure: Failure, retryable = true) {
    const { media } = this;
    if (!media) return;
    const position = media.live ? 0 : this.video.currentTime;
    this.close();
    if (this.playingSince && performance.now() - this.playingSince > STEADY_MS) this.tries = 0;
    this.playingSince = undefined;
    const online = navigator.onLine;
    const next = online ? nextAttempt(this.info.link, ++this.tries, media.links.length, retryable) : undefined;
    if (!next) return this.fail(reason, { ...failure, online });
    if (next.format !== this.info.link) this.tries = 0;
    this.set({ phase: "retrying", retries: this.info.retries + 1, error: reason, link: next.format });
    this.retryTimer = window.setTimeout(() => { this.set({ phase: "loading" }); void this.open(position); }, Math.max(next.waitMs, CLOSE_WAIT_MS));
  }

  private async open(position = 0) {
    if (!navigator.onLine) return this.fail("NO_INTERNET", { online: false });
    const { live, links } = this.media!;
    const { kind, ...link } = links[this.info.link]!;
    // A secure page may only load secure addresses, so try that.
    const url = securePage() ? link.url.replace(/^http:/, "https:") : link.url;
    const blocked = url !== link.url;
    const run = ++this.run;
    const { video } = this;
    /** Status 0 or less means no answer reached the page: often the server does not allow web pages. */
    const failed = (reason: string, http?: number) => {
      if (run === this.run) this.recover(reason, http && http > 0 ? { http } : { blocked: blocked || (http !== undefined && this.info.startMs === undefined) });
    };
    if (position) video.addEventListener("loadedmetadata", () => { if (run === this.run) video.currentTime = position; }, { once: true });
    const firstFrame = () => {
      if (run === this.run && this.info.startMs === undefined) this.set({ startMs: Math.round(performance.now() - this.requestedAt) });
    };
    if ("requestVideoFrameCallback" in video) video.requestVideoFrameCallback(firstFrame);
    else (video as HTMLVideoElement).addEventListener("loadeddata", firstFrame, { once: true });

    if (kind === "hls") {
      const { default: HlsPlayer } = await import("hls.js");
      if (run !== this.run) return;
      if (HlsPlayer.isSupported()) {
        const hls = new HlsPlayer({ maxBufferLength: 20, backBufferLength: 30 });
        this.hls = hls;
        let recovered = false;
        hls.on(HlsPlayer.Events.LEVEL_SWITCHED, (_, d) => {
          const level = hls.levels[d.level];
          // A stream with a single quality often does not describe it.
          if (level?.height) this.set({ quality: `${level.height}p, ${Math.round(level.bitrate / 1000)} kbps, ${hls.levels.length} qualities` });
        });
        const tracks = () => run === this.run && this.set({
          qualities: hls.levels.length > 1 ? hls.levels.map((l, id) => ({ id, name: l.height ? `${l.height}p` : `${Math.round(l.bitrate / 1000)} kbps` })) : [],
          sounds: hls.audioTracks.length > 1 ? hls.audioTracks.map((a, id) => ({ id, name: a.name || a.lang || `${id + 1}` })) : [], chosenSound: Math.max(0, hls.audioTrack),
          subtitles: hls.subtitleTracks.map((s, id) => ({ id, name: s.name || s.lang || `${id + 1}` })), chosenSubtitle: hls.subtitleTrack,
        });
        for (const e of [HlsPlayer.Events.MANIFEST_PARSED, HlsPlayer.Events.AUDIO_TRACKS_UPDATED, HlsPlayer.Events.SUBTITLE_TRACKS_UPDATED, HlsPlayer.Events.AUDIO_TRACK_SWITCHED, HlsPlayer.Events.SUBTITLE_TRACK_SWITCH] as const) hls.on(e, tracks);
        hls.on(HlsPlayer.Events.ERROR, (_, d) => {
          if (!d.fatal) return;
          if (d.type === HlsPlayer.ErrorTypes.MEDIA_ERROR && !recovered) { recovered = true; hls.recoverMediaError(); return; }
          failed(d.details.toUpperCase(), d.type === HlsPlayer.ErrorTypes.NETWORK_ERROR ? (d.response?.code ?? 0) : undefined);
        });
        hls.loadSource(url);
        hls.attachMedia(video);
        this.set({ engine: "hls.js" });
      } else {
        video.src = url;
        this.set({ engine: "Browser HLS" });
      }
    } else if (kind === "ts") {
      const { default: mpegts } = await import("mpegts.js");
      if (run !== this.run) return;
      if (!mpegts.isSupported()) return this.recover("MPEG_TS_NOT_SUPPORTED", { format: true }, false);
      mpegts.LoggingControl.enableAll = false; // Its log lines contain addresses, and so logins.
      const ts = mpegts.createPlayer(
        { type: "mpegts", url, isLive: live, cors: true },
        { customLoader: createTsLoader(mpegts, this.tsEnd.signal, (open) => { this.connected = open; }) as never, enableStashBuffer: !live, lazyLoad: false, liveBufferLatencyChasing: live, liveBufferLatencyMaxLatency: 6, liveBufferLatencyMinRemain: 2, autoCleanupSourceBuffer: true },
      );
      this.ts = ts;
      ts.on(mpegts.Events.ERROR, (type: string, detail: string, info?: { code?: number }) => {
        // The browser has no decoder for this picture or sound (NotSupportedError). Another try would end the same way.
        if (run === this.run && info?.code === 9 && type === mpegts.ErrorTypes.MEDIA_ERROR) return this.recover("FORMAT_NOT_SUPPORTED", { format: true }, false);
        failed(detail.toUpperCase(), type === mpegts.ErrorTypes.NETWORK_ERROR ? (info?.code ?? 0) : undefined);
      });
      if (live) ts.on(mpegts.Events.LOADING_COMPLETE, () => failed("STREAM_ENDED"));
      ts.attachMediaElement(video);
      ts.load();
      this.set({ engine: "mpegts.js" });
    } else {
      video.src = url;
      this.set({ engine: "Browser" });
    }
    video.play().catch((e: DOMException) => {
      if (run === this.run && e.name === "NotAllowedError") this.set({ phase: "paused" }); // The browser wants a click first.
    });
  }

  private fail(error: string, failure: Failure) {
    this.set({ phase: "failed", error, failure });
  }

  /** Ends the network connection as well as the picture. */
  private close() {
    this.release();
    this.run++;
    if (this.connected || this.hls || this.ts || this.video.src) this.closedAt = performance.now();
    this.hls?.destroy();
    this.hls = undefined;
    const { ts } = this, clear = () => { this.video.removeAttribute("src"); this.video.load(); };
    this.ts = undefined;
    if (!ts) return clear();
    // The connection ends now. The player goes after the messages it has already sent, or they would find nothing there.
    this.tsEnd.abort();
    this.tsEnd = new AbortController();
    queueMicrotask(() => { ts.destroy(); clear(); });
  }

  stop() {
    clearTimeout(this.retryTimer);
    this.media = undefined;
    this.playingSince = undefined;
    this.info = EMPTY;
    this.close();
    this.onChange(this.info);
  }

  chooseQuality(id: number) { if (this.hls) { this.hls.nextLevel = id; this.set({ chosenQuality: id }); } }
  chooseSound(id: number) { if (this.hls) this.hls.audioTrack = id; }
  chooseSubtitle(id: number) { if (this.hls) { this.hls.subtitleDisplay = id >= 0; this.hls.subtitleTrack = id; } }

  togglePause() {
    if (this.video.paused) void this.video.play();
    else this.video.pause();
  }

  dispose() {
    this.stop();
    this.off.abort();
  }
}
