import { useCallback, useEffect, useRef, useState, useSyncExternalStore } from "react";
import { ITEM_TYPES, SourceError, type ItemType, type Programme } from "../core/models";
import { library } from "../library/client";
import type { ItemRow } from "../library/db";
import type { Group, Home, Shelf, Shown, SourceInfo } from "../library/library";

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
export const theme = saved<"dark" | "light">("theme", "dark");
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
  const [answer, setAnswer] = useState<{ key: string; value: T }>();
  useEffect(() => {
    let on = true;
    read().then((value) => on && setAnswer({ key, value }), () => {});
    return () => { on = false; };
  }, [key, stamp]); // eslint-disable-line
  return answer?.key === key ? answer.value : undefined;
}
export const useSources = () => useLibrary<SourceInfo[]>(() => library.sources(), ["sources"]);
export const useHome = (id: number) => useLibrary<Home>(() => library.home(id), ["home", id]);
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
export function useRows(id: number, group: Group, stamp: unknown) {
  const key = JSON.stringify([id, group]);
  const store = useRef<{ key: string; stamp: unknown; total?: number; pages: Map<number, Shown[] | null> }>({ key: "", stamp: undefined, pages: new Map() });
  const [, draw] = useState(0);
  if (store.current.key !== key) store.current = { key, stamp, pages: new Map() };
  const load = useCallback((page: number, again = false) => {
    const s = store.current;
    if (!again && s.pages.has(page)) return;
    if (!s.pages.has(page)) s.pages.set(page, null);
    library.rows(id, "live", group, page * PAGE, PAGE).then(({ total, rows }) => { if (s === store.current) { s.total = total; s.pages.set(page, rows); draw((n) => n + 1); } }, () => s.pages.delete(page));
  }, [id, group]);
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
export const setFavourite = (id: number, item: Shown, on: boolean) => void library.setFavourite(id, item, on).then(changed);

// The address holds the page and the number of the source, never anything about the source.
export type Page = "sources" | "add" | "home" | "live" | "watch" | "check";
export interface Route { page: Page; id: number }
const read = (): Route => {
  const [, page = "", id] = /^#\/?(\w*)(?:\/(\w+))?/.exec(location.hash) ?? [];
  return { page: (["add", "home", "live", "watch", "check"].includes(page) ? page : "sources") as Page, id: Number(id) || 0 };
};
export const route = new Store(read());
window.addEventListener("hashchange", () => route.set(read()));
export const go = (page: Page, id?: number, replace = false) => { const to = page === "sources" ? "#/" : `#/${page}${id ? `/${id}` : ""}`; if (replace) { history.replaceState(null, "", to); route.set(read()); } else location.hash = to; };
