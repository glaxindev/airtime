import { Layers, Moon, Sun } from "lucide-react";
import { lazy, Suspense, useEffect, useLayoutEffect, useRef, useState } from "react";
import { library } from "../library/client";
import { FREE_CHANNELS } from "../library/library-links";
import { AddSource } from "./AddSource";
import { HomePage } from "./Home";
import { startKeys } from "./keys";
import { LivePage } from "./Live";
import { leave, playing } from "./playback";
import { Sources } from "./Sources";
import { changed, freeAdded, go, lastSource, need, route, theme, useSources, useStore } from "./state";
import { t } from "./strings";
import { Backdrop, IconButton, Mark } from "./ui";
import { Watch } from "./Watch";

const Check = lazy(() => import("../Check").then((m) => ({ default: m.Check })));
startKeys();

/** The Free channels card is there the first time, and stays away once it is removed. */
async function firstRun() {
  if (freeAdded.value || import.meta.env.VITE_INCLUDE_FREE_CHANNELS === "false") return;
  freeAdded.set(true);
  await library.addPlaylist(t.free, FREE_CHANNELS, "free");
  changed();
}

export function App() {
  const { page, id } = useStore(route), look = useStore(theme), sources = useSources();
  const source = sources?.find((s) => s.id === id);
  const now = useStore(playing);
  const watching = page === "watch" && !!now;
  useLayoutEffect(() => { document.documentElement.dataset.theme = look; }, [look]);
  useEffect(() => { if (page !== "check") void firstRun(); }, [page === "check"]); // eslint-disable-line
  // The list on screen can be older than a source that was just added, so the library is asked before giving up on it.
  useEffect(() => {
    if (!sources || !id || source || page === "sources") return;
    let on = true;
    void library.sources().then((all) => { if (on) if (all.some((s) => s.id === id)) changed(); else go("sources", undefined, true); });
    return () => { on = false; };
  }, [sources, source, id, page]);
  useEffect(() => { if (source) { lastSource.set(source.id); void need(source, "live"); } }, [source?.id]); // eslint-disable-line
  // Leaving the player by any way, also the browser's own Back button.
  const before = useRef(page);
  useEffect(() => {
    if (before.current === "watch" && page !== "watch") leave(page === "live");
    else if (before.current === "live" && page !== "watch" && page !== "live") leave(false);
    before.current = page;
  }, [page]);
  useEffect(() => { if (page === "watch" && !now) go("home", id, true); }, [page, now, id]);
  // The page below the player stays as it was, so Back returns to the same place.
  const [below, setBelow] = useState(page);
  if (page !== "watch" && page !== below) setBelow(page);

  if (page === "check") return <Suspense><Check /></Suspense>;
  return (
    <>
      <Backdrop off={watching} />
      <div className={`app ${watching ? "covered" : ""}`} inert={watching}>
        <header className="bar">
          <a href="#/" className="logo" aria-label={`${t.airtime}, ${t.sources}`}><Mark /></a>
          {source && (below === "home" || below === "live") && <Tabs page={below} id={source.id} />}
          <div className="bar-end">
            {below !== "sources" && <IconButton icon={Layers} label={t.sources} onClick={() => go("sources")} />}
            <IconButton icon={look === "dark" ? Sun : Moon} label={look === "dark" ? t.lightTheme : t.darkTheme} onClick={() => theme.set(look === "dark" ? "light" : "dark")} />
          </div>
        </header>
        <main key={below} className="page">
          {below === "sources" && <Sources sources={sources} />}
          {below === "add" && <AddSource />}
          {below === "home" && source && <HomePage source={source} />}
          {below === "live" && source && <LivePage source={source} />}
        </main>
      </div>
      {watching && <Watch p={now} />}
    </>
  );
}

function Tabs({ page, id }: { page: "home" | "live"; id: number }) {
  const nav = useRef<HTMLElement>(null), [pill, setPill] = useState({ x: 0, w: 0 });
  useLayoutEffect(() => {
    const place = () => { const a = nav.current?.querySelector<HTMLElement>("[aria-current]"); if (a) setPill({ x: a.offsetLeft, w: a.offsetWidth }); };
    place();
    void document.fonts.ready.then(place);
    window.addEventListener("resize", place);
    return () => window.removeEventListener("resize", place);
  }, [page]);
  return (
    <nav ref={nav} className="tabs glass" aria-label={t.pages}>
      <i style={{ width: pill.w, transform: `translateX(${pill.x}px)` }} />
      {(["home", "live"] as const).map((p) => <a key={p} href={`#/${p}/${id}`} aria-current={p === page ? "page" : undefined}>{t[p]}</a>)}
    </nav>
  );
}
