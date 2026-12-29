import { Search as Magnifier, X } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import type { ItemType } from "../core/models";
import { library } from "../library/client";
import type { ItemRow } from "../library/db";
import type { SourceInfo } from "../library/library";
import { Row } from "./Home";
import { changes, need, Store, useLoading, useStore } from "./state";
import { t } from "./strings";
import { deep, IconButton, Note, setScene } from "./ui";

/** Kept while the app is open, so Back returns to the same results. */
const typed = new Store({ source: 0, text: "", found: undefined as ItemRow[] | undefined });

/** Searches channels, movies and series of the open source, while typing. */
export function SearchPage({ source }: { source: SourceInfo }) {
  const all = useStore(typed), mine = all.source === source.id ? all : { text: "", found: undefined }, { text, found } = mine, stamp = useStore(changes), field = useRef<HTMLInputElement>(null);
  const loading = [useLoading(source.id, "movie"), useLoading(source.id, "series"), useLoading(source.id, "live")].some((l) => l?.on);
  const [asked, setAsked] = useState(text);
  useEffect(() => { deep.set(true); setScene({ seed: "Search" }); if (!text) field.current?.focus(); }, []); // eslint-disable-line
  // Search covers everything, so the lists that were never opened are loaded now.
  useEffect(() => { void need(source, "live").then(() => need(source, "movie")).then(() => need(source, "series")); }, [source.id]); // eslint-disable-line
  useEffect(() => {
    if (!text.trim()) return typed.set({ source: source.id, text, found: undefined });
    let on = true;
    const timer = setTimeout(() => void library.search(source.id, text, 60).then((found) => { if (on) { typed.set({ source: source.id, text, found }); setAsked(text); } }, () => {}), 60);
    return () => { on = false; clearTimeout(timer); };
  }, [source.id, text, stamp]);
  const rows = ([["live", t.channels], ["movie", t.movies], ["series", t.series]] as [ItemType, string][]).map(([type, title]) => ({ type, title, cards: (found ?? []).filter((i) => i.type === type).map((item) => ({ item })) })).filter((r) => r.cards.length);
  return (
    <div className="searching">
      <div className="gutter"><div className="search"><Magnifier aria-hidden /><input ref={field} type="search" value={text} data-first placeholder={t.searchHint} aria-label={t.searchHint} onChange={(e) => typed.set({ source: source.id, text: e.target.value, found })} />{text && <IconButton icon={X} label={t.close} onClick={() => { typed.set({ source: source.id, text: "", found: undefined }); field.current?.focus(); }} />}</div></div>
      <div aria-live="polite" className="gutter">{!found ? <p className="dim hint">{t.searchText}</p> : !found.length && <Note title={t.searchNone(asked.trim())} text={loading ? t.searchLoading : t.searchNoneText} />}</div>
      {rows.map((r) => <Row key={r.type} id={source.id} title={r.title} row={{ kind: "added", cards: r.cards }} />)}
    </div>
  );
}
