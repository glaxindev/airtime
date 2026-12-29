import type Hls from "hls.js";
import type Mpegts from "mpegts.js";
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
}

const EMPTY: PlaybackInfo = { phase: "idle", dropped: 0, stalls: 0, retries: 0 };
const RETRY_WAITS_MS = [1000, 2500];
/** Browsers do not say when a connection has really gone, so give the old one a moment to close. */
const CLOSE_WAIT_MS = 150;

/** One reusable player on one video element. The previous stream is always stopped before the next one opens. */
export class PlayerEngine {
  private hls?: Hls;
  private ts?: Mpegts.Player;
  private run = 0; // Changes on every play or stop, so late callbacks from an old stream are ignored.
  private requestedAt = 0;
  private retryTimer?: number;
  private connected = false;
  private closedAt = -Infinity;
  private info: PlaybackInfo = EMPTY;
  private readonly off = new AbortController();

  constructor(private readonly video: HTMLVideoElement, private readonly onChange: (info: PlaybackInfo) => void) {
    const on = (name: string, fn: () => void) => video.addEventListener(name, fn, { signal: this.off.signal });
    on("playing", () => this.active && this.set({ phase: "playing", error: undefined }));
    on("pause", () => this.active && !video.ended && this.set({ phase: "paused" }));
    on("ended", () => this.active && this.set({ phase: "ended" }));
    on("resize", () => this.active && this.set({ size: `${video.videoWidth}x${video.videoHeight}` }));
    on("waiting", () => {
      if (this.active && this.info.phase === "playing") this.set({ phase: "buffering", stalls: this.info.stalls + 1 });
    });
    on("timeupdate", () => {
      const dropped = video.getVideoPlaybackQuality?.().droppedVideoFrames ?? 0;
      if (this.active && dropped !== this.info.dropped) this.set({ dropped });
    });
    on("error", () => {
      if (this.active && !this.hls && !this.ts) this.fail(video.error?.code === 4 ? "FORMAT_NOT_SUPPORTED" : "MEDIA_ERROR");
    });
  }

  private get active() { return !["idle", "failed", "retrying"].includes(this.info.phase); }
  private set(change: Partial<PlaybackInfo>) {
    this.info = { ...this.info, ...change };
    this.onChange(this.info);
  }

  async play(url: string, kind: "hls" | "ts" | "native", live: boolean) {
    this.stop();
    this.requestedAt = performance.now();
    this.set({ phase: "loading" });
    const run = this.run;
    const wait = this.closedAt + CLOSE_WAIT_MS - performance.now();
    if (wait > 0) await new Promise((done) => setTimeout(done, wait));
    if (run === this.run) await this.open(url, kind, live);
  }

  private async open(url: string, kind: "hls" | "ts" | "native", live: boolean) {
    const run = ++this.run;
    const { video } = this;
    const failed = (reason: string) => {
      if (run !== this.run) return;
      this.close();
      if (this.info.retries >= RETRY_WAITS_MS.length) return this.fail(reason);
      const wait = RETRY_WAITS_MS[this.info.retries];
      this.set({ phase: "retrying", retries: this.info.retries + 1, error: reason });
      this.retryTimer = window.setTimeout(() => { this.set({ phase: "loading" }); void this.open(url, kind, live); }, wait);
    };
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
        hls.on(HlsPlayer.Events.LEVEL_SWITCHED, (_, d) => {
          const level = hls.levels[d.level];
          // A stream with a single quality often does not describe it.
          if (level?.height) this.set({ quality: `${level.height}p, ${Math.round(level.bitrate / 1000)} kbps, ${hls.levels.length} qualities` });
        });
        hls.on(HlsPlayer.Events.ERROR, (_, d) => {
          if (!d.fatal) return;
          if (d.type === HlsPlayer.ErrorTypes.MEDIA_ERROR && this.info.retries === 0) { this.set({ retries: 1 }); hls.recoverMediaError(); return; }
          failed(d.details.toUpperCase());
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
      if (!mpegts.isSupported()) return this.fail("MPEG_TS_NOT_SUPPORTED");
      mpegts.LoggingControl.enableAll = false; // Its log lines contain addresses, and so logins.
      const ts = mpegts.createPlayer(
        { type: "mpegts", url, isLive: live, cors: true },
        { customLoader: createTsLoader(mpegts, (open) => { this.connected = open; }) as never, enableStashBuffer: !live, lazyLoad: false, liveBufferLatencyChasing: live, liveBufferLatencyMaxLatency: 6, liveBufferLatencyMinRemain: 2, autoCleanupSourceBuffer: true },
      );
      this.ts = ts;
      ts.on(mpegts.Events.ERROR, (_type: string, detail: string) => failed(detail.toUpperCase()));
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

  private fail(error: string) {
    this.close();
    this.set({ phase: "failed", error });
  }

  /** Ends the network connection as well as the picture. */
  private close() {
    this.run++;
    if (this.connected || this.hls || this.video.src) this.closedAt = performance.now();
    this.hls?.destroy();
    this.hls = undefined;
    this.ts?.destroy();
    this.ts = undefined;
    this.video.removeAttribute("src");
    this.video.load();
  }

  stop() {
    clearTimeout(this.retryTimer);
    this.info = EMPTY;
    this.close();
    this.onChange(this.info);
  }

  togglePause() {
    if (this.video.paused) void this.video.play();
    else this.video.pause();
  }

  dispose() {
    this.stop();
    this.off.abort();
  }
}
