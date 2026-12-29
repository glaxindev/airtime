import { AlertDialog } from "@base-ui/react/alert-dialog";
import { Menu } from "@base-ui/react/menu";
import { Check, Play, type LucideIcon } from "lucide-react";
import { useEffect, useState, type ComponentProps, type ReactNode } from "react";
import type { Shown } from "../library/library";
import { colours, initials, pictureOf, tintOf } from "./art";
import { Store, useStore } from "./state";
import { t } from "./strings";

export const Mark = () => (
  <svg className="mark" viewBox="26 29 68 62" fill="currentColor" role="img" aria-label={t.airtime}><rect x="26" y="29" width="14" height="62" rx="7" /><rect x="44" y="37" width="14" height="46" rx="7" /><rect x="62" y="45" width="14" height="30" rx="7" /><circle cx="87" cy="60" r="7" /></svg>
);

export const Button = ({ icon: Icon, children, primary, ...rest }: { icon?: LucideIcon; primary?: boolean } & ComponentProps<"button">) => (
  <button type="button" {...rest} className={`btn glass ${primary ? "primary" : ""} ${rest.className ?? ""}`}>{Icon && <Icon aria-hidden fill={Icon === Play ? "currentColor" : "none"} />}<span>{children}</span></button>
);
export const IconButton = ({ icon: Icon, label, filled, ...rest }: { icon: LucideIcon; label: string; filled?: boolean } & ComponentProps<"button">) => (
  <button type="button" title={label} aria-label={label} {...rest} className={`round glass ${rest.className ?? ""}`}><Icon aria-hidden fill={filled ? "currentColor" : "none"} /></button>
);
export const Progress = ({ part, plain }: { part: number; plain?: boolean }) => <div className={plain ? "prog plain" : "prog"} aria-hidden><i style={{ width: `${Math.max(2, part * 100)}%` }} /></div>;
export const Buffering = () => <div className="bars" role="status" aria-label="…"><i /><i /><i /><i /></div>;
export const Note = ({ title, text, children }: { title: string; text?: string; children?: ReactNode }) => <div className="note"><h2>{title}</h2>{text && <p className="dim">{text}</p>}{children && <div className="buttons">{children}</div>}</div>;

/** A channel's logo on a quiet tile, or its name on its own two colours when there is no logo. */
export function ChannelArt({ item, small }: { item: Pick<Shown, "name" | "logo" | "missing">; small?: boolean }) {
  const [shown, setShown] = useState(false);
  const [a, b] = item.missing ? ["#4a4e55", "#2b2e33"] : colours(item.name);
  const size = item.name.length <= 10 ? 1.5 : item.name.length <= 18 ? 1.2 : 1;
  return (
    <span className={small ? "tile small" : "tile"} style={{ background: shown ? "radial-gradient(circle farthest-side at 50% 50%,#727985,transparent),linear-gradient(#343942,#22252b)" : `linear-gradient(145deg,${a},${b})` }}>
      {!shown && <b style={small ? undefined : { fontSize: `${size}rem` }}>{small ? initials(item.name) : item.name}</b>}
      {item.logo && <img src={item.logo} alt="" loading="lazy" referrerPolicy="no-referrer" onLoad={() => setShown(true)} onError={() => setShown(false)} style={{ opacity: shown ? 1 : 0 }} />}
    </span>
  );
}
/** A title's picture, or its own colours when there is none. */
export function TitleArt({ item, tall }: { item: Shown; tall?: boolean }) {
  const [failed, setFailed] = useState(false), [a, b] = colours(item.name);
  return <span className={tall ? "tile title tall" : "tile title"} style={{ background: `linear-gradient(145deg,color-mix(in srgb,${a},#0b0d12 42%),color-mix(in srgb,${b},#0b0d12 42%))` }}>{item.logo && !failed && <img src={item.logo} alt="" loading="lazy" referrerPolicy="no-referrer" onError={() => setFailed(true)} />}</span>;
}

// The background: a picture, its blurred copy, and shade in the picture's own colour.
/** `seed` is a page's name, or the name of a channel or title. It chooses one of the app's own pictures when there is no `url`. */
interface Scene { url?: string; seed: string }
export const scene = new Store<Scene>({ seed: "Sources" });
export const deep = new Store(false);
export function setScene(s: Scene) { if (s.url !== scene.value.url || s.seed !== scene.value.seed) scene.set(s); }

export function Backdrop({ off }: { off: boolean }) {
  const want = useStore(scene), isDeep = useStore(deep);
  const [layers, setLayers] = useState<{ url: string; tint: string; narrow: boolean; key: number }[]>([]);
  useEffect(() => {
    let on = true;
    const own = pictureOf(want.seed);
    const add = (url: string, tint: string, narrow = false) => on && setLayers((l) => (l.at(-1)?.url === url ? l : [...l.slice(-1), { url, tint, narrow, key: (l.at(-1)?.key ?? 0) + 1 }]));
    // A picture is shown once it has arrived, so the page never flashes empty.
    const show = (url: string, then: (i: HTMLImageElement) => void, otherwise?: () => void) => { const i = new Image(); i.referrerPolicy = "no-referrer"; i.onload = () => then(i); i.onerror = () => otherwise?.(); i.src = url; };
    const showOwn = () => show(own.url, () => add(own.url, own.tint));
    const timer = setTimeout(() => {
      if (want.url) show(want.url, (i) => void tintOf(want.url!).then((tint) => add(want.url!, tint ?? own.tint, i.naturalWidth < i.naturalHeight * 1.2)), showOwn); else showOwn();
    }, layers.length ? 120 : 0);
    return () => { on = false; clearTimeout(timer); };
  }, [want]); // eslint-disable-line
  return (
    <div className={`scene ${isDeep ? "deep" : ""} ${off ? "off" : ""}`} aria-hidden>
      {layers.map((l) => (
        <div key={l.key} className={l.narrow ? "layer narrow" : "layer"} style={{ "--tint": l.tint } as React.CSSProperties}>
          <img className="sharp" src={l.url} alt="" referrerPolicy="no-referrer" /><img className="soft" src={l.url} alt="" referrerPolicy="no-referrer" />
          <div className="shade" />
        </div>
      ))}
    </div>
  );
}

export const Switch = ({ title, text, on, onChange, icon: Icon }: { title: string; text?: string; on: boolean; onChange: (on: boolean) => void; icon?: LucideIcon }) => (
  <label className="switch">{Icon && <Icon aria-hidden />}<span><b>{title}</b>{text && <span className="small dim">{text}</span>}</span><input type="checkbox" role="switch" checked={on} onChange={(e) => onChange(e.target.checked)} /></label>
);

export interface Option { label: string; icon?: LucideIcon; chosen?: boolean; onChoose: () => void }
/** A menu that opens from a button. `groups` have a heading each. */
export const MenuButton = ({ trigger, groups, label }: { trigger: React.ReactElement; label: string; groups: { title?: string; options: Option[] }[] }) => (
  <Menu.Root modal={false}>
    <Menu.Trigger render={trigger} />
    <Menu.Portal>
      <Menu.Positioner sideOffset={10} align="end" className="z-top">
        <Menu.Popup className="menu glass" aria-label={label}>
          {groups.map((g, i) => (
            <Menu.Group key={g.title ?? i}>
              {g.title && <Menu.GroupLabel className="menu-title">{g.title}</Menu.GroupLabel>}
              {g.options.map((o) => <Menu.Item key={o.label} className="menu-item" onClick={o.onChoose}>{o.icon && <o.icon aria-hidden />}<span>{o.label}</span>{o.chosen && <><Check aria-hidden /><span className="sr-only">✓</span></>}</Menu.Item>)}
            </Menu.Group>
          ))}
        </Menu.Popup>
      </Menu.Positioner>
    </Menu.Portal>
  </Menu.Root>
);

export const Confirm = ({ title, text, yes, no, icon: Icon, onYes, onClose }: { title: string; text: string; yes: string; no: string; icon: LucideIcon; onYes: () => void; onClose: () => void }) => (
  <AlertDialog.Root open onOpenChange={(o) => !o && onClose()}>
    <AlertDialog.Portal>
      <AlertDialog.Backdrop className="veil" />
      <AlertDialog.Popup className="dialog glass">
        <AlertDialog.Title className="dialog-title">{title}</AlertDialog.Title>
        <AlertDialog.Description className="dim">{text}</AlertDialog.Description>
        <div className="buttons"><AlertDialog.Close className="btn glass primary"><span>{no}</span></AlertDialog.Close><button type="button" className="btn glass" onClick={onYes}><Icon aria-hidden /><span>{yes}</span></button></div>
      </AlertDialog.Popup>
    </AlertDialog.Portal>
  </AlertDialog.Root>
);
