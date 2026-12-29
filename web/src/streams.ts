import data from "../../shared/test-streams/bundle/streams.json";

export interface Stream {
  id: string;
  name: string;
  group: string;
  live: boolean;
  type: string;
  url?: string;
  clip?: string;
  video: string;
  audio: string;
  web: string;
}

export const streams: Stream[] = data.streams;
export const testServer = new URLSearchParams(location.search).get("server") ?? `http://${location.hostname}:8090`;

/** Which player opens it. "native" means the browser's own. */
export function sourceOf(s: Stream): { url: string; kind: "hls" | "ts" | "native" } {
  const url = s.clip ? `${testServer}/clips/${s.clip}` : (s.url ?? "").replace("{server}", testServer);
  const path = new URL(url).pathname;
  return { url, kind: path.endsWith(".m3u8") ? "hls" : path.endsWith(".ts") ? "ts" : "native" };
}
