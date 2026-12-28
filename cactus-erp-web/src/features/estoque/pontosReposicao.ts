import { comprasApi, estoqueApi } from '@shared/api/httpClients'
import type { ProdutoEmPedido } from './pedidosPendentes'

export interface PontoReposicao {
  id: number
  produtoId: number
  produtoNome: string
  depositoId: number
  depositoNome: string
  estoqueMinimo: number | null
  estoqueMaximo: number | null
  pontoPedido: number | null
}

export interface ReposicaoDeposito {
  produtoId: number
  produtoNome: string
  depositoId: number
  depositoNome: string
  quantidadeDisponivel: number
  estoqueMinimo: number | null
  pontoPedido: number
  estoqueMaximo: number | null
  quantidadeSugerida: number
  emPedido?: number
}

export type Parametros = Partial<Pick<PontoReposicao, 'estoqueMinimo' | 'estoqueMaximo' | 'pontoPedido'>>

export async function listarReposicao(empresaId: number, depositoId?: number) {
  const { data } = await estoqueApi.get<ReposicaoDeposito[]>('/api/v1/pontos-reposicao/reposicao', {
    params: { empresaId, depositoId },
  })
  return data
}

export interface SugestaoTransferencia {
  produtoId: number
  depositoId: number
  origemEmpresaId: number
  origemDepositoId: number
  origemDepositoNome: string
  quantidade: number
}

export async function listarTransferencias(empresaId: number, depositoId?: number) {
  const { data } = await estoqueApi.get<SugestaoTransferencia[]>('/api/v1/pontos-reposicao/reposicao/entre-filiais', {
    params: { empresaId, depositoId },
  })
  return data
}

export async function listarPontos(empresaId: number, depositoId: number | undefined, page: number) {
  const { data } = await estoqueApi.get<{ conteudo: PontoReposicao[]; totalElementos: number }>(
    '/api/v1/pontos-reposicao',
    { params: { empresaId, depositoId, page, size: 20 } },
  )
  return data
}

export async function salvarPonto(produtoId: number, depositoId: number, p: Parametros) {
  await estoqueApi.put(`/api/v1/pontos-reposicao/produto/${produtoId}/deposito/${depositoId}`, {
    estoqueMinimo: p.estoqueMinimo,
    estoqueMaximo: p.estoqueMaximo,
    pontoPedido: p.pontoPedido,
  })
}

export async function excluirPonto(produtoId: number, depositoId: number) {
  await estoqueApi.delete(`/api/v1/pontos-reposicao/produto/${produtoId}/deposito/${depositoId}`)
}

export async function listarPendentes(empresaId: number) {
  return (await comprasApi.get<ProdutoEmPedido[]>('/api/v1/pedidos/pendentes', { params: { empresaId } })).data
}

/** O pedido de compra é por produto: abate uma vez só, na ordem das linhas (a mais urgente primeiro). */
export function descontarPendentes(linhas: ReposicaoDeposito[], pendentes: ProdutoEmPedido[]): ReposicaoDeposito[] {
  const saldo = new Map(pendentes.map((p) => [p.produtoId, p.quantidade]))
  return linhas.map((l) => {
    const usado = Math.min(saldo.get(l.produtoId) ?? 0, l.quantidadeSugerida)
    if (usado <= 0) return l
    saldo.set(l.produtoId, saldo.get(l.produtoId)! - usado)
    return { ...l, emPedido: usado, quantidadeSugerida: l.quantidadeSugerida - usado }
  })
}
