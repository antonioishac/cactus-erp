import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { comprasApi, estoqueApi } from '@shared/api/httpClients'
import {
  aplicarPrazos,
  descontarPedidos,
  maiorPrazo,
  type PrazoEntrega,
  type ProdutoEmPedido,
  type SugestaoReposicao,
} from './pedidosPendentes'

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
  const prazos = useQuery({
    queryKey: ['compras-prazos', empresaId],
    queryFn: async () => (await comprasApi.get<PrazoEntrega[]>('/api/v1/pedidos/prazos', { params: { empresaId } })).data,
    enabled: empresaId !== undefined,
    retry: false,
  })
  const prazoConsulta = maiorPrazo(prazoDias, prazos.data ?? [])
  const sugestao = useQuery({
    queryKey: ['estoque-insights-reposicao', empresaId, prazoConsulta, coberturaDias],
    queryFn: async () =>
      (await estoqueApi.get<SugestaoReposicao[]>('/api/v1/insights/reposicao', {
        params: { empresaId, prazoDias: prazoConsulta, coberturaDias, limite: 500 },
      })).data,
    placeholderData: keepPreviousData,
    // espera o histórico (ou a falha dele) para não calcular duas vezes
    enabled: empresaId !== undefined && !prazos.isLoading,
  })
  return {
    ...sugestao,
    isLoading: sugestao.isLoading || prazos.isLoading,
    data:
      sugestao.data &&
      descontarPedidos(
        aplicarPrazos(sugestao.data, prazos.data ?? [], { prazoPadrao: prazoDias, prazoConsulta, coberturaDias }),
        pendentes.data ?? [],
      ),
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
