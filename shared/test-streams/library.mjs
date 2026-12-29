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

// A small library with invented names and pictures, for screenshots and design checks.
const SCENES = ["harbor", "summit", "dunes", "city", "orchard", "ferry"];
const DEMO_CHANNELS = [["Harbor One", 4], ["Lantern", 1], ["Northlight", 1], ["Copper Kids", 3], ["Cedar", 6], ["Tidal", 5], ["Granite", 2], ["Meridian News", 1], ["Willow Garden", 6], ["Saffron Kitchen", 6], ["Juniper Junior", 3], ["Cobalt Sport", 2], ["Velvet Jazz", 5], ["Atlas World", 1], ["Beacon Local", 4], ["Quartz Motors", 2], ["Prairie Wild", 6], ["Zephyr Classics", 4], ["Ember Drama", 4], ["Marble Arts", 5]];
const DEMO_TITLES = {
  movies: [["Salt Harbor", "harbor", "Mystery", 7080, "A lighthouse keeper finds a boat that sank forty years ago, moored and freshly painted."], ["Northlight", "summit", "Adventure", 7440, "Four climbers wait out the longest night of the year."], ["The Long Orchard", "orchard", "Drama", 6720, "Two sisters have one harvest to save the farm."], ["Paper Lighthouse", "ferry", "Drama", 5940, "A letter arrives at an island that no longer has a postman."], ["The Quiet Summit", "summit", "Adventure", 6300, "The rescue team hears a radio call from a hut that burned down."], ["Low Tide", "harbor", "Mystery", 6060, "What the sea gives back, the town wants to keep."], ["Late Harvest", "orchard", "Family", 5700, "Three generations, one tractor, and a week of rain."], ["Neon Rain", "city", "Thriller", 6540, "A courier has until sunrise to return a parcel to its sender."]],
  series: [["Copper Street", "city", "Comedy", 0, "Everyone on the block owes the baker a favour."], ["Night Ferry", "ferry", "Thriller", 0, "One crossing, nine passengers, no captain."], ["Glass Desert", "dunes", "Science Fiction", 0, "A mapmaker follows a river that is not there."], ["Dune Post", "dunes", "Adventure", 0, "The last mail route runs through the largest sand sea on the map."]],
};
function demo() {
  const liveGroups = ["News", "Sport", "Kids", "Entertainment", "Music", "Nature"].map((name, i) => ({ id: String(i + 1), name }));
  const genres = ["Mystery", "Adventure", "Drama", "Family", "Thriller"].map((name, i) => ({ id: String(1001 + i), name }));
  const shows = ["Comedy", "Thriller", "Science Fiction", "Adventure"].map((name, i) => ({ id: String(2001 + i), name }));
  const title = (groups, base) => ([name, art, genre, seconds, plot], i) => ({ id: base + i, name, art, genre, seconds, plot, year: 2025 - (i % 4), category: groups.find((g) => g.name === genre).id, rating: 8.4 - i * 0.2, ext: name === "The Quiet Summit" ? "mkv" : "mp4", seasons: 1 + (i % 3), added: 1766000000 - i * 90000 });
  const live = DEMO_CHANNELS.flatMap(([name, group], i) => [{ id: 10001 + i, number: i + 1, name, category: String(group), epg: `demo${i}` }]);
  return { liveGroups, movieGroups: genres, seriesGroups: shows, live, movies: DEMO_TITLES.movies.map(title(genres, 500001)), series: DEMO_TITLES.series.map(title(shows, 900001)) };
}

const cache = {};
export function library(size) {
  if (cache[size]) return cache[size];
  if (size === "demo") return (cache.demo = demo());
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
  const movies = Array.from({ length: n.movies }, (_, i) => { const year = 1960 + Math.floor(next() * 66); return { id: 500001 + i, name: `${title()} ${i + 1} (${year})`, year, category: movieGroups[i % movieGroups.length].id, rating: Math.round(next() * 60 + 35) / 10, ext: ["mp4", "mkv"][i % 2], added: 1735689600 + i * 60, art: i % 5 ? SCENES[i % 6] : null }; });
  const series = Array.from({ length: n.series }, (_, i) => ({ id: 900001 + i, name: `${title()} ${i + 1}`, category: seriesGroups[i % 8].id, rating: Math.round(next() * 60 + 35) / 10, seasons: 1 + (i % 4), added: 1735689600 + i * 600, art: i % 4 ? SCENES[i % 6] : null }));
  return (cache[size] = { liveGroups, movieGroups, seriesGroups, live, movies, series });
}
