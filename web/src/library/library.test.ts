import "fake-indexeddb/auto";
import { createServer, type Server } from "node:http";
import { gzipSync } from "node:zlib";
import { afterAll, afterEach, beforeAll, beforeEach, expect, test, vi } from "vitest";
// @ts-expect-error The mock provider is plain JavaScript.
import { handleXtream } from "../../../shared/test-streams/xtream.mjs";
import { SourceError } from "../core/models";
import { AirtimeDb } from "./db";
import { Http } from "./http";
import { Library, type Page } from "./library";

let http: Server, server = "", n = 0;
let lib: Library;

beforeAll(async () => {
  http = createServer((req, res) => {
    const url = new URL(req.url!, "http://x");
    if (url.pathname === "/list.gz") return void res.end(gzipSync("#EXTM3U\n#EXTINF:-1,Zipped\nhttp://a.example/1.m3u8\n"));
    if (url.pathname === "/cut") { res.write("#EXTM3U\n#EXTINF:-1,Half\nhttp://a.example/1.m3u8\n"); return void setTimeout(() => res.destroy(), 20); }
    handleXtream(req, res, url);
  });
  await new Promise<void>((go) => http.listen(0, "127.0.0.1", go));
  server = `http://127.0.0.1:${(http.address() as { port: number }).port}`;
});
afterAll(() => { http.close(); });
beforeEach(() => { lib = new Library(new AirtimeDb(`test${n++}`), new Http([20, 1000])); });

afterEach(() => { vi.unstubAllGlobals(); });

const cards = (p: Page, kind: string) => p.rows.find((r) => r.kind === kind)?.cards ?? [];
const source = (user: string, password = "demo") => lib.addXtream(user, server, { username: user, password });
const problem = async (p: Promise<unknown>) => { try { await p; } catch (e) { if (e instanceof SourceError) return e.problem; throw e; } throw new Error("No problem reported"); };

test("imports all three kinds and hides adult categories", async () => {
  const id = await source("small");
  expect([(await lib.refresh(id, "live")).items, (await lib.refresh(id, "movie")).items, (await lib.refresh(id, "series")).items]).toEqual([300, 150, 50]);
  const categories = await lib.categories(id, "live");
  expect(categories).toHaveLength(10);
  expect((await lib.inCategory(id, "live", categories[0]!.id, 10))[0]!.name).toBe("Harbor One 1 4K");
  await lib.db.categoryChoices.bulkPut([{ sourceId: id, type: "live", categoryId: "900", hidden: false }, { sourceId: id, type: "live", categoryId: "3", pinned: true }]);
  const changed = await lib.categories(id, "live");
  expect([changed[0]!.id, changed.some((c) => c.adult)]).toEqual(["3", true]);
  expect((await lib.search(id, "HARBOR")).every((r) => r.cleanName.includes("harbor"))).toBe(true);
  expect(await lib.search(id, "***")).toEqual([]);
  expect((await lib.episodes(id, "900002")).length).toBe(12);
  expect((await lib.nowAndNext(id, "10001"))[0]!.title).toMatch(/Café|Harbor|Bridge|News/);
});

test("says what is wrong", async () => {
  expect(await problem(source("small", "wrong"))).toBe("WrongLogin");
  expect(await problem(source("expired"))).toBe("Expired");
  expect(await problem(source("banned"))).toBe("Banned");
  expect(await problem(source("disabled"))).toBe("Disabled");
  expect(await problem(source("forbidden"))).toBe("Refused");
  expect(await problem(source("broken"))).toBe("NotThisKind");
  expect(await problem(lib.addXtream("x", "http://127.0.0.1:1", { username: "a", password: "b" }))).toBe("BlockedOrUnreachable");
});

test("survives difficult servers", async () => {
  const messy = await source("messy");
  expect([(await lib.refresh(messy, "live")).items, (await lib.refresh(messy, "movie")).items, (await lib.refresh(messy, "series")).items]).toEqual([6, 1, 0]);
  for (const user of ["nofull", "redirect", "strict"]) expect((await lib.refresh(await source(user), "live")).items, user).toBe(300);
  const special = await source("ana+test@exämple", "p&ss/wörd?#%");
  expect((await lib.refresh(special, "live")).items).toBe(300);
  const play = await lib.playable(special, (await lib.inCategory(special, "live", "1", 1))[0]!, "ts");
  expect(play.urls.map((u) => u.split(".").pop())).toEqual(["ts", "m3u8"]);
});

test("a failed refresh keeps the old library", async () => {
  const id = await source("small");
  await lib.refresh(id, "live");
  const before = await lib.db.libraries.toArray();
  expect(await problem(lib.importer.m3u(id, undefined, (read) => new Http().get(`${server}/cut`, read)))).toBe("Unreachable");
  expect(await lib.db.libraries.toArray()).toEqual(before);
  expect(await lib.db.items.count()).toBe(300);
  await lib.refresh(id, "live");
  expect([await lib.db.libraries.count(), await lib.db.items.count(), await lib.db.names.count() > 0]).toEqual([1, 300, true]);
  expect((await lib.find(id, "live", { id: "999", cleanName: "harbor one 1" }))?.id).toBe("10001");
  expect(await lib.find(id, "live", { id: "999", cleanName: "gone" })).toBeUndefined();
  await lib.remove(id);
  expect([await lib.db.items.count(), await lib.db.categories.count(), await lib.db.names.count(), await lib.db.sources.count()]).toEqual([0, 0, 0, 0]);
});

test("a playlist hides its login, and may be zipped", async () => {
  const id = await lib.addPlaylist("List", `${server}/get.php?username=small&password=demo&type=m3u_plus`);
  await lib.refresh(id, "live");
  const item = (await lib.find(id, "live", { id: "10001", cleanName: "" }))!;
  expect(item.url).toContain("/live/{user}/{pass}/10001.ts");
  expect((await lib.playable(id, item)).urls).toEqual([`${server}/live/small/demo/10001.ts`]);
  const zip = await lib.addPlaylist("Zip", `${server}/list.gz`);
  expect((await lib.refresh(zip, "live")).items).toBe(1);
});

test("everything in Free channels is live", async () => {
  const id = await lib.addPlaylist("Mixed", `${server}/get.php?username=small&password=demo&type=m3u_plus`);
  const list = async (read: (t: string) => void | Promise<void>) => void (await read("#EXTM3U\n#EXTINF:-1,Quay\nhttps://a.example/loop.mp4\n"));
  expect((await lib.importer.m3u(id, undefined, list)).movie.items).toBe(1);
  const counts = await lib.importer.m3u(id, undefined, list, undefined, true);
  expect([counts.live.items, counts.movie.items]).toEqual([1, 0]);
});

test("never more than two requests at once", async () => {
  let open = 0, most = 0;
  const s = createServer((_, res) => { most = Math.max(most, ++open); setTimeout(() => { open--; res.end("{}"); }, 30); });
  await new Promise<void>((go) => s.listen(0, "127.0.0.1", go));
  const h = new Http();
  await Promise.all(Array.from({ length: 7 }, () => h.json(`http://127.0.0.1:${(s.address() as { port: number }).port}/`)));
  s.close();
  expect(most).toBe(2);
});

test("a secure page tries HTTPS, and never plain HTTP", async () => {
  const asked: string[] = [];
  vi.stubGlobal("location", { protocol: "https:" });
  vi.stubGlobal("fetch", (url: string) => {
    asked.push(new URL(url).origin);
    return url.startsWith("https://good.example/") ? Promise.resolve(new Response('{"user_info":{"auth":1,"status":"Active"},"server_info":{}}')) : Promise.reject(new TypeError("Failed to fetch"));
  });
  const login = { username: "a", password: "b" };
  await lib.addXtream("Good", "http://good.example:8080", login);
  expect((await lib.sources())[0]!.address).toBe("https://good.example");
  expect(await problem(lib.addXtream("Bad", "http://bad.example:8080", login))).toBe("NotEncrypted");
  expect(await problem(new Http().json("http://bad.example/"))).toBe("NotEncrypted");
  expect(asked).toEqual(["https://good.example:8080", "https://good.example", "https://bad.example:8080", "https://bad.example"]);
});

test("lists, favourites and Home follow what the user does", async () => {
  const id = await source("demo");
  for (const type of ["live", "movie", "series"] as const) await lib.refresh(id, type);
  const all = await lib.rows(id, "live", "all", 0, 5), [first, second] = all.rows;
  expect([all.rows.length, all.total === (await lib.shelves(id)).live!.items]).toEqual([5, true]);
  const news = (await lib.categories(id, "live"))[0]!;
  const inNews = await lib.rows(id, "live", `c:${news.id}`, 0, 1000);
  expect(inNews.rows.every((r) => r.categoryId === news.id) && inNews.rows.length === inNews.total).toBe(true);
  expect(await lib.placeOf(id, "live", "all", second!.id)).toBe(1);

  await lib.setFavourite(id, second!, true);
  await lib.setFavourite(id, second!, true);
  await lib.setFavourite(id, first!, true);
  expect((await lib.favourites(id, "live")).map((f) => f.id)).toEqual([second!.id, first!.id]);
  let home = await lib.home(id);
  expect(cards(home, "favourites")).toHaveLength(2);
  expect(cards(home, "onNow").some((c) => c.item.id === first!.id)).toBe(false);
  expect(cards(home, "added").every((c, i, l) => !i || l[i - 1]!.item.added! >= c.item.added!)).toBe(true);
  expect(home.hero?.name).toBe("Northlight"); // The first film opens the Movies page, so Home shows the next one.
  expect((await lib.titles(id, "movie")).hero?.name).toBe("Salt Harbor");
  await lib.setFavourite(id, first!, false);
  expect(await lib.favouriteKeys(id)).toHaveLength(1);

  // A favourite that left the source stays, marked as missing.
  await lib.db.favourites.put({ sourceId: id, type: "live", providerId: "gone", name: "Old One", cleanName: "old one", position: 9, added: 1 });
  expect((await lib.favourites(id, "live")).at(-1)).toMatchObject({ name: "Old One", missing: true });

  await lib.addRecent(id, first!);
  expect((await lib.rows(id, "live", "recent", 0, 9)).rows.map((r) => r.id)).toEqual([first!.id]);

  const film = cards(home, "added").find((c) => c.item.type === "movie")!.item, show = cards(home, "added").find((c) => c.item.type === "series")!.item;
  await lib.saveProgress(id, film, "", 50, 100);
  expect(await lib.start(id, film)).toEqual({ seconds: 50 });
  const episodes = await lib.episodes(id, show.id);
  await lib.saveProgress(id, show, episodes[0]!.id, 97, 100);
  expect(await lib.start(id, show)).toMatchObject({ episode: { id: episodes[1]!.id }, seconds: 0 });
  home = await lib.home(id);
  expect(cards(home, "started").map((c) => [c.item.id, c.part])).toEqual([[film.id, 0.5]]);
  await lib.saveProgress(id, film, "", 96, 100);
  expect(cards(await lib.home(id), "started")).toEqual([]);
  expect((await lib.details(id, film))?.plot).toBeTruthy();
});

test("keeps a playlist file to read it again, and never hands out logins", async () => {
  const id = await lib.addFile("File", new Blob(["#EXTM3U\n#EXTINF:-1,Here\nhttp://a.example/1.m3u8\n"]));
  expect((await lib.refresh(id, "live")).items).toBe(1);
  expect((await lib.refresh(id, "live")).items).toBe(1);
  await source("full");
  const shown = await lib.sources();
  expect(JSON.stringify(shown)).not.toMatch(/"(password|username|link|file)"/);
  expect(await lib.checkAccount(shown.find((s) => s.name === "full")!.id)).toEqual({ expired: false, limitReached: true });
});
