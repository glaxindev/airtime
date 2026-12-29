import { Check, ChevronLeft, ChevronRight, List, Play, Plus, RefreshCw } from "lucide-react";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { library } from "../library/client";
import type { ItemType } from "../core/models";
import type { Card, Row as RowData, Shown, SourceInfo } from "../library/library";
import { watch } from "./playback";
import { clock, problemText, t } from "./strings";
import { minute, need, open, part, refresh, setFavourite, to, useFavourites, useLibrary, useLoading, useNow, useShelf, useShelves, useStore } from "./state";
import { Button, ChannelArt, deep, IconButton, Note, Progress, setScene, TitleArt } from "./ui";

const KINDS = { home: ["Home", "live"], movies: ["Movies", "movie"], series: ["Series", "series"] } as const;

/** Home, Movies and Series: one large item, then rows. */
export function ShelfPage({ source, page }: { source: SourceInfo; page: "home" | "movies" | "series" }) {
  const [seed, type] = KINDS[page], shelf = useShelf(source.id, page), shelves = useShelves(source.id), busy = useLoading(source.id, type), box = useRef<HTMLDivElement>(null);
  const ready = !!shelves?.live?.ready;
  // Movies and series fill the hero and one row of Home, so they load once the channels are there.
  useEffect(() => { if (page !== "home") void need(source, type); else if (ready) void need(source, "movie").then(() => need(source, "series")); }, [source.id, ready, page]); // eslint-disable-line
  const full = !!shelf?.hero;
  useEffect(() => {
    const el = box.current!.closest(".page")!, look = () => deep.set(el.scrollTop > innerHeight * 0.28);
    look();
    el.addEventListener("scroll", look, { passive: true });
    return () => el.removeEventListener("scroll", look);
  }, []);
  useEffect(() => { if (!full) setScene({ seed }); }, [full, seed]);
  const again = <Button primary data-first icon={RefreshCw} onClick={() => void refresh(source, type)}>{t.tryAgain}</Button>;
  return (
    <div ref={box}>
      {shelf?.hero ? <>
        <Hero key={shelf.hero.type + shelf.hero.id} source={source} item={shelf.hero} seed={seed} all={page === "home" ? undefined : type} />
        {busy?.problem && <p className="gutter small dim old">{t.oldList(problemText(busy.problem))}</p>}
        {shelf.rows.map((r) => <Row key={r.kind} id={source.id} title={titleOf(r, page === "home")} row={r} type={type} />)}
      </> : busy?.problem ? <div className="gutter middle"><Note title={t.cannotLoad} text={problemText(busy.problem)}>{again}</Note></div>
        : shelf && shelves?.[type]?.ready && !busy?.on ? <div className="gutter middle"><Note title={t.nothingHere} text={t.nothingHereText}>{again}</Note></div>
          : <Waiting count={busy?.count ?? 0} />}
    </div>
  );
}
const titleOf = (r: RowData, home: boolean) => ({ favourites: home ? t.favouriteChannels : t.favourites, started: t.continueWatching, onNow: t.onNow, added: t.recentlyAdded, categories: t.categories })[r.kind];

const Waiting = ({ count }: { count: number }) => <div className="waiting" aria-busy><div className="gutter hero"><i className="ghost" style={{ width: "min(26rem,80%)", height: "3.6rem" }} /><i className="ghost" style={{ width: "14rem", height: "1rem" }} /><p role="status" className="dim">{count ? t.loaded(count) : t.checking}</p></div><div className="track">{Array.from({ length: 6 }, (_, i) => <i key={i} className="ghost card" />)}</div></div>;

/** Sets the page's picture from a title: its wide picture, or its poster when the provider has no more to show. */
export function useTitleScene(source: SourceInfo, item: Shown, backdrop: string | undefined, asked: boolean, seed: string, poster = true) {
  useEffect(() => {
    // A poster or logo is too narrow for a whole page. Such pages keep their own picture.
    if (item.type === "live" || (!poster && !backdrop)) return setScene({ seed });
    if (asked || source.kind !== "xtream") return setScene({ url: backdrop ?? item.logo, seed });
    const timer = setTimeout(() => setScene({ url: item.logo, seed }), 1500);
    return () => clearTimeout(timer);
  }, [source.kind, item, backdrop, asked, seed, poster]);
}

function Hero({ source, item, seed, all }: { source: SourceInfo; item: Shown; seed: string; all?: ItemType }) {
  const live = item.type === "live", now = useNow(source.id, item)[0], favourite = useFavourites(source.id)(item);
  const details = useLibrary(async () => (await library.details(source.id, item)) ?? null, ["details", source.id, item.type, item.id]);
  useStore(minute);
  useTitleScene(source, item, details?.backdrop, details !== undefined, seed, false);
  const title = now?.title ?? item.name, rating = details?.rating || item.rating;
  const facts = live ? (now ? `${item.name}, ${t.fromTo(clock(now.start), clock(now.end))}` : t.live)
    : [details?.genre?.split(",")[0]?.trim() || t[item.type === "movie" ? "movie" : "series"], /^\d{4}/.exec(details?.released ?? "")?.[0], details?.seconds && details.seconds >= 60 && t.length(details.seconds)].filter(Boolean).join(", ");
  return (
    <section className="gutter hero swap" aria-label={title}>
      <h1 className={title.length > 24 ? "long" : ""}>{title}</h1>
      <p className={live ? "facts onair" : "facts"}><span>{facts}</span>{!!rating && <span className="badge">{rating.toFixed(1)}</span>}</p>
      <p className="plot">{now?.description || details?.plot}</p>
      <div className="buttons">
        <Button icon={Play} primary data-first data-k="play" onClick={() => void watch(source.id, item, live ? { group: "all", place: -1 } : undefined)}>{t.play}</Button>
        <Button icon={favourite ? Check : Plus} aria-pressed={favourite} onClick={() => setFavourite(source.id, item, !favourite)}>{favourite ? t.inFavourites : t.favourite}</Button>
        {all && <Button icon={List} data-k="all" onClick={() => open(to("browse", source.id, all, "all"))}>{all === "movie" ? t.allMovies : t.allSeries}</Button>}
      </div>
    </section>
  );
}

/** Cards side by side. Only they move sideways, never the page. */
export function Track({ count, children }: { count: number; children: ReactNode }) {
  const track = useRef<HTMLDivElement>(null), [ends, setEnds] = useState({ left: false, right: false });
  const look = () => { const l = track.current; if (l) setEnds({ left: l.scrollLeft > 8, right: l.scrollLeft + l.clientWidth < l.scrollWidth - 8 }); };
  useEffect(() => { look(); const o = new ResizeObserver(look); o.observe(track.current!); return () => o.disconnect(); }, [count]);
  const move = (d: number) => track.current?.scrollBy({ left: d * track.current.clientWidth * 0.8, behavior: "smooth" });
  return <>
    <div className="track" data-track ref={track} onScroll={look}>{children}</div>
    {ends.left && <IconButton tabIndex={-1} className="move left" icon={ChevronLeft} label={t.scrollLeft} onClick={() => move(-1)} />}
    {ends.right && <IconButton tabIndex={-1} className="move right" icon={ChevronRight} label={t.scrollRight} onClick={() => move(1)} />}
  </>;
}

/** A row that moves sideways. */
export function Row({ id, title, row, type }: { id: number; title: string; row: RowData; type?: ItemType }) {
  const list = row.kind === "favourites" ? "favourites" : "all";
  return (
    <section className="row" aria-label={title}>
      <h2 className="gutter">{title}</h2>
      <Track count={row.cards.length + (row.categories?.length ?? 0)}>
        {row.cards.map((c, i) => (c.item.type === "live" ? <ChannelCard key={c.item.id} id={id} item={c.item} group={list} place={list === "favourites" ? i : -1} mark={`${row.kind}/${c.item.id}`} /> : <TitleCard key={c.item.type + c.item.id} id={id} card={c} mark={`${row.kind}/${c.item.type}${c.item.id}`} />))}
        {row.categories?.map((c) => <a key={c.id} className="card" data-k={`c/${c.id}`} href={to("browse", id, type!, `c:${c.id}`)}><span className="pic"><ChannelArt item={{ name: c.name }} /></span></a>)}
      </Track>
    </section>
  );
}

function ChannelCard({ id, item, group, place, mark }: { id: number; item: Shown; group: "favourites" | "all"; place: number; mark: string }) {
  const box = useRef<HTMLButtonElement>(null), [visible, setVisible] = useState(false);
  useEffect(() => { const o = new IntersectionObserver(([e]) => setVisible(e!.isIntersecting)); o.observe(box.current!); return () => o.disconnect(); }, []);
  const now = useNow(id, item, visible)[0];
  useStore(minute);
  return (
    <button ref={box} type="button" className="card" data-k={mark} aria-disabled={item.missing} onClick={async () => { if (!item.missing) void watch(id, item, { group, place: place >= 0 ? place : await library.placeOf(id, "live", group, item.id) }); }}>
      <span className="pic"><ChannelArt item={item} />{now && <Progress plain part={part(now)} />}</span>
      <span className="under">{item.missing ? t.notInList : (now?.title ?? (item.number !== undefined ? t.channelNumber(item.number) : ""))}<span className="sr-only">{item.name}</span></span>
    </button>
  );
}

export const titlePage = (id: number, item: Shown) => to(item.type === "series" ? "show" : "movie", id, item.id);
/** A title that was started goes on at once. Any other opens its page. */
function TitleCard({ id, card: { item, part, episode }, mark }: { id: number; card: Card; mark: string }) {
  const inside = <span className={part === undefined ? "pic" : "pic started"}><TitleArt item={item} /><b className="name">{item.name}</b>{part !== undefined && <Progress part={part} />}</span>;
  if (part !== undefined) return <button type="button" className="card" data-k={mark} onClick={() => void watch(id, item, undefined, episode)}>{inside}</button>;
  return item.missing ? <button type="button" className="card" data-k={mark} aria-disabled>{inside}<span className="under">{t.notInList}</span></button> : <a className="card" data-k={mark} href={titlePage(id, item)}>{inside}</a>;
}
