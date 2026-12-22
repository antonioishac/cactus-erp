import { afterEach, describe, expect, it, vi } from "vitest";
import { ErroApi, chamar } from "@/lib/carrinho";

afterEach(() => vi.unstubAllGlobals());

describe("motivo do cupom recusado", () => {
  it("repassa o detail específico do ProblemDetail (422) ao comprador", async () => {
    vi.stubGlobal("fetch", vi.fn(async () => new Response(JSON.stringify({ detail: "Faltam R$ 150,00 para usar este cupom (pedido mínimo de R$ 200,00)." }), { status: 422 })));
    const erro = await chamar("POST", "/carrinhos/x/finalizar-compra", {}).catch((e) => e);
    expect(erro).toBeInstanceOf(ErroApi);
    expect(erro.message).toContain("Faltam R$ 150,00");
  });
});
