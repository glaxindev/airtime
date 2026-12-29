import { expect, test, type Page } from "@playwright/test";

const server = "http://localhost:8090";
const stats = async () => (await fetch(`${server}/stats`)).json() as Promise<{ open: number; mostAtOnce: number; total: number; log: string[] }>;
const focused = (page: Page) => page.evaluate(() => document.activeElement?.getAttribute("aria-label") ?? document.activeElement?.textContent ?? "");
const plays = (page: Page) => expect.poll(async () => {
  const at = () => page.locator("video").evaluate((v: HTMLVideoElement) => (v.videoWidth ? v.currentTime : -1), undefined, { timeout: 2000 }).catch(() => -1);
  const before = await at();
  await page.waitForTimeout(600);
  return before >= 0 && (await at()) > before + 0.25;
}, { timeout: 15_000 }).toBe(true);
/** How often the video started from nothing. */
const loads = (page: Page) => page.evaluate(() => (window as unknown as { loads: number }).loads);
const errors: string[] = [];

/** Adds a source by keyboard and opens it. */
async function open(page: Page, user = "demo") {
  await page.goto("/#/add");
  await page.getByLabel("Server address").fill(server);
  await page.keyboard.press("Tab"); await page.keyboard.type(user);
  await page.keyboard.press("Tab"); await page.keyboard.type("demo");
  await page.getByLabel(/^Name/).fill("Harbor TV");
  await page.keyboard.press("Enter");
  await expect(page.getByRole("heading", { name: "Harbor TV is ready" })).toBeVisible();
  await page.keyboard.press("Enter");
  await expect(page.getByRole("button", { name: "Play", exact: true })).toBeVisible({ timeout: 15_000 });
}
const live = async (page: Page) => { await page.getByRole("link", { name: "Live" }).click(); await expect(page.getByRole("button", { name: /^HO|Harbor One/ }).first()).toBeVisible(); };
const video = (page: Page) => page.locator("video").evaluate((v: HTMLVideoElement) => ({ muted: v.muted, full: !!v.closest(".player") }));

test.beforeEach(async ({ page }) => {
  await expect.poll(async () => (await stats()).open).toBe(0);
  await fetch(`${server}/control?reset=1&fail=0`);
  await page.addInitScript(() => localStorage.setItem("airtime.freeAdded", "true"));
  await page.addInitScript(() => { const w = window as unknown as { loads: number }; w.loads = 0; window.addEventListener("loadstart", () => { w.loads++; }, true); });
  errors.length = 0;
  page.on("pageerror", (e) => errors.push(e.message));
});
test.afterEach(() => { expect(errors).toEqual([]); });

test("the free channels card is there at first, and stays away once removed", async ({ page }) => {
  await page.route("https://raw.githubusercontent.com/**", (r) => r.fulfill({ body: "#EXTM3U\n#EXTINF:-1,Quay\nhttps://a.example/1.m3u8\n", headers: { "access-control-allow-origin": "*" } }));
  await page.addInitScript(() => { if (!sessionStorage.seen) { sessionStorage.seen = "1"; localStorage.removeItem("airtime.freeAdded"); } });
  await page.goto("/");
  await expect(page.getByRole("heading", { name: "Free channels" })).toBeVisible();
  await expect(page.getByText("Free-TV project")).toBeVisible();
  await page.getByRole("button", { name: "Options for Free channels" }).click();
  await page.getByRole("menuitem", { name: "Remove" }).click();
  await expect(page.getByRole("button", { name: "Keep it" })).toBeFocused();
  await page.getByRole("button", { name: "Remove", exact: true }).click();
  await expect(page.getByRole("heading", { name: "Free channels" })).toBeHidden();
  await page.evaluate(() => localStorage.setItem("airtime.freeAdded", "true"));
  await page.reload();
  await expect(page.getByRole("link", { name: /Add source/ })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Free channels" })).toBeHidden();
});

test("a pasted playlist link becomes a login, and a wrong password is explained", async ({ page }) => {
  await page.goto("/#/add");
  await page.getByRole("tab", { name: "Playlist link" }).click();
  await page.getByLabel("Playlist link").last().fill(`${server}/get.php?username=demo&password=nope&type=m3u_plus`);
  await expect(page.getByLabel("Username")).toHaveValue("demo");
  await expect(page.getByText(/filled in as one/)).toBeVisible();
  await expect(page.getByText(/not a secure vault/)).toBeVisible();
  await page.getByRole("button", { name: "Add source", exact: true }).click();
  await expect(page.getByText("The username or password is not right.")).toBeVisible();
  expect(page.url()).not.toContain("nope");
  expect(await page.evaluate(() => JSON.stringify(localStorage))).not.toContain("nope");
});

test("a playlist file is read, and an empty one is not kept", async ({ page }) => {
  await page.goto("/#/add");
  await page.getByRole("tab", { name: "Playlist file" }).click();
  const file = page.locator("input[type=file]");
  await file.setInputFiles({ name: "none.m3u", mimeType: "audio/x-mpegurl", buffer: Buffer.from("#EXTM3U\n") });
  await expect(page.getByText("The list has no channels in it.")).toBeVisible();
  await file.setInputFiles({ name: "mine.m3u", mimeType: "audio/x-mpegurl", buffer: Buffer.from(`#EXTM3U\n#EXTINF:-1,Quay\n${server}/live/northlight/index.m3u8\n`) });
  await expect(page.getByRole("heading", { name: "mine is ready" })).toBeVisible();
  await page.goto("/#/");
  await expect(page.getByRole("heading", { level: 2 })).toHaveCount(1);
});

test("the preview grows into the player and back on one connection", async ({ page }) => {
  await open(page);
  await live(page);
  await plays(page);
  expect(await video(page)).toEqual({ muted: true, full: false });
  await page.getByRole("button", { name: "Watch", exact: true }).click();
  await plays(page);
  expect(await video(page)).toEqual({ muted: false, full: true });
  await page.keyboard.press("Escape");
  await plays(page);
  expect(await video(page)).toEqual({ muted: true, full: false });
  expect(await focused(page)).toBe("Watch");
  expect(await loads(page)).toBe(1);

  // Another channel, by keyboard: the preview follows after a rest, then Enter opens it.
  await page.getByRole("list").getByRole("button", { name: /Harbor One/ }).first().focus();
  await page.keyboard.press("ArrowDown"); await page.keyboard.press("ArrowDown");
  await expect.poll(() => focused(page)).toContain("Northlight");
  await page.keyboard.press("Enter");
  await plays(page);
  await expect(page).toHaveURL(/#\/watch\/\d+$/);
  await page.keyboard.press("ArrowUp"); // The next channel
  await expect(page.getByRole("region", { name: "Copper Kids" })).toBeVisible();
  await plays(page);
  await page.keyboard.press("ArrowLeft");
  await expect(page.getByRole("group", { name: "Channels" })).toBeVisible();
  await expect.poll(() => focused(page)).toContain("Copper Kids");
  await page.keyboard.press("Escape");
  await expect(page.getByRole("group", { name: "Channels" })).toBeHidden();
  await page.goBack();
  await expect(page.getByRole("searchbox")).toBeVisible();
  await page.getByRole("link", { name: "Home" }).click();
  await expect(page.locator("video")).toHaveCount(0);
});

test("raw streams: never two connections, also on fast channel changes", async ({ page }) => {
  test.setTimeout(60_000);
  await page.route(/\/live\/.*\.m3u8/, (r) => r.abort());
  await open(page);
  await live(page);
  // This channel has Dolby sound, which Chrome does not decode.
  await page.getByRole("button", { name: "Watch", exact: true }).click();
  await expect(page.getByRole("heading", { name: "Your browser cannot play this format" })).toBeVisible({ timeout: 15_000 });
  await page.keyboard.press("Escape");
  const before = (await stats()).total;
  await page.getByRole("list").getByRole("button", { name: /Lantern/ }).first().click();
  await plays(page);
  await page.getByRole("button", { name: "Watch", exact: true }).click();
  await plays(page);
  await page.keyboard.press("Escape");
  await plays(page);
  await page.getByRole("button", { name: "Watch", exact: true }).click();
  await plays(page);
  expect((await stats()).total).toBe(before + 1);
  for (let i = 0; i < 6; i++) { await page.keyboard.press("ArrowUp"); await page.waitForTimeout(i % 2 ? 120 : 420); }
  await plays(page);
  await page.goBack();
  await page.getByRole("link", { name: "Home" }).click();
  await expect.poll(async () => (await stats()).open).toBe(0);
  const seen = await stats();
  expect(seen.mostAtOnce, seen.log.join(", ")).toBe(1);
});

test("arrow keys reach everything on Home", async ({ page }) => {
  await open(page);
  await expect(page.getByRole("region", { name: "Recently added" })).toBeVisible({ timeout: 15_000 });
  await page.getByRole("button", { name: "Play", exact: true }).focus();
  await page.keyboard.press("ArrowRight"); expect(await focused(page)).toBe("Favourite");
  await page.keyboard.press("ArrowDown"); await page.keyboard.press("ArrowDown");
  await expect.poll(() => page.evaluate(() => document.activeElement?.closest("section")?.getAttribute("aria-label"))).toBe("Recently added");
  for (let i = 0; i < 4; i++) await page.keyboard.press("ArrowUp");
  expect(await page.evaluate(() => !!document.activeElement?.closest("header"))).toBe(true);
});

test("favourites, resume and search", async ({ page }) => {
  await open(page);
  await live(page);
  await page.getByRole("button", { name: "Add to favourites, Lantern" }).first().click({ force: true });
  await page.getByRole("button", { name: /^Favourites/ }).click();
  await expect(page.getByRole("list").getByRole("button", { name: /Lantern/ }).first()).toBeVisible();
  await page.getByRole("searchbox").fill("tid");
  await expect(page.getByRole("list").getByRole("button", { name: /Tidal/ }).first()).toBeVisible();
  await page.getByRole("searchbox").fill("zzzz");
  await expect(page.getByText("Nothing found for “zzzz”")).toBeVisible();
  await page.getByRole("link", { name: "Home" }).click();
  await expect(page.getByRole("region", { name: "Favourite channels" })).toBeVisible();
  await page.getByRole("button", { name: "Salt Harbor" }).last().click();
  await plays(page);
  await page.getByRole("slider", { name: "Position" }).press("ArrowRight");
  await page.waitForTimeout(2500);
  await page.keyboard.press("Escape");
  await expect(page.getByRole("region", { name: "Continue watching" })).toBeVisible();
  await page.getByRole("region", { name: "Continue watching" }).getByRole("button", { name: "Salt Harbor" }).click();
  await plays(page);
  expect(await page.locator("video").evaluate((v: HTMLVideoElement) => v.currentTime)).toBeGreaterThan(2);
});

test("says when another device is using the account", async ({ page }) => {
  await open(page, "full");
  await live(page);
  await page.getByRole("button", { name: "Watch", exact: true }).click();
  await expect(page.getByRole("heading", { name: "Another device is likely using your account" })).toBeVisible({ timeout: 25_000 });
  await expect(page.getByRole("button", { name: "Try again" })).toBeVisible();
});

test("light theme and a small phone", async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 });
  await open(page);
  await page.getByRole("button", { name: "Use the light theme" }).click();
  await page.reload();
  await expect(page.locator("html")).toHaveAttribute("data-theme", "light");
  await live(page);
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
  await page.getByRole("list").getByRole("button", { name: /Harbor One/ }).first().click();
  await plays(page);
  expect(await video(page)).toEqual({ muted: false, full: true });
});

test("an open menu keeps the keys, and no internet is said at once", async ({ page, context }) => {
  await open(page);
  await live(page);
  await page.getByRole("button", { name: "Watch", exact: true }).click();
  await plays(page);
  await page.getByRole("button", { name: "More options" }).click();
  await page.getByRole("menuitem", { name: "Fill the screen" }).click();
  await expect(page.locator("video")).toHaveCSS("object-fit", "cover");
  await page.getByRole("button", { name: "More options" }).click();
  await expect(page.getByRole("menu")).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(page.getByRole("menu")).toBeHidden();
  await expect(page.locator(".player")).toBeVisible();
  await context.setOffline(true);
  await page.keyboard.press("PageUp");
  await expect(page.getByRole("heading", { name: "This device is not connected to the internet" })).toBeVisible({ timeout: 3000 });
  await context.setOffline(false);
  await plays(page);
});
