import type { RecebivelCartaoResponse } from './types'

export interface TotaisRecebiveis {
  bruto: number
  taxa: number
  liquido: number
}

const arredondar = (valor: number) => Math.round(valor * 100) / 100

/** Soma bruto/taxa/líquido dos recebíveis informados, ignorando cancelados (não representam valor a receber). */
export function totalizarRecebiveis(recebiveis: readonly RecebivelCartaoResponse[]): TotaisRecebiveis {
  const totais = recebiveis
    .filter((r) => r.situacao !== 'CANCELADO')
    .reduce((acc, r) => ({ bruto: acc.bruto + r.valorBruto, taxa: acc.taxa + r.valorTaxa, liquido: acc.liquido + r.valorLiquido }), {
      bruto: 0,
      taxa: 0,
      liquido: 0,
    })
  return { bruto: arredondar(totais.bruto), taxa: arredondar(totais.taxa), liquido: arredondar(totais.liquido) }
}

export function formatarReais(valor: number): string {
  return valor.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
}

/** "2/5" para parcelado; parcela única vira "À vista". */
export function formatarParcela(parcela: number, totalParcelas: number): string {
  return totalParcelas <= 1 ? 'À vista' : `${parcela}/${totalParcelas}`
}

/** Descarta filtros vazios (string '' de Input limpo) para não enviar `?nsu=` ao backend. Mantém `false`. */
export function limparFiltro<T extends object>(filtro: T): Partial<T> {
  return Object.fromEntries(Object.entries(filtro).filter(([, v]) => v !== undefined && v !== null && v !== '')) as Partial<T>
}
