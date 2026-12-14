import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { comprasApi, estoqueApi } from '@shared/api/httpClients'
import { descontarPedidos, type ProdutoEmPedido, type SugestaoReposicao } from './pedidosPendentes'

export type { SugestaoReposicao }

export interface EstoqueParado {
  produtoId: number
  produtoNome: string
  quantidade: number
  valorImobilizado: number
  ultimaSaida: string | null
}

export function useSugestaoReposicao(empresaId: number | undefined, prazoDias = 7, coberturaDias = 30) {
  // Sem permissão ou sem o serviço de compras a sugestão continua valendo, só não desconta.
  const pendentes = useQuery({
    queryKey: ['compras-pendentes', empresaId],
    queryFn: async () => (await comprasApi.get<ProdutoEmPedido[]>('/api/v1/pedidos/pendentes', { params: { empresaId } })).data,
    enabled: empresaId !== undefined,
    retry: false,
  })
  const sugestao = useQuery({
    queryKey: ['estoque-insights-reposicao', empresaId, prazoDias, coberturaDias],
    queryFn: async () =>
      (await estoqueApi.get<SugestaoReposicao[]>('/api/v1/insights/reposicao', { params: { empresaId, prazoDias, coberturaDias } })).data,
    placeholderData: keepPreviousData,
    enabled: empresaId !== undefined,
  })
  return {
    ...sugestao,
    data: sugestao.data && descontarPedidos(sugestao.data, pendentes.data ?? []),
    semPedidos: pendentes.isError,
  }
}

export function useEstoqueParado(empresaId: number | undefined, dias = 60) {
  return useQuery({
    queryKey: ['estoque-insights-parado', empresaId, dias],
    queryFn: async () => (await estoqueApi.get<EstoqueParado[]>('/api/v1/insights/estoque-parado', { params: { empresaId, dias } })).data,
    placeholderData: keepPreviousData,
    enabled: empresaId !== undefined,
  })
}
