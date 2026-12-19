import { chromium, firefox, webkit } from "playwright";
import assert from "node:assert/strict";
const base = process.env.NEWSFLOW_URL || "http://localhost:5173";
for (const [engine, channel, width] of [
  [chromium, "chrome", 1440],
  [chromium, "msedge", 1280],
  [firefox, undefined, 820],
  [webkit, undefined, 390],
]) {
  const browser = await engine.launch({ channel });
  try {
    const page = await browser.newPage({ viewport: { width, height: 900 } });
    page.setDefaultTimeout(25000);
    const errors = [];
    let details = 0;
    page.on("pageerror", (err) => errors.push(err.message));
    page.on("request", (r) => {
      if (r.url().includes("/api/articles/") && r.url().includes("trackView="))
        details++;
    });
    const visit = async (url, selector) => {
      await page.goto(base + url);
      await page.waitForSelector(selector);
      assert.equal(
        await page.evaluate(
          () => document.documentElement.scrollWidth <= window.innerWidth,
        ),
        true,
        url,
      );
    };
    await visit("/", ".hero");
    const path = await page.locator(".hero").getAttribute("href");
    await page.locator('button[aria-label="Info suivante"]').click();
    await visit(path + "?trackView=false", "article h1");
    await page.locator("textarea").fill("Lecture seule");
    await page.locator(".tools button").last().click();
    assert.equal(details, 1);
    await page.locator(".byline a").click();
    await page.waitForSelector(".card");
    await visit("/search?q=France", ".card");
    await page
      .locator('.filters select[name="category"]')
      .selectOption("societe");
    await page.locator(".filters button").click();
    await page.waitForURL(/category=societe/);
    await page.waitForSelector(".card");
    await page.locator('.pager button[aria-label="Suivant"]').click();
    await page.waitForURL(/page=1/);
    await page.waitForSelector(".card");
    await visit("/category/sport", ".card");
    await visit("/tag/tetouan", ".card");
    await visit("/articles", ".card");
    await visit("/trending", ".ranking .link");
    await visit("/page-inconnue", ".notice");
    assert.deepEqual(errors, []);
    console.log(channel || engine.name(), browser.version(), width, "OK");
  } finally {
    await browser.close();
  }
}
