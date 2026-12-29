import { hideLogin, playerApi } from "../core/address";
import { hash } from "../core/hash";
import { M3uReader } from "../core/m3u";
import { ITEM_TYPES, SourceError, type Category, type Episode, type Item, type ItemType, type Login, type Problem } from "../core/models";
import { cleanName, isAdult } from "../core/names";
import { RecordReader, type Json } from "../core/records";
import { readCategory, readLive, readMovie, readSeries } from "../core/xtream";
import type { AirtimeDb, LibraryRow } from "./db";
import type { Http } from "./http";

export interface ImportCount { items: number; skipped: number }
type OnProgress = (saved: number) => void;

const BATCH = 500;
const ACTIONS = { live: ["get_live_categories", "get_live_streams"], movie: ["get_vod_categories", "get_vod_streams"], series: ["get_series_categories", "get_series"] } as const;
const READERS = { live: readLive, movie: readMovie, series: readSeries };
const PARTIAL: Problem[] = ["ServerError", "TimedOut", "Unreachable", "NotThisKind", "TooLarge", "BlockedOrUnreachable"];

/** Fills a new version of a library while it downloads, then swaps it in. If anything fails, the old one stays as it was. */
export class Importer {
  constructor(private readonly db: AirtimeDb, private readonly http: Http) {}

  /** Removes what an interrupted import left behind. Call once at start. */
  async cleanUp() {
    for (const l of await this.db.libraries.filter((l) => !l.ready).toArray()) await this.remove(l.id);
  }

  async xtream(sourceId: number, type: ItemType, server: string, login: Login, onProgress: OnProgress = () => {}): Promise<ImportCount> {
    const categories: Category[] = [];
    const seen = new Set<string>();
    await this.records(playerApi(server, login, ACTIONS[type][0]), (o) => { const c = readCategory(o); if (c && !seen.has(c.id)) { seen.add(c.id); categories.push(c); } });
    const load = async (add: (item: Item) => void, flush: () => Promise<void>, category?: string) => {
      let unusable = 0;
      const broken = await this.records(playerApi(server, login, ACTIONS[type][1], category === undefined ? {} : { category_id: category }), (o) => { const item = READERS[type](o); if (item) add(item); else unusable++; }, flush);
      return broken + unusable;
    };
    const run = (download: (add: (item: Item) => void, flush: () => Promise<void>) => Promise<number>) => this.fill(sourceId, [type], onProgress, async (writers, flush) => {
      const w = writers[type];
      for (const c of categories) w.category(c);
      return download((item) => { w.category({ id: item.categoryId, name: "Other", adult: false }); w.item(item); }, flush);
    });
    try {
      return (await run((add, flush) => load(add, flush)))[type];
    } catch (e) {
      // Some servers fail on the full list but can send one category at a time.
      if (!(e instanceof SourceError) || !categories.length || !PARTIAL.includes(e.problem)) throw e;
      return (await run(async (add, flush) => { let skipped = 0; for (const c of categories) skipped += await load(add, flush, c.id); return skipped; }))[type];
    }
  }

  /** One playlist fills three libraries. With [liveOnly] everything is a channel, also when its address ends like a film. */
  async m3u(sourceId: number, login: Login | undefined, download: (read: (text: string) => void | Promise<void>) => Promise<void>, onProgress: OnProgress = () => {}, liveOnly = false): Promise<Record<ItemType, ImportCount>> {
    return this.fill(sourceId, ITEM_TYPES, onProgress, async (writers, flush) => {
      const shows = new Set<string>();
      const reader = new M3uReader((e) => {
        if (liveOnly) e = { ...e, type: "live" };
        const w = writers[e.type];
        const categoryId = e.group ?? "";
        w.category({ id: categoryId, name: categoryId || "Other", adult: isAdult(categoryId) });
        const url = hideLogin(e.url, login);
        if (e.type === "series" && e.episode !== undefined) {
          const show = hash(cleanName(e.name));
          if (!shows.has(show)) { shows.add(show); w.item({ type: "series", id: show, name: e.name, categoryId, logo: e.logo }); }
          w.episode({ seriesId: show, id: e.id, season: e.season!, number: e.episode, name: `Episode ${e.episode}`, url });
        } else w.item({ type: e.type, id: e.id, name: e.name, categoryId, number: e.number, logo: e.logo, epgId: e.epgId, url, userAgent: e.userAgent, referrer: e.referrer });
      });
      await download(async (text) => { reader.push(text); await flush(); });
      reader.end();
      if (!reader.entries) throw new SourceError("Empty");
      return reader.skipped;
    });
  }

  private async records(url: string, onRecord: (o: Json) => void, flush?: () => Promise<void>): Promise<number> {
    const reader = new RecordReader(onRecord);
    await this.http.get(url, async (text) => { reader.push(text); await flush?.(); });
    reader.end();
    return reader.skipped;
  }

  private async fill<T extends ItemType>(sourceId: number, types: T[], onProgress: OnProgress, produce: (writers: Record<T, Writer>, flush: () => Promise<void>) => Promise<number>): Promise<Record<T, ImportCount>> {
    const { db } = this;
    const writers = {} as Record<T, Writer>;
    const all: Writer[] = [];
    try {
      for (const type of types) {
        const row = { sourceId, type, ready: 0 as const, items: 0, skipped: 0 };
        all.push(writers[type] = new Writer(db, (await db.libraries.add(row)) as number));
      }
      const report = () => onProgress(all.reduce((n, w) => n + w.saved, 0));
      // Waiting here slows the download when storage is slow, so memory stays small.
      const skipped = await produce(writers, async () => { for (const w of all) if (await w.flush(false)) report(); });
      for (const w of all) await w.flush(true);
      report();
      const old: LibraryRow[] = [];
      if (types.includes("live" as T)) await this.markNew(sourceId, writers["live" as T].libraryId);
      // The swap. Readers see either the old library or the new one, never a mix.
      await db.transaction("rw", db.libraries, async () => {
        for (const [i, type] of types.entries()) {
          const w = all[i]!;
          const others = await db.libraries.where({ sourceId, type }).filter((l) => l.id !== w.libraryId).toArray();
          old.push(...others);
          await db.libraries.bulkDelete(others.map((l) => l.id));
          await db.libraries.update(w.libraryId, { ready: 1, items: w.saved, skipped, finished: Date.now() });
        }
      });
      for (const l of old) await this.remove(l.id);
      return Object.fromEntries(types.map((t) => [t, { items: writers[t].saved, skipped }])) as Record<T, ImportCount>;
    } catch (e) {
      for (const w of all) await this.remove(w.libraryId);
      throw e;
    }
  }

  /** Channels that were not there before, by id and by name, wait in the New list when the user wants that. */
  private async markNew(sourceId: number, now: number) {
    const { db } = this;
    if (!(await db.sources.get(sourceId))?.holdNew) return;
    const before = await db.libraries.where({ sourceId, type: "live" }).filter((l) => !!l.ready && l.id !== now).first();
    if (!before) return;
    const read = (index: string, id: number) => db.items.where(`[libraryId+${index}]`).between([id, ""], [id, HIGHEST]).keys() as unknown as Promise<[number, string][]>;
    const ids = new Set((await read("id", before.id)).map(([, x]) => x)), names = new Set((await read("cleanName", before.id)).map(([, x]) => x));
    const fresh = (await read("id", now)).map(([, x]) => x).filter((x) => !ids.has(x));
    const rows = await db.items.where("[libraryId+id]").anyOf(fresh.map((x) => [now, x])).toArray();
    await db.newItems.bulkPut(rows.filter((r) => !names.has(r.cleanName)).map((r) => ({ sourceId, type: "live" as const, providerId: r.id })));
  }

  async remove(libraryId: number) {
    const { db } = this;
    await db.libraries.delete(libraryId);
    const range = [[libraryId, LOWEST], [libraryId, HIGHEST]] as const;
    await db.categories.where("[libraryId+id]").between(...range).delete();
    await db.names.where("[libraryId+from]").between(...range).delete();
    await db.items.where("[libraryId+position]").between(...range).delete();
    await db.episodes.where("[libraryId+seriesId+season+number+id]").between([libraryId], [libraryId, HIGHEST]).delete();
  }
}

// IndexedDB orders numbers, then text, then lists.
const LOWEST = -Infinity;
const HIGHEST: never[] = [];

class Writer {
  saved = 0;
  private items: Item[] = [];
  private episodes: Episode[] = [];
  private categories: (Category & { position: number })[] = [];
  private readonly known = new Set<string>();

  constructor(private readonly db: AirtimeDb, readonly libraryId: number) {}

  category(c: Category) { if (!this.known.has(c.id)) { this.categories.push({ ...c, position: this.known.size }); this.known.add(c.id); } }
  item(i: Item) { this.items.push(i); }
  episode(e: Episode) { this.episodes.push(e); }

  /** Saves in batches. The first one is small so the screen fills at once. */
  async flush(all: boolean): Promise<boolean> {
    const { db, libraryId } = this;
    let wrote = false;
    while (this.items.length >= (all ? 1 : this.saved ? BATCH : 60) || (all && (this.episodes.length || this.categories.length)) || this.episodes.length >= BATCH) {
      const from = this.saved;
      const rows = this.items.splice(0, BATCH).map((i, n) => ({ ...i, libraryId, position: from + n, cleanName: cleanName(i.name) }));
      const categories = this.categories.splice(0), episodes = this.episodes.splice(0);
      await db.transaction("rw", [db.items, db.names, db.categories, db.episodes], async () => {
        if (categories.length) void db.categories.bulkPut(categories.map((c) => ({ ...c, libraryId })));
        if (episodes.length) void db.episodes.bulkPut(episodes.map((e) => ({ ...e, libraryId })));
        if (rows.length) {
          void db.names.add({ libraryId, from, names: rows.map((r) => r.cleanName), categories: rows.map((r) => r.categoryId), adult: rows.flatMap((r, n) => (r.adult ? [n] : [])), ...(rows.some((r) => r.added) && { added: rows.map((r) => r.added ?? 0) }) });
          void db.items.bulkAdd(rows);
        }
      });
      this.saved += rows.length;
      wrote = true;
    }
    return wrote;
  }
}
