import { useCallback, useEffect, useRef, useState, useSyncExternalStore } from "react";
import { ITEM_TYPES, SourceError, type ItemType, type Programme } from "../core/models";
import { library } from "../library/client";
import type { ItemRow } from "../library/db";
import type { Group, Page as Shelves, Shelf, Shown, SourceInfo } from "../library/library";

/** A value that screens can watch. */
export class Store<T> {
  private readonly watchers = new Set<() => void>();
  constructor(public value: T) {}
  set(value: T) { this.value = value; for (const w of this.watchers) w(); }
  update(change: Partial<T>) { this.set({ ...this.value, ...change }); }
  readonly watch = (w: () => void) => { this.watchers.add(w); return () => void this.watchers.delete(w); };
}
export const useStore = <T,>(s: Store<T>) => useSyncExternalStore(s.watch, () => s.value);

// Settings. Only choices about the app are kept here, never anything about a source's login.
const saved = <T,>(key: string, start: T) => {
  let value = start;
  try { const text = localStorage.getItem(`airtime.${key}`); if (text) value = JSON.parse(text) as T; } catch { /* Storage may be turned off. */ }
  const store = new Store(value);
  store.watch(() => { try { localStorage.setItem(`airtime.${key}`, JSON.stringify(store.value)); } catch { /* same */ } });
  return store;
};
export const autoLaunch = saved("autoLaunch", false);
export const lessMotion = saved("lessMotion", false);
export const previewOn = saved("preview", true);
export const lastSource = saved("lastSource", 0);
export const volume = saved("volume", 1);
export const freeAdded = saved("freeAdded", false);

/** Goes up whenever saved data changed, so what is on screen is read again. */
export const changes = new Store(0);
export const changed = () => changes.set(changes.value + 1);

/** Reads from the library, and again after a change. The old answer stays on screen meanwhile. */
export function useLibrary<T>(read: () => Promise<T>, keys: unknown[]): T | undefined {
  const stamp = useStore(changes), key = JSON.stringify(keys);
  const [, draw] = useState(0);
  useEffect(() => {
    let on = true;
    read().then((value) => { kept.delete(key); kept.set(key, value); if (kept.size > 80) kept.delete(kept.keys().next().value!); if (on) draw((n) => n + 1); }, () => {});
    return () => { on = false; };
  }, [key, stamp]); // eslint-disable-line
  return kept.get(key) as T | undefined;
}
/** The last answers, so a page that is opened again is there at once and in the same place. */
const kept = new Map<string, unknown>();
export const useSources = () => useLibrary<SourceInfo[]>(() => library.sources(), ["sources"]);
export const useShelf = (id: number, page: "home" | "movies" | "series") => useLibrary<Shelves>(() => (page === "home" ? library.home(id) : library.titles(id, page === "movies" ? "movie" : "series")), [page, id]);
export const useShelves = (id: number) => useLibrary<Record<ItemType, Shelf | undefined>>(() => library.shelves(id), ["shelves", id]);

export interface Loading { on: boolean; count: number; problem?: string }
/** What is being loaded, by source and kind. */
export const loading = new Store<Record<string, Loading>>({});
export const useLoading = (id: number, type: ItemType): Loading | undefined => useStore(loading)[`${id}/${type}`];
const FRESH_MS = 12 * 3600_000;

/** Loads a kind when it was never loaded or is half a day old. The old list stays in use meanwhile. */
export async function need(source: SourceInfo, type: ItemType) {
  const shelf = (await library.shelves(source.id))[type];
  if (!shelf?.ready || Date.now() - (shelf.finished ?? 0) > FRESH_MS) await refresh(source, type);
}

export async function refresh(source: SourceInfo, type: ItemType): Promise<string | undefined> {
  // One playlist holds all three kinds, so it is only downloaded once.
  const types = source.kind === "xtream" ? [type] : ITEM_TYPES;
  if (types.some((x) => loading.value[`${source.id}/${x}`]?.on)) return undefined;
  const set = (l: Loading) => loading.update(Object.fromEntries(types.map((x) => [`${source.id}/${x}`, l])));
  set({ on: true, count: 0 });
  let first = true, problem: string | undefined;
  try {
    await library.refresh(source.id, type, (count) => { set({ on: true, count }); if (first && count) { first = false; changed(); } });
  } catch (e) { problem = e instanceof SourceError ? e.problem : "Unknown"; }
  set({ on: false, count: 0, problem });
  changed();
  if (type === "live" && source.kind === "xtream" && !problem) void library.checkAccount(source.id).then(changed, () => {});
  return problem;
}

const PAGE = 100;
/** A long list, read page by page as it scrolls into view. */
export function useRows(id: number, type: ItemType, group: Group, stamp: unknown) {
  const key = JSON.stringify([id, type, group]);
  const store = useRef<{ key: string; stamp: unknown; total?: number; pages: Map<number, Shown[] | null> }>({ key: "", stamp: undefined, pages: new Map() });
  const [, draw] = useState(0);
  if (store.current.key !== key) store.current = { key, stamp, pages: new Map() };
  const load = useCallback((page: number, again = false) => {
    const s = store.current;
    if (!again && s.pages.has(page)) return;
    if (!s.pages.has(page)) s.pages.set(page, null);
    library.rows(id, type, group, page * PAGE, PAGE).then(({ total, rows }) => { if (s === store.current) { s.total = total; s.pages.set(page, rows); draw((n) => n + 1); } }, () => s.pages.delete(page));
  }, [id, type, group]);
  useEffect(() => {
    const s = store.current, pages = [...s.pages.keys()];
    if (!pages.length) return load(0);
    if (s.stamp !== stamp) { s.stamp = stamp; for (const p of pages) load(p, true); }
  }, [load, stamp]);
  return { total: store.current.total, get: (i: number) => store.current.pages.get(Math.floor(i / PAGE))?.[i % PAGE], want: (from: number, to: number) => { for (let p = Math.floor(from / PAGE); p <= Math.floor(to / PAGE); p++) load(p); } };
}

const known = new Map<string, Programme[]>();
const current = (list?: Programme[]) => list?.filter((p) => p.end > Date.now() / 1000);
/** Now and next, asked for only while the channel is on screen and after a short rest, so fast scrolling asks for nothing. */
export function useNow(id: number, item: Shown | undefined, visible = true): Programme[] {
  const key = `${id}/${item?.id}`, clock = useStore(minute);
  const [, draw] = useState(0);
  const list = item?.type === "live" && !item.missing ? current(known.get(key)) : [];
  const wanted = visible && !!item && !list?.length;
  useEffect(() => {
    if (!wanted || item.type !== "live" || item.missing) return;
    let on = true;
    const timer = setTimeout(() => void library.nowAndNext(id, item.id).then((l) => { known.set(key, l); if (on) draw((n) => n + 1); }, () => {}), 300);
    return () => { on = false; clearTimeout(timer); };
  }, [key, wanted, clock]); // eslint-disable-line
  return list ?? [];
}
/** Ticks twice a minute, for the progress of what is on. */
export const minute = new Store(0);
setInterval(() => minute.set(minute.value + 1), 30_000);
export const part = (p: Programme) => Math.min(1, Math.max(0, (Date.now() / 1000 - p.start) / (p.end - p.start)));

export const useFavourites = (id: number) => {
  const keys = useLibrary(() => library.favouriteKeys(id), ["favourites", id]);
  return (item: ItemRow) => !!keys?.some((f) => f.type === item.type && (f.id === item.id || f.cleanName === item.cleanName));
};
export const online = new Store(navigator.onLine);
for (const name of ["online", "offline"]) window.addEventListener(name, () => online.set(navigator.onLine));
interface Ask extends Event { prompt: () => Promise<unknown> }
/** The browser's own offer to install the website, on browsers that have one. */
export const offer = new Store<Ask | undefined>(undefined);
window.addEventListener("beforeinstallprompt", (e) => { e.preventDefault(); offer.set(e as Ask); });
window.addEventListener("appinstalled", () => offer.set(undefined));
export const setFavourite = (id: number, item: Shown, on: boolean) => void library.setFavourite(id, item, on).then(changed);

// The address holds the page, the number of the source and what is open in it, never anything about the source itself.
const PAGES = ["sources", "add", "edit", "home", "live", "movies", "series", "search", "browse", "movie", "show", "settings", "install", "watch", "check"] as const;
export type Page = (typeof PAGES)[number];
export interface Route { page: Page; id: number; rest: string[]; /** The place in the browser's history. */ n: number; /** Returned to, so the page opens where it was left. */ back: boolean }

const plain = (s: string) => { try { return decodeURIComponent(s); } catch { return s; } };
const read = (): Route => {
  const [page = "", id = "", ...rest] = location.hash.replace(/^#\/?/, "").split("/").map(plain);
  const state = history.state as { n?: number } | null, n = state?.n ?? Date.now();
  if (!state?.n) history.replaceState({ n }, "");
  return { page: (PAGES as readonly string[]).includes(page) ? page as Page : "sources", id: Number(id) || 0, rest, n, back: !!state?.n };
};
export const route = new Store(read());
window.addEventListener("hashchange", () => route.set(read()));
export const to = (page: Page, id = 0, ...rest: string[]) => page === "sources" ? "#/" : `#/${[page, ...(id || rest.length ? [id] : []), ...rest.map(encodeURIComponent)].join("/")}`;
export const open = (hash: string, replace = false) => { if (replace) { history.replaceState(history.state, "", hash); route.set(read()); } else location.hash = hash; };
export const go = (page: Page, id?: number, replace = false) => open(to(page, id), replace);
export const back = () => { if (history.length > 1) history.back(); else go("sources"); };
