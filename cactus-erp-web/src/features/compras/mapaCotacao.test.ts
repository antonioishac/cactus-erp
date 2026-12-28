import { describe, expect, it } from 'vitest'
import { montarMapaCotacao } from './mapaCotacao'
import type { FornecedorCotacaoResponse } from './types'

const fornecedor = (id: number, itens: [produtoId: number, quantidade: number, valorTotal: number][]) =>
  ({
    id,
    itens: itens.map(([produtoId, quantidade, valorTotal]) => ({ produtoId, quantidade, valorTotal })),
  }) as FornecedorCotacaoResponse

describe('montarMapaCotacao', () => {
  it('marca o menor unitário líquido por produto e deixa vazio quem não cotou', () => {
    const [a, b] = montarMapaCotacao([fornecedor(1, [[10, 2, 20]]), fornecedor(2, [[10, 10, 90], [11, 1, 5]])])

    expect(a!.ofertas[1]).toEqual({ unitarioLiquido: 10, melhor: false })
    expect(a!.ofertas[2]).toEqual({ unitarioLiquido: 9, melhor: true })
    expect(b!.ofertas[1]).toBeUndefined()
    expect(b!.ofertas[2]!.melhor).toBe(true)
  })
})
