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
  /** Prazo usado no cálculo, quando veio do histórico de entregas. */
  prazoHistorico?: number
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

export interface PrazoEntrega {
  produtoId: number
  dias: number
  pedidos: number
}

/** Mesmo teto que a API de reposição aceita. */
export const PRAZO_MAXIMO = 180
const FOLGA_ATENCAO_DIAS = 7

/** Prazo que a consulta precisa usar para não deixar de fora produto de entrega demorada. */
export function maiorPrazo(padrao: number, prazos: PrazoEntrega[]): number {
  return Math.min(PRAZO_MAXIMO, Math.max(padrao, ...prazos.map((p) => p.dias)))
}

/**
 * Refaz, com o prazo de cada produto, o que a API calculou com um prazo único (`prazoConsulta`, o maior de todos).
 * Sem histórico vale o prazo informado na tela.
 */
export function aplicarPrazos(
  sugestoes: SugestaoReposicao[],
  prazos: PrazoEntrega[],
  opcoes: { prazoPadrao: number; prazoConsulta: number; coberturaDias: number },
): SugestaoReposicao[] {
  const porProduto = new Map(prazos.map((p) => [p.produtoId, Math.min(PRAZO_MAXIMO, p.dias)]))
  return sugestoes.flatMap((s) => {
    const historico = porProduto.get(s.produtoId)
    const prazo = historico ?? opcoes.prazoPadrao
    if (prazo === opcoes.prazoConsulta) return [{ ...s, prazoHistorico: historico }]
    if (s.diasCobertura > prazo + FOLGA_ATENCAO_DIAS) return []
    const quantidade = Math.ceil(s.consumoDiario * (prazo + opcoes.coberturaDias) - s.quantidadeDisponivel)
    if (quantidade <= 0) return []
    return [
      {
        ...s,
        quantidadeSugerida: quantidade,
        urgencia: s.diasCobertura <= prazo ? ('REPOR_AGORA' as const) : ('ATENCAO' as const),
        prazoHistorico: historico,
      },
    ]
  })
}
