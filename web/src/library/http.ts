import { SourceError, type Problem } from "../core/models";

/** A page opened over HTTPS may not load plain HTTP addresses. */
export const securePage = () => globalThis.location?.protocol === "https:";

/** At most two requests run at a time for one source, and it backs off when the server is busy. */
export class Http {
  private running = 0;
  private readonly waiting: (() => void)[] = [];

  constructor(private readonly backoffMs = [1000, 3000], private readonly timeoutMs = 60_000) {}

  /** `read` gets the text while it is still arriving. */
  async get(url: string, read: (text: string) => void | Promise<void>, signal?: AbortSignal): Promise<void> {
    if (this.running >= 2) await new Promise<void>((go) => this.waiting.push(go)); else this.running++;
    try {
      for (let attempt = 0; ; attempt++) {
        const busy = await this.once(url, read, signal);
        if (!busy) return;
        if (attempt >= this.backoffMs.length) throw new SourceError(busy.problem);
        await new Promise((go) => setTimeout(go, Math.max(this.backoffMs[attempt]!, busy.waitMs)));
      }
    } finally {
      const next = this.waiting.shift();
      if (next) next(); else this.running--;
    }
  }

  private async once(url: string, read: (text: string) => void | Promise<void>, signal?: AbortSignal): Promise<{ problem: Problem; waitMs: number } | undefined> {
    if (securePage() && url.startsWith("http:")) throw new SourceError("NotEncrypted");
    // Stops when nothing has arrived for a while, not after a total time: large lists may take long.
    const quiet = new AbortController();
    let timer = setTimeout(() => quiet.abort(), this.timeoutMs);
    const alive = () => { clearTimeout(timer); timer = setTimeout(() => quiet.abort(), this.timeoutMs); };
    let started = false;
    try {
      const response = await fetch(url, { signal: signal ? AbortSignal.any([signal, quiet.signal]) : quiet.signal, credentials: "omit", referrerPolicy: "no-referrer", cache: "no-store" });
      started = true;
      const { status } = response;
      if (status === 429 || status === 503) return { problem: status === 429 ? "TooManyRequests" : "ServerError", waitMs: Math.min(30, Number(response.headers.get("Retry-After")) || 0) * 1000 };
      if (status === 401 || status === 403) throw new SourceError("Refused");
      if (status === 404 || status === 410) throw new SourceError("NotFound");
      if (!response.ok || !response.body) throw new SourceError("ServerError");
      const reader = (await unzipped(response.body)).pipeThrough(new TextDecoderStream()).getReader();
      for (;;) {
        const { done, value } = await reader.read();
        if (done) return undefined;
        alive();
        await read(value);
      }
    } catch (e) {
      if (e instanceof SourceError) throw e;
      if (signal?.aborted) throw e;
      if (quiet.signal.aborted) throw new SourceError("TimedOut");
      if (e instanceof TypeError) throw new SourceError(navigator.onLine === false ? "NoInternet" : started ? "Unreachable" : "BlockedOrUnreachable");
      throw e;
    } finally {
      clearTimeout(timer);
    }
  }

  async json(url: string, signal?: AbortSignal): Promise<Record<string, unknown>> {
    let text = "";
    await this.get(url, (part) => { text += part; if (text.length > 8 * 1024 * 1024) throw new SourceError("TooLarge"); }, signal);
    try {
      const value = JSON.parse(text) as unknown;
      if (typeof value === "object" && value && !Array.isArray(value)) return value as Record<string, unknown>;
    } catch { /* below */ }
    throw new SourceError("NotThisKind");
  }
}

/** Playlists are sometimes gzip files, whatever the server calls them. */
export async function unzipped(body: ReadableStream<Uint8Array<ArrayBuffer>>): Promise<ReadableStream<Uint8Array<ArrayBuffer>>> {
  const reader = body.getReader();
  const { value: first } = await reader.read();
  const all = new ReadableStream<Uint8Array<ArrayBuffer>>({
    start(c) { if (first) c.enqueue(first); else c.close(); },
    async pull(c) { const { done, value } = await reader.read(); if (done) c.close(); else c.enqueue(value); },
    cancel: (reason) => reader.cancel(reason),
  });
  return first?.[0] === 0x1f && first[1] === 0x8b ? all.pipeThrough(new DecompressionStream("gzip")) : all;
}
