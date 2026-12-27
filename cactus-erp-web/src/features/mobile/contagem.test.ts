import { describe, expect, it } from 'vitest'
import type { InventarioFisicoItemResponse } from '@features/estoque/types'
import type { ProdutoResponse } from '@features/produtos/types'
import { destinoDaLeitura, somarQuantidade } from './contagem'

const item = (id: number, produtoId: number) => ({ id, produtoId, quantidadeSistema: 0 }) as InventarioFisicoItemResponse
const lido = { produto: { id: 7 } as ProdutoResponse, fator: 12 }

describe('contagem pelo coletor', () => {
  it('soma na linha única, pede o lote ou avisa que está fora', () => {
    expect(destinoDaLeitura([item(1, 7), item(2, 8)], lido)).toMatchObject({ tipo: 'somar', fator: 12, item: { id: 1 } })
    expect(destinoDaLeitura([item(1, 7), item(2, 7)], lido).tipo).toBe('escolher')
    expect(destinoDaLeitura([item(2, 8)], lido).tipo).toBe('fora')
  })

  it('soma sem erro de ponto flutuante', () => {
    expect(somarQuantidade(undefined, 1)).toBe(1)
    expect(somarQuantidade(0.1, 0.2)).toBe(0.3)
  })
})
