import { expect, test } from "@playwright/test";
import { stats, focused, plays, loads, open, live, video, still, STILL, prepare } from "./helpers";

prepare();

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

test("a mouse that rests on a channel plays it at the side, and a click opens it", async ({ page }) => {
  await open(page);
  // The answer is held back, so the waiting state can be seen.
  let hold = true;
  await page.route(/\/live\/.*\.(m3u8|ts)/, async (r) => { while (hold) await new Promise((go) => setTimeout(go, 50)); await r.continue().catch(() => {}); });
  await live(page);
  const line = page.getByRole("list").getByRole("button", { name: /Northlight/ }).first(), side = page.getByRole("complementary");
  await line.hover();
  await expect(side).toHaveAccessibleName(/Northlight/);
  await expect(side.locator(".starting")).toBeVisible();
  hold = false;
  await plays(page);
  await expect(side.locator(".starting")).toHaveCount(0);
  expect(await video(page)).toEqual({ muted: true, full: false });
  await line.click();
  await expect(page).toHaveURL(/#\/watch\/\d+$/);
  await plays(page);
  expect(await video(page)).toEqual({ muted: false, full: true });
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
  await page.getByRole("list").getByRole("button", { name: /Lantern/ }).first().hover();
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
  await page.getByRole("region", { name: "Recently added" }).getByRole("link", { name: "Salt Harbor" }).click();
  await expect(page.getByRole("heading", { name: "Salt Harbor" })).toBeVisible();
  await page.getByRole("button", { name: "Play", exact: true }).click();
  await plays(page);
  await page.getByRole("slider", { name: "Position" }).press("ArrowRight");
  await page.waitForTimeout(2500);
  await page.keyboard.press("Escape");
  await expect(page.getByRole("button", { name: "Resume" })).toBeVisible();
  await expect(page.getByRole("button", { name: "From the start" })).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(page.getByRole("region", { name: "Continue watching" })).toBeVisible();
  await page.getByRole("region", { name: "Continue watching" }).getByRole("button", { name: "Salt Harbor" }).click();
  await plays(page);
  expect(await page.locator("video").evaluate((v: HTMLVideoElement) => v.currentTime)).toBeGreaterThan(10);
});

test("says when another device is using the account", async ({ page }) => {
  await open(page, "full");
  await live(page);
  await page.getByRole("button", { name: "Watch", exact: true }).click();
  await expect(page.getByRole("heading", { name: "Another device is likely using your account" })).toBeVisible({ timeout: 25_000 });
  await expect(page.getByRole("button", { name: "Try again" })).toBeVisible();
});

test("a series goes on with the next episode", async ({ page }) => {
  await open(page);
  await page.getByRole("link", { name: "Series", exact: true }).click();
  await page.getByRole("region", { name: "Recently added" }).getByRole("link", { name: "Copper Street" }).click();
  const list = page.getByRole("region", { name: "Episodes" });
  await expect(list.locator(".channel").first()).toBeVisible();
  await expect(page.getByRole("button", { name: /Play S1 E1|season 1/i }).first()).toBeVisible();
  await list.getByRole("button", { name: /^Mark .* as watched/ }).first().click();
  await expect(list.getByRole("button", { name: /not watched/ })).toHaveCount(1);
  await expect(list.locator("[data-next]")).toContainText("2");
  await list.locator(".channel").first().click();
  await plays(page);
  await page.getByRole("button", { name: /Next/ }).first().click();
  await plays(page);
  await page.keyboard.press("Escape");
  await expect(list).toBeVisible();
});

test("dark only, and a small phone", async ({ page }) => {
  await page.emulateMedia({ colorScheme: "light" });
  await page.setViewportSize({ width: 360, height: 740 });
  await open(page);
  expect(await page.evaluate(() => getComputedStyle(document.documentElement).colorScheme)).toBe("dark");
  await expect(page.getByRole("button", { name: /theme/i })).toHaveCount(0);
  const tabs = await page.getByRole("navigation", { name: "Pages" }).boundingBox();
  expect(tabs!.y).toBeGreaterThan(600);
  await live(page);
  expect(await still(page)).toEqual(STILL);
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
