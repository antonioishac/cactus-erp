import { moeda } from '@shared/format/moeda'
import type { CupomResponse } from './types'

/** Texto do desconto do cupom: "10%" para percentual, "R$ 15,00" para valor fixo. */
export function formatarValorCupom(cupom: Pick<CupomResponse, 'tipo' | 'valor'>): string {
  if (cupom.tipo === 'FRETE_GRATIS') return 'Frete grátis'
  return cupom.tipo === 'PERCENTUAL' ? `${cupom.valor}%` : moeda(cupom.valor)
}
