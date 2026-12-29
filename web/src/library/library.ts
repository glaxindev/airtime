import { fillLogin, parseAddress, playerApi, xtreamLink } from "../core/address";
import { BackupError, open, seal } from "../core/backup";
import { ITEM_TYPES, SourceError, type Details, type Episode, type ItemType, type Login, type Programme } from "../core/models";
import { cleanName } from "../core/names";
import { findSaved, liveFormats, type SavedKey } from "../core/playback";
import { object, records, text, whole, type Json } from "../core/records";
import { readAccount, readDetails, readEpisodes, readProgrammes } from "../core/xtream";
import { AirtimeDb, type CategoryRow, type FavouriteRow, type ItemRow, type ProgressRow, type SourceRow } from "./db";
import { Http, securePage, unzipped } from "./http";
import { Importer, type ImportCount } from "./importer";
import { FREE_CHANNELS } from "./library-links";

const LAST = "\uffff";

/** Links to try in order. `needsHeaders` means the channel wants values that a browser will not send. */
export interface Playable { urls: string[]; live: boolean; needsHeaders: boolean }
/** What a list shows: favourites, recent, everything, or one category as "c:" and its id. */
export type Group = "favourites" | "recent" | "new" | "all" | `c:${string}`;
/** An item on screen. `missing` means it was saved but is not in the source now. */
export interface Shown extends ItemRow { missing?: boolean }
export interface Card { item: Shown; part?: number; episode?: string }
export type RowKind = "favourites" | "started" | "onNow" | "added" | "categories";
export interface Row { kind: RowKind; cards: Card[]; categories?: Shelved[] }
/** Home, Movies or Series: one large item, then rows. */
export interface Page { hero?: Shown; rows: Row[] }
/** A category with how much it holds, and what the user chose for it. */
export interface Shelved extends CategoryRow { items: number; hidden: boolean; pinned: boolean }
/** What the edit form starts with. Never put anywhere else. */
export interface Secrets { server: string; username?: string; password?: string; link?: string }
export interface Shelf { items: number; ready: boolean; finished?: number }
/** What is needed to play an episode, or to go on where the user stopped. */
export interface Start { episode?: Episode; next?: Episode; seconds: number }
export type SourceInfo = Omit<SourceRow, "password" | "link" | "username" | "file">;
interface SearchList { libraryId: number; type: ItemType; items: number; names: string[]; hidden: Uint8Array; categories: string[]; added: number[]; gone: Set<number> }

/** Everything about sources and libraries. Runs in a worker, so the page never waits for it. */
export class Library {
  readonly importer: Importer;
  private readonly guide = new Map<string, { until: number; list: Programme[] }>();
  private readonly lists = new Map<string, SearchList>();

  constructor(readonly db = new AirtimeDb(), private readonly http = new Http()) { this.importer = new Importer(db, http); }

  /** Checks the login before saving anything. Tries HTTPS first, because a secure page cannot load anything else. */
  async addXtream(name: string, address: string, login: Login): Promise<number> { return await this.db.sources.add(await this.checked(name, address, login)) as number; }

  private async checked(name: string, address: string, login: Login): Promise<Omit<SourceRow, "id">> {
    if (securePage() && address.startsWith("http:")) {
      const secure = [address.replace("http:", "https:"), address.replace(/^http:(.*?)(:\d+)?$/, "https:$1")];
      for (const a of new Set(secure)) try { return await this.checked(name, a, login); } catch (e) { if (!(e instanceof SourceError) || e.problem !== "BlockedOrUnreachable") throw e; }
      throw new SourceError("NotEncrypted");
    }
    const account = readAccount(await this.http.json(playerApi(address, login)), Date.now() / 1000);
    if (account.status !== "active") throw new SourceError(({ expired: "Expired", banned: "Banned", disabled: "Disabled" } as const)[account.status]);
    const { status, expires, max, active, formats } = account;
    return { kind: "xtream", name, address, ...login, status, expires, max, active, formats };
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
        : (await this.importer.m3u(sourceId, loginOf(source), (read) => (source.file ? readFile(source.file, read) : this.http.get(source.link!, read)), onProgress, source.kind === "free"))[type];
      await this.db.sources.update(sourceId, { lastRefresh: Date.now(), problem: undefined });
      this.forget(sourceId);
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

  categories = async (sourceId: number, type: ItemType) => (await this.allCategories(sourceId, type)).filter((c) => !c.hidden);

  /** Every category in the user's order, also the hidden ones, for the page where they are managed. */
  async allCategories(sourceId: number, type: ItemType): Promise<Shelved[]> {
    const library = await this.current(sourceId, type), list = await this.searchList(sourceId, type);
    if (!library || !list) return [];
    const choices = await this.choices(sourceId, type), counts = new Map<string, number>();
    list.categories.forEach((c, i) => { if (!list.gone.has(i)) counts.set(c, (counts.get(c) ?? 0) + 1); });
    return (await this.db.categories.where("[libraryId+id]").between([library.id, ""], [library.id, LAST]).toArray())
      .map((c) => { const u = choices.get(c.id); return { ...c, items: counts.get(c.id) ?? 0, hidden: u?.hidden ?? c.adult, pinned: !!u?.pinned, position: u?.position ?? c.position }; })
      .sort((a, b) => Number(b.pinned) - Number(a.pinned) || a.position - b.position);
  }

  async chooseCategory(sourceId: number, type: ItemType, categoryId: string, change: { hidden?: boolean; pinned?: boolean }) {
    const old = (await this.choices(sourceId, type)).get(categoryId);
    await this.db.categoryChoices.put({ ...old, sourceId, type, categoryId, ...change });
    this.forget(sourceId);
  }
  /** Saves the order the user made. */
  async orderCategories(sourceId: number, type: ItemType, ids: string[]) {
    const old = await this.choices(sourceId, type);
    await this.db.categoryChoices.bulkPut(ids.map((categoryId, position) => ({ ...old.get(categoryId), sourceId, type, categoryId, position })));
  }

  // Channels the user hid, and channels that arrived with a refresh

  private forget(sourceId: number) { for (const k of [...this.lists.keys()]) if (k.startsWith(`${sourceId}/`)) this.lists.delete(k); this.opened = undefined; }
  async hide(sourceId: number, item: Shown, on = true) {
    if (on) await this.db.hiddenItems.put({ sourceId, type: item.type, providerId: item.id, cleanName: item.cleanName }); else await this.db.hiddenItems.where("[sourceId+type+providerId]").equals([sourceId, item.type, item.id]).delete();
    this.forget(sourceId);
  }
  hiddenItems = async (sourceId: number, type: ItemType) => this.held(sourceId, type, await this.db.hiddenItems.where({ sourceId }).toArray());
  /** Takes one new channel, or all of them, into the lists. */
  async accept(sourceId: number, id?: string) {
    await this.db.newItems.where({ sourceId }).filter((n) => id === undefined || n.providerId === id).delete();
    this.forget(sourceId);
  }
  async holdNew(sourceId: number, on: boolean) { await this.db.sources.update(sourceId, { holdNew: on }); if (!on) await this.accept(sourceId); }
  private async held(sourceId: number, type: ItemType, keys: { type: ItemType; providerId: string }[]): Promise<ItemRow[]> {
    const library = await this.current(sourceId, type);
    if (!library) return [];
    return (await this.db.items.where("[libraryId+id]").anyOf(keys.filter((k) => k.type === type).map((k) => [library.id, k.providerId])).toArray()).sort((a, b) => a.position - b.position);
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
    // What the user hid, and what still waits in the New list, is left out everywhere.
    const gone = new Set<number>();
    for (const r of await this.held(sourceId, type, [...await this.db.hiddenItems.where({ sourceId }).toArray(), ...await this.db.newItems.where({ sourceId }).toArray()])) { gone.add(r.position); hidden[r.position] = 1; }
    const list = { libraryId: library.id, type, items: names.length, names, hidden, categories, added, gone };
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

  private opened?: { list: SearchList; group: Group; libraryId: number; at: number[] };
  /** Where the visible items of a group are, in order. Kept for the list that is open, so scrolling only reads rows. */
  private async places(sourceId: number, type: ItemType, group: Group): Promise<{ libraryId: number; at: number[] }> {
    const list = await this.searchList(sourceId, type);
    if (!list) return { libraryId: -1, at: [] };
    if (this.opened?.list === list && this.opened.group === group) return this.opened;
    const at: number[] = [], category = group.startsWith("c:") ? group.slice(2) : undefined;
    for (let i = 0; i < list.items; i++) if (!list.hidden[i] && (category === undefined || list.categories[i] === category)) at.push(i);
    this.opened = { list, group, libraryId: list.libraryId, at };
    return this.opened;
  }

  /** Part of a list, and how long the whole list is. */
  async rows(sourceId: number, type: ItemType, group: Group, from: number, limit: number): Promise<{ total: number; rows: Shown[] }> {
    if (group === "favourites" || group === "recent" || group === "new") {
      const all = group === "favourites" ? await this.favourites(sourceId, type) : group === "recent" ? await this.recent(sourceId, type) : await this.held(sourceId, type, await this.db.newItems.where({ sourceId }).toArray());
      return { total: all.length, rows: all.slice(from, from + limit) };
    }
    const { libraryId, at } = await this.places(sourceId, type, group);
    const rows = await this.db.items.bulkGet(at.slice(from, from + limit).map((p) => [libraryId, p] as [number, number]));
    return { total: at.length, rows: rows.filter((r) => r !== undefined) };
  }

  /** The place of a channel in a list, or -1. */
  async placeOf(sourceId: number, type: ItemType, group: Group, id: string): Promise<number> {
    if (group === "favourites" || group === "recent" || group === "new") return (await this.rows(sourceId, type, group, 0, 1000)).rows.findIndex((r) => r.id === id);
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
    const all = (await this.db.progress.where({ sourceId }).toArray()).filter((p) => !p.watched && p.seconds > 10).sort((a, b) => b.updated - a.updated);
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

  private static lead(items: Shown[], taken: Shown[] = []) { return items.find((i) => i.logo && !taken.some((t) => t.logo === i.logo)) ?? items.find((i) => i.logo) ?? items[0]; }

  /** The same rows, in the same order, as on the TV. */
  async home(sourceId: number): Promise<Page> {
    const favourites = await this.favourites(sourceId, "live");
    const movies = await this.newest(sourceId, "movie", 14), series = await this.newest(sourceId, "series", 14);
    const added = [...movies, ...series].sort((a, b) => b.added! - a.added!).slice(0, 14);
    // Movies and Series open with their own newest title, so Home takes the one after them and no two pages look the same.
    const taken = [Library.lead(movies), Library.lead(series)].filter((i) => i !== undefined);
    // Channels the user knows first, then the start of the list.
    const known = [...(await this.recent(sourceId, "live")).slice(0, 6), ...(await this.rows(sourceId, "live", "all", 0, 14)).rows];
    const onNow = [...new Map(known.map((c) => [c.id, c])).values()].filter((c) => !favourites.some((f) => f.id === c.id)).slice(0, 12);
    return { hero: Library.lead(added, taken) ?? favourites.find((f) => !f.missing) ?? onNow[0], rows: rowsOf({ favourites, onNow, added }, await this.started(sourceId), ["favourites", "started", "onNow", "added"]) };
  }

  /** The Movies or Series page. */
  async titles(sourceId: number, type: ItemType): Promise<Page> {
    let added: Shown[] = await this.newest(sourceId, type, 20);
    if (!added.length) added = (await this.rows(sourceId, type, "all", 0, 20)).rows;
    const page: Page = { hero: Library.lead(added), rows: rowsOf({ added, favourites: await this.favourites(sourceId, type) }, (await this.started(sourceId)).filter((c) => c.item.type === type), ["added", "started", "favourites"]) };
    const categories = (await this.categories(sourceId, type)).filter((c) => c.items);
    if (categories.length) page.rows.push({ kind: "categories", cards: [], categories });
    return page;
  }

  /** One title by its id, for a page that is opened from its address. */
  async item(sourceId: number, type: ItemType, id: string): Promise<ItemRow | undefined> {
    const library = await this.current(sourceId, type);
    return library && this.db.items.where("[libraryId+id]").equals([library.id, id]).first();
  }
  progressOf = async (sourceId: number, type: ItemType, id: string): Promise<ProgressRow[]> => (await this.db.progress.where({ sourceId }).toArray()).filter((p) => p.type === type && p.providerId === id).sort((a, b) => b.updated - a.updated);
  async setWatched(sourceId: number, item: Shown, episodeId: string, on: boolean) {
    await this.db.progress.put({ sourceId, type: item.type, providerId: item.id, episodeId, cleanName: item.cleanName, seconds: 0, length: 1, watched: on ? 1 : 0, updated: Date.now() });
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
    const resume = (p?: ProgressRow) => (p && !p.watched && p.seconds > 10 ? p.seconds : 0);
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

  // Changing a source

  async secrets(sourceId: number): Promise<Secrets> { const s = await this.source(sourceId); return { server: s.address, username: s.username, password: s.password, link: s.link }; }

  /** A new address or password for the same source. Favourites and progress stay, and find their channels again by id or name. */
  async changeXtream(sourceId: number, name: string, address: string, login: Login) {
    const { id: _, ...account } = await this.checked(name, address, login) as SourceRow;
    await this.db.sources.update(sourceId, { ...account, problem: undefined });
    this.guide.clear();
  }
  async changePlaylist(sourceId: number, name: string, link?: string) {
    const address = link && parseAddress(link);
    if (link && !address) throw new SourceError("Unreachable");
    await this.db.sources.update(sourceId, { name, ...(address && { address: address.server, link: link.trim(), problem: undefined }) });
  }

  // Backup. The same encrypted file as on the TV, see shared/backup.schema.json.

  async backup(passphrase: string, settings: object): Promise<string> {
    const { db } = this, sources = [];
    for (const s of await db.sources.toArray()) {
      const mine = { sourceId: s.id }, key = (k: { type: ItemType; providerId: string; cleanName: string }) => ({ type: k.type, id: k.providerId, cleanName: k.cleanName });
      sources.push({
        // A playlist that came from a file is not in the backup. Its favourites are.
        kind: s.kind, name: s.name, holdNew: !!s.holdNew, ...(s.kind === "xtream" ? { server: s.address, username: s.username, password: s.password } : s.link && { link: s.link }),
        favourites: (await db.favourites.where(mine).toArray()).map((f) => ({ ...key(f), name: f.name, position: f.position })),
        progress: (await db.progress.where(mine).toArray()).map((p) => ({ ...key(p), episodeId: p.episodeId, seconds: Math.round(p.seconds), length: Math.round(p.length), watched: !!p.watched, updated: p.updated })),
        categories: (await db.categoryChoices.where(mine).toArray()).map(({ type, categoryId, hidden, pinned, position }) => ({ type, id: categoryId, hidden, pinned: !!pinned, position })),
        hidden: (await db.hiddenItems.where(mine).toArray()).map(key),
      });
    }
    return seal(JSON.stringify({ created: Math.round(Date.now() / 1000), settings, sources }), passphrase);
  }

  /** Adds what is in the file to what is here. A source that already exists is updated, not doubled. */
  async restore(file: string, passphrase: string): Promise<{ sources: number; settings: Record<string, unknown> }> {
    let root: Json;
    try { root = JSON.parse(await open(file, passphrase)) as Json; } catch (e) { throw new SourceError(e instanceof BackupError && e.wrongPassphrase ? "WrongPassphrase" : "NotBackup"); }
    let sources = 0;
    for (const s of records(root.sources)) if (await this.restoreSource(s)) sources++;
    this.lists.clear();
    this.opened = undefined;
    return { sources, settings: object(root.settings) ?? {} };
  }

  private async restoreSource(s: Json): Promise<boolean> {
    const { db } = this, kind = s.kind as SourceRow["kind"], name = text(s, "name");
    if (!["xtream", "m3u", "free"].includes(kind) || !name) return false;
    const username = text(s, "username"), password = text(s, "password"), link = kind === "free" ? FREE_CHANNELS : text(s, "link");
    const address = parseAddress((kind === "xtream" ? text(s, "server") : link) ?? "")?.server ?? "";
    const same = (await db.sources.toArray()).find((o) => o.kind === kind && (kind === "free" || (kind === "xtream" ? o.address === address && o.username === username : link ? o.link === link : o.name === name)));
    if (!same && (kind === "xtream" ? !address || !username || password === undefined : !address)) return false;
    const sourceId = same?.id ?? await db.sources.add({ kind, name, address, formats: [], holdNew: s.holdNew === true, ...(kind === "xtream" ? { username, password } : { link }) }) as number;
    const list = (key: string) => records(s[key]).filter((o) => ITEM_TYPES.includes(o.type as ItemType) && typeof o.id === "string");
    const key = (o: Json) => ({ sourceId, type: o.type as ItemType, providerId: o.id as string, cleanName: text(o, "cleanName") ?? "" });
    const now = Date.now();
    await db.favourites.bulkPut(list("favourites").map((o) => ({ ...key(o), name: text(o, "name") ?? key(o).cleanName, position: whole(o, "position") ?? 0, added: now })));
    await db.progress.bulkPut(list("progress").map((o) => ({ ...key(o), episodeId: text(o, "episodeId") ?? "", seconds: whole(o, "seconds") ?? 0, length: Math.max(1, whole(o, "length") ?? 1), watched: o.watched === true ? 1 : 0, updated: whole(o, "updated") ?? now })));
    await db.categoryChoices.bulkPut(list("categories").map((o) => ({ sourceId, type: o.type as ItemType, categoryId: o.id as string, ...(typeof o.hidden === "boolean" && { hidden: o.hidden }), pinned: o.pinned === true, position: whole(o, "position") })));
    await db.hiddenItems.bulkPut(list("hidden").map(key));
    return true;
  }

  async remove(sourceId: number) {
    const { db } = this;
    for (const l of await db.libraries.filter((l) => l.sourceId === sourceId).toArray()) await this.importer.remove(l.id);
    for (const t of [db.favourites, db.progress, db.recents, db.hiddenItems, db.newItems, db.categoryChoices]) await t.where({ sourceId }).delete();
    await db.sources.delete(sourceId);
    this.lists.clear();
    this.opened = undefined;
  }

  private async source(id: number): Promise<SourceRow> {
    const source = await this.db.sources.get(id);
    if (!source) throw new SourceError("NotFound");
    return source;
  }
}

const rowsOf = (items: Partial<Record<RowKind, Shown[]>>, started: Card[], order: RowKind[]): Row[] =>
  order.map((kind) => ({ kind, cards: kind === "started" ? started : (items[kind] ?? []).map((item) => ({ item })) })).filter((r) => r.cards.length);

const gone = (f: FavouriteRow): Shown => ({ libraryId: -1, position: -1, type: f.type, id: f.providerId, name: f.name, cleanName: f.cleanName, categoryId: "", logo: f.logo, missing: true });

async function readFile(file: Blob, read: (text: string) => void | Promise<void>) {
  const reader = (await unzipped(file.stream() as ReadableStream<Uint8Array<ArrayBuffer>>)).pipeThrough(new TextDecoderStream()).getReader();
  for (;;) { const { done, value } = await reader.read(); if (done) return; await read(value); }
}

const loginOf = (s: SourceRow): Login | undefined => (s.kind === "xtream" ? { username: s.username!, password: s.password! } : s.link ? parseAddress(s.link)?.login : undefined);
