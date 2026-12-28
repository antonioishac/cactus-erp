import type { FornecedorCotacaoResponse } from './types'

export interface OfertaCotacao {
  unitarioLiquido: number
  melhor: boolean
}

export interface LinhaMapaCotacao {
  produtoId: number
  /** Chave: id do FornecedorCotacao. Ausente = o fornecedor não cotou o produto. */
  ofertas: Record<number, OfertaCotacao>
}

/** Cruza produto × fornecedor pelo preço unitário líquido (já com desconto) e marca o menor de cada linha. */
export function montarMapaCotacao(fornecedores: FornecedorCotacaoResponse[]): LinhaMapaCotacao[] {
  const linhas = new Map<number, LinhaMapaCotacao>()
  for (const fornecedor of fornecedores) {
    for (const item of fornecedor.itens) {
      if (!item.quantidade) continue
      const linha = linhas.get(item.produtoId) ?? { produtoId: item.produtoId, ofertas: {} }
      const unitarioLiquido = item.valorTotal / item.quantidade
      const anterior = linha.ofertas[fornecedor.id]
      if (!anterior || unitarioLiquido < anterior.unitarioLiquido) {
        linha.ofertas[fornecedor.id] = { unitarioLiquido, melhor: false }
      }
      linhas.set(item.produtoId, linha)
    }
  }
  for (const linha of linhas.values()) {
    const menor = Math.min(...Object.values(linha.ofertas).map((o) => o.unitarioLiquido))
    for (const oferta of Object.values(linha.ofertas)) oferta.melhor = oferta.unitarioLiquido === menor
  }
  return [...linhas.values()]
}
