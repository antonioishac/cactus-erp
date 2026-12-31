import { test, expect } from "@playwright/test";
import { adicionarPrimeiroProduto } from "./ajudas";

// Campo de texto + botão (CEP, cupom, e-mail) já estouraram a largura do celular.
test("produto e carrinho não rolam na horizontal no celular", async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 800 });
  await adicionarPrimeiroProduto(page);
  const sobra = () => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  expect(await sobra(), "produto").toBeLessThanOrEqual(0);
  await page.goto("/carrinho");
  expect(await sobra(), "carrinho").toBeLessThanOrEqual(0);
});
