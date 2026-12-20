import { expect, test } from "@playwright/test";

test.describe("listagem e filtros", () => {
  test("ordenar troca a URL e os filtros viram chips removíveis", async ({ page }) => {
    await page.goto("/produtos");
    await expect(page.locator(".cartao").first()).toBeVisible();
    await page.getByLabel("Ordenar por").selectOption("MENOR_PRECO");
    await expect(page).toHaveURL(/ordem=MENOR_PRECO/);

    await page.goto("/produtos?disponiveis=1&frete=1");
    await expect(page.locator(".chips .chip")).toHaveCount(2);
    await page.getByRole("link", { name: "Remover filtro Frete grátis" }).click();
    await expect(page).not.toHaveURL(/frete=1/);
    await expect(page.locator(".chips .chip")).toHaveCount(1);
    await page.getByRole("link", { name: "Limpar tudo" }).click();
    await expect(page).toHaveURL(/\/produtos$/);
    await expect(page.locator(".chips")).toHaveCount(0);
  });

  test("faixa de preço aparece como filtro ativo e o resultado respeita o teto", async ({ page }) => {
    await page.goto("/produtos?min=1&max=100");
    await expect(page.getByText(/Mostrando|Nenhum produto/).first()).toBeVisible();
    await expect(page.locator(".chips .chip")).toHaveCount(1);
    const api = await page.request.get("/api/produtos?precoMaximo=100&tamanho=50");
    if (api.ok()) {
      const corpo = await api.json();
      const lista = corpo.conteudo ?? [];
      for (const p of lista) expect(p.precoAPartirDe).toBeLessThanOrEqual(100);
    }
  });

  test("busca sem resultado mostra estado vazio com saída", async ({ page }) => {
    await page.goto("/produtos?busca=zzzxxyy");
    await expect(page.getByRole("heading", { name: "Nenhum produto encontrado" })).toBeVisible();
    await expect(page.getByRole("link", { name: "Limpar filtros" })).toBeVisible();
  });

  test("paginação preserva os filtros", async ({ page }) => {
    await page.goto("/produtos?disponiveis=1&ordem=MENOR_PRECO");
    const proxima = page.locator("a[href*='pagina=1']").first();
    await expect(proxima).toBeVisible();
    await proxima.click();
    await expect(page).toHaveURL(/disponiveis=1/);
    await expect(page).toHaveURL(/ordem=MENOR_PRECO/);
  });
});
