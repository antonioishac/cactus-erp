import { describe, expect, it } from 'vitest'
import { porPrazo, totalDoDia, variacao } from './resumo'
import type { TituloEmAbertoResponse } from '@features/financeiro/types'
import type { FaturamentoDiarioIndicadorResponse } from '@features/bi/types'

const dia = (dataReferencia: string, quantidadeVendas: number, valorLiquido: number) =>
  ({ dataReferencia, quantidadeVendas, valorLiquido }) as FaturamentoDiarioIndicadorResponse

const titulo = (dataVencimento: string, valorSaldo: number) =>
  ({ dataVencimento, valorSaldo }) as TituloEmAbertoResponse

describe('resumo mobile', () => {
  it('soma os canais do mesmo dia e calcula o ticket pelo total', () => {
    const total = totalDoDia([dia('2026-12-14', 1, 100), dia('2026-12-14', 3, 100), dia('2026-12-13', 1, 9)], '2026-12-14')
    expect(total).toEqual({ vendas: 4, liquido: 200, ticketMedio: 50 })
  })

  it('não inventa variação sem base', () => {
    expect(variacao(10, 0)).toBeNull()
    expect(variacao(150, 100)).toBe(50)
  })

  it('separa vencidos, hoje e próximos 7 dias', () => {
    const r = porPrazo(
      [titulo('2026-12-21', 4), titulo('2026-12-22', 100), titulo('2026-12-14', 2), titulo('2026-12-01', 1)],
      '2026-12-14',
    )
    expect([r.vencidos.total, r.hoje.total, r.proximos7.total]).toEqual([1, 2, 4])
    expect(r.lista.map((t) => t.dataVencimento)).toEqual(['2026-12-01', '2026-12-14', '2026-12-21'])
  })
})
