// A mock Xtream provider. The username picks the behaviour; the password is always "demo" unless noted.
import { library } from "./library.mjs";

export const ACCOUNTS = {
  small: {}, large: {}, demo: {},
  expired: { status: "Expired", exp: -86400 }, banned: { status: "Banned" }, disabled: { status: "Disabled" },
  full: { active: 1, max: 1 },
  messy: { messy: true },       // wrong types, nulls, broken records
  plain: { plainTitles: true }, // programme titles without Base64
  slow: { delay: 1500 }, redirect: { redirect: true },
  strict: { strict: true },     // 429 when more than two requests run at once, and for the first one
  nofull: { noFull: true },     // full lists fail, lists by category work
  forbidden: { http: 403 }, broken: { html: true },
  lapsing: { demo: true, lapsing: true }, // works, then expires for 40 seconds as soon as something plays
  growing: { demo: true, growing: true }, // two channels are new after the first load, for two minutes
  "ana+test@exämple": { password: "p&ss/wörd?#%" },
};
const DEMO_NOW = [["Morning Café", "Tide Tables"], ["The Midday Report", "World in Ten"], ["Ice Road Kitchen", "Aurora Watch"], ["Pip and the Paper Boat", "Moon Bakery"], ["Small Plots", "Rain Barrel"], ["Slow Sunday Session", "Night Shift"], ["Cliff Diving Final", "Track Day"], ["Headlines at Noon", "Weather Room"], ["The Rose Doctor", "Potting Shed"], ["One Pan, Five Ways", "Spice Route"]];
const running = {};
/** When the account last started something, or first asked for its channels. */
export const moments = {};
let strictFirst = true;

const user = (name, a, req) => {
  const [host, port] = (req.headers.host ?? "localhost:8090").split(":");
  const now = Math.floor(Date.now() / 1000);
  return {
    user_info: { username: name, password: a.password ?? "demo", message: "", auth: 1, status: a.status ?? "Active", exp_date: String(now + (a.exp ?? 90 * 86400)), is_trial: "0", active_cons: String(a.active ?? 0), created_at: "1735689600", max_connections: String(a.max ?? 1), allowed_output_formats: ["m3u8", "ts"] },
    server_info: { url: host, port: port ?? "80", https_port: "443", server_protocol: "http", rtmp_port: "0", timezone: "UTC", timestamp_now: now, time_now: new Date().toISOString().slice(0, 19).replace("T", " ") },
  };
};
const live = (c) => ({ num: c.number, name: c.name, stream_type: "live", stream_id: c.id, stream_icon: "", epg_channel_id: c.epg, added: "1735689600", is_adult: c.category === "900" ? "1" : "0", category_id: c.category, custom_sid: "", tv_archive: 0, direct_source: "", tv_archive_duration: 0 });
const movie = (m, i, base) => ({ num: i + 1, name: m.name, stream_type: "movie", stream_id: m.id, stream_icon: m.art ? `${base}/art/${m.art}.jpg` : "", rating: String(m.rating), rating_5based: m.rating / 2, added: String(m.added), category_id: m.category, container_extension: m.ext, custom_sid: "", direct_source: "" });
const CAST = "Mara Ellison, Tomas Varga, Ines Calloway"; // Invented
const show = (s, i, base) => ({ num: i + 1, name: s.name, series_id: s.id, cover: s.art ? `${base}/art/${s.art}.jpg` : "", plot: s.plot ?? "An invented story for testing.", cast: s.art ? CAST : "", director: "", genre: "Drama", releaseDate: "", last_modified: String(s.added), rating: String(s.rating), rating_5based: s.rating / 2, backdrop_path: [], youtube_trailer: "", episode_run_time: "45", category_id: s.category });

function grown(name, list) {
  const first = Date.now() - (moments[name] ?? 0) > 120_000;
  if (first) moments[name] = Date.now();
  return first ? list.slice(0, -2) : list;
}

/** Sends a large list in pieces, the way real panels do. */
function sendList(res, list, map, base) {
  res.setHeader("Content-Type", "application/json");
  let i = 0;
  const step = () => {
    while (i < list.length) {
      let part = i === 0 ? "[" : "";
      for (const end = Math.min(i + 200, list.length); i < end; i++) part += (i ? "," : "") + JSON.stringify(map(list[i], i, base));
      if (i >= list.length) part += "]";
      if (!res.write(part)) return void res.once("drain", step);
    }
    res.end(list.length ? "" : "[]");
  };
  step();
}

/** Every oddity seen in the wild, in one list of six usable channels. */
export const MESSY_LIVE = `[
{"num":"1","name":"Harbor News","stream_id":"10001","category_id":1,"stream_icon":null,"epg_channel_id":""},
{"num":null,"name":12345,"stream_id":10002,"category_id":null},
{"num":3,"name":"Broken quote,"stream_id":10003,"category_id":"1"},
{"name":"Lantern {Kids} \\"Live\\"","stream_id":10004,"category_id":"2","category_ids":[1,2]},
{"num":5,"name":"No id here","category_id":"1"},
"not a record", null, [], 7,
{"num":6,"name":"Missing end","stream_id":10006,"category_id":"1",
{"num":7,"name":"  Copper   Cinema ","stream_id":10007.0,"category_id":"1","is_adult":0},
{"num":8,"name":"Caf\\u00e9 M\\u00fasica","stream_id":10008,"category_id":"1","direct_source":"http://example.com/x.ts"}
]`;

export function handleXtream(req, res, url) {
  const json = (body, code = 200) => void res.writeHead(code, { "Content-Type": "application/json" }).end(typeof body === "string" ? body : JSON.stringify(body));
  const q = url.searchParams;
  const name = q.get("username") ?? "";
  const a = ACCOUNTS[name];
  if (!a || q.get("password") !== (a.password ?? "demo")) return json({ user_info: { auth: 0 } });
  if (a.lapsing) return lapsed(name) ? json(user(name, { ...a, status: "Expired", exp: -60 }, req)) : handleAs(name, a, req, res, url, json);
  handleAs(name, a, req, res, url, json);
}
export const lapsed = (name) => Date.now() - (moments[name] ?? 0) < 40_000;

function handleAs(name, a, req, res, url, json) {
  const q = url.searchParams;
  if (a.http) return json("", a.http);
  if (a.html) return void res.setHeader("Content-Type", "text/html").end("<html><body>Welcome</body></html>");
  if (a.redirect && !q.has("moved")) return void res.writeHead(302, { Location: `${url.pathname}?${q}&moved=1` }).end();
  running[name] = (running[name] ?? 0) + 1;
  res.on("close", () => running[name]--);
  if (a.strict) {
    if (strictFirst || running[name] > 2) { strictFirst = false; return void res.writeHead(429, { "Retry-After": "1" }).end(); }
  }
  const base = `http://${req.headers.host}`;
  const answer = () => {
    const lib = library(a.demo ? "demo" : name === "large" || name === "demo" ? name : "small");
    const category = q.get("category_id");
    const byCategory = (list) => (category ? list.filter((x) => x.category === category) : list);
    const groups = (list) => json(list.map((g) => ({ category_id: g.id, category_name: g.name, parent_id: 0 })));
    const full = a.noFull && !category;
    if (url.pathname === "/get.php") {
      res.setHeader("Content-Type", "audio/x-mpegurl");
      const login = `${encodeURIComponent(name)}/${encodeURIComponent(a.password ?? "demo")}`;
      const label = Object.fromEntries([...lib.liveGroups, ...lib.movieGroups].map((g) => [g.id, g.name]));
      res.write("#EXTM3U\n");
      res.write(lib.live.map((c) => `#EXTINF:-1 tvg-id="${c.epg ?? ""}" tvg-name="${c.name}" tvg-logo="" group-title="${label[c.category]}",${c.name}\n${base}/live/${login}/${c.id}.ts\n`).join(""));
      return void res.end(lib.movies.map((m) => `#EXTINF:-1 tvg-name="${m.name}" group-title="${label[m.category]}",${m.name}\n${base}/movie/${login}/${m.id}.${m.ext}\n`).join(""));
    }
    switch (q.get("action")) {
      case null: return json(user(name, a, req));
      case "get_live_categories": return a.messy ? json(`[{"category_id":1,"category_name":"News"},{"category_id":"2","category_name":null},{"category_name":"No id"},{"category_id":"3","category_name":"XXX"}]`) : groups(lib.liveGroups);
      case "get_vod_categories": return a.messy ? json("{}") : groups(lib.movieGroups);
      case "get_series_categories": return a.messy ? json("null") : groups(lib.seriesGroups);
      case "get_live_streams": return a.messy ? json(MESSY_LIVE) : full ? json("", 500) : sendList(res, byCategory(a.growing ? grown(name, lib.live) : lib.live), live);
      case "get_vod_streams": return a.messy ? json(`{"0":{"name":"Keyed Film","stream_id":"500001","container_extension":null,"category_id":"1001"}}`) : full ? json("", 500) : sendList(res, byCategory(lib.movies), movie, base);
      case "get_series": return a.messy ? json("[]") : full ? json("", 500) : sendList(res, byCategory(lib.series), show, base);
      case "get_vod_info": {
        const m = lib.movies.find((x) => String(x.id) === q.get("vod_id"));
        return json(a.messy || !m ? { info: [], movie_data: null } : { info: { plot: m.plot ?? "An invented story for testing.", releasedate: `${m.year}-01-01`, duration_secs: m.seconds ?? 60, rating: m.rating, genre: m.genre ?? "Drama", cast: m.art ? CAST : "", director: "", backdrop_path: m.art ? [`${base}/art/${m.art}.jpg`] : [] }, movie_data: { stream_id: m.id, name: m.name, container_extension: m.ext } });
      }
      case "get_series_info": {
        const s = lib.series.find((x) => String(x.id) === q.get("series_id"));
        if (!s) return json({ seasons: [], info: [], episodes: [] });
        const episodes = {};
        for (let n = 1; n <= s.seasons; n++) episodes[n] = Array.from({ length: 6 }, (_, i) => ({ id: String(s.id * 100 + n * 10 + i), episode_num: i + 1, title: `${s.name} - S0${n}E0${i + 1}`, container_extension: "mp4", season: n, info: i % 2 ? [] : { duration_secs: 60, plot: "An invented episode." } }));
        return json({ seasons: [], info: { name: s.name, plot: s.plot ?? "An invented story for testing.", genre: s.genre ?? "Drama", rating: s.rating, releaseDate: s.year ? `${s.year}-01-01` : "", backdrop_path: s.art ? [`${base}/art/${s.art}.jpg`] : [] }, episodes: a.messy ? Object.values(episodes) : episodes });
      }
      case "get_short_epg": {
        const start = Math.floor(Date.now() / 1.8e6) * 1800;
        const demo = name === "demo" && DEMO_NOW[(Number(q.get("stream_id")) - 10001) % DEMO_NOW.length];
        const titles = demo || ["Morning Café", "Harbor Tonight", "The Long Bridge", "Late News"];
        const text = (s) => (a.plainTitles ? s : Buffer.from(s).toString("base64"));
        return json({ epg_listings: Array.from({ length: Number(q.get("limit") ?? 4) }, (_, i) => ({ id: String(i), title: text(titles[i % titles.length]), description: text("An invented programme."), start_timestamp: String(start + i * 1800), stop_timestamp: String(start + (i + 1) * 1800) })) });
      }
      default: return json([]);
    }
  };
  setTimeout(answer, a.delay ?? 0);
}
