import { useVirtualizer } from "@tanstack/react-virtual";
import { Check, EyeOff, Heart, Play, RefreshCw, Search, X } from "lucide-react";
import { useEffect, useLayoutEffect, useRef, useState, type PointerEvent } from "react";
import { library } from "../library/client";
import type { Group, Shown, SourceInfo } from "../library/library";
import { info, leave, playing, preview, video, watch } from "./playback";
import { clock, problemText, t } from "./strings";
import { changed, changes, minute, part, previewOn, refresh, setFavourite, to, useFavourites, useLibrary, useLoading, useNow, useRows, useShelves, useStore } from "./state";
import { Buffering, Button, ChannelArt, deep, IconButton, Note, Progress, setScene } from "./ui";

const wide = matchMedia("(min-width: 64rem)");

export function LivePage({ source }: { source: SourceInfo }) {
  const { id } = source;
  const [group, setGroup] = useState<Group>((source.lastGroup as Group) ?? "all");
  const [query, setQuery] = useState(""), [chosen, setChosen] = useState<{ item: Shown; place: number }>();
  const categories = useLibrary(() => library.categories(id, "live"), ["categories", id]);
  const favourites = useLibrary(() => library.rows(id, "live", "favourites", 0, 1), ["favourites count", id])?.total, fresh = useLibrary(() => library.rows(id, "live", "new", 0, 1), ["new count", id])?.total;
  const total = useShelves(id)?.live;
  useEffect(() => { deep.set(true); if (!chosen) setScene({ seed: "Sources" }); }, []); // eslint-disable-line
  // The background takes its light from the channel.
  useEffect(() => { if (chosen) setScene({ seed: chosen.item.name }); }, [chosen]);
  const groups: [Group, string, number?][] = [["favourites", t.favourites, favourites], ["recent", t.recent], ...(fresh ? [["new", t.newChannels, fresh] as [Group, string, number]] : []), ["all", t.allChannels, total?.ready ? total.items : undefined], ...(categories ?? []).map((c) => [`c:${c.id}`, c.name, c.items] as [Group, string, number])];
  // A category that is gone after a refresh falls back to the whole list.
  useEffect(() => { if (categories && group.startsWith("c:") && !categories.some((c) => `c:${c.id}` === group)) setGroup("all"); }, [categories, group]);
  useEffect(() => { if (fresh === 0 && group === "new") setGroup("all"); }, [fresh, group]);
  const choose = (item: Shown, place: number) => { setChosen({ item, place }); if (!query) void library.remember(id, { lastGroup: group, lastChannel: item.id }); };

  return (
    <div className="gutter live">
      <div className="cats glass panel" role="group" aria-label={t.categories}>
        {groups.map(([g, name, n]) => <button key={g} type="button" className="item" aria-pressed={g === group && !query} onClick={() => { setGroup(g); setQuery(""); setChosen(undefined); }}><span className="el">{name}</span>{n !== undefined && <span className="tiny dim num">{n.toLocaleString()}</span>}</button>)}
        <a className="item manage" href={to("settings", id, "categories")}><span className="el dim">{t.manageCategories}</span></a>
      </div>
      <div className="middle-pane">
        <div className="search"><Search aria-hidden /><input type="search" value={query} placeholder={t.searchChannels} aria-label={t.searchChannels} onChange={(e) => setQuery(e.target.value)} />{query && <IconButton icon={X} label={t.close} onClick={() => setQuery("")} />}</div>
        {group === "new" && !query && <div className="fresh"><p className="small dim">{t.newText}</p><Button icon={Check} onClick={() => void library.accept(id).then(changed)}>{t.acceptAll}</Button></div>}
        {query.trim() ? <Found key="found" source={source} query={query} chosen={chosen?.item} onChoose={choose} /> : <Channels key={group} source={source} group={group} chosen={chosen?.item} onChoose={choose} />}
      </div>
      <Side source={source} chosen={chosen} group={query ? "all" : group} />
    </div>
  );
}

interface ListProps { source: SourceInfo; chosen?: Shown; onChoose: (item: Shown, place: number) => void }

function Channels({ source, group, chosen, onChoose }: ListProps & { group: Group }) {
  const { id } = source, stamp = useStore(changes), busy = useLoading(id, "live");
  const { total, get, want } = useRows(id, "live", group, stamp);
  // Starts on the channel that was watched last, when it is in this list.
  const [start, setStart] = useState<number>();
  useEffect(() => { let on = true; void (source.lastChannel ? library.placeOf(id, "live", group, source.lastChannel) : Promise.resolve(0)).then((p) => on && setStart(Math.max(0, p)), () => on && setStart(0)); return () => { on = false; }; }, []); // eslint-disable-line
  if (total === undefined || start === undefined || (!total && busy?.on && group !== "favourites" && group !== "recent")) return <div className="list" aria-busy>{Array.from({ length: 8 }, (_, i) => <i key={i} className="ghost line" />)}</div>;
  if (!total) {
    if (group === "favourites") return <Note title={t.noFavourites} text={t.noFavouritesText} />;
    if (group === "recent") return <Note title={t.noRecent} text={t.noRecentText} />;
    return <Note title={busy?.problem ? t.cannotLoad : t.nothingHere} text={busy?.problem ? problemText(busy.problem) : t.nothingHereText}><Button icon={RefreshCw} onClick={() => void refresh(source, "live")}>{t.tryAgain}</Button></Note>;
  }
  return <Lines source={source} group={group} total={total} start={start} get={get} want={want} chosen={chosen} onChoose={onChoose} />;
}

function Found({ source, query, chosen, onChoose }: ListProps & { query: string }) {
  const [rows, setRows] = useState<Shown[]>();
  useEffect(() => { let on = true; const timer = setTimeout(() => void library.search(source.id, query, 100, ["live"]).then((r) => on && setRows(r), () => {}), 60); return () => { on = false; clearTimeout(timer); }; }, [source.id, query]);
  if (!rows) return <div className="list" aria-busy />;
  if (!rows.length) return <Note title={t.searchNone(query.trim())} text={t.searchNoneText} />;
  return <Lines source={source} group="all" total={rows.length} start={0} get={(i) => rows[i]} want={() => {}} chosen={chosen} onChoose={onChoose} searching />;
}

function Lines({ source, group, total, start, get, want, chosen, onChoose, searching }: ListProps & { group: Group; total: number; start: number; get: (i: number) => Shown | undefined; want: (from: number, to: number) => void; searching?: boolean }) {
  const box = useRef<HTMLDivElement>(null), size = parseFloat(getComputedStyle(document.documentElement).fontSize) * 4.25;
  const list = useVirtualizer({ count: total, getScrollElement: () => box.current, estimateSize: () => size, overscan: 6, initialOffset: Math.max(0, start - 2) * size });
  const lines = list.getVirtualItems(), first = lines[0]?.index ?? 0, last = lines.at(-1)?.index ?? 0;
  useEffect(() => want(first, last), [first, last, want]);
  const top = get(start) ?? get(0);
  // The preview pane is never empty. Typing in the search field does not start anything by itself.
  useEffect(() => { if (top && (!chosen || searching)) onChoose(top, start); }, [top?.id]); // eslint-disable-line
  const aim = useRef(-1);
  const focusLine = (i: number) => {
    const line = () => box.current?.querySelector<HTMLElement>(`[data-i="${i}"] .item`);
    const near = line();
    list.scrollToIndex(i, { align: "auto" });
    if (near) { aim.current = -1; return near.focus({ preventScroll: true }); }
    // Not drawn yet. The next key press counts from here, so quick presses are not lost.
    aim.current = i;
    const wait = (left: number) => requestAnimationFrame(() => { if (aim.current !== i) return; const l = line(); if (l) { aim.current = -1; l.focus({ preventScroll: true }); } else if (left) wait(left - 1); });
    wait(60);
  };
  // A mouse that rests on a channel chooses it. Lines that scroll past under a still mouse do not count.
  const rest = useRef({ x: 0, y: 0, i: -1, timer: 0 });
  const forget = () => { clearTimeout(rest.current.timer); rest.current.i = -1; };
  useEffect(() => forget, []);
  const point = (e: PointerEvent) => {
    const r = rest.current, i = Number((e.target as HTMLElement).closest<HTMLElement>("[data-i]")?.dataset.i ?? -1);
    if (e.pointerType !== "mouse" || !wide.matches || (e.clientX === r.x && e.clientY === r.y)) return;
    r.x = e.clientX; r.y = e.clientY;
    if (i === r.i) return;
    forget(); r.i = i;
    r.timer = window.setTimeout(() => { const item = get(i); if (item) onChoose(item, i); }, 250);
  };
  const open = async (item: Shown, i: number) => { if (!item.missing) void watch(source.id, item, { group, place: searching ? await library.placeOf(source.id, "live", "all", item.id) : i }); };
  return (
    <div className="list" ref={box} role="list" aria-label={t.channels} data-keep onPointerMove={point} onPointerLeave={forget} onKeyDown={(e) => {
      const at = aim.current >= 0 ? aim.current : Number((e.target as HTMLElement).closest<HTMLElement>("[data-i]")?.dataset.i);
      const to = e.key === "ArrowDown" ? at + 1 : e.key === "ArrowUp" ? at - 1 : e.key === "PageDown" ? at + 6 : e.key === "PageUp" ? at - 6 : e.key === "Home" ? 0 : e.key === "End" ? total - 1 : NaN;
      if (Number.isNaN(to) || (e.key === "ArrowUp" && at === 0)) return;
      e.preventDefault();
      focusLine(Math.min(total - 1, Math.max(0, to)));
    }}>
      <div style={{ height: list.getTotalSize(), position: "relative" }}>
        {lines.map((l) => { const item = get(l.index); return (
          <div key={l.key} role="listitem" data-i={l.index} className="line" style={{ height: size, transform: `translateY(${l.start}px)` }}>
            {item && <Line source={source} item={item} current={item.id === chosen?.id} onFocus={() => onChoose(item, l.index)}
              onOpen={(touch) => { if (!touch || !wide.matches || item.id === chosen?.id) void open(item, l.index); else { onChoose(item, l.index); if (previewOn.value) preview(source.id, item, group, l.index); } }} onEnter={() => void open(item, l.index)} />}
          </div>
        ); })}
      </div>
    </div>
  );
}

function Line({ source, item, current, onOpen, onEnter, onFocus }: { source: SourceInfo; item: Shown; current: boolean; onOpen: (touch: boolean) => void; onEnter: () => void; onFocus: () => void }) {
  const now = useNow(source.id, item)[0], favourite = useFavourites(source.id)(item), pressed = useRef("");
  useStore(minute);
  return (
    <div className="line-body">
      <button type="button" className="item channel" aria-current={current || undefined} aria-disabled={item.missing}
        // A click opens the channel. A finger cannot rest on a line, so its first tap shows the preview. The focus of a tap must not choose the channel, or every first tap would count as the second.
        onPointerDown={(e) => { pressed.current = e.pointerType; }} onFocus={() => { if (!pressed.current) onFocus(); }} onClick={() => { const by = pressed.current; pressed.current = ""; onOpen(by === "touch" || by === "pen"); }}
        onKeyDown={(e) => { if (e.key === "Enter") { e.preventDefault(); onEnter(); } }}>
        <ChannelArt item={item} small />
        <span className="two"><span className="el">{item.name}</span><span className="el small dim">{item.missing ? t.notInList : (now?.title ?? (item.number !== undefined ? t.channelNumber(item.number) : ""))}</span></span>
        {now && <span className="line-prog"><Progress part={part(now)} /></span>}
      </button>
      <IconButton className={favourite ? "heart on" : "heart"} icon={Heart} filled={favourite} aria-pressed={favourite} label={`${favourite ? t.removeFavourite : t.addFavourite}, ${item.name}`} onClick={() => setFavourite(source.id, item, !favourite)} />
    </div>
  );
}

/** The chosen channel. It plays here after a moment of rest, without sound and on the app's one connection. */
function Side({ source, chosen, group }: { source: SourceInfo; chosen?: { item: Shown; place: number }; group: Group }) {
  const on = useStore(previewOn), now = useStore(playing), { phase } = useStore(info), item = chosen?.item;
  const list = useNow(source.id, item), [first, next] = list;
  useStore(minute);
  useEffect(() => {
    if (!item || item.missing || !on || !wide.matches) return;
    const timer = setTimeout(() => preview(source.id, item, group, chosen.place), 450);
    return () => clearTimeout(timer);
  }, [source.id, item?.id, on]); // eslint-disable-line
  // The preview of another channel ends as soon as the user moves on.
  useEffect(() => { if (playing.value?.preview && item && playing.value.item.id !== item.id) leave(false); }, [item?.id]); // eslint-disable-line
  if (!item) return <aside className="side" />;
  const mine = now?.preview && now.item.id === item.id, shown = mine && ["playing", "paused", "buffering"].includes(phase), failed = mine && phase === "failed";
  const waiting = on && !item.missing && !failed && (!shown || phase === "buffering");
  return (
    <aside className="side" aria-label={item.name}>
      <button type="button" className="screen" aria-label={`${t.watch} ${item.name}`} onClick={() => void watch(source.id, item, { group, place: chosen.place })} disabled={item.missing}>
        <ChannelArt item={item} />
        {mine && <VideoSlot className={shown ? "shown" : ""} />}
        {waiting && <span key={item.id} className="starting" aria-hidden><Buffering /></span>}
        {failed && <span className="unplayed small">{t.previewFailed}</span>}
      </button>
      <div className="swap" key={item.id}>
        <h2>{first?.title ?? item.name}</h2>
        <p className="onair dim">{first ? `${item.name}, ${t.fromTo(clock(first.start), clock(first.end))}` : t.live}</p>
        {first && <Progress part={part(first)} />}
        {next && <p className="dim next">{t.upNext} <span>{next.title}</span></p>}
      </div>
      <div className="buttons"><Button primary icon={Play} disabled={item.missing} onClick={() => void watch(source.id, item, { group, place: chosen.place })}>{t.watch}</Button>
        {group === "new" ? <Button icon={Check} onClick={() => void library.accept(source.id, item.id).then(changed)}>{t.accept}</Button> : !item.missing && <Button icon={EyeOff} onClick={() => void library.hide(source.id, item).then(changed)}>{t.hideChannel}</Button>}</div>
    </aside>
  );
}

const slots: HTMLElement[] = [];
/** The place where the app's one picture is shown. When a newer place goes away, the picture returns to the one before. */
export function VideoSlot({ className = "" }: { className?: string }) {
  const box = useRef<HTMLSpanElement>(null);
  useLayoutEffect(() => {
    const el = box.current!, playingNow = !video.paused;
    slots.push(el);
    el.append(video);
    if (playingNow) void video.play().catch(() => {});
    return () => {
      const was = !video.paused;
      slots.splice(slots.indexOf(el), 1);
      if (video.parentElement === el) { const last = slots.at(-1); if (last) last.append(video); else video.remove(); if (was && video.isConnected) void video.play().catch(() => {}); }
    };
  }, []);
  return <span ref={box} className={`slot ${className}`} />;
}
