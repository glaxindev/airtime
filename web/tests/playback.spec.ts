import { expect, test, type Page } from "@playwright/test";

import { server } from "./helpers";
const stats = async () => (await fetch(`${server}/stats`)).json() as Promise<{ open: number; mostAtOnce: number; total: number; log: string[] }>;
const pick = (page: Page, id: string) => page.locator(`#stream-${id}`).click();
/** True once pictures are shown and time moves forward. */
const plays = (page: Page) => expect.poll(async () => {
  const at = () => page.locator("video").evaluate((v: HTMLVideoElement) => (v.videoWidth ? v.currentTime : -1));
  const before = await at();
  await page.waitForTimeout(700);
  return before >= 0 && (await at()) > before + 0.3;
}, { timeout: 15_000 }).toBe(true);

test.beforeEach(async ({ page }) => {
  await expect.poll(async () => (await stats()).open).toBe(0);
  await fetch(`${server}/control?reset=1&fail=0`);
  await page.goto(`/?server=${server}#check`);
});

for (const id of ["hls-public-ts", "hls-public-fmp4", "hls-public-mux", "live-ts", "live-ts-2", "live-hls", "clip-ts-h264-aac", "clip-mp4-av1", "clip-webm-vp9"]) {
  test(`plays ${id}`, async ({ page }) => {
    await pick(page, id);
    await plays(page);
    await expect(page.locator("dl")).toContainText(/\d+ ms/);
    console.log(`      ${(await page.locator("dl > div").allInnerTexts()).join(" | ").replaceAll("\n", " ")}`);
  });
}

test("never holds two live connections", async ({ page }) => {
  for (const id of ["live-ts", "live-ts-2", "live-ts", "live-ts-2", "live-ts"]) {
    await pick(page, id);
    await page.waitForTimeout(400);
  }
  await plays(page);
  const seen = await stats();
  expect(seen.total).toBeGreaterThanOrEqual(4);
  expect(seen.mostAtOnce, seen.log.join(", ")).toBe(1);
});

test("retries twice, then plays", async ({ page }) => {
  await fetch(`${server}/control?fail=2`);
  await pick(page, "live-ts");
  await expect(page.getByRole("status")).toHaveText("Trying again");
  await plays(page);
  await expect(page.locator("dl")).toContainText("retries 2");
});

test("stops after two retries and says so", async ({ page }) => {
  await fetch(`${server}/control?fail=9`);
  await pick(page, "live-ts");
  await expect(page.getByText("Could not play").first()).toBeVisible({ timeout: 10_000 });
  expect((await stats()).log.filter((l) => l.includes("refused"))).toHaveLength(3);
});

test("explains formats the browser cannot play, without connecting", async ({ page }) => {
  for (const [id, name] of [["clip-ts-mpeg2-mp2", "MPEG-2"], ["clip-mkv-dts", "DTS"], ["clip-mkv-truehd", "TrueHD"], ["clip-mkv-subs", "MKV"]] as const) {
    await pick(page, id);
    await expect(page.getByText(`This browser cannot play ${name}`)).toBeVisible();
  }
});

test("arrow keys change stream", async ({ page }) => {
  await pick(page, "live-ts");
  await page.keyboard.press("ArrowDown");
  await expect(page.locator("#stream-live-ts-2")).toBeFocused();
  await expect(page.getByRole("heading", { level: 2, name: "Lantern News" })).toBeVisible();
});

test("fits a small phone without sideways scrolling", async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 });
  await pick(page, "live-ts");
  await plays(page);
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
  await page.evaluate(() => scrollTo(0, 0));
  await page.screenshot({ path: "test-results/phone.png" });
});
