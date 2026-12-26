import { describe, expect, it } from 'vitest'
import type { ProdutoResponse, ProdutosFiltro } from '@features/produtos/types'
import { buscarPorCodigo } from './consultaCodigo'

const produto = { id: 1, codigoInterno: 'A1', codigosBarras: [{ codigo: '789', fator: 12 }] } as ProdutoResponse
const listar = async (f: ProdutosFiltro) => (f.gtin === '789' || f.codigoInterno === 'A1' ? [produto] : [])

describe('buscarPorCodigo', () => {
  it('lê embalagem com o fator e cai para o código interno', async () => {
    expect((await buscarPorCodigo(' 789 ', listar))?.fator).toBe(12)
    expect((await buscarPorCodigo('A1', listar))?.fator).toBe(1)
  })
  it('devolve nulo quando não acha ou o código está vazio', async () => {
    expect(await buscarPorCodigo('000', listar)).toBeNull()
    expect(await buscarPorCodigo('  ', listar)).toBeNull()
  })
})
