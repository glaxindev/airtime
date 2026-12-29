import { expect, test, type Page } from "@playwright/test";

/** Every worker has its own server, because the tests count connections. */
export const server = `http://localhost:${8191 + Number(process.env.TEST_PARALLEL_INDEX ?? 0)}`;
export const stats = async () => (await fetch(`${server}/stats`)).json() as Promise<{ open: number; mostAtOnce: number; total: number; log: string[] }>;
export const focused = (page: Page) => page.evaluate(() => document.activeElement?.getAttribute("aria-label") ?? document.activeElement?.textContent ?? "");
export const plays = (page: Page) => expect.poll(async () => {
  const at = () => page.locator("video").evaluate((v: HTMLVideoElement) => (v.videoWidth ? v.currentTime : -1), undefined, { timeout: 2000 }).catch(() => -1);
  const before = await at();
  await page.waitForTimeout(600);
  return before >= 0 && (await at()) > before + 0.25;
}, { timeout: 15_000 }).toBe(true);
/** How often the video started from nothing. */
export const loads = (page: Page) => page.evaluate(() => (window as unknown as { loads: number }).loads);
export const errors: string[] = [];

/** Adds a source by keyboard and opens it. */
export async function open(page: Page, user = "demo") {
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
export const live = async (page: Page) => { await page.getByRole("link", { name: "Live" }).click(); await expect(page.getByRole("button", { name: /^HO|Harbor One/ }).first()).toBeVisible(); };
export const video = (page: Page) => page.locator("video").evaluate((v: HTMLVideoElement) => ({ muted: v.muted, full: !!v.closest(".player") }));

/** Nothing but the page itself moves, and it never moves sideways. */
export const still = (page: Page) => page.evaluate(() => {
  const root = document.documentElement, main = document.querySelector(".page")!;
  return { wide: root.scrollWidth - root.clientWidth, tall: root.scrollHeight - root.clientHeight, x: scrollX, y: scrollY, main: main.scrollLeft, bar: (main as HTMLElement).offsetWidth - main.clientWidth };
});
export const STILL = { wide: 0, tall: 0, x: 0, y: 0, main: 0, bar: 0 };

export function prepare() {
  test.beforeEach(async ({ page }) => {
    await expect.poll(async () => (await stats()).open).toBe(0);
    await fetch(`${server}/control?reset=1&fail=0`);
    await page.addInitScript(() => localStorage.setItem("airtime.freeAdded", "true"));
    await page.addInitScript(() => { const w = window as unknown as { loads: number }; w.loads = 0; window.addEventListener("loadstart", () => { w.loads++; }, true); });
    errors.length = 0;
    page.on("pageerror", (e) => errors.push(e.message));
  });
  test.afterEach(() => { expect(errors).toEqual([]); });
}
