import { describe, expect, it } from "vitest";
import { rotuloSituacao, situacaoExibida } from "@/lib/situacao";

describe("situação exibida no cabeçalho do pedido", () => {
  it("pagamento aprovado vale como PAGO mesmo com o servidor ainda em AGUARDANDO_PAGAMENTO", () => {
    expect(situacaoExibida("AGUARDANDO_PAGAMENTO", "APROVADO")).toBe("PAGO");
  });
  it("pendente ou sem cobrança mantém a situação do pedido", () => {
    expect(situacaoExibida("AGUARDANDO_PAGAMENTO", "PENDENTE")).toBe("AGUARDANDO_PAGAMENTO");
    expect(situacaoExibida("AGUARDANDO_PAGAMENTO", null)).toBe("AGUARDANDO_PAGAMENTO");
  });
  it("não regride situações posteriores", () => {
    expect(situacaoExibida("ENVIADO", "APROVADO")).toBe("ENVIADO");
  });
});

describe("rotuloSituacao", () => {
  it("pagamento na entrega não anuncia pagamento confirmado", () => {
    expect(rotuloSituacao("PAGO", null, false, true)).toBe("Confirmado");
    expect(rotuloSituacao("PAGO", null, false, false)).toBe("Pagamento confirmado");
    expect(rotuloSituacao("PAGO", "EM_PREPARO", false, true)).toBe("Em preparo");
  });
});
