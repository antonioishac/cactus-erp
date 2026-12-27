import { describe, expect, it } from 'vitest'
import type { LeituraProduto } from './consultaCodigo'
import { destinoNaSeparacao, separacaoCompleta } from './separacao'

const leitura = (id: number, fator: number) => ({ produto: { id }, fator }) as LeituraProduto
const item = { itemId: 1, produtoId: 7, quantidade: 12, quantidadeConferida: 11 }

describe('separação', () => {
  it('soma até o pedido e recusa o excesso', () => {
    expect(destinoNaSeparacao([item], leitura(7, 1))).toEqual({ tipo: 'conferir', itemId: 1, quantidade: 12 })
    expect(destinoNaSeparacao([item], leitura(7, 12))).toEqual({ tipo: 'excede' })
    expect(destinoNaSeparacao([item], leitura(8, 1))).toEqual({ tipo: 'fora' })
    expect(separacaoCompleta([item])).toBe(false)
  })
})
