import { ArrowDown, ArrowUp, EyeOff, FolderOpen, Info, List, Pencil, Pin, PinOff, RefreshCw, Save, SlidersHorizontal, Trash2, TriangleAlert, Tv, Undo2, type LucideIcon } from "lucide-react";
import { useEffect, useState, type FormEvent, type ReactNode } from "react";
import { ITEM_TYPES, SourceError, type ItemType } from "../core/models";
import { library } from "../library/client";
import type { SourceInfo } from "../library/library";
import { Field } from "./AddSource";
import { FREE } from "./App";
import { RemoveSource } from "./Sources";
import { autoLaunch, changed, lessMotion, loading, open, previewOn, refresh, to, useLibrary, useShelves, useSources, useStore } from "./state";
import { ago, problemText, t } from "./strings";
import { Button, deep, IconButton, Note, setScene, Switch } from "./ui";

const PARTS = { general: [SlidersHorizontal, t.general], source: [Tv, t.thisSource], categories: [List, t.categories], hidden: [EyeOff, t.hiddenChannels], backup: [Save, t.backup], about: [Info, t.about] } as const;
type Part = keyof typeof PARTS;

export function Settings({ source, part: asked }: { source?: SourceInfo; part?: string }) {
  const parts = (Object.keys(PARTS) as Part[]).filter((p) => source || !["source", "categories", "hidden"].includes(p)), part = parts.find((p) => p === asked) ?? "general";
  useEffect(() => { deep.set(true); setScene({ seed: "Settings" }); }, []);
  return (
    <div className="gutter settings">
      <h1>{t.settings}</h1>
      <div className="settings-body">
        <nav className="ways glass panel" aria-label={t.settings}>
          {parts.map((p) => { const [Icon, name] = PARTS[p]; return <a key={p} className="item" aria-current={p === part || undefined} href={to("settings", source?.id, p)} onClick={(e) => { e.preventDefault(); open(to("settings", source?.id, p), true); }}><Icon aria-hidden /><span className="el">{name}</span></a>; })}
        </nav>
        <section className="glass panel settings-part" aria-label={PARTS[part][1]}>
          {part === "general" && <General />}
          {part === "source" && source && <ThisSource source={source} />}
          {part === "categories" && source && <Categories source={source} />}
          {part === "hidden" && source && <Hidden source={source} />}
          {part === "backup" && <Backup />}
          {part === "about" && <About />}
        </section>
      </div>
    </div>
  );
}

function General() {
  return <>
    <Switch title={t.autoLaunch} text={t.autoLaunchText} on={useStore(autoLaunch)} onChange={(v) => autoLaunch.set(v)} />
    <Switch title={t.preview} text={t.previewSetting} on={useStore(previewOn)} onChange={(v) => previewOn.set(v)} />
    <Switch title={t.lessMotion} text={t.lessMotionText} on={useStore(lessMotion)} onChange={(v) => lessMotion.set(v)} />
  </>;
}

const Line = ({ icon: Icon, title, text, value, onClick }: { icon: LucideIcon; title: string; text: string; value?: string; onClick: () => void }) => (
  <button type="button" className="item setting" onClick={onClick}><Icon aria-hidden /><span className="two"><span>{title}</span><span className="small dim">{text}</span></span>{value && <span className="small dim" role="status">{value}</span>}</button>
);

function ThisSource({ source }: { source: SourceInfo }) {
  const busy = useStore(loading), shelves = useShelves(source.id), [leaving, setLeaving] = useState(false);
  const now = ITEM_TYPES.map((x) => busy[`${source.id}/${x}`]), on = now.filter((l) => l?.on), problem = now.find((l) => l?.problem);
  const again = async () => { for (const x of ITEM_TYPES) if (x === "live" || (source.kind === "xtream" && shelves?.[x]?.ready)) await refresh(source, x); };
  return <>
    <h2>{source.name}</h2>
    <Line icon={RefreshCw} title={t.refreshNow} text={t.refreshText} value={on.length ? t.loaded(on.reduce((n, l) => n + l!.count, 0)) : problem ? t.cannotRefresh : source.lastRefresh ? t.updated(ago(source.lastRefresh)) : undefined} onClick={() => void again()} />
    <Switch title={t.holdNew} text={t.holdNewText} on={!!source.holdNew} onChange={(v) => void library.holdNew(source.id, v).then(changed)} />
    {source.kind !== "free" && <Line icon={Pencil} title={t.edit} text={t.editRow} onClick={() => open(to("edit", source.id))} />}
    <Line icon={Trash2} title={t.remove} text={t.removeRow} onClick={() => setLeaving(true)} />
    {leaving && <RemoveSource source={source} onClose={() => setLeaving(false)} />}
  </>;
}

/** Every category, also the hidden ones. */
function Categories({ source }: { source: SourceInfo }) {
  const [type, setType] = useState<ItemType>("live"), shelves = useShelves(source.id), all = useLibrary(() => library.allCategories(source.id, type), ["all categories", source.id, type]);
  const names = { live: t.live, movie: t.movies, series: t.series }, types = ITEM_TYPES.filter((x) => x === "live" || !!shelves?.[x]?.items);
  const choose = (id: string, change: { hidden?: boolean; pinned?: boolean }) => void library.chooseCategory(source.id, type, id, change).then(changed);
  const move = (from: number, by: number) => { const ids = all!.map((c) => c.id); ids.splice(from + by, 0, ...ids.splice(from, 1)); void library.orderCategories(source.id, type, ids).then(changed); };
  return <>
    {types.length > 1 && <div className="seasons" role="group" aria-label={t.categories}>{types.map((x) => <button key={x} type="button" className="item" aria-pressed={x === type} onClick={() => setType(x)}>{names[x]}</button>)}</div>}
    <p className="small dim lead">{t.categoriesText}</p>
    {all && !all.length && <Note title={t.nothingHere} text={t.nothingHereText} />}
    <ul className="manage-list">
      {all?.map((c, i) => (
        <li key={c.id} className={c.hidden ? "off" : ""}>
          <span className="two"><span className="el">{c.name}</span><span className="tiny dim num">{c.items.toLocaleString()}</span></span>
          <IconButton icon={ArrowUp} label={`${t.moveUp}, ${c.name}`} disabled={!i || all[i - 1]!.pinned !== c.pinned} onClick={() => move(i, -1)} />
          <IconButton icon={ArrowDown} label={`${t.moveDown}, ${c.name}`} disabled={i === all.length - 1 || all[i + 1]!.pinned !== c.pinned} onClick={() => move(i, 1)} />
          <IconButton icon={c.pinned ? PinOff : Pin} label={`${c.pinned ? t.unpin : t.pin}, ${c.name}`} aria-pressed={c.pinned} onClick={() => choose(c.id, { pinned: !c.pinned })} />
          <span className="switch"><input type="checkbox" role="switch" aria-label={`${t.show} ${c.name}`} checked={!c.hidden} onChange={(e) => choose(c.id, { hidden: !e.target.checked })} /></span>
        </li>
      ))}
    </ul>
  </>;
}

function Hidden({ source }: { source: SourceInfo }) {
  const rows = useLibrary(() => library.hiddenItems(source.id, "live"), ["hidden", source.id]);
  if (rows && !rows.length) return <Note title={t.noHidden} text={t.noHiddenText} />;
  return <ul className="manage-list">{rows?.map((i) => <li key={i.id}><span className="two"><span className="el">{i.name}</span></span><Button icon={Undo2} aria-label={`${t.showAgain}, ${i.name}`} onClick={() => void library.hide(source.id, i, false).then(changed)}>{t.showAgain}</Button></li>)}</ul>;
}

function Backup() {
  const sources = useSources();
  return <>
    {!!sources?.length && <Form title={t.saveBackup} text={t.saveBackupText} icon={Save} action={t.saveFile} twice run={async (pass) => {
      const text = await library.backup(pass, { autoLaunch: autoLaunch.value, preview: previewOn.value, reducedMotion: lessMotion.value });
      const url = URL.createObjectURL(new Blob([text], { type: "application/json" })), now = new Date();
      Object.assign(document.createElement("a"), { href: url, download: `airtime-backup-${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}-${String(now.getDate()).padStart(2, "0")}.json` }).click();
      setTimeout(() => URL.revokeObjectURL(url), 60_000);
      return t.backupSaved;
    }} />}
    <Form title={t.restoreBackup} text={t.restoreBackupText} icon={FolderOpen} action={t.restoreFile} file run={async (pass, file) => {
      if (file!.size > 50e6) throw new SourceError("TooLarge");
      const { sources: n, settings: s } = await library.restore(await file!.text(), pass);
      if (typeof s.autoLaunch === "boolean") autoLaunch.set(s.autoLaunch);
      if (typeof s.preview === "boolean") previewOn.set(s.preview);
      if (typeof s.reducedMotion === "boolean") lessMotion.set(s.reducedMotion);
      changed();
      return t.restored(n);
    }} />
  </>;
}

function Form({ title, text, icon, action, twice, file: wantsFile, run }: { title: string; text: string; icon: LucideIcon; action: string; twice?: boolean; file?: boolean; run: (pass: string, file?: File) => Promise<string> }) {
  const [f, setF] = useState({ pass: "", again: "" }), [file, setFile] = useState<File>(), [busy, setBusy] = useState(false), [answer, setAnswer] = useState<{ good: boolean; text: string }>();
  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (busy) return;
    const wrong = twice ? (f.pass.length < 8 ? t.passphraseShort : f.pass !== f.again ? t.passphraseDiffers : "") : !file || !f.pass ? t.fillFields : "";
    if (wrong) return setAnswer({ good: false, text: wrong });
    setBusy(true); setAnswer(undefined);
    try { setAnswer({ good: true, text: await run(f.pass, file) }); setF({ pass: "", again: "" }); } catch (e) { setAnswer({ good: false, text: problemText(e instanceof SourceError ? e.problem : "Unknown") }); }
    setBusy(false);
  };
  return (
    <form className="form part-form" onSubmit={submit}>
      <div><h2>{title}</h2><p className="small dim">{text}</p></div>
      {wantsFile && <label className="field"><span>{t.chooseBackup}</span><input type="file" onChange={(e) => setFile(e.target.files?.[0])} /></label>}
      <Field label={t.passphrase} value={f.pass} secret autoComplete="new-password" onValue={(pass) => setF({ ...f, pass })} />
      {twice && <Field label={t.passphraseAgain} value={f.again} secret autoComplete="new-password" onValue={(again) => setF({ ...f, again })} />}
      {twice && <p className="small dim">{t.passphraseText}</p>}
      <div className="buttons"><Button type="submit" icon={icon} disabled={busy}>{busy ? t.working : action}</Button></div>
      {answer && <p className={answer.good ? "small" : "small warn"} role="status">{!answer.good && <TriangleAlert aria-hidden />}{answer.text}</p>}
    </form>
  );
}

function About() {
  const Block = ({ title, children }: { title: string; children: ReactNode }) => <div className="block"><h2>{title}</h2>{children}</div>;
  return <>
    <Block title={t.version(__VERSION__)}><p className="dim">{t.aboutText}</p></Block>
    <Block title={t.privacy}><p className="dim">{t.privacyText}</p></Block>
    {FREE && <Block title={t.freeTitle}><p className="dim">{t.freeAbout}</p></Block>}
    <Block title={t.licences}>{t.licencesText.map((l) => <p key={l} className="dim">{l}</p>)}</Block>
  </>;
}
