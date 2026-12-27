import { beforeEach, describe, expect, it, vi } from 'vitest'
import { enfileirar, sincronizar, useFilaContagem, type Pendente } from './filaContagem'

const p = (itemId: number, quantidade: number): Pendente => ({
  usuarioId: 'u',
  empresaId: 1,
  inventarioId: 9,
  itemId,
  quantidade,
})
const fila = () => Object.values(useFilaContagem.getState().fila)

describe('fila da contagem offline', () => {
  beforeEach(() => useFilaContagem.setState({ fila: {}, salvos: {} }))

  it('manda uma vez só o último total da linha', async () => {
    enfileirar(p(1, 1))
    enfileirar(p(1, 2))
    const enviar = vi.fn<(x: Pendente) => Promise<void>>(async () => {})
    await Promise.all([sincronizar('u', 1, enviar), sincronizar('u', 1, enviar)])
    expect(enviar.mock.calls.map(([x]) => x.quantidade)).toEqual([2])
    expect(fila()).toEqual([])
  })

  it('mantém sem rede, marca o recusado e não envia o de outra empresa', async () => {
    enfileirar(p(1, 1))
    await sincronizar('u', 1, async () => Promise.reject({}))
    expect(fila()[0]!.erro).toBeUndefined()
    await sincronizar('u', 2, async () => Promise.reject({ status: 409 }))
    expect(fila()[0]!.erro).toBeUndefined()
    await sincronizar('u', 1, async () => Promise.reject({ status: 409, message: 'finalizado' }))
    expect(fila()[0]!.erro).toBe('finalizado')
  })

  it('recontagem durante o envio segue para o servidor', async () => {
    enfileirar(p(1, 1))
    const enviados: number[] = []
    await sincronizar('u', 1, async (x) => {
      enviados.push(x.quantidade)
      if (x.quantidade === 1) enfileirar(p(1, 5))
    })
    expect(enviados).toEqual([1, 5])
  })
})
