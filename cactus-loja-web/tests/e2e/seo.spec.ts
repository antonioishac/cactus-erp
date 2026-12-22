import { expect, test } from "@playwright/test";

test.describe("SEO e PWA", () => {
  test("home tem título, descrição, canonical e Open Graph", async ({ page }) => {
    await page.goto("/");
    await expect(page).toHaveTitle(/.+/);
    await expect(page.locator('meta[name="description"]')).toHaveAttribute("content", /.+/);
    await expect(page.locator('link[rel="canonical"]')).toHaveAttribute("href", /^http/);
    await expect(page.locator('meta[property="og:site_name"]')).toHaveAttribute("content", /.+/);
    await expect(page.locator('link[rel="manifest"]')).toHaveAttribute("href", "/manifest.webmanifest");
  });

  test("produto expõe JSON-LD de Product e BreadcrumbList com URLs absolutas", async ({ page }) => {
    await page.goto("/produtos?disponiveis=1");
    await page.locator('.cartao a[href^="/produtos/"]').first().click();
    await page.waitForURL(/\/produtos\/\d+/);
    await expect(page.locator("h1")).toBeVisible();
    const blocos = await page.locator('script[type="application/ld+json"]').allTextContents();
    const dados = blocos.map((b) => JSON.parse(b));
    const produto = dados.find((d) => d["@type"] === "Product");
    const trilha = dados.find((d) => d["@type"] === "BreadcrumbList");
    expect(produto.name).toBeTruthy();
    expect(produto.offers.priceCurrency).toBe("BRL");
    for (const img of produto.image ?? []) expect(img).toMatch(/^https?:\/\//);
    expect(trilha.itemListElement.length).toBeGreaterThanOrEqual(3);
    expect(trilha.itemListElement[0].item).toMatch(/^https?:\/\//);
    await expect(page.locator('meta[property="og:image"]')).toHaveAttribute("content", /^https?:\/\//);
  });

  test("listagem filtrada não é indexada; sem filtro é", async ({ page }) => {
    await page.goto("/produtos?busca=teclado");
    await expect(page.locator('meta[name="robots"]')).toHaveAttribute("content", /noindex/);
    await page.goto("/produtos");
    await expect(page.locator('meta[name="robots"]')).toHaveCount(0);
  });

  test("robots.txt, sitemap.xml e manifest respondem", async ({ request }) => {
    const robots = await (await request.get("/robots.txt")).text();
    expect(robots).toContain("Sitemap:");
    expect(robots).toContain("Disallow: /checkout");
    const sitemap = await (await request.get("/sitemap.xml")).text();
    expect(sitemap).toMatch(/<loc>https?:\/\/[^<]+\/produtos\/\d+<\/loc>/);
    const manifest = await (await request.get("/manifest.webmanifest")).json();
    expect(manifest.display).toBe("standalone");
    expect(manifest.icons.length).toBeGreaterThanOrEqual(3);
    for (const icone of manifest.icons) {
      const r = await request.get(icone.src);
      expect(r.status()).toBe(200);
      expect(r.headers()["content-type"]).toBe("image/png");
    }
  });
});
