import { describe, expect, it } from "vitest";
import { avisoFreteCupom, cupomNormalizado, freteGratisPorCupom } from "@/lib/frete-cupom";

describe("frete grátis por cupom", () => {
  const zerado = { valor: 0, valorOriginal: 25 };
  it("normaliza o cupom", () => expect(cupomNormalizado("  frete10 ")).toBe("FRETE10"));
  it("reconhece frete zerado com cupom aplicado", () => expect(freteGratisPorCupom(zerado, "frete10")).toBe(true));
  it("sem cupom não atribui ao cupom", () => expect(freteGratisPorCupom(zerado, "")).toBe(false));
  it("retirada (original 0) não conta", () => expect(freteGratisPorCupom({ valor: 0, valorOriginal: 0 }, "X")).toBe(false));
  it("frete pago não conta", () => expect(freteGratisPorCupom({ valor: 20, valorOriginal: 20 }, "X")).toBe(false));
  it("monta o aviso", () => {
    expect(avisoFreteCupom([zerado], "frete10")).toBe("Frete grátis com o cupom FRETE10");
    expect(avisoFreteCupom([{ valor: 20, valorOriginal: 20 }], "frete10")).toBeNull();
  });
});
