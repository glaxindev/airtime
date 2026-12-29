import { Eye, EyeOff, FileText, FolderOpen, Info, Layers, Link, LockOpen, LogIn, Play, Plus, TriangleAlert, X } from "lucide-react";
import { useEffect, useRef, useState, type ComponentProps } from "react";
import { parseAddress } from "../core/address";
import { SourceError } from "../core/models";
import { library } from "../library/client";
import { securePage } from "../library/http";
import type { SourceInfo } from "../library/library";
import { changed, go, loading, refresh, useStore } from "./state";
import { day, problemText, t } from "./strings";
import { Button, deep, IconButton, setScene } from "./ui";

type Way = "login" | "link" | "file";
const WAYS = { login: LogIn, link: Link, file: FileText };

export function AddSource() {
  const [way, setWay] = useState<Way>("login"), [found, setFound] = useState(false);
  const [f, setF] = useState({ server: "", username: "", password: "", link: "", name: "" });
  const [problem, setProblem] = useState<string>(), [busy, setBusy] = useState(false), [added, setAdded] = useState<SourceInfo>();
  const count = Object.values(useStore(loading)).find((l) => l.on)?.count ?? 0;
  const picker = useRef<HTMLInputElement>(null), run = useRef(0);
  useEffect(() => { setScene({ seed: "Airtime" }); deep.set(false); return () => { run.current = -1; }; }, []);

  // A provider's playlist link holds the whole login, so it is taken apart wherever it is pasted.
  const type = (key: keyof typeof f) => (value: string) => {
    const address = parseAddress(value);
    setProblem(undefined);
    if (address?.login) { setF({ ...f, server: address.server, ...address.login, link: "" }); setWay("login"); setFound(true); } else setF({ ...f, [key]: value });
  };

  const save = async (file?: File) => {
    const text = way === "login" ? f.server : f.link, address = parseAddress(text);
    if (!file && (way === "login" ? !f.server.trim() || !f.username.trim() || !f.password : !f.link.trim())) return setProblem(t.fillFields);
    if (!file && !address) return setProblem(problemText("NotFound"));
    const mine = ++run.current, name = f.name.trim() || file?.name.replace(/\.\w+$/, "") || new URL(address!.server).hostname.replace(/^www\./, "");
    setBusy(true); setProblem(undefined);
    let id = 0, why: string | undefined;
    try {
      id = file ? await library.addFile(name, file) : way === "login" ? await library.addXtream(name, address!.server, { username: f.username.trim(), password: f.password }) : await library.addPlaylist(name, f.link);
      const source = (await library.sources()).find((s) => s.id === id)!;
      // A playlist is read at once, and taken away again when it holds nothing. A login was checked already, so its list may load in the background.
      if (source.kind === "xtream") void refresh(source, "live"); else why = await refresh(source, "live");
      if (why || mine !== run.current) await library.remove(id); else setAdded((await library.sources()).find((s) => s.id === id));
      changed();
    } catch (e) { why = e instanceof SourceError ? e.problem : "Unknown"; }
    if (mine !== run.current) return;
    setBusy(false);
    if (why) setProblem(problemText(why));
  };

  if (added) return (
    <div className="gutter middle"><h1>{t.ready(added.name)}</h1>
      <p className="dim">{[added.expires && t.expires(day(added.expires)), added.max && t.connections(added.max)].filter(Boolean).join(", ") || t.readyText}</p>
      <div className="buttons"><Button primary icon={Play} autoFocus onClick={() => go("home", added.id)}>{t.launch}</Button><Button icon={Layers} onClick={() => go("sources")}>{t.goSources}</Button></div>
    </div>
  );
  const plain = way !== "file" && parseAddress(way === "login" ? f.server : f.link)?.server.startsWith("http:");
  return (
    <div className="gutter adding">
      <h1>{t.addSource}</h1>
      <div className="add-body">
        <div className="ways glass panel" role="tablist" aria-label={t.addSource}>
          {(Object.keys(WAYS) as Way[]).map((w) => { const Icon = WAYS[w]; return <button key={w} type="button" role="tab" aria-selected={w === way} className="item" disabled={busy} onClick={() => { setWay(w); setProblem(undefined); }}><Icon aria-hidden />{t[w]}</button>; })}
        </div>
        <form className="form" onSubmit={(e) => { e.preventDefault(); if (busy) { run.current++; setBusy(false); } else if (way === "file") picker.current?.click(); else void save(); }}>
          {way === "login" && <>
            <Field label={t.server} value={f.server} onValue={type("server")} inputMode="url" autoFocus />
            <Field label={t.username} value={f.username} onValue={type("username")} autoComplete="off" />
            <Field label={t.password} value={f.password} onValue={type("password")} secret autoComplete="off" />
          </>}
          {way === "link" && <Field label={t.link} value={f.link} onValue={type("link")} inputMode="url" autoFocus />}
          {way === "file" && <p className="dim">{t.fileText}</p>}
          <Field label={t.name} value={f.name} onValue={type("name")} autoComplete="off" />
          <input ref={picker} type="file" accept=".m3u,.m3u8,.txt,.gz" hidden onChange={(e) => { const file = e.target.files?.[0]; e.target.value = ""; if (file) void save(file); }} />
          <div className="buttons"><Button type="submit" primary={!busy} icon={busy ? X : way === "file" ? FolderOpen : Plus}>{busy ? t.cancel : way === "file" ? t.chooseFile : t.addSource}</Button>{busy && <span className="dim" role="status">{count ? t.loaded(count) : t.checking}</span>}</div>
          <div aria-live="polite" className="notices">
            {problem ? <p className="warn"><TriangleAlert aria-hidden />{problem}</p> : found && way === "login" && <p className="dim"><Info aria-hidden />{t.foundLogin}</p>}
            {plain && <p className="dim"><LockOpen aria-hidden />{securePage() ? t.secureText : t.notEncryptedText}</p>}
            {way !== "file" && <p className="dim"><Info aria-hidden />{t.storageText}</p>}
          </div>
        </form>
      </div>
    </div>
  );
}

function Field({ label, onValue, secret, ...rest }: { label: string; onValue: (v: string) => void; secret?: boolean } & ComponentProps<"input">) {
  const [open, setOpen] = useState(false);
  return (
    <label className="field"><span>{label}</span>
      <span className="field-line"><input {...rest} type={secret && !open ? "password" : "text"} spellCheck={false} autoCapitalize="none" onChange={(e) => onValue(e.target.value)} />
        {secret && <IconButton icon={open ? EyeOff : Eye} label={open ? t.hidePassword : t.showPassword} onClick={() => setOpen(!open)} />}</span>
    </label>
  );
}
