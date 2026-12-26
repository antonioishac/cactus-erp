import { describe, expect, it } from 'vitest'
import type { Ordem } from './ordens'
import { atrasada, porUrgencia, progresso } from './painel'

const ordem = (id: number, dataPrevista: string | null, produzida = 0) =>
  ({
    id,
    dataPrevista,
    quantidadePlanejada: 10,
    quantidadeProduzida: produzida,
    quantidadeRefugo: 0,
  }) as Ordem

describe('painel de produção', () => {
  it('ordena por data, sem data no fim', () => {
    const lista = porUrgencia([ordem(1, null), ordem(2, '2026-02-01'), ordem(3, '2026-01-01')])
    expect(lista.map((o) => o.id)).toEqual([3, 2, 1])
  })

  it('marca atraso só antes de hoje e limita o progresso', () => {
    expect(atrasada(ordem(1, '2026-01-01'), '2026-01-02')).toBe(true)
    expect(atrasada(ordem(1, '2026-01-02'), '2026-01-02')).toBe(false)
    expect(progresso(ordem(1, null, 25))).toBe(100)
  })
})
