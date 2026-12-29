import { expect, test, type Page } from "@playwright/test";

import { server } from "./helpers";
const status = (page: Page) => page.getByRole("navigation").getByRole("status");
const phase = (page: Page) => page.getByRole("main").getByRole("status");
const load = async (page: Page, sample: string) => {
  await page.goto(`/?server=${server}#check`);
  await page.getByRole("button", { name: "Library" }).click();
  await page.getByRole("button", { name: sample, exact: true }).click();
  await expect(status(page)).toHaveText(/ items in /, { timeout: 60_000 });
};
const rows = (page: Page) => page.getByRole("list").getByRole("button");

test.beforeEach(async () => { await fetch(`${server}/control?reset=1&fail=0`); });

test("imports 500 items and plays a channel, a film and a series", async ({ page }) => {
  await load(page, "500 items");
  await rows(page).nth(0).click();
  await expect(phase(page)).toHaveText("Playing", { timeout: 15_000 });
  await expect(page.locator("dl")).toContainText("On now");
  for (const [query, name] of [["lighthouse 1", /Lighthouse/], ["orchard highmoor", /Orchard of Highmoor/]] as const) {
    await page.getByRole("searchbox").fill(query);
    await rows(page).filter({ hasText: name }).first().click();
    await expect(phase(page)).toHaveText("Playing", { timeout: 15_000 });
  }
  expect(await page.evaluate(() => JSON.stringify({ ...localStorage }))).toBe("{}");
});

test("imports 50,000 items while the page stays usable, and searches fast", async ({ page }) => {
  await page.goto(`/?server=${server}#check`);
  await page.getByRole("button", { name: "Library" }).click();
  // The longest time the page could not react while importing.
  await page.evaluate(() => {
    const w = window as unknown as { longest: number };
    w.longest = 0;
    let last = performance.now();
    setInterval(() => { const now = performance.now(); w.longest = Math.max(w.longest, now - last - 20); last = now; }, 20);
  });
  await page.getByRole("button", { name: "50,000 items" }).click();
  await expect(rows(page).first()).toBeVisible({ timeout: 5_000 });
  await expect(status(page)).toHaveText(/50,000 items in/, { timeout: 60_000 });
  const longest = await page.evaluate(() => (window as unknown as { longest: number }).longest);
  const times: string[] = [];
  for (const q of ["harbor news", "the", "t", "long bridge", "nothing here"]) {
    await page.getByRole("searchbox").fill(q);
    await expect(status(page)).toHaveText(/results in/);
    await page.waitForTimeout(400);
    times.push(`${q}: ${await status(page).innerText()}`);
  }
  console.log(`      longest pause ${Math.round(longest)} ms | ${times.join(" | ")}`);
  expect(longest).toBeLessThan(200);
  for (const t of times.slice(1)) expect(Number(/in (\d+) ms/.exec(t)![1]), t).toBeLessThan(200);
});

test("switches from HLS to MPEG-TS when HLS fails", async ({ page }) => {
  await page.route("**/live/small/**/*.m3u8", (r) => r.fulfill({ status: 500, headers: { "Access-Control-Allow-Origin": "*" } }));
  await load(page, "500 items");
  await rows(page).nth(1).click();
  await expect(phase(page)).toHaveText("Playing", { timeout: 20_000 });
  await expect(page.locator("dl")).toContainText("mpegts.js");
  await expect(page.locator("dl")).toContainText("retries 3");
});

test("reconnects when a live channel hangs up", async ({ page }) => {
  await page.goto(`/?server=${server}#check`);
  await page.locator("#stream-live-ts").click();
  await expect(phase(page)).toHaveText("Playing", { timeout: 15_000 });
  await fetch(`${server}/control?drop=1`);
  await expect(page.locator("dl")).toContainText("retries 1", { timeout: 15_000 });
  await expect(phase(page)).toHaveText("Playing", { timeout: 15_000 });
});

test("continues when the internet returns", async ({ page, context }) => {
  await page.goto(`/?server=${server}#check`);
  await page.locator("#stream-live-ts").click();
  await expect(phase(page)).toHaveText("Playing", { timeout: 15_000 });
  await context.setOffline(true);
  await fetch(`${server}/control?drop=1`);
  await expect(page.getByText("This device has no internet").first()).toBeVisible({ timeout: 15_000 });
  await context.setOffline(false);
  await expect(phase(page)).toHaveText("Playing", { timeout: 15_000 });
});

test("the free channel list imports", async ({ page }) => {
  await load(page, "Free channels");
  console.log(`      ${await status(page).innerText()}`);
  expect(await rows(page).count()).toBeGreaterThan(5);
});
