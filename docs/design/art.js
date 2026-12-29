// Invented artwork, drawn by code. Used by the design comparison and as sample posters. No real show or channel appears here.
export const TITLES = {
  harbor: { name: "Salt Harbor", kind: "Series", line: "A lighthouse keeper finds a boat that sank forty years ago, moored and freshly painted.", meta: "2 seasons, Mystery" },
  orchard: { name: "The Long Orchard", kind: "Movie", line: "Two sisters have one harvest to save the farm.", meta: "2024, 1 h 52 min, Drama" },
  summit: { name: "Northlight", kind: "Movie", line: "Four climbers wait out the longest night of the year.", meta: "2025, 2 h 4 min, Adventure" },
  city: { name: "Copper Street", kind: "Series", line: "Everyone on the block owes the baker a favour.", meta: "4 seasons, Comedy" },
  dunes: { name: "Glass Desert", kind: "Movie", line: "A mapmaker follows a river that is not there.", meta: "2023, 1 h 41 min, Science fiction" },
  ferry: { name: "Night Ferry", kind: "Series", line: "One crossing, nine passengers, no captain.", meta: "1 season, Thriller" },
};
const rng = (s) => () => ((s = (s * 16807) % 2147483647) / 2147483647);
const W = 1600, H = 900;
const ridge = (r, y, amp, step, fill, rough = 1) => {
  let d = `M0 ${H}L0 ${y}`, v = y;
  for (let x = 0; x <= W; x += step) { v = y + Math.sin(x / (step * 3.1) + r() * rough) * amp * 0.6 + (r() - 0.5) * amp; d += `L${x} ${v.toFixed(0)}`; }
  return `<path d="${d}L${W} ${H}Z" fill="${fill}"/>`;
};
const hill = (y, amp, phase, fill, len = 420) => {
  let d = `M0 ${H}`;
  for (let x = 0; x <= W; x += 20) d += `L${x} ${(y + Math.sin(x / len + phase) * amp + Math.sin(x / (len / 2.7) + phase * 2) * amp * 0.3).toFixed(1)}`;
  return `<path d="${d}L${W} ${H}Z" fill="${fill}"/>`;
};
const sky = (id, stops) => `<defs><linearGradient id="${id}" x1="0" y1="0" x2="0" y2="1">${stops.map(([o, c]) => `<stop offset="${o}" stop-color="${c}"/>`).join("")}</linearGradient></defs><rect width="${W}" height="${H}" fill="url(#${id})"/>`;
const water = (r, y, n, fill) => Array.from({ length: n }, () => { const yy = y + r() ** 1.6 * (H - y), w = 30 + r() * 190 * ((yy - y) / (H - y) + 0.3); return `<rect x="${(r() * W).toFixed(0)}" y="${yy.toFixed(0)}" width="${w.toFixed(0)}" height="${(2 + ((yy - y) / (H - y)) * 5).toFixed(1)}" rx="3" fill="${fill}" opacity="${(0.15 + r() * 0.45).toFixed(2)}"/>`; }).join("");
const scenes = {
  harbor(id) {
    const r = rng(11);
    return sky(id, [[0, "#1d2b3a"], [0.35, "#8a4a4a"], [0.55, "#e8825a"], [0.68, "#f8c380"]]) + `<circle cx="1010" cy="560" r="92" fill="#ffe3b0"/>` + ridge(r, 575, 34, 60, "#7a4650") + ridge(r, 600, 22, 45, "#4d3444") +
      `<rect y="618" width="${W}" height="282" fill="#3a3148"/>` + water(r, 622, 150, "#f6b183") +
      `<path d="M1180 900C1190 730 1260 650 1370 640C1500 630 1560 690 1600 700V900Z" fill="#1b1a26"/><path d="M1352 645L1366 330H1424L1438 645Z" fill="#f3e6d6"/><path d="M1359 500L1363 420H1427L1431 500ZM1354 610L1357 560H1433L1436 610Z" fill="#c4473d"/><rect x="1352" y="316" width="86" height="16" fill="#1b1a26"/><rect x="1370" y="262" width="50" height="54" fill="#ffdf9a"/><path d="M1362 262L1395 226L1428 262Z" fill="#1b1a26"/><defs><linearGradient id="${id}b"><stop offset="0" stop-color="#ffe9bd" stop-opacity="0"/><stop offset="1" stop-color="#ffe9bd" stop-opacity=".5"/></linearGradient></defs><path d="M1370 280L560 150V320L1370 298Z" fill="url(#${id}b)"/>` +
      `<g transform="translate(720 690)"><path d="M0 34H190L160 78H30Z" fill="#14131d"/><path d="M92 -110V34" stroke="#14131d" stroke-width="7"/><path d="M100 -100L172 22H100Z" fill="#f3e6d6"/><path d="M84 -76L30 22H84Z" fill="#c4473d"/></g>`;
  },
  orchard(id) {
    const r = rng(5); let trees = "";
    for (let row = 0; row < 6; row++) for (let i = 0; i < 9 + row; i++) { const s = 0.4 + row * 0.27, x = i * (W / (8.4 + row * 0.2 - row * 0.9)) + row * 37 - 60, y = 585 + row * row * 9 + row * 16; trees += `<g transform="translate(${x.toFixed(0)} ${y}) scale(${s.toFixed(2)})"><rect x="-5" y="0" width="10" height="46" fill="#3f2a20"/><circle r="38" cy="-18" fill="${["#c5542e", "#dd7a32", "#b9432c"][(i + row) % 3]}"/><circle r="25" cx="-20" cy="-4" fill="#a53c29"/><circle r="6" cx="14" cy="-24" fill="#ffd27a"/><circle r="6" cx="-8" cy="-34" fill="#ffd27a"/></g>`; }
    return sky(id, [[0, "#f0b45c"], [0.5, "#f7d58f"], [0.7, "#fbe9bd"]]) + `<circle cx="420" cy="330" r="120" fill="#fff4d2"/>` + hill(500, 40, 1, "#d39a55") + hill(555, 34, 2.6, "#a6823f") + hill(600, 26, 0.4, "#75702f") + trees + `<g transform="translate(1130 470)"><path d="M0 0L80 -56L160 0V96H0Z" fill="#8e2f27"/><path d="M-12 4L80 -64L172 4L160 14L80 -44L0 14Z" fill="#4a1d1b"/><rect x="56" y="36" width="48" height="60" fill="#4a1d1b"/></g>`;
  },
  summit(id) {
    const r = rng(29); const stars = Array.from({ length: 130 }, () => `<circle cx="${(r() * W).toFixed(0)}" cy="${(r() * 430).toFixed(0)}" r="${(0.8 + r() * 2).toFixed(1)}" fill="#fff" opacity="${(0.3 + r() * 0.7).toFixed(2)}"/>`).join("");
    const band = (y, c, o) => `<path d="M0 ${y}C300 ${y - 190} 520 ${y + 120} 820 ${y - 40}S1330 ${y - 200} 1600 ${y - 60}V${y + 60}C1330 ${y - 60} 1120 ${y + 160} 820 ${y + 110}S300 ${y} 0 ${y + 130}Z" fill="${c}" opacity="${o}"/>`;
    return sky(id, [[0, "#081a24"], [0.6, "#14504f"], [0.8, "#2f8a72"]]) + stars + band(270, "#4fd39a", 0.35) + band(330, "#a5f0b4", 0.22) + band(220, "#d46fa0", 0.18) +
      `<path d="M0 900V640L190 470L300 560L520 300L640 430L720 380L930 640L1100 500L1230 590L1420 400L1600 580V900Z" fill="#1d4a52"/><path d="M520 300L640 430L600 455L566 420L520 480L474 430L430 452L410 430ZM1420 400L1530 510L1480 500L1440 540L1400 480L1340 500L1330 488ZM190 470L262 530L216 520L180 552L130 524Z" fill="#e4f4ef"/>` + ridge(r, 690, 40, 40, "#123039") + ridge(r, 780, 30, 26, "#0b1e26", 3) +
      `<g transform="translate(980 742)"><path d="M0 0L54 -74L108 0Z" fill="#f29a45"/><path d="M54 -74L74 0H108Z" fill="#b5602b"/><path d="M40 0L54 -34L64 0Z" fill="#ffe6ad"/></g>`;
  },
  city(id) {
    const r = rng(17); const b = (y, min, max, c, lit) => { let x = -20, o = ""; while (x < W) { const w = min + r() * (max - min), h = 120 + r() * 330, top = y - h; o += `<rect x="${x.toFixed(0)}" y="${top.toFixed(0)}" width="${w.toFixed(0)}" height="${(H - top).toFixed(0)}" fill="${c}"/>`; for (let wy = top + 24; wy < y + 130; wy += 38) for (let wx = x + 14; wx < x + w - 20; wx += 30) if (r() < lit) o += `<rect x="${wx.toFixed(0)}" y="${wy.toFixed(0)}" width="14" height="20" fill="${r() < 0.75 ? "#ffcf80" : "#ff9a6b"}"/>`; x += w + 4; } return o; };
    return sky(id, [[0, "#4a2348"], [0.45, "#b1475a"], [0.75, "#f2935c"]]) + `<circle cx="1240" cy="330" r="86" fill="#ffd9a6"/>` + b(640, 70, 150, "#7c3450", 0.12) + b(740, 100, 200, "#43203f", 0.3) + `<rect y="760" width="${W}" height="140" fill="#22122a"/>` +
      `<g transform="translate(560 610)"><rect width="360" height="190" fill="#8c3b34"/><path d="M-16 0H376L352 62H8Z" fill="#f4e3cb"/><path d="M50 0H110L98 62H50ZM180 0H240L236 62H176ZM310 0H376L352 62H300Z" fill="#c5503f"/><rect x="34" y="82" width="170" height="84" fill="#ffd98f"/><rect x="240" y="82" width="78" height="108" fill="#3d1a1f"/></g>`;
  },
  dunes(id) {
    return sky(id, [[0, "#2d5d62"], [0.4, "#8fb7a2"], [0.6, "#f2d6a2"]]) + `<circle cx="560" cy="300" r="150" fill="#f7efd9"/><circle cx="800" cy="210" r="42" fill="#d9825b"/>` + hill(560, 50, 0.6, "#dba568") + hill(630, 70, 2.4, "#c47c45", 520) + hill(710, 60, 4.1, "#9c5434", 460) + hill(810, 46, 1.4, "#5f3029", 380) +
      `<path d="M900 640C840 690 1050 720 960 770S700 830 780 900H1010C960 840 1160 800 1130 750S960 690 990 640Z" fill="#a9e2df"/><g fill="#321a1b"><rect x="1216" y="600" width="9" height="62" rx="4"/><circle cx="1220" cy="592" r="11"/><path d="M1206 604H1236L1242 646H1200Z"/></g>`;
  },
  ferry(id) {
    const r = rng(41);
    return sky(id, [[0, "#0d1f22"], [0.5, "#1f4a49"], [0.62, "#5f8f7c"]]) + `<circle cx="330" cy="240" r="70" fill="#f3efcf"/>` + ridge(r, 540, 26, 80, "#16393b") + `<rect y="560" width="${W}" height="340" fill="#0f2b2f"/>` + water(r, 566, 120, "#f3d98c") +
      `<g transform="translate(560 380)"><path d="M0 170H760L690 270H70Z" fill="#c9553d"/><path d="M0 170H760L746 190H14Z" fill="#f4ead2"/><rect x="90" y="96" width="560" height="74" fill="#f4ead2"/><rect x="180" y="34" width="380" height="62" fill="#e4d6b6"/><rect x="430" y="-40" width="66" height="74" fill="#c9553d"/><rect x="430" y="-22" width="66" height="18" fill="#10282b"/>${Array.from({ length: 13 }, (_, i) => `<rect x="${112 + i * 41}" y="118" width="24" height="26" rx="3" fill="${i === 7 ? "#10282b" : "#ffcb66"}"/>`).join("")}${Array.from({ length: 8 }, (_, i) => `<rect x="${200 + i * 44}" y="52" width="26" height="22" rx="3" fill="#ffcb66"/>`).join("")}</g>`;
  },
};
let n = 0;
/** One scene as an SVG. `box` chooses the part that shows, so posters and wide cards use the same picture. */
export const art = (key, box = `0 0 ${W} ${H}`, extra = "") => `<svg class="art" viewBox="${box}" preserveAspectRatio="xMidYMid slice" ${extra} aria-hidden="true">${scenes[key](`g${n++}`)}</svg>`;
export const CHANNELS = [
  ["1", "Harbor One", "Morning Café", "Up next: Tide Tables", 62, "H1", "#c4473d"], ["2", "Lantern News", "The Midday Report", "Up next: World in Ten", 35, "LN", "#e0a030"],
  ["3", "Northlight", "Ice Road Kitchen", "Up next: Aurora Watch", 80, "NL", "#2f8a72"], ["4", "Copper Kids", "Pip and the Paper Boat", "Up next: Moon Bakery", 18, "CK", "#d9825b"],
  ["5", "Cedar Garden", "Small Plots", "Up next: Rain Barrel", 47, "CG", "#75702f"], ["6", "Tidal Music", "Slow Sunday Session", "Up next: Night Shift", 71, "TM", "#8a4a78"], ["7", "Granite Sport", "Cliff Diving Final", "Up next: Track Day", 54, "GS", "#54606e"],
];
