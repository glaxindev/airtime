import { Ellipsis, Inbox, List, LockOpen, Play, Plus, RefreshCw, Trash2, TriangleAlert, Tv } from "lucide-react";
import { useEffect, useState } from "react";
import { library } from "../library/client";
import type { SourceInfo } from "../library/library";
import { playing, stop } from "./playback";
import { changed, go, lastSource, loading, refresh, useStore } from "./state";
import { ago, day, problemText, t } from "./strings";
import { Confirm, deep, IconButton, MenuButton, setScene } from "./ui";

const ICONS = { xtream: Tv, m3u: List, free: Inbox };

export function Sources({ sources }: { sources?: SourceInfo[] }) {
  const [leaving, setLeaving] = useState<SourceInfo>();
  useEffect(() => { setScene({ seed: "Airtime" }); deep.set(false); }, []);
  return (
    <div className="gutter sources">
      <h1>{t.sources}</h1>
      <p className="dim">{t.sourcesText}</p>
      <ul className="cards">
        {sources?.map((s) => <li key={s.id}><Card s={s} onRemove={() => setLeaving(s)} /></li>)}
        {sources && <li><a className="source glass add" href="#/add"><Plus aria-hidden /><b>{t.addSource}</b><span className="small dim">{t.addSourceText}</span></a></li>}
      </ul>
      {sources?.some((s) => s.kind === "free") && <p className="small dim credit">{t.freeCredit}</p>}
      {leaving && <Confirm title={t.removeQuestion(leaving.name)} text={t.removeText} yes={t.remove} no={t.keep} icon={Trash2} onClose={() => setLeaving(undefined)} onYes={() => { if (playing.value?.sourceId === leaving.id) stop(); setLeaving(undefined); void library.remove(leaving.id).then(changed); }} />}
    </div>
  );
}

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
        <a className="launch" href={`#/home/${s.id}`} aria-label={`${t.launch}, ${s.name}`} data-first={s.id === lastSource.value || undefined}><Play aria-hidden fill="currentColor" />{t.launch}</a>
      </span>
      <MenuButton label={t.options(s.name)} trigger={<IconButton icon={Ellipsis} label={t.options(s.name)} className="more" />} groups={[{ options: [
        { label: t.launch, icon: Play, onChoose: () => go("home", s.id) },
        { label: t.refresh, icon: RefreshCw, onChoose: () => void refresh(s, "live") },
        { label: t.remove, icon: Trash2, onChoose: onRemove },
      ] }]} />
    </div>
  );
}
