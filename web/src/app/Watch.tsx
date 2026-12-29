import { ArrowLeft, Captions, EyeOff, Heart, List, Maximize, Minimize, Pause, PictureInPicture2, Play, RefreshCw, SkipForward, SlidersHorizontal, AudioLines, Volume2, VolumeX, Layers } from "lucide-react";
import { useCallback, useEffect, useRef, useState } from "react";
import { explain } from "../core/playback";
import { library } from "../library/client";
import type { Shown } from "../library/library";
import { VideoSlot } from "./Live";
import { engine, info, playNext, retry, video, watch, zap, type Playing } from "./playback";
import { focusBack } from "./keys";
import { clock, t, time2 } from "./strings";
import { changed, go, minute, part, setFavourite, useFavourites, useLibrary, useNow, useStore } from "./state";
import { Buffering, Button, ChannelArt, IconButton, MenuButton, Progress, type Option } from "./ui";

type Fit = "contain" | "cover" | "fill";

export function Watch({ p }: { p: Playing }) {
  const { sourceId: id, item } = p, live = item.type === "live", i = useStore(info);
  const [awake, setAwake] = useState(true), [panel, setPanel] = useState(false), [fit, setFit] = useState<Fit>("contain");
  const [full, setFull] = useState(false), [sound, setSound] = useState({ muted: video.muted, volume: video.volume }), [at, setAt] = useState({ now: 0, length: 0 });
  const box = useRef<HTMLDivElement>(null), sleep = useRef(0);
  const now = useNow(id, item), favourite = useFavourites(id)(item);
  useStore(minute);
  const failed = i.phase === "failed" || p.empty, paused = i.phase === "paused";
  const back = useCallback(() => { if (document.fullscreenElement) void document.exitFullscreen(); if (history.length > 1) history.back(); else go("home", id, true); }, [id]);
  const hide = () => { void library.hide(id, item).then(changed); back(); };

  const wake = useCallback(() => { setAwake(true); clearTimeout(sleep.current); sleep.current = window.setTimeout(() => setAwake(false), 5000); }, []);
  useEffect(() => { wake(); box.current?.focus(); return () => clearTimeout(sleep.current); }, [wake, item.id]);
  useEffect(() => {
    const stop = new AbortController(), on = (el: EventTarget, name: string, fn: () => void) => el.addEventListener(name, fn, { signal: stop.signal });
    on(video, "volumechange", () => setSound({ muted: video.muted, volume: video.volume }));
    on(video, "timeupdate", () => setAt({ now: video.currentTime, length: Number.isFinite(video.duration) ? video.duration : 0 }));
    on(document, "fullscreenchange", () => setFull(!!document.fullscreenElement));
    return () => { stop.abort(); focusBack(); if (document.pictureInPictureElement) void document.exitPictureInPicture(); };
  }, []);
  useEffect(() => { video.style.objectFit = fit; return () => { video.style.objectFit = ""; }; }, [fit]);
  useEffect(() => { document.title = `${item.name}, ${t.airtime}`; return () => { document.title = t.airtime; }; }, [item.name]);
  const fullScreen = () => { if (document.fullscreenElement) void document.exitFullscreen(); else if (document.documentElement.requestFullscreen) void document.documentElement.requestFullscreen(); else (video as unknown as { webkitEnterFullscreen?: () => void }).webkitEnterFullscreen?.(); };
  const seek = (d: number) => { video.currentTime = Math.min(video.duration || 0, Math.max(0, video.currentTime + d)); };

  useEffect(() => {
    const keys = (e: KeyboardEvent) => {
      if (e.ctrlKey || e.metaKey || e.altKey || document.querySelector("[role=menu]")) return; // An open menu has the keys.
      wake();
      const onButton = (e.target as HTMLElement).closest?.("button,input"), quiet = !onButton || onButton.classList.contains("stage");
      const list = panel && (e.target as HTMLElement).closest?.(".channel-panel");
      const act: Record<string, () => void> = {
        Escape: () => (panel ? setPanel(false) : back()), Backspace: () => (panel ? setPanel(false) : back()),
        f: fullScreen, m: () => { video.muted = !video.muted; }, c: () => live && p.group && setPanel(!panel),
        PageUp: () => void zap(1), PageDown: () => void zap(-1),
        ...(!list && live && { ArrowUp: () => void zap(1), ArrowDown: () => void zap(-1) }),
        ...(quiet && !panel && { " ": () => engine.togglePause(), ArrowLeft: () => (live ? p.group && setPanel(true) : seek(-10)), ArrowRight: () => !live && seek(10) }),
      };
      const run = act[e.key];
      if (run) { e.preventDefault(); if (!e.repeat || /^Arrow|^Page/.test(e.key)) run(); }
    };
    // Before the page's own arrow keys.
    window.addEventListener("keydown", keys, true);
    return () => window.removeEventListener("keydown", keys, true);
  });

  const off: Option = { label: t.off, chosen: i.chosenSubtitle < 0, onChoose: () => engine.chooseSubtitle(-1) };
  const options = [
    ...(i.qualities.length ? [{ title: t.quality, options: [{ label: t.automatic, chosen: i.chosenQuality < 0, onChoose: () => engine.chooseQuality(-1) }, ...i.qualities.map((q) => ({ label: q.name, chosen: q.id === i.chosenQuality, onChoose: () => engine.chooseQuality(q.id) }))] }] : []),
    { title: t.pictureSize, options: (["contain", "cover", "fill"] as const).map((f) => ({ label: t.fit[f], chosen: f === fit, onChoose: () => setFit(f) })) },
    ...(live ? [{ options: [{ label: t.hideChannel, icon: EyeOff, onChoose: hide }] }] : []),
  ];
  const show = awake || paused || !!failed, first = now[0];
  const title = live ? (first?.title ?? item.name) : item.name;
  const above = live ? (first ? `${item.name}${item.number !== undefined ? `, ${t.channelNumber(item.number)}` : ""}` : t.live) : p.episode && t.seasonEpisode(p.episode.season, p.episode.number);
  const waiting = ["loading", "buffering", "retrying"].includes(i.phase);
  return (
    <div ref={box} tabIndex={-1} className={`player ${show ? "" : "quiet"}`} role="region" aria-label={item.name} onPointerMove={wake} onFocus={wake}>
      <button type="button" className="stage" tabIndex={-1} aria-hidden onClick={(e) => { if (panel) setPanel(false); else if ((e.nativeEvent as PointerEvent).pointerType === "touch") wake(); else engine.togglePause(); }} onDoubleClick={fullScreen}><VideoSlot className="shown" /></button>
      {waiting && !p.empty && <div className="center"><Buffering />{i.phase === "retrying" && <p role="status">{t.reconnecting}</p>}</div>}
      {failed && <Help p={p} onChannels={() => setPanel(true)} />}
      <div className="player-top"><IconButton icon={ArrowLeft} label={t.back} onClick={back} /></div>
      {!failed && <div className="player-bar">
        <div className="player-head">
          <div className="player-title">{above && <p className={live ? "onair small" : "small"}>{above}</p>}<h1>{title}</h1></div>
          <div className="controls">
            <IconButton icon={paused ? Play : Pause} filled label={paused ? t.play : t.pause} onClick={() => engine.togglePause()} />
            {p.next && <IconButton icon={SkipForward} label={t.nextEpisode} onClick={() => void playNext()} />}
            <IconButton icon={Heart} filled={favourite} aria-pressed={favourite} label={favourite ? t.removeFavourite : t.addFavourite} onClick={() => setFavourite(id, item, !favourite)} />
            {live && p.group && <IconButton icon={List} label={t.channels} aria-expanded={panel} onClick={() => setPanel(!panel)} />}
            {!!i.subtitles.length && <MenuButton label={t.subtitles} trigger={<IconButton icon={Captions} label={t.subtitles} />} groups={[{ title: t.subtitles, options: [off, ...i.subtitles.map((s) => ({ label: s.name, chosen: s.id === i.chosenSubtitle, onChoose: () => engine.chooseSubtitle(s.id) }))] }]} />}
            {!!i.sounds.length && <MenuButton label={t.sound} trigger={<IconButton icon={AudioLines} label={t.sound} />} groups={[{ title: t.sound, options: i.sounds.map((s) => ({ label: s.name, chosen: s.id === i.chosenSound, onChoose: () => engine.chooseSound(s.id) })) }]} />}
            <MenuButton label={t.moreOptions} trigger={<IconButton icon={SlidersHorizontal} label={t.moreOptions} />} groups={options} />
            <span className="volume"><IconButton icon={sound.muted || !sound.volume ? VolumeX : Volume2} label={sound.muted ? t.unmute : t.mute} onClick={() => { video.muted = !video.muted; }} />
              <input type="range" min={0} max={1} step={0.05} value={sound.muted ? 0 : sound.volume} aria-label={t.volume} onChange={(e) => { video.volume = Number(e.target.value); video.muted = false; }} /></span>
            {document.pictureInPictureEnabled && <IconButton icon={PictureInPicture2} label={t.pip} onClick={() => void (document.pictureInPictureElement ? document.exitPictureInPicture() : video.requestPictureInPicture()).catch(() => {})} />}
            <IconButton icon={full ? Minimize : Maximize} label={full ? t.leaveFullScreen : t.fullScreen} onClick={fullScreen} />
          </div>
        </div>
        {live ? first && <><Progress part={part(first)} /><p className="times tiny"><span>{clock(first.start)}</span><span>{clock(first.end)}</span></p></>
          : <><input className="seek" type="range" min={0} max={at.length || 1} step={1} value={at.now} style={{ "--at": `${(at.now / (at.length || 1)) * 100}%` } as React.CSSProperties} aria-label={t.position} aria-valuetext={time2(at.now)} onKeyDown={(e) => { const by = { ArrowLeft: -10, ArrowRight: 10 }[e.key]; if (by) { e.preventDefault(); seek(by); } }} onChange={(e) => { video.currentTime = Number(e.target.value); }} /><p className="times tiny"><span>{time2(at.now)}</span><span>−{time2(Math.max(0, at.length - at.now))}</span></p></>}
        {p.needsHeaders && <p className="small dim">{t.needsHeaders}</p>}
      </div>}
      {panel && p.group && <Panel p={p} onClose={() => { setPanel(false); box.current?.focus(); }} />}
    </div>
  );
}

/** The channels around this one, over the picture. */
function Panel({ p, onClose }: { p: Playing; onClose: () => void }) {
  const [from] = useState(() => Math.max(0, p.place - 20)), box = useRef<HTMLDivElement>(null);
  const rows = useLibrary(() => library.rows(p.sourceId, "live", p.group!, from, 80), ["panel", p.sourceId, p.group, from])?.rows;
  useEffect(() => { const el = box.current?.querySelector<HTMLElement>("[aria-current]") ?? box.current?.querySelector("button"); el?.focus({ preventScroll: true }); el?.scrollIntoView({ block: "center" }); }, [!!rows]); // eslint-disable-line
  return (
    <div ref={box} className="channel-panel glass panel" role="group" aria-label={t.channels} onKeyDown={(e) => { if (e.key === "ArrowRight") { e.stopPropagation(); e.preventDefault(); onClose(); } }}>
      {rows?.map((item, n) => <PanelLine key={item.id} p={p} item={item} onChoose={() => { if (item.id !== p.item.id) void watch(p.sourceId, item, { group: p.group!, place: from + n }); onClose(); }} />)}
    </div>
  );
}
function PanelLine({ p, item, onChoose }: { p: Playing; item: Shown; onChoose: () => void }) {
  const box = useRef<HTMLButtonElement>(null), [visible, setVisible] = useState(false), now = useNow(p.sourceId, item, visible)[0];
  useEffect(() => { const o = new IntersectionObserver(([e]) => setVisible(e!.isIntersecting)); o.observe(box.current!); return () => o.disconnect(); }, []);
  return <button ref={box} type="button" className="item channel" aria-current={item.id === p.item.id || undefined} disabled={item.missing} onClick={onChoose}><ChannelArt item={item} small /><span className="two"><span className="el">{item.name}</span><span className="el small dim">{item.missing ? t.notInList : now?.title}</span></span></button>;
}

/** One likely cause and one thing to do. */
function Help({ p, onChannels }: { p: Playing; onChannels: () => void }) {
  const i = useStore(info), { cause } = explain(i.failure ?? {});
  const [title, text] = p.empty ? [t.noEpisodes, ""] : t.help[cause];
  const other = p.group && ["Region", "ChannelOffline", "BrowserBlocked", "FormatNotSupported"].includes(cause);
  return (
    <div className="help" role="alert">
      <p className="small dim">{p.item.name}</p><h1>{title}</h1><p className="dim">{text}</p>
      {p.needsHeaders && <p className="dim">{t.needsHeaders}</p>}
      <div className="buttons">
        {p.empty ? null : cause === "AccountExpired" ? <Button primary icon={Layers} onClick={() => go("sources")}>{t.goSources}</Button>
          : other && cause !== "ChannelOffline" ? <Button primary icon={List} onClick={onChannels}>{t.chooseChannel}</Button> : <Button primary icon={RefreshCw} autoFocus onClick={retry}>{t.tryAgain}</Button>}
      </div>
    </div>
  );
}
