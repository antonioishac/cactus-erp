import { expect, type Page } from "@playwright/test";

/** Abre o primeiro produto disponível da listagem e o coloca no carrinho (escolhendo a 1ª opção de cada variante). */
export async function adicionarPrimeiroProduto(page: Page, destino: "Adicionar ao carrinho" | "Comprar agora" = "Adicionar ao carrinho") {
  await page.goto("/produtos?disponiveis=1");
  await page.locator('.cartao a[href^="/produtos/"]').first().click();
  await page.waitForURL(/\/produtos\/\d+/);
  await expect(page.locator("h1")).toBeVisible();
  for (const grupo of await page.locator("fieldset.opcoes-grupo").all()) {
    const opcao = grupo.locator("input[type=radio]:not(:disabled), button:not(:disabled)").first();
    if (await opcao.count()) await opcao.click({ force: true });
  }
  await page.getByRole("button", { name: destino }).first().click();
  if (destino === "Comprar agora") await page.waitForURL(/\/checkout/);
  else await expect(page.locator('[aria-label^="Carrinho,"]')).toHaveAttribute("aria-label", /Carrinho, [1-9]/);
}
