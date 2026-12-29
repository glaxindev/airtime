// Invented libraries for tests. The same size always gives the same library.
const FIRST = "Harbor Lantern Northlight Meridian Copper Juniper Willow Granite Ember Saffron Cobalt Orchard Summit Tidal Velvet Aurora Cedar Falcon Marble Prairie Quartz Raven Silver Thistle Umber Violet Winter Zephyr Atlas Beacon".split(" ");
const LIVE = "News One Cinema Sports Music Kids Nature Kitchen Travel Classics Drama Comedy Science History Garden Motors Stage Local World Weather".split(" ");
const FILM = "Bridge River Letter Garden Signal Island Promise Winter Harbour Mountain Window Journey Mirror Stranger Orchard Voyage Silence Festival Lighthouse Shadow".split(" ");
const PLACE = "Norrland Eastmere Calder Vale Sundale Westray Highmoor Lakeside Riverton Oakfield Stonebay Brightwater Fernhill Coldbrook Maplewood".split(" ");
const LIVE_GROUPS = ["News", "Sports", "Movies", "Kids", "Music", "Documentary", "Local", "Entertainment", "Food", "Science"];
const GENRES = ["Drama", "Comedy", "Adventure", "Mystery", "Family", "Documentary", "Science Fiction", "Romance"];
const TAGS = ["", "", "", " HD", " FHD", " 4K"];

export const SIZES = { small: { live: 300, movies: 150, series: 50, groups: 10 }, large: { live: 20000, movies: 24000, series: 6000, groups: 120 } };

function random(seed) { // mulberry32
  let a = seed;
  return () => { a = (a + 0x6d2b79f5) | 0; let t = Math.imul(a ^ (a >>> 15), 1 | a); t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t; return ((t ^ (t >>> 14)) >>> 0) / 2 ** 32; };
}

const cache = {};
export function library(size) {
  if (cache[size]) return cache[size];
  const n = SIZES[size];
  const next = random(7);
  const pick = (list) => list[Math.floor(next() * list.length)];
  const groups = (names, count, base) => Array.from({ length: count }, (_, i) => ({ id: String(base + i), name: count <= names.length ? names[i] : `${PLACE[i % PLACE.length]} ${names[Math.floor(i / PLACE.length) % names.length]}` }));
  const liveGroups = [...groups(LIVE_GROUPS, n.groups, 1), { id: "900", name: "Adults 18+" }];
  const movieGroups = groups(GENRES, Math.max(8, n.groups / 2), 1001);
  const seriesGroups = groups(GENRES, 8, 2001);
  const live = Array.from({ length: n.live }, (_, i) => ({
    id: 10001 + i, number: i + 1, name: `${pick(FIRST)} ${pick(LIVE)} ${i + 1}${pick(TAGS)}`,
    category: i % 150 === 149 ? "900" : liveGroups[Math.floor((i * n.groups) / n.live)].id, epg: next() < 0.6 ? `ch${i + 1}.example` : null,
  }));
  const title = () => (next() < 0.5 ? `The ${pick(FIRST)} ${pick(FILM)}` : `${pick(FILM)} of ${pick(PLACE)}`);
  const movies = Array.from({ length: n.movies }, (_, i) => { const year = 1960 + Math.floor(next() * 66); return { id: 500001 + i, name: `${title()} ${i + 1} (${year})`, year, category: movieGroups[i % movieGroups.length].id, rating: Math.round(next() * 60 + 35) / 10, ext: ["mp4", "mkv"][i % 2], added: 1735689600 + i * 60 }; });
  const series = Array.from({ length: n.series }, (_, i) => ({ id: 900001 + i, name: `${title()} ${i + 1}`, category: seriesGroups[i % 8].id, rating: Math.round(next() * 60 + 35) / 10, seasons: 1 + (i % 4), added: 1735689600 + i * 600 }));
  return (cache[size] = { liveGroups, movieGroups, seriesGroups, live, movies, series });
}
