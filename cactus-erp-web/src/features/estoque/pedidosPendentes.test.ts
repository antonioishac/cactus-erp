import { describe, expect, it } from 'vitest'
import { descontarPedidos, type SugestaoReposicao } from './pedidosPendentes'

const sugestao = (produtoId: number, quantidadeSugerida: number): SugestaoReposicao => ({
  produtoId,
  produtoNome: `P${produtoId}`,
  quantidadeDisponivel: 1,
  consumoDiario: 1,
  diasCobertura: 1,
  quantidadeSugerida,
  urgencia: 'REPOR_AGORA',
})

describe('descontarPedidos', () => {
  it('desconta o que está a caminho sem ficar negativo nem sumir com o item', () => {
    const resultado = descontarPedidos(
      [sugestao(1, 30), sugestao(2, 10), sugestao(3, 5)],
      [
        { produtoId: 1, quantidade: 12.5, previsao: '2026-12-20' },
        { produtoId: 2, quantidade: 40, previsao: null },
      ],
    )
    expect(resultado.map((r) => r.quantidadeSugerida)).toEqual([18, 0, 5])
    expect(resultado[0]?.previsao).toBe('2026-12-20')
    expect(resultado[2]?.emPedido).toBeUndefined()
  })
})
