import { lazy, Suspense, useCallback, useEffect, useRef, useState, type KeyboardEvent } from "react";
import { explain } from "./core/playback";
import { EMPTY, PlayerEngine, type Media, type PlaybackInfo } from "./player/engine";
import { mediaOf, streams, testServer, type Stream } from "./streams";
import { t } from "./check-strings";
import { environment, formats, missingFormat, supports } from "./support";

const LibraryPanel = lazy(() => import("./LibraryPanel").then((m) => ({ default: m.LibraryPanel })));
const groups = [...new Set(streams.map((s) => s.group))];

/** Hidden test screens at #check: every test stream, a library import, and what this browser can decode. */
export function Check() {
  const video = useRef<HTMLVideoElement>(null);
  const engine = useRef<PlayerEngine>(undefined);
  const [current, setCurrent] = useState<Stream>();
  const [info, setInfo] = useState<PlaybackInfo>(EMPTY);
  const [tab, setTab] = useState<"playback" | "library">("playback");
  const [item, setItem] = useState<{ name: string; now?: string }>();
  const [diagnostics, setDiagnostics] = useState(location.hash === "#check/diagnostics");
  const missing = current && missingFormat(current.video, current.audio);
  const blocked = missing ?? (current?.clip?.endsWith(".mkv") ? "MKV" : undefined);

  useEffect(() => {
    const e = new PlayerEngine(video.current!, setInfo);
    engine.current = e;
    return () => e.dispose();
  }, []);

  const open = useCallback((s: Stream) => {
    setCurrent(s);
    setItem(undefined);
    if (missingFormat(s.video, s.audio) || s.clip?.endsWith(".mkv")) return engine.current?.stop();
    void engine.current?.play(mediaOf(s));
  }, []);

  const openMedia = useCallback((name: string, media: Media, now?: string) => {
    setCurrent(undefined);
    setItem({ name, now });
    if (now === undefined) void engine.current?.play(media);
  }, []);
  const name = current?.name ?? item?.name;
  const why = info.phase === "failed" && info.failure ? explain(info.failure) : undefined;

  // Hidden: the version label opens this too, on a double click.
  const showDiagnostics = (show: boolean) => {
    if (show) engine.current?.stop();
    setDiagnostics(show);
  };

  const onKey = (e: KeyboardEvent) => {
    if (diagnostics || tab === "library") return;
    const step = e.key === "ArrowDown" ? 1 : e.key === "ArrowUp" ? -1 : 0;
    if (step) {
      e.preventDefault();
      if (e.repeat) return; // Holding the key must not open many connections.
      const index = current ? streams.indexOf(current) : step > 0 ? -1 : 0;
      const next = streams[(index + step + streams.length) % streams.length]!;
      open(next);
      document.getElementById(`stream-${next.id}`)?.focus();
    } else if (e.key === " " && current) {
      e.preventDefault();
      engine.current?.togglePause();
    } else if (e.key === "f") {
      if (document.fullscreenElement) void document.exitFullscreen();
      else void video.current?.requestFullscreen();
    }
  };

  return (
    <div className="flex min-h-dvh flex-col lg:h-dvh lg:flex-row" onKeyDown={onKey}>
      <nav aria-label={t.title} className="order-2 flex flex-col gap-6 overflow-y-auto p-5 lg:order-1 lg:w-90 lg:shrink-0 lg:p-8 lg:pr-4">
        <header className="flex items-center gap-3">
          <img src="/airtime-tile.svg" alt="Airtime" className="size-9" />
          <h1 className="text-title">{t.title}</h1>
        </header>
        <div className="flex gap-2">
          {(["playback", "library"] as const).map((id) => (
            <button key={id} type="button" aria-pressed={tab === id} onClick={() => setTab(id)} className="min-h-12 flex-1 rounded-full bg-surface font-medium hover:bg-raised aria-pressed:bg-raised aria-pressed:text-brand-text">{t[id]}</button>
          ))}
        </div>
        {tab === "library" && <Suspense><LibraryPanel onPlay={openMedia} /></Suspense>}
        {tab === "playback" && groups.map((group) => (
          <section key={group} className="flex flex-col gap-1.5">
            <h2 className="pb-1 text-sm text-muted">{group}</h2>
            {streams.filter((s) => s.group === group).map((s) => (
              <button
                key={s.id} id={`stream-${s.id}`} type="button" onClick={() => open(s)} aria-current={s === current}
                className="flex min-h-12 items-center justify-between gap-3 rounded-card px-4 text-left font-medium hover:bg-raised aria-[current=true]:bg-brand aria-[current=true]:text-on-brand"
              >
                <span className="truncate">{s.name}</span>
                {s.live && <LiveMark />}
              </button>
            ))}
          </section>
        ))}
        <footer className="mt-auto flex flex-col gap-1 text-sm text-muted">
          <span className="break-all">{t.server} {testServer}</span>
          <button type="button" className="min-h-12 self-start text-left" onDoubleClick={() => showDiagnostics(!diagnostics)}>{t.version}</button>
        </footer>
      </nav>

      <main className="order-1 flex min-w-0 flex-1 flex-col lg:order-2 lg:p-8 lg:pl-4">
        <div className={diagnostics ? "hidden" : "flex flex-1 flex-col gap-6"}>
          <div className="relative aspect-video w-full overflow-hidden bg-black lg:rounded-panel">
            <video ref={video} playsInline controls={!!name && !blocked && info.phase !== "failed"} className="size-full" />
            {!name && <Message title={t.pick} help={t.pickHelp} />}
            {blocked && <Message title={t.unsupported(blocked)} help={t.unsupportedHelp} />}
            {!blocked && info.phase === "failed" && <Message title={t.phases.failed} help={why ? t.causes[why.cause] : (info.error ?? "")} />}
          </div>
          {name && (
            <div className="flex flex-col gap-4 px-5 lg:px-0">
              <div className="flex flex-wrap items-baseline gap-x-4 gap-y-1">
                <h2 className="text-2xl font-semibold lg:text-3xl">{name}</h2>
                {current && <span className="text-brand-text">{current.video}, {current.audio}</span>}
                <span role="status" className="text-muted">{blocked ? "" : t.phases[info.phase]}</span>
              </div>
              {!blocked && (
                <Facts rows={[
                  [t.player, info.engine ?? t.none],
                  [t.picture, info.size ?? t.none],
                  ...(info.quality ? [[t.quality, info.quality] as [string, string]] : []),
                  [t.start, info.startMs === undefined ? t.none : `${info.startMs} ms`],
                  [t.health, t.healthValue(info.stalls, info.dropped, info.retries)],
                  ...(item?.now ? [[t.onNow, item.now] as [string, string]] : []),
                  ...(why ? [[why.certain ? t.cause : t.likely, t.causes[why.cause]] as [string, string]] : []),
                  ...(info.error ? [[t.problem, info.error] as [string, string]] : []),
                ]} />
              )}
            </div>
          )}
        </div>
        {diagnostics && (
          <div className="flex flex-col gap-8 p-5 lg:p-0">
            <h2 className="text-3xl font-semibold">{t.diagnostics}</h2>
            <Facts rows={environment()} />
            <section className="flex flex-col gap-3">
              <h3 className="text-xl font-semibold">{t.browserFormats}</h3>
              <Facts rows={formats.map((f) => [f, supports(f) ? t.yes : t.no])} />
            </section>
            <button type="button" className="min-h-12 self-start rounded-full bg-brand px-6 font-semibold text-on-brand" onClick={() => showDiagnostics(false)}>{t.back}</button>
          </div>
        )}
      </main>
    </div>
  );
}

const LiveMark = () => (
  <span className="flex shrink-0 items-center gap-1.5 text-sm"><span className="size-2 rounded-full bg-live" />{t.live}</span>
);

const Message = ({ title, help }: { title: string; help: string }) => (
  <div className="absolute inset-0 flex flex-col items-center justify-center gap-2 bg-surface p-6 text-center">
    <p className="text-xl font-semibold text-balance lg:text-3xl">{title}</p>
    <p className="max-w-prose text-muted">{help}</p>
  </div>
);

const Facts = ({ rows }: { rows: [string, string][] }) => (
  <dl className="grid grid-cols-[minmax(7rem,auto)_1fr] justify-start gap-x-6 gap-y-1.5">
    {rows.map(([name, value]) => (
      <div key={name} className="contents"><dt className="text-muted">{name}</dt><dd className="tabular-nums">{value}</dd></div>
    ))}
  </dl>
);
