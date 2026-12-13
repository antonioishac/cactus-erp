import { describe, expect, it } from 'vitest'
import { formatarParcela, limparFiltro, totalizarRecebiveis } from './recebivelCartao'
import type { RecebivelCartaoResponse } from './types'

const rec = (extra: Partial<RecebivelCartaoResponse>): RecebivelCartaoResponse =>
  ({ id: 1, valorBruto: 0, valorTaxa: 0, valorLiquido: 0, situacao: 'A_RECEBER', ...extra }) as RecebivelCartaoResponse

describe('recebíveis de cartão', () => {
  it('totaliza ignorando cancelados e sem erro de ponto flutuante', () => {
    const totais = totalizarRecebiveis([
      rec({ valorBruto: 0.1, valorTaxa: 0.01, valorLiquido: 0.09 }),
      rec({ valorBruto: 0.2, valorTaxa: 0.02, valorLiquido: 0.18 }),
      rec({ valorBruto: 999, valorTaxa: 9, valorLiquido: 990, situacao: 'CANCELADO' }),
    ])
    expect(totais).toEqual({ bruto: 0.3, taxa: 0.03, liquido: 0.27 })
  })

  it('formata parcela', () => {
    expect(formatarParcela(1, 1)).toBe('À vista')
    expect(formatarParcela(2, 5)).toBe('2/5')
  })

  it('limpa filtros vazios mas mantém false', () => {
    expect(limparFiltro({ nsu: '', bandeira: undefined, conciliado: false, situacao: 'RECEBIDO' })).toEqual({
      conciliado: false,
      situacao: 'RECEBIDO',
    })
  })
})
