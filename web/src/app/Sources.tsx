import { Ellipsis, FileText, Inbox, Link, List, LockOpen, LogIn, Pencil, Play, Plus, RefreshCw, Trash2, TriangleAlert, Tv } from "lucide-react";
import { useEffect, useState } from "react";
import { library } from "../library/client";
import { FREE_CHANNELS } from "../library/library-links";
import type { SourceInfo } from "../library/library";
import { environment, supports } from "../support";
import { FREE } from "./App";
import { playing, stop } from "./playback";
import { autoLaunch, changed, go, lastSource, loading, refresh, useStore } from "./state";
import { ago, day, problemText, t } from "./strings";
import { Confirm, deep, IconButton, MenuButton, setScene, Switch } from "./ui";

const ICONS = { xtream: Tv, m3u: List, free: Inbox };
const WAYS = { login: LogIn, link: Link, file: FileText } as const;
const VIDEO = ["H.264", "HEVC", "AV1", "VP9"], SOUND = ["AAC", "MP3", "AC-3", "E-AC-3", "Opus"];

export function Sources({ sources }: { sources?: SourceInfo[] }) {
  const [leaving, setLeaving] = useState<SourceInfo>(), auto = useStore(autoLaunch);
  useEffect(() => { setScene({ seed: "Sources" }); deep.set(false); }, []);
  const addFree = () => void library.addPlaylist(t.free, FREE_CHANNELS, "free").then(changed);
  const streams = environment().find(([k]) => k === "MPEG-TS and HLS")?.[1].startsWith("Media Source") ? "HLS, MPEG-TS, MP4" : "HLS, MP4";
  return (
    <div className="gutter sources">
      <h1>{t.sources}</h1>
      <p className="dim">{t.sourcesText}</p>
      {!!sources?.length && <ul className="cards">{sources.map((s) => <li key={s.id}><Card s={s} onRemove={() => setLeaving(s)} /></li>)}</ul>}
      {sources && <section className="providers" aria-labelledby="add">
        <h2 id="add">{t.addSource}</h2>
        <p className="dim">{t.addSourceText}</p>
        <ul>
          {(Object.keys(WAYS) as (keyof typeof WAYS)[]).map((w) => { const Icon = WAYS[w], [name, text] = t.ways[w]!; return <li key={w}><a className="way glass" data-k={w} data-first={!sources.length && w === "login" || undefined} href={`#/add/0/${w}`}><Icon aria-hidden /><b>{name}</b><span className="small dim">{text}</span><Plus aria-hidden className="plus" /></a></li>; })}
          {FREE && !sources.some((s) => s.kind === "free") && <li><button type="button" className="way glass" onClick={addFree}><Inbox aria-hidden /><b>{t.ways.free[0]}</b><span className="small dim">{t.ways.free[1]}</span><Plus aria-hidden className="plus" /></button></li>}
        </ul>
        <div className="plays">
          <dl aria-label={t.plays}>
            <div><dt className="small dim">{t.streams}</dt><dd>{streams}</dd></div>
            <div><dt className="small dim">{t.videoFormats}</dt><dd>{VIDEO.filter(supports).join(", ")}</dd></div>
            <div><dt className="small dim">{t.soundFormats}</dt><dd>{SOUND.filter(supports).join(", ")}</dd></div>
          </dl>
          <p className="small dim">{t.playsMore}</p>
        </div>
      </section>}
      <div className="sources-end"><Switch title={t.autoLaunch} on={auto} onChange={(v) => autoLaunch.set(v)} />{sources?.some((s) => s.kind === "free") && <p className="small dim">{t.freeCredit}</p>}</div>
      {leaving && <RemoveSource source={leaving} onClose={() => setLeaving(undefined)} />}
    </div>
  );
}

export const RemoveSource = ({ source, onClose }: { source: SourceInfo; onClose: () => void }) => (
  <Confirm title={t.removeQuestion(source.name)} text={t.removeText} yes={t.remove} no={t.keep} icon={Trash2} onClose={onClose} onYes={() => { if (playing.value?.sourceId === source.id) stop(); onClose(); void library.remove(source.id).then(() => { changed(); go("sources", undefined, true); }); }} />
);

function Card({ s, onRemove }: { s: SourceInfo; onRemove: () => void }) {
  const Icon = ICONS[s.kind], busy = useStore(loading)[`${s.id}/live`];
  const problem = busy?.problem ?? s.problem;
  const facts = [
    s.kind === "xtream" && (s.expires ? t.expires(day(s.expires)) : s.status && t.neverExpires), s.max && t.connections(s.max), s.kind === "free" && t.freeText,
  ].filter(Boolean);
  return (
    <div className="source glass">
      <span className="kind small dim"><Icon aria-hidden />{t.kinds[s.kind]}</span>
      <h2>{s.name}</h2>
      {facts.map((f) => <span key={f as string} className="small dim">{f}</span>)}
      <span className="grow" />
      {problem ? <span className="small warn"><TriangleAlert aria-hidden />{problemText(problem)}</span> : s.address.startsWith("http:") && <span className="kind small dim"><LockOpen aria-hidden />{t.notEncrypted}</span>}
      <span className="source-end">
        <span className="tiny dim" role="status">{busy?.on ? t.loaded(busy.count) : s.lastRefresh ? t.updated(ago(s.lastRefresh)) : t.neverUpdated}</span>
        <a className="blue" href={`#/home/${s.id}`} data-k={`s${s.id}`} aria-label={`${t.launch}, ${s.name}`} data-first={s.id === lastSource.value || undefined}><Play aria-hidden fill="currentColor" /><span>{t.launch}</span></a>
      </span>
      <MenuButton label={t.options(s.name)} trigger={<IconButton icon={Ellipsis} label={t.options(s.name)} className="more" />} groups={[{ options: [
        { label: t.launch, icon: Play, onChoose: () => go("home", s.id) },
        { label: t.refresh, icon: RefreshCw, onChoose: () => void refresh(s, "live") },
        ...(s.kind === "free" ? [] : [{ label: t.edit, icon: Pencil, onChoose: () => go("edit", s.id) }]),
        { label: t.remove, icon: Trash2, onChoose: onRemove },
      ] }]} />
    </div>
  );
}
