import { describe, expect, it } from "vitest";
import { corHex, precoDe } from "@/lib/produto-util";
import type { Produto } from "@/lib/api";

const base = { variantes: [], precoAPartirDe: null, precoDe: undefined, descontoPercentual: undefined } as unknown as Produto;

describe("precoDe", () => {
  it("usa de/por/desconto entregues pela API", () => {
    expect(precoDe({ ...base, precoAPartirDe: 80, precoDe: 100, descontoPercentual: 20 })).toEqual({ atual: 80, de: 100, desconto: 20 });
  });
  it("sem preço 'de' maior, não há desconto", () => {
    expect(precoDe({ ...base, precoAPartirDe: 100, precoDe: 100 })).toEqual({ atual: 100, de: null, desconto: 0 });
  });
  it("sem dados da API, calcula pela variante disponível mais barata", () => {
    const variantes = [
      { disponivel: true, precoVenda: 100, precoPromocional: 75 },
      { disponivel: true, precoVenda: 90, precoPromocional: null },
      { disponivel: false, precoVenda: 10, precoPromocional: null },
    ];
    expect(precoDe({ ...base, variantes } as unknown as Produto)).toEqual({ atual: 75, de: 100, desconto: 25 });
  });
});

describe("corHex", () => {
  it("reconhece nomes de cor sem diferenciar caixa", () => {
    expect(corHex(" Preto ")).toBe("#111827");
    expect(corHex("inexistente")).toBeNull();
  });
});
