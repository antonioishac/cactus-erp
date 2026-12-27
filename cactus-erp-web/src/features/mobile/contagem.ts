import type { InventarioFisicoItemResponse } from '@features/estoque/types'
import type { LeituraProduto } from './consultaCodigo'

export type LeituraContagem =
  | { tipo: 'somar'; item: InventarioFisicoItemResponse; fator: number }
  | { tipo: 'escolher'; itens: InventarioFisicoItemResponse[] }
  | { tipo: 'fora' }

/** Decide o que a leitura faz no inventário: soma na linha única, pede o lote ou avisa que o produto não está nele. */
export function destinoDaLeitura(itens: InventarioFisicoItemResponse[], { produto, fator }: LeituraProduto): LeituraContagem {
  const doProduto = itens.filter((i) => i.produtoId === produto.id)
  if (doProduto.length === 0) return { tipo: 'fora' }
  if (doProduto.length > 1) return { tipo: 'escolher', itens: doProduto }
  return { tipo: 'somar', item: doProduto[0]!, fator }
}

export const somarQuantidade = (atual: number | undefined, fator: number) => Number(((atual ?? 0) + fator).toFixed(6))
