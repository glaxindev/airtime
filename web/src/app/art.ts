/** The same name always gets the same two colours, and the same ones as on the TV. */
const PAIRS = [["#ff7a59", "#b3263f"], ["#ffb53d", "#d9582b"], ["#2fd0a0", "#0c5a6b"], ["#f2a65a", "#b5475c"], ["#9fbf5a", "#3f6b3a"], ["#a98bff", "#5b3bb0"], ["#8d99a8", "#3b4452"], ["#5ab0ff", "#2456b8"], ["#ff8fa3", "#a83268"], ["#6fd3d0", "#2a6a8c"]] as const;
export function colours(seed: string): readonly [string, string] {
  let h = 0;
  for (let i = 0; i < seed.length; i++) h = (Math.imul(h, 31) + seed.charCodeAt(i)) | 0;
  return PAIRS[(Math.imul(h, 31) >>> 4) % PAIRS.length]!;
}
/** Up to two letters for a small square: "Harbor One" is HO, "Lantern" is La. */
export function initials(name: string) {
  const words = name.split(" ").filter((w) => /^[\p{L}\p{N}]/u.test(w));
  return words.length > 1 ? (words[0]![0]! + words[1]![0]!).toUpperCase() : (words[0]?.slice(0, 2) ?? "?");
}

/** The app's own pictures. Each page has one, and a channel or title without a picture always gets the same one. The TV app has the same list. */
const FILES = import.meta.glob<string>("../art/*.webp", { eager: true, query: "?url", import: "default" });
const ART = { summit: "4 26 30", harbor: "9 14 42", city: "28 11 42", dunes: "44 28 20", ferry: "5 20 28", orchard: "46 26 6" };
const PAGES: Record<string, keyof typeof ART> = { Home: "summit", Movies: "harbor", Series: "city", Search: "dunes", Sources: "ferry", Settings: "ferry", Install: "harbor" };
const OTHERS = ["harbor", "city", "dunes", "ferry", "orchard"] as const;
export function pictureOf(seed: string): { url: string; tint: string } {
  let h = 0;
  for (let i = 0; i < seed.length; i++) h = (Math.imul(h, 31) + seed.charCodeAt(i)) | 0;
  const name = PAGES[seed] ?? OTHERS[(Math.imul(h, 31) >>> 4) % OTHERS.length]!;
  return { url: FILES[`../art/${name}.webp`]!, tint: `rgb(${ART[name]})` };
}

const tints = new Map<string, string>();
/** A dark shade of the picture's own colour, for the text side of the page. Undefined when the server does not let pages read its pictures. */
export async function tintOf(url: string): Promise<string | undefined> {
  if (tints.has(url)) return tints.get(url);
  try {
    const image = new Image();
    image.crossOrigin = "anonymous";
    image.src = url;
    await image.decode();
    const w = 32, h = 18, c = Object.assign(document.createElement("canvas"), { width: w, height: h }).getContext("2d", { willReadFrequently: true })!;
    c.drawImage(image, 0, 0, w, h);
    const { data } = c.getImageData(0, 0, w, h), sum = [0, 0, 0];
    let all = 0.01;
    for (let i = 0; i < data.length; i += 4) {
      const [r, g, b] = [data[i]!, data[i + 1]!, data[i + 2]!], n = i / 4, x = n % w, y = Math.floor(n / w), max = Math.max(r, g, b), min = Math.min(r, g, b);
      // Left and bottom count more: that is where the text sits.
      const weight = (0.15 + (max ? (max - min) / max : 0)) * (1 - x / (w * 1.3)) * (0.4 + y / h);
      sum[0]! += r * weight; sum[1]! += g * weight; sum[2]! += b * weight; all += weight;
    }
    const rgb = sum.map((v) => v / all), scale = 34 / Math.max(34, rgb[0]! * 0.3 + rgb[1]! * 0.59 + rgb[2]! * 0.11);
    const tint = `rgb(${rgb.map((v) => Math.round(v * scale)).join(" ")})`;
    tints.set(url, tint);
    return tint;
  } catch { return undefined; }
}
