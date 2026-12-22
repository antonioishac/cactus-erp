import { describe, expect, it } from "vitest";
import { LIMITE_AVISO_PIX_SEGUNDOS, formatarContagem } from "@/components/PagamentoPedido";

describe("contagem do PIX", () => {
  it("formata mm:ss", () => {
    expect(formatarContagem(0)).toBe("00:00");
    expect(formatarContagem(65)).toBe("01:05");
    expect(formatarContagem(1800)).toBe("30:00");
  });
  it("avisa nos últimos 5 minutos", () => {
    expect(LIMITE_AVISO_PIX_SEGUNDOS).toBe(300);
  });
});
