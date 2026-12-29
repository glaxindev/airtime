export type Json = Record<string, unknown>;
const MAX_RECORD = 256 * 1024;

const parse = (text: string): Json | undefined => {
  try { const v = JSON.parse(text) as unknown; return isObject(v) ? v : undefined; } catch { return undefined; }
};
const isObject = (v: unknown): v is Json => typeof v === "object" && v !== null && !Array.isArray(v);

/**
 * Reads a huge list one record at a time. A record that cannot be read is skipped and counted; the rest still arrive.
 * Works for `[{...},{...}]` and for `{"0":{...},"1":{...}}`. The Android app has the same code in JsonRecords.kt.
 */
export class RecordReader {
  skipped = 0;
  private record = ""; // Text of the open record from earlier pieces.
  private open = false;
  private depth = 0;
  private inString = false;
  private escaped = false;
  private lost = false; // After a runaway record, skip to the next "},{".
  private last = "";
  private beforeLast = "";

  constructor(private readonly onRecord: (record: Json) => void) {}

  push(text: string) {
    let from = 0; // Where the open record starts in this piece.
    for (let i = 0; i < text.length; i++) {
      const c = text[i]!;
      if (this.lost) {
        if (c === "{" && this.last === "," && this.beforeLast === "}") this.lost = false;
        else {
          if (c.trim()) { this.beforeLast = this.last; this.last = c; }
          continue;
        }
      }
      if (this.inString) {
        if (this.escaped) this.escaped = false;
        else if (c === "\\") this.escaped = true;
        else if (c === '"') this.inString = false;
      } else if (c === '"') this.inString = true;
      else if (c === "{" || c === "[") {
        if (++this.depth === 2 && c === "{") { this.open = true; this.record = ""; from = i; }
      } else if (c === "}" || c === "]") {
        if (--this.depth === 1 && this.open) { this.finish(this.record + text.slice(from, i + 1)); }
      }
      if (this.open && this.record.length + i - from > MAX_RECORD) {
        this.finish(this.record + text.slice(from, i + 1));
        this.depth = 1; this.inString = this.escaped = false; this.lost = true;
      }
    }
    if (this.open) this.record += text.slice(from);
  }

  end() { if (this.open) this.finish(this.record); }

  private finish(text: string) {
    this.open = false;
    this.record = "";
    const whole = parse(text);
    if (whole) return this.onRecord(whole);
    // A missing quote or bracket swallows the records after it. Separate them again.
    for (const part of text.split(/,\s*(?=\{\s*")/)) {
      const one = parse(part) ?? parse(part.slice(0, part.lastIndexOf("}") + 1)) ?? parse(`${part.trimEnd().replace(/[,\]]+$/, "")}}`);
      if (one) this.onRecord(one); else this.skipped++;
    }
  }
}

/** Providers mix up text and numbers, so every read accepts both. */
export function text(o: Json | undefined, ...keys: string[]): string | undefined {
  for (const k of keys) {
    const v = o?.[k];
    const s = typeof v === "string" ? v.trim() : typeof v === "number" || typeof v === "boolean" ? String(v) : "";
    if (s) return s;
  }
  return undefined;
}
export function decimal(o: Json | undefined, ...keys: string[]): number | undefined {
  for (const k of keys) { const s = text(o, k); if (s !== undefined && Number.isFinite(+s)) return +s; }
  return undefined;
}
export const whole = (o: Json | undefined, ...keys: string[]) => { const n = decimal(o, ...keys); return n === undefined ? undefined : Math.trunc(n); };
/** An id as text, so 10007 and 10007.0 and "10007" are the same. */
export const id = (o: Json, key: string) => text(o, key)?.replace(/\.0$/, "");
export const object = (v: unknown) => (isObject(v) ? v : undefined);
/** Lists arrive as arrays, or as objects keyed by number. */
export const records = (v: unknown): Json[] => (Array.isArray(v) ? v : isObject(v) ? Object.values(v) : []).filter(isObject);
