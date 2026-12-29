const COUNTRY = /^\s*(?:\|[A-Z]{2,3}\||[A-Z]{2,3}\s*[:|])\s*/;
const QUALITY = new Set("sd hd fhd uhd 4k 8k hevc h264 h265 x264 x265 576p 720p 1080p 1080i 2160p 50fps 60fps raw vip backup".split(" "));

/** The name without quality, country and accents. Used for search and to find a favourite again after its id changes. */
export function cleanName(name: string): string {
  const plain = name.replace(COUNTRY, "").normalize("NFKD").replace(/\p{M}+/gu, "").toLowerCase().replaceAll("+", " plus ");
  return plain.split(/[^\p{L}\p{N}]+/u).filter((w) => w && !QUALITY.has(w)).join(" ") || name.trim().toLowerCase();
}

const ADULT = /(?:^|[^\p{L}\p{N}])(?:xxx|adults?(?!\s*swim)|18\s?\+|\+\s?18|porn\p{L}*|erotic\p{L}*|nsfw)(?=$|[^\p{L}\p{N}])/iu;
export const isAdult = (name: string) => ADULT.test(name);

/** Some servers send programme titles as Base64, others as plain text, and none say which. */
export function decodeTitle(text: string): string {
  if (!text || text.length % 4 || !/^[A-Za-z0-9+/]+={0,2}$/.test(text)) return text;
  try {
    const decoded = new TextDecoder("utf-8", { fatal: true }).decode(Uint8Array.from(atob(text), (c) => c.charCodeAt(0)));
    return /[\0-\x08\x0b\x0c\x0e-\x1f\x7f-\x9f]/.test(decoded) ? text : decoded;
  } catch {
    return text;
  }
}

/** Artwork may only come from the web. */
export const webLink = (url?: string) => (url && url.length < 2048 && /^https?:\/\//i.test(url) ? url : undefined);
export const tidy = (name: string) => name.replace(/[\s\p{Cc}]+/gu, " ").trim().slice(0, 300);
