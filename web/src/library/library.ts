import { fillLogin, parseAddress, playerApi, xtreamLink } from "../core/address";
import { SourceError, type Episode, type ItemType, type Login, type Programme } from "../core/models";
import { cleanName } from "../core/names";
import { findSaved, liveFormats, type SavedKey } from "../core/playback";
import { readAccount, readEpisodes, readProgrammes } from "../core/xtream";
import { AirtimeDb, type CategoryRow, type ItemRow, type SourceRow } from "./db";
import { Http, securePage } from "./http";
import { Importer, type ImportCount } from "./importer";

const LAST = "\uffff";

/** Links to try in order. `needsHeaders` means the channel wants values that a browser will not send. */
export interface Playable { urls: string[]; live: boolean; needsHeaders: boolean }
interface SearchList { libraryId: number; type: ItemType; items: number; names: string[]; hidden: Uint8Array }

/** Everything about sources and libraries. Runs in a worker, so the page never waits for it. */
export class Library {
  readonly importer: Importer;
  private readonly guide = new Map<string, { until: number; list: Programme[] }>();
  private readonly lists = new Map<string, SearchList>();

  constructor(readonly db = new AirtimeDb(), private readonly http = new Http()) { this.importer = new Importer(db, http); }

  /** Checks the login before saving anything. Tries HTTPS first, because a secure page cannot load anything else. */
  async addXtream(name: string, address: string, login: Login): Promise<number> {
    if (securePage() && address.startsWith("http:")) {
      const secure = [address.replace("http:", "https:"), address.replace(/^http:(.*?)(:\d+)?$/, "https:$1")];
      for (const a of new Set(secure)) try { return await this.addXtream(name, a, login); } catch (e) { if (!(e instanceof SourceError) || e.problem !== "BlockedOrUnreachable") throw e; }
      throw new SourceError("NotEncrypted");
    }
    const account = readAccount(await this.http.json(playerApi(address, login)), Date.now() / 1000);
    if (account.status !== "active") throw new SourceError(({ expired: "Expired", banned: "Banned", disabled: "Disabled" } as const)[account.status]);
    const { status, expires, max, active, formats } = account;
    return await this.db.sources.add({ kind: "xtream", name, address, ...login, status, expires, max, active, formats }) as number;
  }

  async addPlaylist(name: string, link: string, kind: "m3u" | "free" = "m3u"): Promise<number> {
    const address = parseAddress(link);
    if (!address) throw new SourceError("Unreachable");
    return await this.db.sources.add({ kind, name, address: address.server, link: link.trim(), formats: [] }) as number;
  }

  sources = async () => (await this.db.sources.toArray()).map(({ password: _, link: _link, ...rest }) => rest);

  async refresh(sourceId: number, type: ItemType, onProgress?: (saved: number) => void): Promise<ImportCount> {
    const source = await this.source(sourceId);
    try {
      const count = source.kind === "xtream"
        ? await this.importer.xtream(sourceId, type, source.address, loginOf(source)!, onProgress)
        : (await this.importer.m3u(sourceId, loginOf(source), (read) => this.http.get(source.link!, read), onProgress))[type];
      await this.db.sources.update(sourceId, { lastRefresh: Date.now(), problem: undefined });
      return count;
    } catch (e) {
      if (e instanceof SourceError) await this.db.sources.update(sourceId, { problem: e.problem });
      throw e;
    }
  }

  /** The library in use, or during the very first import the one being filled, so channels show at once. */
  private async current(sourceId: number, type: ItemType) {
    const all = await this.db.libraries.where({ sourceId, type }).toArray();
    return all.sort((a, b) => b.ready - a.ready || b.id - a.id)[0];
  }

  private async choices(sourceId: number, type: ItemType) {
    return new Map((await this.db.categoryChoices.where({ sourceId }).toArray()).filter((c) => c.type === type).map((c) => [c.categoryId, c]));
  }

  async categories(sourceId: number, type: ItemType): Promise<CategoryRow[]> {
    const library = await this.current(sourceId, type);
    if (!library) return [];
    const choices = await this.choices(sourceId, type);
    const order = (c: CategoryRow) => { const u = choices.get(c.id); return [u?.pinned ? 0 : 1, u?.position ?? c.position] as const; };
    return (await this.db.categories.where("[libraryId+id]").between([library.id, ""], [library.id, LAST]).toArray())
      .filter((c) => !(choices.get(c.id)?.hidden ?? c.adult))
      .sort((a, b) => { const x = order(a), y = order(b); return x[0] - y[0] || x[1] - y[1]; });
  }

  async inCategory(sourceId: number, type: ItemType, categoryId: string, limit: number, offset = 0): Promise<ItemRow[]> {
    const library = await this.current(sourceId, type);
    return library ? this.db.items.where("[libraryId+categoryId+position]").between([library.id, categoryId, 0], [library.id, categoryId, Infinity]).offset(offset).limit(limit).toArray() : [];
  }

  /** Every word must start a word of the name. Names that begin with the text come first, then shorter ones. */
  async search(sourceId: number, query: string, limit = 60): Promise<ItemRow[]> {
    const clean = cleanName(query);
    const words = clean.split(" ").filter((w) => /[\p{L}\p{N}]/u.test(w)).map((w) => ` ${w}`);
    if (!words.length) return [];
    const found: { list: SearchList; at: number; score: number }[] = [];
    for (const type of ["live", "movie", "series"] as const) {
      const list = await this.searchList(sourceId, type);
      if (!list) continue;
      for (let at = 0; at < list.names.length; at++) {
        const name = list.names[at]!;
        if (list.hidden[at] || !words.every((w) => name.includes(w))) continue;
        found.push({ list, at, score: (name.startsWith(` ${clean}`) ? 0 : 1000) + name.length });
      }
    }
    found.sort((a, b) => a.score - b.score);
    const rows = await this.db.items.bulkGet(found.slice(0, limit).map((f) => [f.list.libraryId, f.at] as [number, number]));
    return rows.filter((r) => r !== undefined);
  }

  /** Names stay in memory after the first search. */
  private async searchList(sourceId: number, type: ItemType): Promise<SearchList | undefined> {
    const library = await this.current(sourceId, type);
    if (!library) return undefined;
    const key = `${sourceId}/${type}`;
    const cached = this.lists.get(key);
    if (library.ready && cached?.libraryId === library.id) return cached;
    const choices = await this.choices(sourceId, type);
    const hiddenCategories = new Set((await this.db.categories.where("[libraryId+id]").between([library.id, ""], [library.id, LAST]).toArray()).filter((c) => choices.get(c.id)?.hidden ?? c.adult).map((c) => c.id));
    const blocks = await this.db.names.where("[libraryId+from]").between([library.id, 0], [library.id, Infinity]).toArray();
    const names = blocks.flatMap((b) => b.names.map((n) => ` ${n}`));
    const hidden = new Uint8Array(names.length);
    for (const b of blocks) {
      b.categories.forEach((c, i) => { if (hiddenCategories.has(c)) hidden[b.from + i] = 1; });
      for (const i of b.adult) hidden[b.from + i] = 1;
    }
    const list = { libraryId: library.id, type, items: names.length, names, hidden };
    if (library.ready) this.lists.set(key, list);
    return list;
  }

  async find(sourceId: number, type: ItemType, saved: SavedKey): Promise<ItemRow | undefined> {
    const library = await this.current(sourceId, type);
    if (!library) return undefined;
    const byId = await this.db.items.where("[libraryId+id]").equals([library.id, saved.id]).first();
    const byName = await this.db.items.where("[libraryId+cleanName]").equals([library.id, saved.cleanName]).first();
    return findSaved(saved, byId, () => byName);
  }

  /** Asked for when a series opens. A playlist already has them. */
  async episodes(sourceId: number, seriesId: string): Promise<Episode[]> {
    const source = await this.source(sourceId);
    if (source.kind === "xtream") return readEpisodes(seriesId, await this.http.json(playerApi(source.address, loginOf(source)!, "get_series_info", { series_id: seriesId })));
    const library = await this.current(sourceId, "series");
    return library ? this.db.episodes.where("[libraryId+seriesId+season+number+id]").between([library.id, seriesId], [library.id, seriesId, Infinity]).toArray() : [];
  }

  /** What is on now and next. Kept until the current programme ends, or five minutes when there is no guide. */
  async nowAndNext(sourceId: number, channelId: string): Promise<Programme[]> {
    const now = Date.now() / 1000;
    const key = `${sourceId}/${channelId}`;
    const known = this.guide.get(key);
    if (known && known.until > now) return known.list;
    const source = await this.source(sourceId);
    if (source.kind !== "xtream") return [];
    const list = await this.http.json(playerApi(source.address, loginOf(source)!, "get_short_epg", { stream_id: channelId, limit: "4" })).then(readProgrammes, () => []);
    const coming = list.filter((p) => p.end > now);
    this.guide.set(key, { until: coming[0]?.end ?? now + 300, list: coming });
    return coming;
  }

  /** Built only when something plays. */
  async playable(sourceId: number, item: ItemRow | Episode, lastFormat?: string): Promise<Playable> {
    const source = await this.source(sourceId);
    const type = "seriesId" in item ? "series" : item.type;
    const live = type === "live";
    const headers = "userAgent" in item || "referrer" in item ? !!(item.userAgent ?? item.referrer) : false;
    if (item.url) return { urls: [fillLogin(item.url, loginOf(source))], live, needsHeaders: headers };
    const formats = live ? liveFormats(source.formats, lastFormat) : [item.ext ?? "mp4"];
    return { urls: formats.map((f) => xtreamLink(source.address, loginOf(source)!, type, item.id, f)), live, needsHeaders: false };
  }

  async remove(sourceId: number) {
    const { db } = this;
    for (const l of await db.libraries.filter((l) => l.sourceId === sourceId).toArray()) await this.importer.remove(l.id);
    for (const t of [db.favourites, db.progress, db.recents, db.hiddenItems, db.categoryChoices]) await t.where({ sourceId }).delete();
    await db.sources.delete(sourceId);
    this.lists.clear();
  }

  private async source(id: number): Promise<SourceRow> {
    const source = await this.db.sources.get(id);
    if (!source) throw new SourceError("NotFound");
    return source;
  }
}

const loginOf = (s: SourceRow): Login | undefined => (s.kind === "xtream" ? { username: s.username!, password: s.password! } : s.link ? parseAddress(s.link)?.login : undefined);
