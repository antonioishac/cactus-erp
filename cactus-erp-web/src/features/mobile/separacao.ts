import type { LeituraProduto } from './consultaCodigo'

export interface ItemSeparacao {
  itemId: number
  produtoId: number
  quantidade: number
  quantidadeConferida: number
}

export interface Separacao {
  vendaId: number
  itens: ItemSeparacao[]
}

export type LeituraSeparacao =
  | { tipo: 'conferir'; itemId: number; quantidade: number }
  | { tipo: 'excede' }
  | { tipo: 'fora' }

/** Soma a leitura na primeira linha do produto em que ela ainda cabe (embalagem não é fracionada). */
export function destinoNaSeparacao(itens: ItemSeparacao[], { produto, fator }: { produto: Pick<LeituraProduto['produto'], 'id'>; fator: number }): LeituraSeparacao {
  const doProduto = itens.filter((i) => i.produtoId === produto.id)
  if (doProduto.length === 0) return { tipo: 'fora' }
  for (const item of doProduto) {
    const total = Number((item.quantidadeConferida + fator).toFixed(6))
    if (total <= item.quantidade) return { tipo: 'conferir', itemId: item.itemId, quantidade: total }
  }
  return { tipo: 'excede' }
}

export const separacaoCompleta = (itens: ItemSeparacao[]) => itens.every((i) => i.quantidadeConferida === i.quantidade)
