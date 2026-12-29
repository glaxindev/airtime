// Keeps the app's own files, and nothing else. Lists, artwork and streams come from other addresses and are never touched.
const KEEP = "airtime-1";
self.addEventListener("install", (e) => { self.skipWaiting(); e.waitUntil(caches.open(KEEP).then((c) => c.add("/"))); });
self.addEventListener("activate", (e) => e.waitUntil(caches.keys().then((all) => Promise.all(all.filter((k) => k !== KEEP).map((k) => caches.delete(k)))).then(() => self.clients.claim())));
self.addEventListener("fetch", (e) => {
  const { request } = e, url = new URL(request.url);
  if (request.method !== "GET" || url.origin !== location.origin || url.pathname.startsWith("/airtime-tv")) return;
  // The page itself is always asked for first, so a new version arrives at once.
  if (request.mode === "navigate") return e.respondWith(fetch(request).then((r) => { if (r.ok) { const copy = r.clone(); e.waitUntil(caches.open(KEEP).then((c) => c.put("/", copy))); } return r; }).catch(() => caches.match("/")));
  // These files have a new name whenever they change.
  if (url.pathname.startsWith("/assets/")) e.respondWith(caches.match(request).then((hit) => hit ?? fetch(request).then((r) => { if (r.ok) { const copy = r.clone(); e.waitUntil(caches.open(KEEP).then((c) => c.put(request, copy)).then(tidy)); } return r; })));
});
/** Files of old versions are dropped once there are many. */
async function tidy() { const c = await caches.open(KEEP), all = await c.keys(); if (all.length > 80) await Promise.all(all.slice(1, all.length - 60).map((k) => c.delete(k))); }
