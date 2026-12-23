/** Frete zerado por cupom FRETE_GRATIS: há cupom aplicado, o valor veio 0 e o original era maior que 0 (retirada tem original 0). */
export interface OpcaoComOriginal { valor: number; valorOriginal?: number }

export function cupomNormalizado(c: string | null | undefined): string {
  return (c ?? "").trim().toUpperCase().slice(0, 30);
}

export function freteGratisPorCupom(o: OpcaoComOriginal, cupom: string | null | undefined): boolean {
  return !!cupomNormalizado(cupom) && o.valor === 0 && (o.valorOriginal ?? 0) > 0;
}

export function avisoFreteCupom(opcoes: OpcaoComOriginal[], cupom: string | null | undefined): string | null {
  const c = cupomNormalizado(cupom);
  return c && opcoes.some((o) => freteGratisPorCupom(o, c)) ? `Frete grátis com o cupom ${c}` : null;
}
