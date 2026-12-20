import { expect, test } from "@playwright/test";
import { adicionarPrimeiroProduto } from "./ajudas";

test.describe("carrinho e checkout", () => {
  test("adiciona, altera quantidade e remove", async ({ page }) => {
    await adicionarPrimeiroProduto(page);
    await page.goto("/carrinho");
    const titulo = page.getByRole("heading", { name: /Carrinho/ });
    await expect(titulo).toContainText("(1 item)");
    await page.getByRole("button", { name: "Aumentar quantidade" }).click();
    await expect(titulo).toContainText("(2 itens)");
    await page.getByRole("button", { name: "Diminuir quantidade" }).click();
    await expect(titulo).toContainText("(1 item)");
    await page.getByRole("button", { name: "Remover" }).click();
    await expect(page.getByRole("heading", { name: "Seu carrinho está vazio" })).toBeVisible();
  });

  test("checkout valida a identificação e avança para a entrega", async ({ page }) => {
    await adicionarPrimeiroProduto(page, "Comprar agora");
    await expect(page).toHaveURL(/\/checkout/);
    await expect(page.getByRole("heading", { name: "Finalizar compra" })).toBeVisible();

    await page.getByRole("button", { name: "Continuar" }).click();
    await expect(page.getByText("Informe nome e sobrenome.")).toBeVisible();
    await expect(page.getByText("Informe um e-mail válido.")).toBeVisible();

    await page.getByLabel("Nome completo").fill("Maria Teste");
    await page.getByLabel("E-mail").fill("maria@teste.com.br");
    await page.getByLabel("CPF").fill("111.111.111-11");
    await page.getByRole("button", { name: "Continuar" }).click();
    await expect(page.getByText("CPF inválido. Confira os números.")).toBeVisible();

    await page.getByLabel("CPF").fill("529.982.247-25");
    await page.getByRole("button", { name: "Continuar" }).click();
    await expect(page.getByLabel("CEP")).toBeVisible();

    await page.getByRole("button", { name: /Voltar/ }).click();
    await expect(page.getByLabel("Nome completo")).toHaveValue("Maria Teste");
  });

  test("entrega exige CEP válido", async ({ page }) => {
    await adicionarPrimeiroProduto(page, "Comprar agora");
    await page.getByLabel("Nome completo").fill("Maria Teste");
    await page.getByLabel("E-mail").fill("maria@teste.com.br");
    await page.getByRole("button", { name: "Continuar" }).click();
    await page.getByRole("button", { name: "Continuar" }).click();
    await expect(page.locator("#e-cep")).toBeVisible();
  });
});
