import { Check, Eye, EyeOff, Play, Plus, RefreshCw, RotateCcw } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { SourceError, type Episode, type ItemType } from "../core/models";
import { library } from "../library/client";
import type { ProgressRow } from "../library/db";
import type { Shown, SourceInfo } from "../library/library";
import { useTitleScene } from "./Home";
import { watch } from "./playback";
import { back, changed, setFavourite, useFavourites, useLibrary } from "./state";
import { problemText, t } from "./strings";
import { Button, deep, IconButton, Note, Progress } from "./ui";

/** A movie, or a series with its seasons and episodes. */
export function Details({ source, type, id }: { source: SourceInfo; type: ItemType; id: string }) {
  const found = useLibrary(async () => (await library.item(source.id, type, id)) ?? null, ["item", source.id, type, id]);
  useEffect(() => { deep.set(false); }, []);
  if (found === null) return <div className="gutter middle"><Note title={t.titleGone}><Button primary data-first onClick={back}>{t.back}</Button></Note></div>;
  return found ? <Title source={source} item={found} /> : null;
}

function Title({ source, item }: { source: SourceInfo; item: Shown }) {
  const series = item.type === "series", favourite = useFavourites(source.id)(item);
  const details = useLibrary(async () => (await library.details(source.id, item)) ?? null, ["details", source.id, item.type, item.id]);
  const mine = useLibrary(() => library.progressOf(source.id, item.type, item.id), ["progress", source.id, item.type, item.id]) ?? [];
  const { list, problem, again } = useEpisodes(source, item);
  useTitleScene(source, item, details?.backdrop, details !== undefined, series ? "Series" : "Movies");
  const last = mine[0], left = last && !last.watched && last.seconds > 10 ? last : undefined;
  // The episode to play next: the one that was left, or the one after the last watched.
  const at = list?.findIndex((e) => e.id === last?.episodeId) ?? -1;
  const upNext = at >= 0 ? (last!.watched ? list![at + 1] ?? list![at] : list![at]) : list?.[0];
  const seasons = list && new Set(list.map((e) => e.season)).size, rating = details?.rating || item.rating;
  const facts = [details?.genre || t[series ? "series" : "movie"], /^\d{4}/.exec(details?.released ?? "")?.[0], !series && details?.seconds && details.seconds >= 60 && t.length(details.seconds), !!seasons && t.seasons(seasons)].filter(Boolean).join(", ");
  const watched = (episode: string, on: boolean) => void library.setWatched(source.id, item, episode, on).then(changed);
  return (
    <div className={series ? "gutter title-page with-episodes" : "gutter title-page"}>
      <section className="about swap" aria-label={item.name}>
        <h1 className={item.name.length > 24 ? "long" : ""}>{item.name}</h1>
        <p className="facts"><span>{facts}</span>{!!rating && <span className="badge">{rating.toFixed(1)}</span>}</p>
        <div>{details?.plot && <p className="story">{details.plot}</p>}{details?.cast && <p className="small dim cast">{t.withCast(details.cast)}</p>}</div>
        <div>
          {left && <div className="left"><Progress part={left.seconds / Math.max(1, left.length)} /><span className="small dim">{t.timeLeft(t.length(Math.max(60, left.length - left.seconds)))}</span></div>}
          <div className="buttons">
            <Button primary icon={Play} data-first data-k="play" disabled={series && !upNext} onClick={() => void watch(source.id, item, undefined, upNext?.id)}>{series ? (upNext ? t.playEpisode(upNext.season, upNext.number) : t.play) : left ? t.resume : t.play}</Button>
            {!series && left && <Button icon={RotateCcw} onClick={() => void watch(source.id, item, undefined, undefined, true)}>{t.fromStart}</Button>}
            <Button icon={favourite ? Check : Plus} aria-pressed={favourite} onClick={() => setFavourite(source.id, item, !favourite)}>{favourite ? t.inFavourites : t.favourite}</Button>
            {!series && <Button icon={last?.watched ? EyeOff : Eye} onClick={() => watched("", !last?.watched)}>{last?.watched ? t.notWatched : t.watched}</Button>}
          </div>
        </div>
      </section>
      {series && <section className="episodes glass panel" aria-label={t.episodes}>
        {problem ? <Note title={t.cannotLoad} text={problemText(problem)}><Button icon={RefreshCw} onClick={again}>{t.tryAgain}</Button></Note>
          : !list ? <div aria-busy>{Array.from({ length: 7 }, (_, i) => <i key={i} className="ghost line" />)}</div>
            : !list.length ? <Note title={t.noEpisodes} /> : <Episodes key={list.length} list={list} upNext={upNext} mine={mine} onPlay={(e) => void watch(source.id, item, undefined, e.id)} onWatched={watched} />}
      </section>}
    </div>
  );
}

function useEpisodes(source: SourceInfo, item: Shown) {
  const [round, setRound] = useState(0), [state, setState] = useState<{ list?: Episode[]; problem?: string }>({});
  useEffect(() => {
    if (item.type !== "series") return;
    let on = true;
    setState({});
    library.episodes(source.id, item.id).then((list) => on && setState({ list }), (e: unknown) => on && setState({ problem: e instanceof SourceError ? e.problem : "Unknown" }));
    return () => { on = false; };
  }, [source.id, item.type, item.id, round]);
  return { ...state, again: () => setRound((n) => n + 1) };
}

function Episodes({ list, upNext, mine, onPlay, onWatched }: { list: Episode[]; upNext?: Episode; mine: ProgressRow[]; onPlay: (e: Episode) => void; onWatched: (id: string, on: boolean) => void }) {
  const seasons = [...new Set(list.map((e) => e.season))], [season, setSeason] = useState(upNext?.season ?? seasons[0]!), box = useRef<HTMLDivElement>(null);
  useEffect(() => { const el = box.current, line = el?.querySelector<HTMLElement>("[data-next]"); if (el) el.scrollTop = line ? Math.max(0, line.offsetTop - el.clientHeight / 3) : 0; }, [season]);
  return (
    <>
      {seasons.length > 1 ? <div className="seasons" role="group" aria-label={t.episodes} data-track>{seasons.map((s) => <button key={s} type="button" className="item" aria-pressed={s === season} onClick={() => setSeason(s)}>{t.season(s)}</button>)}</div> : <h2>{t.episodes}</h2>}
      <div className="episode-list" ref={box} data-keep>
        {list.filter((e) => e.season === season).map((e) => {
          const p = mine.find((x) => x.episodeId === e.id), name = e.name || t.episode(e.number), text = e.plot || (e.seconds && e.seconds >= 60 ? t.length(e.seconds) : "");
          return (
            <div key={e.id} className="line-body" data-next={e.id === upNext?.id || undefined}>
              <button type="button" className="item channel" data-k={e.id} onClick={() => onPlay(e)}>
                <b className="number dim num">{e.number}</b><span className="two"><span className="el">{name}</span>{text && <span className="el small dim">{text}</span>}</span>
                {!!p && !p.watched && p.seconds > 10 && <span className="line-prog"><Progress part={p.seconds / Math.max(1, p.length)} /></span>}
              </button>
              <IconButton className={p?.watched ? "heart on" : "heart"} icon={p?.watched ? Check : Eye} aria-pressed={!!p?.watched} label={(p?.watched ? t.markNotWatched : t.markWatched)(name)} onClick={() => onWatched(e.id, !p?.watched)} />
            </div>
          );
        })}
      </div>
    </>
  );
}
