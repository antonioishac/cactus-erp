import { describe, expect, it } from 'vitest'
import type { Alerta } from './alertas'
import { montarSincronizacao } from './historicoModelo'

const alerta = (chave: string, itens: Alerta['itens'], grave = true): Alerta => ({ chave, titulo: `T ${chave}`, grave, itens })

describe('montarSincronizacao', () => {
  it('uma linha por item, com a chave do navegador e o detalhe juntando valor', () => {
    const r = montarSincronizacao(
      [alerta('pagar-hoje', [{ chave: 7, titulo: 'Aluguel', detalhe: 'Vence 16/12', valor: 'R$ 1.000,00' }])],
      ['pagar-hoje', 'pagar-hoje', 'parados'],
    )
    expect(r.tiposAvaliados).toEqual(['pagar-hoje', 'parados'])
    expect(r.itens).toEqual([
      { tipo: 'pagar-hoje', chave: 'Aluguel|7', titulo: 'Aluguel', detalhe: 'Vence 16/12 · R$ 1.000,00', grave: true },
    ])
  })

  it('usa a identidade quando o item tem uma e respeita os limites do servidor', () => {
    const longo = 'x'.repeat(300)
    const itens = Array.from({ length: 600 }, (_, n) => ({ chave: n, titulo: longo, valor: '', identidade: 'id' + n }))
    const r = montarSincronizacao([alerta('precos', itens, false)], ['precos'])
    expect(r.itens).toHaveLength(500)
    expect(r.itens[0]?.chave.length).toBeLessThanOrEqual(120)
    expect(r.itens[0]?.titulo.length).toBe(200)
    expect(r.itens[0]?.detalhe).toBeUndefined()
    expect(r.itens[0]?.grave).toBe(false)
  })

  it('sem alertas e com tipos avaliados manda lista vazia (resolve o que sumiu)', () => {
    expect(montarSincronizacao([], ['reposicao'])).toEqual({ tiposAvaliados: ['reposicao'], itens: [] })
  })
})
