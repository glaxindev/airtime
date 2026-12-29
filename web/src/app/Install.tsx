import { Check, Copy, Download, MonitorDown } from "lucide-react";
import { useEffect, useState } from "react";
import home from "../art/screens/tv-home.webp";
import live from "../art/screens/tv-live.webp";
import movies from "../art/screens/tv-movies.webp";
import { offer, useStore } from "./state";
import { t } from "./strings";
import { Button, deep, Note, setScene } from "./ui";

/** Written beside the APK when the site is built (web/scripts/apk.mjs). */
interface Apk { file: string; version: string; bytes: number; sha256: string }
const SCREENS = [[t.home, home], [t.live, live], [t.movies, movies]] as const;

export function Install() {
  const [apk, setApk] = useState<Apk | null>(), [shown, setShown] = useState(0), [copied, setCopied] = useState(false), ask = useStore(offer);
  useEffect(() => { setScene({ seed: "Install" }); deep.set(true); }, []);
  useEffect(() => { let on = true; fetch("/airtime-tv.json").then((r) => (r.ok ? r.json() as Promise<Apk> : null)).then((a) => on && setApk(a?.file ? a : null), () => on && setApk(null)); return () => { on = false; }; }, []);
  const size = apk && `${(apk.bytes / 1e6).toFixed(0)} MB`;
  return (
    <div className="gutter installing">
      <section className="pitch">
        <div className="swap">
          <h1>{t.installTitle}</h1>
          <p className="dim">{t.installText}</p>
          <div>
            {apk === null ? <Note title={t.noDownload} text={t.noDownloadText} /> : <div className="buttons">
              <a className="blue big" data-first aria-disabled={!apk} href={apk?.file} download><Download aria-hidden /><span>{t.download}</span></a>
              {ask && <Button icon={MonitorDown} onClick={() => void ask.prompt().then(() => offer.set(undefined))}>{t.installHere}</Button>}
            </div>}
            <p className="small dim facts-line">{apk ? t.downloadFacts(apk.version, size!) : ""}</p>
          </div>
        </div>
        <figure className="tv">
          <div className="tv-screen">{SCREENS.map(([name, src], i) => <img key={name} src={src} alt={i === shown ? t.screenOf(name) : ""} className={i === shown ? "on" : ""} width={960} height={540} />)}</div>
          <i className="tv-foot" aria-hidden />
          <figcaption className="seasons glass" role="group" aria-label={t.screens}>{SCREENS.map(([name], i) => <button key={name} type="button" className="item" aria-pressed={i === shown} onClick={() => setShown(i)}>{name}</button>)}</figcaption>
        </figure>
      </section>
      <section className="how">
        <h2>{t.howTo}</h2>
        <ol>{t.steps.map(([title, text], i) => <li key={title}><b className="num" aria-hidden>{i + 1}</b><h3>{title}</h3><p className="dim">{text}</p></li>)}</ol>
      </section>
      <dl className="glass file-facts">
        <div><dt className="small dim">{t.needs}</dt><dd>{t.needsText}</dd></div>
        <div><dt className="small dim">{t.playsOnTv}</dt><dd>{t.playsOnTvText}</dd></div>
        {apk && <div className="sum"><dt className="small dim">{t.checksum}</dt><dd><code>{apk.sha256}</code><Button icon={copied ? Check : Copy} onClick={() => void navigator.clipboard.writeText(apk.sha256).then(() => { setCopied(true); setTimeout(() => setCopied(false), 2000); })}>{copied ? t.copied : t.copy}</Button></dd></div>}
      </dl>
    </div>
  );
}
