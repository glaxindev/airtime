/** Asks this browser what it can decode. Used before playing, so nothing is promised that will not work. */
const canStream = (type: string) => typeof MediaSource !== "undefined" && MediaSource.isTypeSupported(type);
const canPlay = (type: string) => document.createElement("video").canPlayType(type) !== "";

const mp4 = (kind: string, codec: string) => `${kind}/mp4; codecs="${codec}"`;

const checks: Record<string, () => boolean> = {
  "H.264": () => canStream(mp4("video", "avc1.640028")) || canPlay(mp4("video", "avc1.640028")),
  HEVC: () => canStream(mp4("video", "hvc1.1.6.L120.B0")) || canPlay(mp4("video", "hvc1.1.6.L120.B0")),
  AV1: () => canStream(mp4("video", "av01.0.08M.08")) || canPlay(mp4("video", "av01.0.08M.08")),
  VP9: () => canStream('video/webm; codecs="vp9"') || canPlay('video/webm; codecs="vp9"'),
  "MPEG-2": () => false,
  AAC: () => canStream(mp4("audio", "mp4a.40.2")) || canPlay(mp4("audio", "mp4a.40.2")),
  MP3: () => canStream("audio/mpeg") || canPlay("audio/mpeg"),
  "AC-3": () => canStream(mp4("audio", "ac-3")) || canPlay(mp4("audio", "ac-3")),
  "E-AC-3": () => canStream(mp4("audio", "ec-3")) || canPlay(mp4("audio", "ec-3")),
  Opus: () => canStream('audio/webm; codecs="opus"') || canPlay('audio/webm; codecs="opus"'),
  MP2: () => false,
  DTS: () => false,
  TrueHD: () => false,
};

export const formats = Object.keys(checks);
export const supports = (format: string) => checks[format]?.() ?? true;

/** The first format in a description such as "AC-3 5.1" that this browser cannot decode. */
export function missingFormat(...descriptions: string[]): string | undefined {
  for (const text of descriptions) {
    if (text.includes(" or ")) continue; // The stream offers a choice.
    const name = [...formats].sort((a, b) => b.length - a.length).find((f) => text.startsWith(f));
    if (name && !supports(name)) return name;
  }
  return undefined;
}

export function environment(): [string, string][] {
  const ua = navigator.userAgent;
  const browser = /(Edg|Firefox|Chrome|Version)\/([\d.]+)/.exec(ua);
  return [
    ["Browser", browser ? `${{ Edg: "Edge", Version: "Safari" }[browser[1]!] ?? browser[1]} ${browser[2]}` : ua],
    ["Screen", `${screen.width}x${screen.height} at ${devicePixelRatio}x`],
    ["MPEG-TS and HLS", typeof MediaSource !== "undefined" ? "Media Source available" : "ManagedMediaSource" in window ? "Managed Media Source only" : "Not available"],
    ["Built-in HLS", canPlay("application/vnd.apple.mpegurl") ? "Yes" : "No"],
    ["Picture-in-picture", document.pictureInPictureEnabled ? "Yes" : "No"],
    ["Secure page", isSecureContext ? "Yes" : "No"],
  ];
}
