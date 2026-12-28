import { describe, expect, it } from 'vitest'
import { adiadosVigentes, ordenarPorLucroPerdido } from './estoqueBaixo'

const item = (produtoId: number, consumoDiario: number) => ({
  produtoId,
  produtoNome: `P${produtoId}`,
  quantidadeDisponivel: 0,
  consumoDiario,
  diasCobertura: 0,
  quantidadeSugerida: 1,
  urgencia: 'REPOR_AGORA' as const,
})

describe('estoque baixo', () => {
  it('ordena pela venda em risco por dia, sem preço por último', () => {
    const r = ordenarPorLucroPerdido([item(1, 10), item(2, 1), item(3, 50)], new Map([[1, 2], [2, 100]]))
    expect(r.map((x) => x.produtoId)).toEqual([2, 1, 3])
    expect(r[0]?.vendaPorDia).toBe(100)
  })

  it('ordena pelo lucro perdido quando há custo', () => {
    const r = ordenarPorLucroPerdido([item(1, 1), item(2, 1)], new Map([[1, 100], [2, 50]]), new Map([[1, 90], [2, 10]]))
    expect(r.map((x) => x.produtoId)).toEqual([2, 1])
    expect(r[0]?.lucroPorDia).toBe(40)
  })

  it('descarta adiamentos vencidos', () => {
    expect(adiadosVigentes({ '1': '2026-12-24', '2': '2026-12-25' }, '2026-12-24')).toEqual({ '2': '2026-12-25' })
  })
})
