import { kindOf, type Media } from "./player/engine";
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

export function mediaOf(s: Stream): Media {
  const url = s.clip ? `${testServer}/clips/${s.clip}` : (s.url ?? "").replace("{server}", testServer);
  return { links: [{ url, kind: kindOf(url) }], live: s.live };
}
