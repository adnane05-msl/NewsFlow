import { chromium } from "playwright";
import assert from "node:assert/strict";
const { TEST_LOGIN, TEST_PASS, OFFLINE, SHOTS } = process.env;
assert(TEST_LOGIN && TEST_PASS);
const b = await chromium.launch();
try {
  const p = await b.newPage({ viewport: { width: 1360, height: 980 } });
  p.setDefaultTimeout(45000);
  const server = "http://localhost:5173";
  const errors = [];
  p.on("pageerror", (e) => errors.push(e.name));
  await p.route("**/*", async (route) => {
    const r = route.request(),
      u = new URL(r.url());
    if (u.origin !== server) return route.abort();
    if (!u.pathname.startsWith("/api/")) return route.continue();
    const resp = await route.fetch({
      url: "http://127.0.0.1:18089" + u.pathname + u.search,
      maxRedirects: 0,
    });
    if (resp.status() >= 400)
      console.log(r.method(), u.pathname, resp.status());
    await route.fulfill({ response: resp });
  });
  const goto = (path) => p.goto(server + "/admin/" + path);
  const button = (name) => p.getByRole("button", { name, exact: true });
  const click = async (name) => button(name).first().click();
  const shot = async (name) => {
    if (SHOTS) {
      await p.waitForTimeout(450);
      await p.screenshot({
        path: SHOTS + "/" + name + ".jpg",
        quality: 86,
        fullPage: true,
      });
    }
  };
  const field = (name) => p.locator("dialog [name=" + name + "]");
  const fill = (name, val) => field(name).fill(val);
  async function mutate(method, action) {
    const result = p.waitForResponse(
      (r) => r.request().method() === method && r.url().includes("/api/admin/"),
    );
    await action();
    const res = await result;
    console.log(method, res.status(), new URL(res.url()).pathname);
    assert.ok(res.ok(), method + " " + res.status());
    return res.status() === 204 ? null : res.json();
  }
  await goto("monitoring");
  await p.waitForURL("**/admin/login");
  await p.fill("[name=email]", TEST_LOGIN);
  await p.fill("[name=password]", TEST_PASS);
  await click("Se connecter");
  await p.waitForSelector(".health");
  console.log("route", p.url(), await p.locator(".health").innerText());
  assert(p.url().endsWith("/monitoring"));
  if (!OFFLINE && (await button("Comparer").isDisabled())) {
    await click("Actualiser");
    await p.waitForSelector(".health");
  }
  if (OFFLINE) {
    await p.locator(".warning").waitFor();
    assert(await button("Comparer").isDisabled());
    await shot("redis-indisponible");
    console.log("offline OK");
  } else {
    const compare = await mutate("POST", () => click("Comparer"));
    console.log("comparison", JSON.stringify(compare));
    assert.equal(compare.samples[2].hits, compare.requests);
    await p.waitForSelector("tbody");
    await shot("comparaison");
    await mutate("PATCH", () => click("Désactiver le cache"));
    await mutate("PATCH", () => click("Activer le cache"));
    await click("Réinitialiser");
    await mutate("POST", () => click("Confirmer"));
    await p.waitForSelector(".success");
    for (const [kind, noun] of [
      ["authors", "un auteur"],
      ["categories", "une rubrique"],
      ["tags", "un tag"],
      ["articles", "un article"],
    ]) {
      await goto(kind);
      await click("Créer " + noun);
      if (kind === "articles") {
        await fill("title", "Article de vérification");
        await fill("summary", "Résumé de vérification");
        await fill("content", "Corps de texte pour vérifier la publication.");
        await field("authorId").selectOption({ index: 1 });
        await field("categoryId").selectOption({ index: 1 });
        await field("tagIds").waitFor();
      } else {
        await fill("name", "AAA Validation");
        if (kind === "authors") await fill("email", "validation@example.org");
      }
      const item = await mutate("POST", () => click("Enregistrer"));
      const row = p
        .locator("tbody tr")
        .filter({ hasText: item.name || item.title })
        .first();
      if (kind === "articles") {
        await mutate("PATCH", () => row.getByText("Publier").click());
        await row.getByText("Publié", { exact: true }).waitFor();
        assert.equal(
          (
            await p.evaluate(
              (id) => fetch("/api/articles/id/" + id).then((r) => r.json()),
              item.id,
            )
          ).title,
          item.title,
        );
      }
      await row.getByLabel("Modifier").click();
      await fill(kind === "articles" ? "title" : "name", "AAA Modifié");
      if (kind === "articles") {
        for (const name of ["authorId", "categoryId", "tagIds"]) {
          await field(name).waitFor();
        }
      }
      assert.deepEqual(
        await p.locator("dialog form :invalid").evaluateAll((fields) => fields.map((f) => f.name)),
        [],
      );
      await mutate("PUT", () => click("Enregistrer"));
      if (kind === "articles") {
        const fresh = await p.evaluate(
          (id) => fetch("/api/articles/id/" + id).then((r) => r.json()),
          item.id,
        );
        assert.equal(fresh.title, "AAA Modifié");
        console.log("invalidation OK");
      }
      const updated = p
        .locator("tbody tr")
        .filter({ hasText: "AAA Modifié" })
        .first();
      await updated.getByLabel("Supprimer").click();
      await mutate("DELETE", () => click("Confirmer"));
      console.log(kind, "OK");
    }
    await goto("comments");
    await mutate("PATCH", () => click("Approuver"));
    await mutate("PATCH", () => click("Rejeter"));
    await click("Supprimer");
    await mutate("DELETE", () => click("Confirmer"));
    console.log("comments OK");
    await p.evaluate(() => {
      const key = "newsflow.admin";
      const session = JSON.parse(sessionStorage.getItem(key));
      session.until = Date.now() + 2000;
      sessionStorage.setItem(key, JSON.stringify(session));
    });
    await p.reload();
    await p.waitForSelector(".sign");
    console.log("expiry OK");
  }
  assert.deepEqual(errors, []);
} finally {
  await b.close();
}
