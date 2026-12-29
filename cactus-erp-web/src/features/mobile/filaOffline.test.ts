import { beforeEach, describe, expect, it } from 'vitest'
import {
  comPendencias,
  enfileirarConferencia,
  enfileirarTarefa,
  sincronizarOperacoes,
  useFilaOffline,
  type Operacao,
} from './filaOffline'

const fila = () => Object.values(useFilaOffline.getState().fila)

describe('fila offline de tarefas e conferência', () => {
  beforeEach(() => useFilaOffline.setState({ fila: {}, tarefas: {}, separacoes: {} }))

  it('junta as leituras da venda numa só entrada com os totais', async () => {
    enfileirarConferencia('u', 1, 9, [{ itemId: 1, quantidade: 1 }], false)
    enfileirarConferencia('u', 1, 9, [{ itemId: 1, quantidade: 2 }], false)
    enfileirarConferencia('u', 1, 9, [], true)
    const venda = { vendaId: 9, itens: [{ itemId: 1, produtoId: 7, quantidade: 2, quantidadeConferida: 0 }] }
    expect(comPendencias(venda, fila()[0]).itens[0]!.quantidadeConferida).toBe(2)
    const enviados: Operacao[] = []
    await sincronizarOperacoes('u', 1, async (p) => void enviados.push(p))
    expect(enviados).toMatchObject([{ itens: { 1: 2 }, concluir: true }])
    expect(fila()).toEqual([])
  })

  it('guarda a conclusão sem rede e marca a recusada', async () => {
    enfileirarTarefa('u', 1, 3, { quantidade: 4 })
    await sincronizarOperacoes('u', 1, async () => Promise.reject({}))
    expect(fila()[0]!.erro).toBeUndefined()
    await sincronizarOperacoes('u', 1, async () => Promise.reject({ status: 422, message: 'código divergente' }))
    expect(fila()[0]!.erro).toBe('código divergente')
  })
})
