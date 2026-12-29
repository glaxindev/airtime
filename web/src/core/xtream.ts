import { SourceError, type Account, type Category, type Details, type Episode, type Item, type Programme } from "./models";
import { decodeTitle, isAdult, tidy, webLink } from "./names";
import { decimal, id, object, records, text, whole, type Json } from "./records";

/** Reads the login answer. Throws when the login is wrong. */
export function readAccount(root: Json, now: number): Account {
  const user = object(root.user_info);
  if (!user) throw new SourceError("NotThisKind");
  if (["0", "false"].includes(text(user, "auth") ?? "")) throw new SourceError("WrongLogin");
  const server = object(root.server_info);
  const expires = whole(user, "exp_date") || undefined;
  const status = text(user, "status")?.toLowerCase();
  return {
    status: status === "banned" || status === "disabled" || status === "expired" ? status : expires && expires < now ? "expired" : "active",
    expires, active: whole(user, "active_cons"), max: whole(user, "max_connections"),
    formats: Array.isArray(user.allowed_output_formats) ? user.allowed_output_formats.map((f) => String(f).toLowerCase()) : [],
    httpsPort: whole(server, "https_port"), timezone: text(server, "timezone"),
  };
}

export function readCategory(o: Json): Category | undefined {
  const key = id(o, "category_id");
  const name = text(o, "category_name") ?? "Other";
  return key ? { id: key, name, adult: isAdult(name) } : undefined;
}

const nameOf = (o: Json) => tidy(text(o, "name", "title") ?? "");
const common = (o: Json, name: string) => ({ name, categoryId: id(o, "category_id") ?? "", number: whole(o, "num") });

export function readLive(o: Json): Item | undefined {
  const key = id(o, "stream_id"), name = nameOf(o);
  return key && name ? { type: "live", id: key, ...common(o, name), logo: webLink(text(o, "stream_icon")), epgId: text(o, "epg_channel_id"), added: whole(o, "added"), adult: text(o, "is_adult") === "1" } : undefined;
}
export function readMovie(o: Json): Item | undefined {
  const key = id(o, "stream_id"), name = nameOf(o);
  return key && name ? { type: "movie", id: key, ...common(o, name), logo: webLink(text(o, "stream_icon")), ext: text(o, "container_extension") ?? "mp4", added: whole(o, "added"), rating: decimal(o, "rating"), adult: text(o, "is_adult") === "1" } : undefined;
}
export function readSeries(o: Json): Item | undefined {
  const key = id(o, "series_id"), name = nameOf(o);
  return key && name ? { type: "series", id: key, ...common(o, name), logo: webLink(text(o, "cover")), added: whole(o, "last_modified"), rating: decimal(o, "rating") } : undefined;
}

/** Seasons arrive as an object keyed by number, or as a list of lists. */
export function readEpisodes(seriesId: string, root: Json): Episode[] {
  const e = root.episodes;
  const seasons: unknown[] = Array.isArray(e) ? (object(e[0]) ? [e] : e) : Object.values(object(e) ?? {});
  return seasons.flatMap((list, index) => records(list).flatMap((o, i): Episode[] => {
    const key = id(o, "id");
    const info = object(o.info);
    const number = whole(o, "episode_num") ?? i + 1;
    return key ? [{ seriesId, id: key, season: whole(o, "season") ?? index + 1, number, name: text(o, "title") ?? `Episode ${number}`, ext: text(o, "container_extension") ?? "mp4", plot: text(info, "plot"), seconds: whole(info, "duration_secs") }] : [];
  })).sort((a, b) => a.season - b.season || a.number - b.number);
}

export function readDetails(root: Json): Details {
  const i = object(root.info) ?? {};
  // A list, a list of one, or a plain link, depending on the panel.
  const b = Array.isArray(i.backdrop_path) ? i.backdrop_path[0] : i.backdrop_path;
  return { plot: text(i, "plot", "description"), genre: text(i, "genre"), released: text(i, "releasedate", "releaseDate", "release_date"), seconds: whole(i, "duration_secs"), rating: decimal(i, "rating"), cast: text(i, "cast", "actors"), backdrop: typeof b === "string" ? webLink(b) : undefined };
}

export const readProgrammes = (root: Json): Programme[] => records(root.epg_listings).flatMap((o): Programme[] => {
  const start = whole(o, "start_timestamp"), end = whole(o, "stop_timestamp", "end_timestamp");
  const title = decodeTitle(text(o, "title") ?? "");
  return start && end && end > start && title.trim() ? [{ title, description: decodeTitle(text(o, "description") ?? ""), start, end }] : [];
}).sort((a, b) => a.start - b.start);
