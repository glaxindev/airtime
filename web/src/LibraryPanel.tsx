import { useEffect, useRef, useState } from "react";
import type { CategoryRow, ItemRow } from "./library/db";
import { SourceError } from "./core/models";
import { library } from "./library/client";
import { FREE_CHANNELS } from "./library/library-links";
import { kindOf, type Media } from "./player/engine";
import { testServer } from "./streams";
import { t } from "./check-strings";

type Sample = keyof typeof t.samples;
const PAGE = 200;
const samples = (Object.keys(t.samples) as Sample[]).filter((s) => s !== "free" || import.meta.env.VITE_INCLUDE_FREE_CHANNELS !== "false");
const seconds = (ms: number) => (ms / 1000).toFixed(1);

/** Imports a sample source into the real database and shows what arrives, with timings. */
export function LibraryPanel({ onPlay }: { onPlay: (name: string, media: Media, now?: string) => void }) {
  const [sample, setSample] = useState<Sample>();
  const [busy, setBusy] = useState(false);
  const [status, setStatus] = useState<string>(t.libraryHint);
  const [categories, setCategories] = useState<CategoryRow[]>([]);
  const [chosen, setChosen] = useState("");
  const [items, setItems] = useState<ItemRow[]>([]);
  const [query, setQuery] = useState("");
  const [playing, setPlaying] = useState<ItemRow>();
  const source = useRef(0);
  const latest = useRef(0);

  const choose = async (id: string) => {
    const call = ++latest.current;
    setChosen(id);
    setQuery("");
    const rows = await library.inCategory(source.current, "live", id, PAGE);
    if (call === latest.current) setItems(rows);
  };

  const load = async (next: Sample) => {
    setBusy(true); setSample(next); setCategories([]); setItems([]); setQuery(""); setStatus(t.importing(0));
    const start = performance.now();
    let first = 0, items = 0, skipped = 0;
    try {
      for (const s of await library.sources()) await library.remove(s.id);
      source.current = next === "free" ? await library.addPlaylist("Free", FREE_CHANNELS, "free") : await library.addXtream("Test", testServer, { username: next, password: "demo" });
      for (const type of next === "free" ? (["live"] as const) : (["live", "movie", "series"] as const)) {
        const before = items;
        const count = await library.refresh(source.current, type, (saved) => {
          setStatus(t.importing(before + saved));
          if (first || !saved) return;
          first = performance.now() - start;
          void show();
        });
        items += count.items; skipped += count.skipped;
        if (type === "live") void show();
      }
      setStatus(t.imported(items, seconds(performance.now() - start), seconds(first), skipped));
    } catch (e) {
      setStatus(t.importFailed(e instanceof SourceError ? e.problem : "Unknown"));
    }
    setBusy(false);
  };
  const show = async () => {
    const list = await library.categories(source.current, "live");
    setCategories(list);
    if (list[0]) await choose(list[0].id);
  };

  const search = async (text: string) => {
    setQuery(text);
    if (!text.trim()) return choose(chosen);
    const call = ++latest.current;
    const start = performance.now();
    const rows = await library.search(source.current, text);
    if (call !== latest.current) return;
    setItems(rows);
    setStatus(t.found(rows.length, Math.round(performance.now() - start)));
  };

  const more = async () => {
    if (query || items.length < PAGE || items.length % PAGE) return;
    const call = latest.current;
    const rows = await library.inCategory(source.current, "live", chosen, PAGE, items.length);
    if (call === latest.current) setItems([...items, ...rows]);
  };

  const play = async (item: ItemRow) => {
    setPlaying(item);
    const target = item.type === "series" ? (await library.episodes(source.current, item.id))[0] : item;
    if (!target) return;
    const { urls, live } = await library.playable(source.current, target);
    const media = { links: urls.map((url) => ({ url, kind: kindOf(url) })), live };
    onPlay(item.name, media);
    if (live) onPlay(item.name, media, (await library.nowAndNext(source.current, item.id))[0]?.title);
  };

  useEffect(() => () => { latest.current = -1; }, []);
  const row = "group flex min-h-12 w-full items-center gap-3 rounded-card px-4 text-left font-medium hover:bg-raised aria-[current=true]:bg-brand aria-[current=true]:text-on-brand";

  return (
    <div className="flex min-h-0 flex-1 flex-col gap-4">
      <div className="flex flex-wrap gap-2">
        {samples.map((s) => (
          <button key={s} type="button" disabled={busy} aria-pressed={s === sample} onClick={() => void load(s)} className="min-h-12 rounded-full bg-surface px-5 font-medium hover:bg-raised disabled:text-muted aria-pressed:bg-brand aria-pressed:text-on-brand">{t.samples[s]}</button>
        ))}
      </div>
      <p role="status" className="text-small text-muted">{status}</p>
      {(items.length > 0 || query) && <>
        <input type="search" value={query} onChange={(e) => void search(e.target.value)} placeholder={t.search} aria-label={t.search} className="min-h-12 rounded-card bg-raised px-4 placeholder:text-muted" />
        <label className="sr-only" htmlFor="category">{t.categories}</label>
        <select id="category" value={chosen} onChange={(e) => void choose(e.target.value)} className="min-h-12 rounded-card bg-raised px-3">
          {categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
        </select>
        <ul className="flex max-h-96 flex-col gap-1.5 overflow-y-auto p-1 lg:max-h-none" onScroll={(e) => { const l = e.currentTarget; if (l.scrollTop + l.clientHeight > l.scrollHeight - 400) void more(); }}>
          {items.map((i) => (
            <li key={`${i.libraryId}/${i.position}`}>
              <button type="button" className={row} aria-current={i === playing} onClick={() => void play(i)}>
                {i.type === "live" && i.number !== undefined && <span className="w-12 shrink-0 text-small text-muted tabular-nums group-aria-[current=true]:text-on-brand">{i.number}</span>}
                <span className="truncate">{i.name}</span>
              </button>
            </li>
          ))}
        </ul>
      </>}
    </div>
  );
}
