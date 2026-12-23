/**
 * Frete zerado por cupom FRETE_GRATIS. Usa o campo `gratisPorCupom` da API quando ele vem; a heurística antiga
 * (cupom aplicado + valor 0 + original > 0) fica só como fallback para respostas sem o campo.
 */
export interface OpcaoComOriginal { valor: number; valorOriginal?: number; gratisPorCupom?: boolean }

export function cupomNormalizado(c: string | null | undefined): string {
  return (c ?? "").trim().toUpperCase().slice(0, 30);
}

export function freteGratisPorCupom(o: OpcaoComOriginal, cupom: string | null | undefined): boolean {
  if (typeof o.gratisPorCupom === "boolean") return o.gratisPorCupom;
  return !!cupomNormalizado(cupom) && o.valor === 0 && (o.valorOriginal ?? 0) > 0;
}

export function avisoFreteCupom(opcoes: OpcaoComOriginal[], cupom: string | null | undefined): string | null {
  const c = cupomNormalizado(cupom);
  return c && opcoes.some((o) => freteGratisPorCupom(o, c)) ? `Frete grátis com o cupom ${c}` : null;
}
