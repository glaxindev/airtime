import { decode } from "./address";
import { hash } from "./hash";
import { SourceError, type ItemType } from "./models";
import { tidy, webLink } from "./names";

/** One playlist entry. `season` and `episode` are set for episodes, whose `name` is then the name of the series. */
export interface M3uEntry {
  type: ItemType; id: string; name: string; group?: string; url: string; number?: number; logo?: string; epgId?: string;
  userAgent?: string; referrer?: string; season?: number; episode?: number;
}

const MAX_LINE = 64 * 1024;
const FILM_TYPES = new Set("mp4 mkv avi mov m4v webm wmv flv".split(" "));
const PLAYABLE = new Set(["http", "https", "rtsp"]);
const EPISODE = /^(.*?)[\s._-]*\bS(\d{1,3})[\s._-]*E(\d{1,4})\b/i;
const PROVIDER_ID = /^[^/]+\/(?:(?:live|movie|series)\/[^/]+\/[^/]+\/(\d+)(?:\.\w+)?|[^/]+\/[^/]+\/(\d+)(?:\.ts)?)(?:\?.*)?$/;

/** Reads a playlist piece by piece. The text is not trusted: sizes are limited and only known kinds of link are kept. */
export class M3uReader {
  entries = 0;
  skipped = 0;
  private rest = "";
  private info?: string;
  private group?: string;
  private agent?: string;
  private referrer?: string;

  constructor(private readonly onEntry: (entry: M3uEntry) => void, private readonly maxEntries = 500_000) {}

  push(text: string) {
    const lines = (this.rest + text).split(/[\r\n]+/);
    this.rest = lines.pop()!.slice(0, MAX_LINE);
    for (const line of lines) this.line(line.slice(0, MAX_LINE));
  }
  end() { this.line(this.rest); this.rest = ""; }

  private reset() { this.info = this.group = this.agent = this.referrer = undefined; }

  private line(raw: string) {
    const line = raw.trim().replace(/^\uFEFF+/, "");
    if (!line) return;
    if (line[0] !== "#") {
      const entry = read(this.info, line, this.group, this.agent, this.referrer);
      this.reset();
      if (!entry) { this.skipped++; return; }
      if (++this.entries > this.maxEntries) throw new SourceError("TooLarge");
      return this.onEntry(entry);
    }
    const upper = line.slice(0, 24).toUpperCase();
    const value = () => line.slice(line.indexOf(":") + 1);
    if (upper.startsWith("#EXTINF:")) { this.reset(); this.info = value(); }
    else if (upper.startsWith("#EXTGRP:")) this.group = value().trim();
    else if (upper.startsWith("#EXTVLCOPT:")) {
      const [name, ...text] = value().split("=");
      const key = name!.trim().toLowerCase(), v = text.join("=").trim() || undefined;
      if (key === "http-user-agent") this.agent = v; else if (key === "http-referrer" || key === "http-referer") this.referrer = v;
    } else if (upper.startsWith("#EXT-X-TARGETDURATION") || upper.startsWith("#EXT-X-STREAM-INF")) throw new SourceError("NotThisKind"); // One stream, not a list.
  }
}

function read(info: string | undefined, line: string, extGroup?: string, extAgent?: string, extReferrer?: string): M3uEntry | undefined {
  const [url, ...after] = line.split("|") as [string, ...string[]];
  const [scheme, ...others] = url.split("://");
  const target = others.join("://");
  if (!others.length || !PLAYABLE.has(scheme!.toLowerCase()) || /[\s\p{Cc}]/u.test(url)) return undefined;
  const host = target.split(/[/?#:]/, 1)[0]!.toLowerCase();
  if (!host || host === "youtu.be" || host === "youtube.com" || host.endsWith(".youtube.com")) return undefined;
  const options: Record<string, string> = {};
  for (const p of after.join("|").split("&")) { const at = p.indexOf("="); if (at > 0) options[p.slice(0, at).toLowerCase()] = decode(p.slice(at + 1)); }

  const attributes: Record<string, string> = {};
  let label = "";
  if (info !== undefined) {
    const comma = nameStart(info);
    if (comma >= 0) label = info.slice(comma + 1);
    for (const m of (comma < 0 ? info : info.slice(0, comma)).matchAll(/([\w-]+)=(?:"([^"]*)"|'([^']*)'|([^\s,"']+))/g)) attributes[m[1]!.toLowerCase()] = (m[2] ?? m[3] ?? m[4] ?? "").trim();
  }
  const attribute = (...names: string[]) => names.map((n) => attributes[n]).find(Boolean);

  const path = target.split(/[?#]/, 1)[0]!;
  const file = path.includes("/") ? path.slice(path.lastIndexOf("/") + 1) : "";
  const ext = file.includes(".") ? file.slice(file.lastIndexOf(".") + 1).toLowerCase() : "";
  const name = tidy(label) || tidy(attribute("tvg-name") ?? "") || tidy(decode(file).replace(/\.[^.]*$/, "")) || host;
  const provider = PROVIDER_ID.exec(target);
  const episode = FILM_TYPES.has(ext) || url.includes("/series/") ? EPISODE.exec(name) : null;
  const number = attribute("tvg-chno", "channel-number");
  return {
    type: episode ? "series" : FILM_TYPES.has(ext) || url.includes("/movie/") ? "movie" : "live",
    id: provider?.[1] ?? provider?.[2] ?? hash(url), name: episode?.[1]?.trim() || name, group: tidy(attribute("group-title") ?? extGroup ?? "") || undefined, url,
    number: number && /^\d{1,9}$/.test(number) ? +number : undefined, logo: webLink(attribute("tvg-logo", "logo")), epgId: attribute("tvg-id"),
    userAgent: options["user-agent"] || extAgent || attribute("user-agent", "http-user-agent"),
    referrer: options.referer || options.referrer || extReferrer || attribute("referrer", "http-referrer", "http-referer"),
    season: episode ? +episode[2]! : undefined, episode: episode ? +episode[3]! : undefined,
  };
}

/** The name starts at the first comma that is not inside a quoted attribute value. */
function nameStart(info: string): number {
  let quote = "";
  for (let i = 0; i < info.length; i++) {
    const c = info[i]!;
    if (quote) { if (c === quote) quote = ""; } else if ((c === '"' || c === "'") && info[i - 1] === "=") quote = c; else if (c === ",") return i;
  }
  return quote ? info.lastIndexOf(",") : -1;
}
