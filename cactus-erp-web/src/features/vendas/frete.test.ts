import { beforeEach, describe, expect, it, vi } from 'vitest'

const get = vi.fn()

vi.mock('@shared/api/httpClients', () => ({
  cadastroBaseApi: {},
  estoqueApi: {},
  vendasApi: { get: (...args: unknown[]) => get(...args) },
}))

import { buscarFreteVenda } from './api'

describe('buscarFreteVenda', () => {
  beforeEach(() => get.mockReset())

  it('204 (venda sem frete) devolve null sem lançar erro', async () => {
    get.mockResolvedValue({ status: 204, data: '' })
    await expect(buscarFreteVenda(7)).resolves.toBeNull()
    expect(get).toHaveBeenCalledWith('/api/v1/vendas/7/frete')
  })

  it('200 devolve o frete', async () => {
    const frete = { id: 3, placa: 'ABC1D23', ufPlaca: 'PE' }
    get.mockResolvedValue({ status: 200, data: frete })
    await expect(buscarFreteVenda(7)).resolves.toEqual(frete)
  })

  it('404 (venda inexistente) continua sendo erro', async () => {
    get.mockImplementationOnce(() => Promise.reject(Object.assign(new Error('Venda não encontrada'), { status: 404 })))
    await expect(buscarFreteVenda(999)).rejects.toMatchObject({ status: 404 })
  })
})
