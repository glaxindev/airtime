import { inject, pageview } from "@vercel/analytics";
import { injectSpeedInsights } from "@vercel/speed-insights";
import { route } from "./app/state";

/** Everything after the site's own address and the name of the page is dropped, because it tells which source and title is open. */
export const clean = <T extends { url: string }>(event: T): T => { const { origin, pathname } = new URL(event.url); return { ...event, url: origin + pathname }; };

/** Counts visits to pages by name, and measures speed. Only in copies built by Vercel. See PRIVACY.md. */
export function start() {
  inject({ mode: "production", disableAutoTrack: true, beforeSend: clean });
  injectSpeedInsights({ beforeSend: clean });
  let last = "";
  const count = () => { const { page } = route.value; if (page === last) return; last = page; pageview({ route: `/${page}`, path: `/${page}` }); };
  count();
  route.watch(count);
}
