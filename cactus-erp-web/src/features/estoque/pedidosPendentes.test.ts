import { describe, expect, it } from 'vitest'
import { aplicarPrazos, descontarPedidos, maiorPrazo, type SugestaoReposicao } from './pedidosPendentes'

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

describe('aplicarPrazos', () => {
  const base = { ...sugestao(1, 0), consumoDiario: 2, quantidadeDisponivel: 40, diasCobertura: 20 }

  it('usa o prazo de cada produto e tira quem não precisa comprar ainda', () => {
    const prazos = [{ produtoId: 1, dias: 25, pedidos: 3 }]
    expect(maiorPrazo(7, prazos)).toBe(25)
    const resultado = aplicarPrazos(
      [{ ...base, quantidadeSugerida: 70 }, { ...base, produtoId: 2 }],
      prazos,
      { prazoPadrao: 7, prazoConsulta: 25, coberturaDias: 30 },
    )
    // o produto 2, com prazo de 7 dias, ainda dura 20: fica de fora
    expect(resultado.map((r) => [r.produtoId, r.quantidadeSugerida, r.prazoHistorico])).toEqual([[1, 70, 25]])
  })

  it('recalcula quantidade e urgência quando o prazo do produto é menor que o da consulta', () => {
    const resultado = aplicarPrazos([base], [{ produtoId: 1, dias: 15, pedidos: 1 }], {
      prazoPadrao: 7,
      prazoConsulta: 60,
      coberturaDias: 30,
    })
    expect(resultado[0]?.quantidadeSugerida).toBe(50)
    expect(resultado[0]?.urgencia).toBe('ATENCAO')
  })
})
