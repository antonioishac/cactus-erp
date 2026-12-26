import { describe, expect, it } from 'vitest'
import { agruparPorFornecedor, itemDoPedido, montarSugestoes } from './sugestaoCompra'

const ponto = (produtoId: number, depositoId: number, quantidadeSugerida: number) =>
  ({ produtoId, produtoNome: `P${produtoId}`, depositoId, quantidadeDisponivel: 1, quantidadeSugerida }) as never
const compra = { produtoId: 1, fornecedorId: 9, valorUnitario: 24, unidadeCompraId: 3, fatorConversaoEstoque: 12 }

describe('sugestão de compra', () => {
  it('soma depósitos, não duplica com a previsão e separa quem não tem fornecedor', () => {
    const linhas = montarSugestoes(
      [ponto(1, 1, 5), ponto(1, 2, 8), ponto(2, 1, 0)],
      [
        { produtoId: 1, urgencia: 'REPOR_AGORA', quantidadeSugerida: 99 } as never,
        { produtoId: 2, urgencia: 'REPOR_AGORA', quantidadeSugerida: 99 } as never,
        { produtoId: 3, urgencia: 'REPOR_AGORA', quantidadeSugerida: 4, quantidadeDisponivel: 0 } as never,
        { produtoId: 4, urgencia: 'ATENCAO', quantidadeSugerida: 4 } as never,
      ],
      [compra],
    )
    expect(linhas.map((l) => [l.produtoId, l.sugerido])).toEqual([[1, 13], [3, 4]])
    expect(agruparPorFornecedor([...linhas].reverse()).map(([f]) => f)).toEqual([9, undefined])
  })

  it('arredonda para a embalagem da última compra', () => {
    expect(itemDoPedido(compra, 13)).toMatchObject({ quantidade: 2, fatorConversaoEstoque: 12, valorUnitario: 24 })
  })
})
