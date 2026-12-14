export interface SugestaoReposicao {
  produtoId: number
  produtoNome: string
  quantidadeDisponivel: number
  consumoDiario: number
  diasCobertura: number
  quantidadeSugerida: number
  urgencia: 'REPOR_AGORA' | 'ATENCAO'
  /** Quantidade já pedida ao fornecedor e ainda não recebida (preenchida no navegador). */
  emPedido?: number
  previsao?: string | null
}

export interface ProdutoEmPedido {
  produtoId: number
  quantidade: number
  previsao: string | null
}

/** Desconta da sugestão o que já está a caminho. O item continua na lista: o estoque segue baixo até chegar. */
export function descontarPedidos(sugestoes: SugestaoReposicao[], pendentes: ProdutoEmPedido[]): SugestaoReposicao[] {
  const porProduto = new Map(pendentes.map((p) => [p.produtoId, p]))
  return sugestoes.map((s) => {
    const pedido = porProduto.get(s.produtoId)
    if (!pedido) return s
    return {
      ...s,
      emPedido: pedido.quantidade,
      previsao: pedido.previsao,
      quantidadeSugerida: Math.max(0, Math.ceil(s.quantidadeSugerida - pedido.quantidade)),
    }
  })
}
