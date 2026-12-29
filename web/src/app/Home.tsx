import { Check, ChevronLeft, ChevronRight, Play, Plus, RefreshCw } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { library } from "../library/client";
import type { Card, Shown, SourceInfo } from "../library/library";
import { watch } from "./playback";
import { clock, problemText, t } from "./strings";
import { minute, need, part, refresh, setFavourite, useFavourites, useHome, useLibrary, useLoading, useNow, useShelves, useStore } from "./state";
import { Button, ChannelArt, deep, IconButton, Note, Progress, setScene, TitleArt } from "./ui";

export function HomePage({ source }: { source: SourceInfo }) {
  const home = useHome(source.id), shelves = useShelves(source.id), busy = useLoading(source.id, "live");
  // Movies and series fill the hero and one row, so they load once the channels are there.
  useEffect(() => { if (shelves?.live?.ready) void need(source, "movie").then(() => need(source, "series")); }, [source.id, shelves?.live?.ready]); // eslint-disable-line
  useEffect(() => {
    const look = () => deep.set(scrollY > innerHeight * 0.28);
    look();
    addEventListener("scroll", look, { passive: true });
    return () => removeEventListener("scroll", look);
  }, []);
  if (!home?.hero) {
    if (busy?.problem) return <div className="gutter middle"><Note title={t.cannotLoad} text={problemText(busy.problem)}><Button primary icon={RefreshCw} onClick={() => void refresh(source, "live")}>{t.tryAgain}</Button></Note></div>;
    if (home && shelves?.live?.ready && !busy?.on) return <div className="gutter middle"><Note title={t.nothingHere} text={t.nothingHereText}><Button primary icon={RefreshCw} onClick={() => void refresh(source, "live")}>{t.tryAgain}</Button></Note></div>;
    return <Waiting count={busy?.count ?? 0} />;
  }
  const rows: [string, Card[]][] = [[t.favouriteChannels, home.favourites], [t.continueWatching, home.started], [t.onNow, home.onNow], [t.recentlyAdded, home.added]];
  return (
    <>
      <Hero key={home.hero.type + home.hero.id} source={source} item={home.hero} />
      {busy?.problem && <p className="gutter small dim old">{t.oldList(problemText(busy.problem))}</p>}
      {rows.filter(([, c]) => c.length).map(([title, cards]) => <Row key={title} id={source.id} title={title} cards={cards} />)}
    </>
  );
}

function Waiting({ count }: { count: number }) {
  useEffect(() => { setScene({ seed: "Airtime" }); deep.set(false); }, []);
  return <div className="waiting" aria-busy><div className="gutter hero"><i className="ghost" style={{ width: "min(26rem,80%)", height: "3.6rem" }} /><i className="ghost" style={{ width: "14rem", height: "1rem" }} /><p role="status" className="dim">{count ? t.loaded(count) : t.checking}</p></div><div className="track">{Array.from({ length: 6 }, (_, i) => <i key={i} className="ghost card" />)}</div></div>;
}

function Hero({ source, item }: { source: SourceInfo; item: Shown }) {
  const live = item.type === "live", now = useNow(source.id, item)[0], favourite = useFavourites(source.id)(item);
  const details = useLibrary(() => library.details(source.id, item), ["details", source.id, item.type, item.id]);
  useStore(minute);
  useEffect(() => { if (live || details !== undefined || source.kind !== "xtream") setScene({ url: live ? undefined : details?.backdrop ?? item.logo, seed: item.name }); }, [details, item, live, source.kind]);
  // A provider without details still shows the poster.
  useEffect(() => { const timer = setTimeout(() => { if (!live && !details) setScene({ url: item.logo, seed: item.name }); }, 1500); return () => clearTimeout(timer); }, [details]); // eslint-disable-line
  const title = now?.title ?? item.name, rating = details?.rating || item.rating;
  const facts = live ? (now ? `${item.name}, ${t.fromTo(clock(now.start), clock(now.end))}` : t.live)
    : [details?.genre?.split(",")[0]?.trim() || t[item.type === "movie" ? "movie" : "series"], /^\d{4}/.exec(details?.released ?? "")?.[0], details?.seconds && details.seconds >= 60 && t.length(details.seconds)].filter(Boolean).join(", ");
  return (
    <section className="gutter hero swap" aria-label={title}>
      <h1 className={title.length > 24 ? "long" : ""}>{title}</h1>
      <p className={live ? "facts onair" : "facts"}><span>{facts}</span>{!!rating && <span className="badge">{rating.toFixed(1)}</span>}</p>
      <p className="plot">{now?.description || details?.plot}</p>
      <div className="buttons">
        <Button icon={Play} primary data-first onClick={() => void watch(source.id, item, live ? { group: "all", place: -1 } : undefined)}>{t.play}</Button>
        <Button icon={favourite ? Check : Plus} aria-pressed={favourite} onClick={() => setFavourite(source.id, item, !favourite)}>{favourite ? t.inFavourites : t.favourite}</Button>
      </div>
    </section>
  );
}

function Row({ id, title, cards }: { id: number; title: string; cards: Card[] }) {
  const track = useRef<HTMLDivElement>(null), [ends, setEnds] = useState({ left: false, right: false });
  const look = () => { const l = track.current; if (l) setEnds({ left: l.scrollLeft > 8, right: l.scrollLeft + l.clientWidth < l.scrollWidth - 8 }); };
  useEffect(() => { look(); const o = new ResizeObserver(look); o.observe(track.current!); return () => o.disconnect(); }, [cards.length]);
  const move = (d: number) => track.current?.scrollBy({ left: d * track.current.clientWidth * 0.8, behavior: "smooth" });
  return (
    <section className="row" aria-label={title}>
      <h2 className="gutter">{title}</h2>
      <div className="track" data-track ref={track} onScroll={look}>
        {cards.map((c, i) => (c.item.type === "live" ? <ChannelCard key={c.item.id} id={id} item={c.item} group={title === t.favouriteChannels ? "favourites" : "all"} place={title === t.favouriteChannels ? i : -1} /> : <TitleCard key={c.item.type + c.item.id} id={id} card={c} />))}
      </div>
      {ends.left && <IconButton tabIndex={-1} className="move left" icon={ChevronLeft} label={t.scrollLeft} onClick={() => move(-1)} />}
      {ends.right && <IconButton tabIndex={-1} className="move right" icon={ChevronRight} label={t.scrollRight} onClick={() => move(1)} />}
    </section>
  );
}

function ChannelCard({ id, item, group, place }: { id: number; item: Shown; group: "favourites" | "all"; place: number }) {
  const box = useRef<HTMLButtonElement>(null), [visible, setVisible] = useState(false);
  useEffect(() => { const o = new IntersectionObserver(([e]) => setVisible(e!.isIntersecting)); o.observe(box.current!); return () => o.disconnect(); }, []);
  const now = useNow(id, item, visible)[0];
  useStore(minute);
  return (
    <button ref={box} type="button" className="card" aria-disabled={item.missing} onClick={async () => { if (!item.missing) void watch(id, item, { group, place: place >= 0 ? place : await library.placeOf(id, "live", group, item.id) }); }}>
      <span className="pic"><ChannelArt item={item} />{now && <Progress plain part={part(now)} />}</span>
      <span className="under">{item.missing ? t.notInList : (now?.title ?? (item.number !== undefined ? t.channelNumber(item.number) : ""))}<span className="sr-only">{item.name}</span></span>
    </button>
  );
}

const TitleCard = ({ id, card: { item, part, episode } }: { id: number; card: Card }) => (
  <button type="button" className="card" onClick={() => void watch(id, item, undefined, episode)}>
    <span className={part === undefined ? "pic" : "pic started"}><TitleArt item={item} /><b className="name">{item.name}</b>{part !== undefined && <Progress part={part} />}</span>
  </button>
);
