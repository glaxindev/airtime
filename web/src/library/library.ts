import { fillLogin, parseAddress, playerApi, xtreamLink } from "../core/address";
import { SourceError, type Details, type Episode, type ItemType, type Login, type Programme } from "../core/models";
import { cleanName } from "../core/names";
import { findSaved, liveFormats, type SavedKey } from "../core/playback";
import { readAccount, readDetails, readEpisodes, readProgrammes } from "../core/xtream";
import { AirtimeDb, type CategoryRow, type FavouriteRow, type ItemRow, type ProgressRow, type SourceRow } from "./db";
import { Http, securePage, unzipped } from "./http";
import { Importer, type ImportCount } from "./importer";

const LAST = "\uffff";

/** Links to try in order. `needsHeaders` means the channel wants values that a browser will not send. */
export interface Playable { urls: string[]; live: boolean; needsHeaders: boolean }
/** What a list shows: favourites, recent, everything, or one category as "c:" and its id. */
export type Group = "favourites" | "recent" | "all" | `c:${string}`;
/** An item on screen. `missing` means it was saved but is not in the source now. */
export interface Shown extends ItemRow { missing?: boolean }
export interface Card { item: Shown; part?: number; episode?: string }
export interface Home { hero?: Shown; favourites: Card[]; started: Card[]; onNow: Card[]; added: Card[] }
export interface Shelf { items: number; ready: boolean; finished?: number }
/** What is needed to play an episode, or to go on where the user stopped. */
export interface Start { episode?: Episode; next?: Episode; seconds: number }
export type SourceInfo = Omit<SourceRow, "password" | "link" | "username" | "file">;
interface SearchList { libraryId: number; type: ItemType; items: number; names: string[]; hidden: Uint8Array; categories: string[]; added: number[] }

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

  /** A file from this device. It is kept, so the list can be read again. */
  async addFile(name: string, file: Blob): Promise<number> {
    return await this.db.sources.add({ kind: "m3u", name, address: "", file, formats: [] }) as number;
  }

  sources = async (): Promise<SourceInfo[]> => (await this.db.sources.toArray()).map(({ password: _, link: _link, username: _user, file: _file, ...rest }) => rest);

  async remember(sourceId: number, change: Pick<SourceRow, "lastGroup" | "lastChannel" | "lastFormat">) { await this.db.sources.update(sourceId, change); }

  async refresh(sourceId: number, type: ItemType, onProgress?: (saved: number) => void): Promise<ImportCount> {
    const source = await this.source(sourceId);
    try {
      const count = source.kind === "xtream"
        ? await this.importer.xtream(sourceId, type, source.address, loginOf(source)!, onProgress)
        : (await this.importer.m3u(sourceId, loginOf(source), (read) => (source.file ? readFile(source.file, read) : this.http.get(source.link!, read)), onProgress))[type];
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
  async search(sourceId: number, query: string, limit = 60, types: ItemType[] = ["live", "movie", "series"]): Promise<ItemRow[]> {
    const clean = cleanName(query);
    const words = clean.split(" ").filter((w) => /[\p{L}\p{N}]/u.test(w)).map((w) => ` ${w}`);
    if (!words.length) return [];
    const found: { list: SearchList; at: number; score: number }[] = [];
    for (const type of types) {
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
    const hidden = new Uint8Array(names.length), categories = blocks.flatMap((b) => b.categories), added = blocks.flatMap((b) => b.added ?? b.names.map(() => 0));
    for (const b of blocks) {
      b.categories.forEach((c, i) => { if (hiddenCategories.has(c)) hidden[b.from + i] = 1; });
      for (const i of b.adult) hidden[b.from + i] = 1;
    }
    const list = { libraryId: library.id, type, items: names.length, names, hidden, categories, added };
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

  /** How much of each kind there is, for the tabs and to know what still has to be loaded. */
  async shelves(sourceId: number): Promise<Record<ItemType, Shelf | undefined>> {
    const of = async (type: ItemType) => { const l = await this.current(sourceId, type); return l && { items: l.ready ? l.items : 1, ready: !!l.ready, finished: l.finished }; };
    return { live: await of("live"), movie: await of("movie"), series: await of("series") };
  }

  private open?: { list: SearchList; group: Group; libraryId: number; at: number[] };
  /** Where the visible items of a group are, in order. Kept for the list that is open, so scrolling only reads rows. */
  private async places(sourceId: number, type: ItemType, group: Group): Promise<{ libraryId: number; at: number[] }> {
    const list = await this.searchList(sourceId, type);
    if (!list) return { libraryId: -1, at: [] };
    if (this.open?.list === list && this.open.group === group) return this.open;
    const at: number[] = [], category = group.startsWith("c:") ? group.slice(2) : undefined;
    for (let i = 0; i < list.items; i++) if (!list.hidden[i] && (category === undefined || list.categories[i] === category)) at.push(i);
    this.open = { list, group, libraryId: list.libraryId, at };
    return this.open;
  }

  /** Part of a list, and how long the whole list is. */
  async rows(sourceId: number, type: ItemType, group: Group, from: number, limit: number): Promise<{ total: number; rows: Shown[] }> {
    if (group === "favourites" || group === "recent") {
      const all = group === "favourites" ? await this.favourites(sourceId, type) : await this.recent(sourceId, type);
      return { total: all.length, rows: all.slice(from, from + limit) };
    }
    const { libraryId, at } = await this.places(sourceId, type, group);
    const rows = await this.db.items.bulkGet(at.slice(from, from + limit).map((p) => [libraryId, p] as [number, number]));
    return { total: at.length, rows: rows.filter((r) => r !== undefined) };
  }

  /** The place of a channel in a list, or -1. */
  async placeOf(sourceId: number, type: ItemType, group: Group, id: string): Promise<number> {
    if (group === "favourites" || group === "recent") return (await this.rows(sourceId, type, group, 0, 1000)).rows.findIndex((r) => r.id === id);
    const { libraryId, at } = await this.places(sourceId, type, group);
    const row = await this.db.items.where("[libraryId+id]").equals([libraryId, id]).first();
    return row ? at.indexOf(row.position) : -1;
  }

  async favourites(sourceId: number, type: ItemType): Promise<Shown[]> {
    const saved = (await this.db.favourites.where({ sourceId }).toArray()).filter((f) => f.type === type).sort((a, b) => a.position - b.position);
    return Promise.all(saved.map(async (f) => (await this.find(sourceId, type, { id: f.providerId, cleanName: f.cleanName })) ?? gone(f)));
  }
  favouriteKeys = async (sourceId: number) => (await this.db.favourites.where({ sourceId }).toArray()).map((f) => ({ type: f.type, id: f.providerId, cleanName: f.cleanName }));

  async setFavourite(sourceId: number, item: Shown, on: boolean) {
    const { favourites } = this.db;
    const all = await favourites.where({ sourceId }).toArray();
    const same = all.filter((f) => f.type === item.type && (f.providerId === item.id || f.cleanName === item.cleanName));
    if (!on) await favourites.bulkDelete(same.map((f) => [f.sourceId, f.type, f.providerId]) as never[]);
    else if (!same.length) await favourites.put({ sourceId, type: item.type, providerId: item.id, name: item.name, cleanName: item.cleanName, logo: item.logo, position: Math.max(-1, ...all.map((f) => f.position)) + 1, added: Date.now() });
  }

  private async recent(sourceId: number, type: ItemType): Promise<ItemRow[]> {
    const saved = (await this.db.recents.where({ sourceId }).toArray()).filter((r) => r.type === type).sort((a, b) => b.watched - a.watched).slice(0, 30);
    return (await Promise.all(saved.map((r) => this.find(sourceId, type, { id: r.providerId, cleanName: r.cleanName })))).filter((r) => r !== undefined);
  }
  async addRecent(sourceId: number, item: ItemRow) { await this.db.recents.put({ sourceId, type: item.type, providerId: item.id, cleanName: item.cleanName, watched: Date.now() }); }

  /** A title counts as watched once only its credits are left. */
  async saveProgress(sourceId: number, item: ItemRow, episodeId: string, seconds: number, length: number) {
    if (length > 0) await this.db.progress.put({ sourceId, type: item.type, providerId: item.id, episodeId, cleanName: item.cleanName, seconds, length, watched: seconds >= length * 0.95 ? 1 : 0, updated: Date.now() });
  }

  /** Titles that were started and not finished, newest first. A series appears once. */
  private async started(sourceId: number): Promise<Card[]> {
    const seen = new Set<string>(), found: Card[] = [];
    const all = (await this.db.progress.where({ sourceId }).toArray()).filter((p) => !p.watched && p.seconds > 0).sort((a, b) => b.updated - a.updated);
    for (const p of all) {
      const key = p.type + p.providerId;
      if (seen.has(key) || found.length >= 12) continue;
      seen.add(key);
      const item = await this.find(sourceId, p.type, { id: p.providerId, cleanName: p.cleanName });
      if (item) found.push({ item, part: p.seconds / p.length, episode: p.episodeId });
    }
    return found;
  }

  private async newest(sourceId: number, type: ItemType, limit: number): Promise<ItemRow[]> {
    const list = await this.searchList(sourceId, type);
    if (!list) return [];
    const best: number[] = [];
    list.added.forEach((a, i) => { if (a > 0 && !list.hidden[i]) best.push(i); });
    best.sort((a, b) => list.added[b]! - list.added[a]! || a - b);
    return (await this.db.items.bulkGet(best.slice(0, limit).map((p) => [list.libraryId, p] as [number, number]))).filter((r) => r !== undefined);
  }

  /** The same rows, in the same order, as on the TV. */
  async home(sourceId: number): Promise<Home> {
    const favourites = await this.favourites(sourceId, "live");
    const added = [...await this.newest(sourceId, "movie", 14), ...await this.newest(sourceId, "series", 14)].sort((a, b) => b.added! - a.added!).slice(0, 14);
    // Channels the user knows first, then the start of the list.
    const known = [...(await this.recent(sourceId, "live")).slice(0, 6), ...(await this.rows(sourceId, "live", "all", 0, 14)).rows];
    const onNow = [...new Map(known.map((c) => [c.id, c])).values()].filter((c) => !favourites.some((f) => f.id === c.id)).slice(0, 12);
    const cards = (items: Shown[]) => items.map((item) => ({ item }));
    return { hero: added.find((i) => i.logo) ?? added[0] ?? favourites.find((f) => !f.missing) ?? onNow[0], favourites: cards(favourites), started: await this.started(sourceId), onNow: cards(onNow), added: cards(added) };
  }

  /** Plot and artwork, asked for once. */
  async details(sourceId: number, item: ItemRow): Promise<Details | undefined> {
    const source = await this.source(sourceId), key = `${sourceId}/${item.type}/${item.id}`;
    if (source.kind !== "xtream" || item.type === "live") return undefined;
    const known = this.known.get(key);
    if (known) return known;
    const root = await this.http.json(item.type === "movie" ? playerApi(source.address, loginOf(source)!, "get_vod_info", { vod_id: item.id }) : playerApi(source.address, loginOf(source)!, "get_series_info", { series_id: item.id })).catch(() => undefined);
    const details = root && readDetails(root);
    if (details) this.known.set(key, details);
    return details;
  }
  private readonly known = new Map<string, Details>();

  /** Where to begin: the place a movie was left, or the episode of a series that comes next. */
  async start(sourceId: number, item: ItemRow, episodeId?: string): Promise<Start> {
    const mine = (await this.db.progress.where({ sourceId }).toArray()).filter((p) => p.type === item.type && p.providerId === item.id).sort((a, b) => b.updated - a.updated);
    const resume = (p?: ProgressRow) => (p && !p.watched ? p.seconds : 0);
    if (item.type !== "series") return { seconds: resume(mine[0]) };
    const all = await this.episodes(sourceId, item.id);
    let at = all.findIndex((e) => e.id === (episodeId ?? mine[0]?.episodeId));
    if (!episodeId && mine[0]?.watched && at >= 0 && at + 1 < all.length) at++;
    const episode = all[Math.max(0, at)];
    return { episode, next: all[Math.max(0, at) + 1], seconds: resume(mine.find((p) => p.episodeId === episode?.id)) };
  }

  /** Asks the provider about the account again, so Playback help can name the cause. */
  async checkAccount(sourceId: number): Promise<{ expired: boolean; limitReached: boolean }> {
    const source = await this.source(sourceId);
    if (source.kind !== "xtream") return { expired: false, limitReached: false };
    const account = await this.http.json(playerApi(source.address, loginOf(source)!)).then((r) => readAccount(r, Date.now() / 1000), () => undefined);
    if (account) await this.db.sources.update(sourceId, { status: account.status, expires: account.expires, max: account.max, active: account.active });
    const a = account ?? source;
    return { expired: a.status === "expired", limitReached: !!a.max && (a.active ?? 0) >= a.max };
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

const gone = (f: FavouriteRow): Shown => ({ libraryId: -1, position: -1, type: f.type, id: f.providerId, name: f.name, cleanName: f.cleanName, categoryId: "", logo: f.logo, missing: true });

async function readFile(file: Blob, read: (text: string) => void | Promise<void>) {
  const reader = (await unzipped(file.stream() as ReadableStream<Uint8Array<ArrayBuffer>>)).pipeThrough(new TextDecoderStream()).getReader();
  for (;;) { const { done, value } = await reader.read(); if (done) return; await read(value); }
}

const loginOf = (s: SourceRow): Login | undefined => (s.kind === "xtream" ? { username: s.username!, password: s.password! } : s.link ? parseAddress(s.link)?.login : undefined);
