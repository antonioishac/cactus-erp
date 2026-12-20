import AxeBuilder from "@axe-core/playwright";
import { expect, test, type Page } from "@playwright/test";
import { adicionarPrimeiroProduto } from "./ajudas";

const TAGS = ["wcag2a", "wcag2aa", "wcag21a", "wcag21aa"];

async function auditar(page: Page) {
  const r = await new AxeBuilder({ page }).withTags(TAGS).analyze();
  const resumo = r.violations.map((v) => `${v.id} (${v.impact}): ${v.nodes.slice(0, 3).map((n) => n.target.join(" ")).join(" | ")}`);
  expect(resumo, resumo.join("\n")).toEqual([]);
}

test.describe("acessibilidade (axe, WCAG 2.1 AA)", () => {
  for (const [nome, url] of [["home", "/"], ["listagem", "/produtos"], ["listagem filtrada", "/produtos?disponiveis=1&frete=1"], ["entrar", "/entrar"], ["favoritos", "/favoritos"]] as const) {
    test(nome, async ({ page }) => {
      await page.goto(url);
      await expect(page.locator("h1").first()).toBeAttached();
      await auditar(page);
    });
  }

  test("produto, carrinho e checkout", async ({ page }) => {
    await adicionarPrimeiroProduto(page);
    await page.goBack();
    await expect(page.locator("h1")).toBeVisible();
    await auditar(page);
    await page.goto("/carrinho");
    await auditar(page);
    await page.goto("/checkout");
    await expect(page.getByRole("heading", { name: "Finalizar compra" })).toBeVisible();
    await auditar(page);
  });

  test("'pular para o conteúdo' é o primeiro foco e leva ao main", async ({ page }) => {
    await page.goto("/");
    await page.keyboard.press("Tab");
    const foco = page.locator(":focus");
    await expect(foco).toHaveText(/pular|conteúdo/i);
    await expect(foco).toBeVisible();
    await page.keyboard.press("Enter");
    await expect(page.locator("#conteudo")).toBeFocused();
  });

  test("gaveta do carrinho prende o foco e fecha com Esc", async ({ page }) => {
    await page.goto("/");
    await page.locator('[aria-label^="Carrinho,"]').click();
    const gaveta = page.getByRole("dialog", { name: "Seu carrinho" });
    await expect(gaveta).toBeVisible();
    await expect(page.getByRole("button", { name: "Fechar carrinho" })).toBeFocused();
    for (let i = 0; i < 8; i++) await page.keyboard.press("Tab");
    expect(await gaveta.evaluate((el) => el.contains(document.activeElement))).toBe(true);
    await page.keyboard.press("Escape");
    await expect(gaveta).toBeHidden();
  });

  test("o foco do teclado é visível", async ({ page }) => {
    await page.goto("/produtos");
    for (let i = 0; i < 6; i++) await page.keyboard.press("Tab");
    const visivel = await page.evaluate(() => {
      const s = getComputedStyle(document.activeElement as HTMLElement);
      return (s.outlineStyle !== "none" && parseFloat(s.outlineWidth) > 0) || s.boxShadow !== "none";
    });
    expect(visivel).toBe(true);
  });
});
