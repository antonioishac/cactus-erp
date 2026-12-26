import type { ReposicaoDeposito } from '@features/estoque/pontosReposicao'
import type { SugestaoReposicao } from '@features/estoque/pedidosPendentes'

export interface UltimaCompra {
  produtoId: number
  fornecedorId: number
  valorUnitario: number
  unidadeCompraId: number | null
  fatorConversaoEstoque: number | null
}

export interface LinhaSugestao {
  produtoId: number
  produtoNome: string
  disponivel: number
  /** Na unidade de estoque. */
  sugerido: number
  compra?: UltimaCompra
}

/**
 * Junta o ponto de pedido (somado por produto) com o que a previsão de consumo manda repor agora.
 * Os dois já chegam descontados do que está a caminho; o ponto de pedido prevalece.
 */
export function montarSugestoes(
  pontos: ReposicaoDeposito[],
  previsao: SugestaoReposicao[],
  compras: UltimaCompra[],
): LinhaSugestao[] {
  const linhas = new Map<number, LinhaSugestao>()
  for (const p of pontos) {
    const l = linhas.get(p.produtoId) ?? { produtoId: p.produtoId, produtoNome: p.produtoNome, disponivel: 0, sugerido: 0 }
    l.disponivel += p.quantidadeDisponivel
    l.sugerido += p.quantidadeSugerida
    linhas.set(p.produtoId, l)
  }
  for (const s of previsao) {
    if (s.urgencia !== 'REPOR_AGORA' || linhas.has(s.produtoId)) continue
    linhas.set(s.produtoId, {
      produtoId: s.produtoId,
      produtoNome: s.produtoNome,
      disponivel: s.quantidadeDisponivel,
      sugerido: s.quantidadeSugerida,
    })
  }
  const porProduto = new Map(compras.map((c) => [c.produtoId, c]))
  return [...linhas.values()].filter((l) => l.sugerido > 0).map((l) => ({ ...l, compra: porProduto.get(l.produtoId) }))
}

/** Fornecedores em grupos; o grupo sem fornecedor (`undefined`) vai por último. */
export function agruparPorFornecedor(linhas: LinhaSugestao[]): [number | undefined, LinhaSugestao[]][] {
  const grupos = new Map<number | undefined, LinhaSugestao[]>()
  for (const l of linhas) {
    const id = l.compra?.fornecedorId
    grupos.set(id, [...(grupos.get(id) ?? []), l])
  }
  return [...grupos].sort(([a], [b]) => Number(a === undefined) - Number(b === undefined))
}

/** Compra na mesma embalagem da última vez, arredondando para cima. */
export function itemDoPedido(compra: UltimaCompra, quantidadeEstoque: number) {
  const fator = compra.fatorConversaoEstoque || 1
  return {
    produtoId: compra.produtoId,
    unidadeCompraId: compra.unidadeCompraId ?? undefined,
    fatorConversaoEstoque: fator,
    quantidade: Math.ceil(Math.round((quantidadeEstoque / fator) * 1e6) / 1e6),
    valorUnitario: compra.valorUnitario,
  }
}
