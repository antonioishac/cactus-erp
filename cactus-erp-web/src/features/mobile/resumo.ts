import dayjs from 'dayjs'
import type { FaturamentoDiarioIndicadorResponse } from '@features/bi/types'
import type { TituloEmAbertoResponse } from '@features/financeiro/types'

export interface TotalDia {
  vendas: number
  liquido: number
  ticketMedio: number
}

/** O BI devolve uma linha por dia × empresa × canal; aqui soma tudo de um dia. */
export function totalDoDia(dias: FaturamentoDiarioIndicadorResponse[], data: string): TotalDia {
  const linhas = dias.filter((d) => d.dataReferencia === data)
  const vendas = linhas.reduce((s, d) => s + d.quantidadeVendas, 0)
  const liquido = linhas.reduce((s, d) => s + d.valorLiquido, 0)
  return { vendas, liquido, ticketMedio: vendas > 0 ? liquido / vendas : 0 }
}

/** Variação percentual; nula quando não há base de comparação. */
export function variacao(atual: number, anterior: number): number | null {
  return anterior > 0 ? ((atual - anterior) / anterior) * 100 : null
}

export interface FaixaTitulos {
  quantidade: number
  total: number
}

export interface TitulosPorPrazo {
  vencidos: FaixaTitulos
  hoje: FaixaTitulos
  proximos7: FaixaTitulos
  /** Vencidos e a vencer em até 7 dias, o mais antigo primeiro. */
  lista: TituloEmAbertoResponse[]
}

export function porPrazo(titulos: TituloEmAbertoResponse[], hoje: string): TitulosPorPrazo {
  const limite = dayjs(hoje).add(7, 'day').format('YYYY-MM-DD')
  const lista = titulos
    .filter((t) => t.dataVencimento <= limite)
    .sort((a, b) => a.dataVencimento.localeCompare(b.dataVencimento))
  const faixa = (criterio: (vencimento: string) => boolean): FaixaTitulos => {
    const itens = lista.filter((t) => criterio(t.dataVencimento))
    return { quantidade: itens.length, total: itens.reduce((s, t) => s + t.valorSaldo, 0) }
  }
  return {
    vencidos: faixa((v) => v < hoje),
    hoje: faixa((v) => v === hoje),
    proximos7: faixa((v) => v > hoje),
    lista,
  }
}

export const reais = (valor: number) => valor.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
