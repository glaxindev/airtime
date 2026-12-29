import { Clapperboard, Download, House, Layers, Search as Magnifier, Settings as Cog, Tv, TvMinimalPlay, type LucideIcon } from "lucide-react";
import { lazy, Suspense, useEffect, useLayoutEffect, useRef, useState, type ReactNode } from "react";
import { library } from "../library/client";
import { FREE_CHANNELS } from "../library/library-links";
import type { SourceInfo } from "../library/library";
import { AddSource } from "./AddSource";
import { Browse } from "./Browse";
import { Details } from "./Details";
import { ShelfPage } from "./Home";
import { lastMark, startKeys } from "./keys";
import { LivePage } from "./Live";
import { leave, playing } from "./playback";
import { SearchPage } from "./Search";
import { Sources } from "./Sources";
import { autoLaunch, changed, freeAdded, go, lastSource, lessMotion, need, online, open, route, to, useShelves, useSources, useStore, type Page, type Route } from "./state";
import { t } from "./strings";
import { Backdrop, IconButton, Mark } from "./ui";
import { Watch } from "./Watch";

/** Test streams at #check. Only in development and in the build that the browser tests use. */
const Check = import.meta.env.DEV || import.meta.env.VITE_INCLUDE_CHECKS === "true" ? lazy(() => import("../Check").then((m) => ({ default: m.Check }))) : undefined;
const Settings = lazy(() => import("./Settings").then((m) => ({ default: m.Settings })));
const Install = lazy(() => import("./Install").then((m) => ({ default: m.Install })));
startKeys();

export const FREE = import.meta.env.VITE_INCLUDE_FREE_CHANNELS !== "false";
/** The Free channels card is there the first time, and stays away once it is removed. */
async function firstRun() {
  if (freeAdded.value || !FREE) return;
  freeAdded.set(true);
  await library.addPlaylist(t.free, FREE_CHANNELS, "free");
  changed();
}
// Back from Home still leads to Sources, so this is a new place in the history. A link followed while loading would not be.
if (autoLaunch.value && lastSource.value && !location.hash.replace(/^#\/?/, "")) { history.pushState(null, "", to("home", lastSource.value)); open(location.hash, true); }

export function App() {
  const now = useStore(route), sources = useSources(), film = useStore(playing);
  const watching = now.page === "watch" && !!film;
  // The page below the player stays as it was, so Back returns to the same place.
  const [below, setBelow] = useState(now);
  if (now.page !== "watch" && now !== below) setBelow(now);
  const { page, id } = below;
  const source = sources?.find((s) => s.id === id);
  const calm = useStore(lessMotion), connected = useStore(online);
  useLayoutEffect(() => { if (calm) document.documentElement.dataset.calm = "1"; else delete document.documentElement.dataset.calm; }, [calm]);
  useEffect(() => { if (page !== "check") void firstRun(); }, [page === "check"]); // eslint-disable-line
  // The list on screen can be older than a source that was just added, so the library is asked before giving up on it.
  useEffect(() => {
    if (!sources || !id || source) return;
    let on = true;
    void library.sources().then((all) => { if (on) if (all.some((s) => s.id === id)) changed(); else go("sources", undefined, true); });
    return () => { on = false; };
  }, [sources, source, id]);
  useEffect(() => { if (source) { lastSource.set(source.id); if (page !== "edit") void need(source, "live"); } }, [source?.id]); // eslint-disable-line
  // Leaving the player by any way, also the browser's own Back button.
  const before = useRef(now.page);
  useEffect(() => {
    if (before.current === "watch" && now.page !== "watch") leave(now.page === "live");
    else if (before.current === "live" && now.page !== "watch" && now.page !== "live") leave(false);
    before.current = now.page;
  }, [now.page]);
  useEffect(() => { if (now.page === "watch" && !film) go("home", now.id, true); }, [now, film]);

  if (page === "check" && Check) return <Suspense><Check /></Suspense>;
  const own = ["sources", "add", "install"].includes(page) || (page === "settings" && !id);
  return (
    <>
      <Backdrop off={watching} />
      <div className={`app ${watching ? "covered" : ""}`} inert={watching}>
        <header className="bar">
          <a href="#/" className="logo" aria-label={`${t.airtime}, ${t.sources}`}><Mark /></a>
          {source && !own && <Tabs at={below} source={source} />}
          <div className="bar-end">
            {page !== "install" && <a className="blue install" href="#/install"><Download aria-hidden /><span>{t.installApp}</span></a>}
            {page !== "sources" && <IconButton icon={Layers} label={t.sources} onClick={() => go("sources")} />}
            {page !== "settings" && <IconButton icon={Cog} label={t.settings} onClick={() => go("settings", source?.id)} />}
          </div>
        </header>
        <Place key={below.n} at={below} tabs={!!source && !own}>
          {(page === "sources" || page === "check") && <Sources sources={sources} />}
          {page === "add" && <AddSource />}
          {page === "install" && <Suspense><Install /></Suspense>}
          {page === "settings" && (!id || source) && <Suspense><Settings source={source} part={below.rest[0]} /></Suspense>}
          {source && <>
            {page === "edit" && <AddSource edit={source} />}
            {(page === "home" || page === "movies" || page === "series") && <ShelfPage source={source} page={page} />}
            {page === "live" && <LivePage source={source} />}
            {page === "search" && <SearchPage source={source} />}
            {page === "browse" && <Browse source={source} type={below.rest[0] === "series" ? "series" : "movie"} group={below.rest[1]} />}
            {(page === "movie" || page === "show") && <Details source={source} type={page === "movie" ? "movie" : "series"} id={below.rest[0] ?? ""} />}
          </>}
        </Place>
        {!connected && <p className="offline glass" role="status">{t.offline}</p>}
      </div>
      {watching && <Watch p={film} />}
    </>
  );
}

const places = new Map<number, { tops: [number, number][]; mark?: string }>();
/** The only part that scrolls. A page that is returned to opens where it was left, with the same thing in focus. */
function Place({ at, tabs, children }: { at: Route; tabs: boolean; children: ReactNode }) {
  const box = useRef<HTMLElement>(null);
  useLayoutEffect(() => {
    const el = box.current!, moving = () => [el, ...el.querySelectorAll<HTMLElement>("[data-track],[data-keep]")], old = at.back ? places.get(at.n) : undefined;
    let frame = 0;
    const restore = (left: number) => {
      if (!old) return;
      moving().forEach((m, i) => { const [x, y] = old.tops[i] ?? [0, 0]; if (Math.abs(m.scrollTop - y) > 1 || Math.abs(m.scrollLeft - x) > 1) m.scrollTo({ left: x, top: y, behavior: "instant" }); });
      const mark = old.mark && el.querySelector<HTMLElement>(`[data-k="${CSS.escape(old.mark)}"]`);
      if (mark && moving().length >= old.tops.length) { if (document.activeElement === document.body) mark.focus({ preventScroll: true }); return; }
      if (left) frame = requestAnimationFrame(() => restore(left - 1));
    };
    restore(90);
    // Below the top bar, a veil keeps the logo and buttons readable while content passes.
    const veil = () => document.documentElement.toggleAttribute("data-moved", el.scrollTop > 8);
    veil();
    el.addEventListener("scroll", veil, { passive: true });
    return () => { cancelAnimationFrame(frame); el.removeEventListener("scroll", veil); places.set(at.n, { tops: moving().map((m) => [m.scrollLeft, m.scrollTop]), mark: lastMark() }); };
  }, []); // eslint-disable-line
  return <main ref={box} className={tabs ? "page with-tabs" : "page"}>{children}</main>;
}

const TABS: [Page, LucideIcon][] = [["home", House], ["live", Tv], ["movies", Clapperboard], ["series", TvMinimalPlay], ["search", Magnifier]];
function Tabs({ at, source }: { at: Route; source: SourceInfo }) {
  const nav = useRef<HTMLElement>(null), [pill, setPill] = useState({ x: 0, w: 0 }), shelves = useShelves(source.id);
  // Pages that would always be empty are left out. A provider's lists are only known once they were loaded.
  const has = (type: "movie" | "series") => { const s = shelves?.[type]; return s ? s.items > 0 : source.kind === "xtream"; };
  const page = at.page === "browse" ? (at.rest[0] === "series" ? "series" : "movies") : at.page === "movie" ? "movies" : at.page === "show" ? "series" : at.page;
  const shown = TABS.filter(([p]) => (p === "movies" ? has("movie") : p === "series" ? has("series") : true));
  useLayoutEffect(() => {
    const place = () => { const a = nav.current?.querySelector<HTMLElement>("[aria-current]"); setPill(a ? { x: a.offsetLeft, w: a.offsetWidth } : { x: 0, w: 0 }); };
    place();
    void document.fonts.ready.then(place);
    window.addEventListener("resize", place);
    return () => window.removeEventListener("resize", place);
  }, [page, shown.length]);
  return (
    <nav ref={nav} className="tabs glass" aria-label={t.pages}>
      <i style={{ width: pill.w, transform: `translateX(${pill.x}px)` }} />
      {shown.map(([p, Icon]) => <a key={p} href={to(p, source.id)} aria-current={p === page ? "page" : undefined}><Icon aria-hidden /><span>{t[p as "home"]}</span></a>)}
    </nav>
  );
}
