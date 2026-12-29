import { useVirtualizer } from "@tanstack/react-virtual";
import { RefreshCw } from "lucide-react";
import { useEffect, useLayoutEffect, useRef, useState } from "react";
import type { ItemType } from "../core/models";
import { library } from "../library/client";
import type { Group, SourceInfo } from "../library/library";
import { titlePage } from "./Home";
import { changes, need, open, refresh, to, useLibrary, useLoading, useRows, useShelves, useStore } from "./state";
import { problemText, t } from "./strings";
import { Button, deep, Note, setScene, TitleArt } from "./ui";

/** Every movie or series, by category. The same pattern as Live, with posters. */
export function Browse({ source, type, group: asked }: { source: SourceInfo; type: ItemType; group?: string }) {
  const { id } = source, group = (/^(favourites|all|c:.+)$/s.test(asked ?? "") ? asked : "all") as Group;
  const categories = useLibrary(() => library.categories(id, type), ["categories", id, type]);
  const favourites = useLibrary(() => library.rows(id, type, "favourites", 0, 1), ["favourites count", id, type])?.total, shelf = useShelves(id)?.[type];
  useEffect(() => { deep.set(true); setScene({ seed: type === "movie" ? "Movies" : "Series" }); void need(source, type); }, [id, type]); // eslint-disable-line
  const groups: [Group, string, number?][] = [["favourites", t.favourites, favourites], ["all", type === "movie" ? t.allMovies : t.allSeries, shelf?.ready ? shelf.items : undefined], ...(categories ?? []).map((c) => [`c:${c.id}`, c.name, c.items] as [Group, string, number])];
  // Another category takes the place of this one, so Back leaves the page at once.
  return (
    <div className="gutter live posters-page">
      <h1 className="sr-only">{groups.find(([g]) => g === group)?.[1]}</h1>
      <div className="cats glass panel" role="group" aria-label={t.categories} data-keep>
        {groups.map(([g, name, n]) => <button key={g} type="button" className="item" data-k={g} aria-pressed={g === group} onClick={() => open(to("browse", id, type, g), true)}><span className="el">{name}</span>{n !== undefined && <span className="tiny dim num">{n.toLocaleString()}</span>}</button>)}
      </div>
      <Posters key={group} source={source} type={type} group={group} />
    </div>
  );
}

function Posters({ source, type, group }: { source: SourceInfo; type: ItemType; group: Group }) {
  const { id } = source, stamp = useStore(changes), busy = useLoading(id, type), { total, get, want } = useRows(id, type, group, stamp);
  const box = useRef<HTMLDivElement>(null), [size, setSize] = useState({ columns: 0, height: 0 });
  useLayoutEffect(() => {
    const el = box.current!;
    const fit = () => { const rem = parseFloat(getComputedStyle(document.documentElement).fontSize), w = el.clientWidth - rem * 1.2, columns = Math.max(2, Math.floor((w + rem * 1.3) / (rem * (innerWidth < 640 ? 8 : 9.6)))); setSize({ columns, height: ((w - (columns - 1) * rem * 1.3) / columns) * 1.5 + rem * 1.3 }); };
    fit();
    const o = new ResizeObserver(fit);
    o.observe(el);
    return () => o.disconnect();
  }, []);
  const lines = size.columns && total ? Math.ceil(total / size.columns) : 0;
  const list = useVirtualizer({ count: lines, getScrollElement: () => box.current, estimateSize: () => size.height, overscan: 2 });
  useEffect(() => { list.measure(); }, [size.height]); // eslint-disable-line
  const shown = list.getVirtualItems(), first = (shown[0]?.index ?? 0) * size.columns, last = ((shown.at(-1)?.index ?? 0) + 1) * size.columns - 1;
  useEffect(() => { if (size.columns) want(first, last); }, [first, last, want, size.columns]);
  const again = <Button icon={RefreshCw} onClick={() => void refresh(source, type)}>{t.tryAgain}</Button>;
  return (
    <div className="list posters" ref={box} data-keep aria-busy={total === undefined}>
      {!total && (total === undefined || (busy?.on && group !== "favourites") ? <div className="poster-line" style={{ gridTemplateColumns: `repeat(${size.columns || 5},1fr)` }}>{Array.from({ length: (size.columns || 5) * 2 }, (_, i) => <i key={i} className="ghost poster" />)}</div>
        : group === "favourites" ? <Note title={t.noFavourites} text={t.noFavouriteTitlesText} /> : <Note title={busy?.problem ? t.cannotLoad : t.nothingHere} text={busy?.problem ? problemText(busy.problem) : t.nothingHereText}>{again}</Note>)}
      <div style={{ height: list.getTotalSize(), position: "relative" }}>
        {shown.map((l) => (
          <div key={l.key} className="poster-line line" style={{ height: size.height, transform: `translateY(${l.start}px)`, gridTemplateColumns: `repeat(${size.columns},1fr)` }}>
            {Array.from({ length: size.columns }, (_, c) => { const at = l.index * size.columns + c, item = get(at); return at < total! && (item ? <a key={item.id} className="card poster" data-k={item.id} href={item.missing ? undefined : titlePage(id, item)} aria-disabled={item.missing}><span className="pic"><TitleArt item={item} tall /><b className="name">{item.name}</b></span></a> : <i key={at} className="ghost poster" />); })}
          </div>
        ))}
      </div>
    </div>
  );
}
