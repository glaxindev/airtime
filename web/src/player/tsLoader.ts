import type Mpegts from "mpegts.js";

/**
 * Downloads a stream for mpegts.js. Its own loader waits for more data before it stops in Chrome, which
 * leaves the old connection open while the next one starts. This one stops at once.
 */
export function createTsLoader(mpegts: typeof Mpegts, end: AbortSignal, onOpenChange: (open: boolean) => void) {
  const { kIdle, kConnecting, kBuffering, kError, kComplete } = mpegts.LoaderStatus;

  return class TsLoader extends mpegts.BaseLoader {
    declare _status: number;
    private readonly request = new AbortController();

    constructor() {
      super("airtime-loader");
      end.addEventListener("abort", () => this.request.abort());
    }

    override get needStashBuffer() { return true; }

    override open(source: { url: string }, range: { from: number; to: number }) {
      void this.download(source.url, range.from);
    }

    override abort() {
      this.request.abort();
      this._status = kIdle;
    }

    override destroy() {
      this.abort();
      super.destroy();
    }

    private async download(url: string, from: number) {
      this._status = kConnecting;
      onOpenChange(true);
      let received = 0;
      try {
        const headers = from > 0 ? { Range: `bytes=${from}-` } : undefined;
        const response = await fetch(url, { signal: this.request.signal, headers });
        if (!response.ok || !response.body) return this.fail(mpegts.LoaderErrors.HTTP_STATUS_CODE_INVALID, response.status);
        const length = Number(response.headers.get("Content-Length") ?? 0);
        if (length) this.onContentLengthKnown?.(length);
        const reader = response.body.getReader();
        for (;;) {
          const { done, value } = await reader.read();
          if (this.request.signal.aborted) return;
          if (done) break;
          this._status = kBuffering;
          received += value.byteLength;
          this.onDataArrival?.(value.buffer, from + received - value.byteLength, received);
        }
        this._status = kComplete;
        this.onComplete?.(from, from + received - 1);
      } catch {
        if (!this.request.signal.aborted) this.fail(received ? mpegts.LoaderErrors.EARLY_EOF : mpegts.LoaderErrors.EXCEPTION, -1);
      } finally {
        onOpenChange(false);
      }
    }

    /** No message, because browser messages can contain the address, and so the login. */
    private fail(type: Mpegts.LoaderErrors[keyof Mpegts.LoaderErrors], code: number) {
      this._status = kError;
      this.onError?.(type as never, { code, msg: "" });
    }
  };
}
