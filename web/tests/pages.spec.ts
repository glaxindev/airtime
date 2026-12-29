import { expect, test } from "@playwright/test";
import { server, focused, open, live, still, STILL, prepare } from "./helpers";

prepare();

test("the free channels card is there at first, and stays away once removed", async ({ page }) => {
  await page.route("https://raw.githubusercontent.com/**", (r) => r.fulfill({ body: "#EXTM3U\n#EXTINF:-1,Quay\nhttps://a.example/1.m3u8\n", headers: { "access-control-allow-origin": "*" } }));
  await page.addInitScript(() => { if (!sessionStorage.seen) { sessionStorage.seen = "1"; localStorage.removeItem("airtime.freeAdded"); } });
  await page.goto("/");
  await expect(page.getByRole("heading", { name: "Free channels" })).toBeVisible();
  await page.getByRole("button", { name: "Options for Free channels" }).click();
  await page.getByRole("menuitem", { name: "Remove" }).click();
  await expect(page.getByRole("button", { name: "Keep it" })).toBeFocused();
  await page.getByRole("button", { name: "Remove", exact: true }).click();
  await expect(page.getByRole("heading", { name: "Free channels" })).toBeHidden();
  await page.evaluate(() => localStorage.setItem("airtime.freeAdded", "true"));
  await page.reload();
  await expect(page.getByRole("link", { name: /Xtream login/ })).toBeVisible();
  await expect(page.getByRole("button", { name: /Free channels/ })).toBeVisible(); // Can be added again
  await expect(page.getByRole("heading", { name: "Free channels" })).toBeHidden();
});

test("a pasted playlist link becomes a login, and a wrong password is explained", async ({ page }) => {
  await page.goto("/#/");
  await page.getByRole("link", { name: /M3U link/ }).click();
  await expect(page.getByRole("tab", { name: "M3U link" })).toHaveAttribute("aria-selected", "true");
  await page.getByLabel("Playlist link").last().fill(`${server}/get.php?username=demo&password=nope&type=m3u_plus`);
  await expect(page.getByLabel("Username")).toHaveValue("demo");
  await expect(page.getByText(/filled in as one/)).toBeVisible();
  await expect(page.getByText(/kept in this browser/)).toBeVisible();
  await page.getByRole("button", { name: "Add source", exact: true }).click();
  await expect(page.getByText("The username or password is not right.")).toBeVisible();
  expect(page.url()).not.toContain("nope");
  expect(await page.evaluate(() => JSON.stringify(localStorage))).not.toContain("nope");
});

test("a playlist file is read, and an empty one is not kept", async ({ page }) => {
  await page.goto("/#/add");
  await page.getByRole("tab", { name: "M3U file" }).click();
  const file = page.locator("input[type=file]");
  await file.setInputFiles({ name: "none.m3u", mimeType: "audio/x-mpegurl", buffer: Buffer.from("#EXTM3U\n") });
  await expect(page.getByText("The list has no channels in it.")).toBeVisible();
  await file.setInputFiles({ name: "mine.m3u", mimeType: "audio/x-mpegurl", buffer: Buffer.from(`#EXTM3U\n#EXTINF:-1,Quay\n${server}/live/northlight/index.m3u8\n`) });
  await expect(page.getByRole("heading", { name: "mine is ready" })).toBeVisible();
  await page.goto("/#/");
  await expect(page.locator(".source")).toHaveCount(1);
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

test("only the content scrolls, also with the Right key", async ({ page }) => {
  await open(page);
  await expect(page.getByRole("region", { name: "Recently added" })).toBeVisible({ timeout: 15_000 });
  await page.getByRole("region", { name: "On now" }).getByRole("button").first().focus();
  for (let i = 0; i < 25; i++) await page.keyboard.press("ArrowRight");
  await expect.poll(() => page.evaluate(() => document.activeElement!.closest("[data-track]")!.scrollLeft)).toBeGreaterThan(0);
  expect(await still(page)).toEqual(STILL);
  for (const name of ["Live", "Movies", "Series", "Search", "Settings", "Install App", "Sources"]) {
    await page.locator("header").getByLabel(name, { exact: true }).or(page.locator("header").getByRole("link", { name, exact: true })).first().click();
    await page.waitForTimeout(400);
    expect(await still(page), name).toEqual(STILL);
  }
  await page.waitForTimeout(700);
  // Turned, very small and zoomed in.
  for (const [width, height] of [[740, 360], [320, 568], [640, 360]] as const) {
    await page.setViewportSize({ width, height });
    for (const at of ["/#/", "/#/install", "/#/home/1", "/#/live/1", "/#/movies/1", "/#/settings/1/categories", "/#/add"]) { await page.goto(at); await page.waitForTimeout(150); expect(await still(page), `${at} at ${width}`).toEqual(STILL); }
  }
});

test("each page has its own picture", async ({ page }) => {
  await open(page);
  const picture = () => page.locator(".layer img.sharp").last().getAttribute("src");
  await expect.poll(picture).toContain("summit");
  await page.getByRole("link", { name: "Movies", exact: true }).click();
  await expect.poll(picture).toContain("harbor");
  await page.getByRole("link", { name: "Series", exact: true }).click();
  await expect.poll(picture).toContain("city");
  await page.getByRole("link", { name: "Search", exact: true }).click();
  await expect.poll(picture).toContain("dunes");
});

test("movies by category, details and Back to the same place", async ({ page }) => {
  await open(page);
  await page.getByRole("link", { name: "Movies", exact: true }).click();
  await expect(page.getByRole("heading", { name: "Salt Harbor" })).toBeVisible();
  await page.getByRole("button", { name: "All movies" }).or(page.getByRole("link", { name: "All movies" })).first().click();
  const list = page.locator(".posters");
  await expect(list.getByRole("link").first()).toBeVisible();
  await list.getByRole("link", { name: "Northlight" }).click();
  await expect(page.getByRole("heading", { name: "Northlight" })).toBeVisible();
  await expect(page.locator(".story")).not.toBeEmpty();
  await expect(page.getByText(/^With /)).toBeVisible();
  await page.getByRole("button", { name: "Favourite", exact: true }).click();
  await expect(page.getByRole("button", { name: "In favourites" })).toBeVisible();
  await page.getByRole("button", { name: "Watched", exact: true }).click();
  await expect(page.getByRole("button", { name: "Not watched" })).toBeVisible();
  await page.keyboard.press("Escape");
  await expect.poll(() => focused(page)).toContain("Northlight");
  await page.getByRole("group", { name: "Categories" }).getByRole("button", { name: /^Favourites/ }).click();
  await expect(list.getByRole("link")).toHaveCount(1);
  await page.keyboard.press("Escape");
  await expect(page.getByRole("heading", { name: "Salt Harbor" })).toBeVisible();
});

test("search covers channels, movies and series", async ({ page }) => {
  await open(page);
  await page.getByRole("link", { name: "Search", exact: true }).click();
  await expect(page.getByRole("searchbox")).toBeFocused();
  await page.keyboard.type("harb");
  await expect(page.getByRole("region", { name: "Channels" }).getByRole("button").first()).toBeVisible();
  await page.getByRole("region", { name: "Movies" }).getByRole("link", { name: "Salt Harbor" }).click();
  await expect(page.getByRole("heading", { name: "Salt Harbor" })).toBeVisible();
  await page.goBack();
  await expect(page.getByRole("searchbox")).toHaveValue("harb");
  await page.getByRole("searchbox").fill("zzzz");
  await expect(page.getByText("Nothing found for “zzzz”")).toBeVisible();
});

test("categories and channels can be hidden, pinned and shown again", async ({ page }) => {
  await open(page);
  await live(page);
  const cats = page.getByRole("group", { name: "Categories" }), names = async () => (await cats.locator("[data-k], button").allTextContents()).map((n) => n.replace(/[\d,]+$/, ""));
  await expect(cats.getByRole("button", { name: /Nature/ })).toBeVisible();
  const before = await names(), [first, second] = before.slice(-2) as [string, string];
  await page.getByRole("list").getByRole("button", { name: /Lantern/ }).first().hover();
  await expect(page.getByRole("complementary")).toHaveAccessibleName(/Lantern/);
  await page.getByRole("button", { name: "Hide this channel" }).click();
  await expect(page.getByRole("list").getByRole("button", { name: /^\d*\s*Lantern/ })).toHaveCount(0);
  await cats.getByRole("link", { name: "Manage categories" }).click();
  await page.getByRole("switch", { name: `Show ${first}` }).click();
  await expect(page.getByRole("switch", { name: `Show ${first}` })).not.toBeChecked();
  await page.getByRole("button", { name: `Move to the top, ${second}` }).click();
  await page.getByRole("navigation", { name: "Settings" }).getByRole("link", { name: "Hidden channels" }).click();
  await page.getByRole("button", { name: /Show again, .*Lantern/ }).click();
  await expect(page.getByText("No hidden channels")).toBeVisible();
  await page.goto("/#/live/1");
  await expect(cats.getByText(second)).toBeVisible();
  await expect.poll(names).not.toContain(first);
  const after = await names();
  expect(after.indexOf(second)).toBeLessThan(before.indexOf(second));
});

test("a backup restores everything, only with its passphrase", async ({ page, browser }) => {
  await open(page);
  await page.goto("/#/settings/1/backup");
  await page.getByLabel("Passphrase", { exact: true }).first().fill("river stone 42");
  await page.getByLabel("Passphrase again").fill("river stone 42");
  const saved = page.waitForEvent("download");
  await page.getByRole("button", { name: "Save file" }).or(page.getByRole("button", { name: /^Save/ })).first().click();
  const path = await (await saved).path(), other = await browser.newContext({ baseURL: "http://localhost:4173", viewport: { width: 1280, height: 720 } }), fresh = await other.newPage();
  await fresh.addInitScript(() => localStorage.setItem("airtime.freeAdded", "true"));
  await fresh.goto("/#/settings/0/backup");
  await fresh.locator("input[type=file]").setInputFiles(path);
  await fresh.getByLabel("Passphrase", { exact: true }).fill("wrong one here");
  await fresh.getByRole("button", { name: /^Restore/ }).click();
  await expect(fresh.getByText(/passphrase is not right|passphrase does not/i)).toBeVisible();
  await fresh.getByLabel("Passphrase", { exact: true }).fill("river stone 42");
  await fresh.getByRole("button", { name: /^Restore/ }).click();
  await expect(fresh.getByRole("status").filter({ hasText: "1 source is back." })).toBeVisible();
  await fresh.goto("/#/");
  await fresh.getByRole("link", { name: /Launch, Harbor TV/ }).click();
  await expect(fresh.getByRole("button", { name: "Play", exact: true })).toBeVisible({ timeout: 15_000 });
  await other.close();
});

test("editing a source, and opening the last one by itself", async ({ page }) => {
  await open(page);
  await page.goto("/#/");
  await page.getByRole("switch", { name: /Open my last source/ }).check();
  await page.getByRole("button", { name: "Options for Harbor TV" }).click();
  await page.getByRole("menuitem", { name: "Edit" }).click();
  await expect(page.getByLabel("Username")).toHaveValue("demo");
  await page.getByLabel(/^Name/).fill("Quay TV");
  await page.getByRole("button", { name: "Save", exact: true }).click();
  await expect(page.getByRole("heading", { name: /Quay TV/ })).toBeVisible();
  page = await page.context().newPage();
  await page.goto("/");
  await expect(page).toHaveURL(/#\/home\/1$/);
  await expect(page.getByRole("button", { name: "Play", exact: true })).toBeVisible();
  await page.goBack();
  await expect(page.getByRole("heading", { name: "Quay TV" })).toBeVisible();
});

test("the TV app can be downloaded", async ({ page }) => {
  await page.route("**/airtime-tv.json", (r) => r.fulfill({ json: { file: "/airtime-tv.apk", version: "9.9.9", bytes: 35_000_000, sha256: "ab".repeat(32) } }));
  await page.route("**/airtime-tv.apk", (r) => r.fulfill({ body: "apk", headers: { "content-type": "application/vnd.android.package-archive" } }));
  await page.goto("/#/");
  await page.getByRole("link", { name: "Install App" }).click();
  await expect(page.getByText(/9\.9\.9/)).toBeVisible();
  const download = page.waitForEvent("download");
  await page.getByRole("link", { name: "Download for TV" }).click();
  expect((await download).suggestedFilename()).toBe("airtime-tv.apk");
  await page.setViewportSize({ width: 390, height: 800 });
  await page.goto("/#/");
  await expect(page.getByRole("link", { name: "Install App" })).toBeHidden();
  await page.unroute("**/airtime-tv.json");
  await page.route("**/airtime-tv.json", (r) => r.fulfill({ status: 404 }));
  await page.goto("/#/install");
  await page.reload();
  await expect(page.getByRole("link", { name: "Download for TV" })).toHaveCount(0);
});

test.describe("installed", () => {
  test.use({ serviceWorkers: "allow" });
  test("opens without internet", async ({ page, context }) => {
    await open(page);
    await page.evaluate(() => navigator.serviceWorker.ready);
    await page.reload(); // The second visit is the one that keeps the files.
    await expect(page.getByRole("button", { name: "Play", exact: true })).toBeVisible();
    await context.setOffline(true);
    await page.reload();
    await expect(page.getByRole("button", { name: "Play", exact: true })).toBeVisible({ timeout: 15_000 });
    const kept = await page.evaluate(async () => (await (await caches.open("airtime-1")).keys()).map((r) => new URL(r.url).origin));
    expect(new Set(kept).size).toBe(1);
    await context.setOffline(false);
  });
});
