import { AxeBuilder } from "@axe-core/playwright";
import { expect, test } from "@playwright/test";
import { open, prepare } from "./helpers";

prepare();

/** Names, roles, contrast on plain backgrounds and structure. Text over pictures has to be judged by eye. */
test("no page has accessibility faults that a tool can find", async ({ page }) => {
  await open(page, "demo");
  const id = /\/(\d+)/.exec(page.url())![1];
  const found: string[] = [];
  for (const at of ["", `home/${id}`, `live/${id}`, `movies/${id}`, `series/${id}`, `search/${id}`, `browse/${id}/movies`, "settings", "add/login", "install"]) {
    await page.goto(`/#/${at}`);
    await expect(page.locator("main")).toBeVisible();
    await page.waitForTimeout(900);
    expect(page.url(), "must not be sent elsewhere").toContain(`#/${at}`);
    const { violations } = await new AxeBuilder({ page }).analyze();
    for (const v of violations) found.push(`${at || "sources"}: ${v.id}: ${v.nodes.slice(0, 2).map((n) => n.html.slice(0, 160)).join(" | ")}`);
  }
  expect(found).toEqual([]);
});
