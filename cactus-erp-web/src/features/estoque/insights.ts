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
  /** nulo sem a permissão CUSTO_CONSULTAR */
  valorImobilizado: number | null
  ultimaSaida: string | null
  sugestao: Sugestao
  motivo: string
}

export type Sugestao = 'ACOMPANHAR' | 'PROMOCAO' | 'TRANSFERENCIA' | 'DEVOLUCAO'

export interface VencimentoLote {
  loteId: number
  codigo: string
  produtoId: number
  produtoNome: string
  depositoId: number
  depositoNome: string
  dataValidade: string
  diasParaVencer: number
  quantidade: number
  valorEmRisco: number | null
  sugestao: Sugestao
  motivo: string
}

export function useVencimentos(empresaId: number | undefined, dias = 30) {
  return useQuery({
    queryKey: ['estoque-insights-vencimento', empresaId, dias],
    queryFn: async () =>
      (await estoqueApi.get<{ content: VencimentoLote[]; totalElements: number }>('/api/v1/lotes/vencimento', {
        params: { empresaId, dias, size: 500 },
      })).data,
    placeholderData: keepPreviousData,
    enabled: empresaId !== undefined,
  })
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

export interface PerdaSuspeita {
  dimensao: 'PRODUTO' | 'TURNO' | 'DEPOSITO'
  produtoId: number | null
  chave: string
  ocorrencias: number
  produtos: number
  quantidade: number | null
  /** nulo sem a permissão CUSTO_CONSULTAR */
  valor: number | null
}

export function usePerdasSuspeitas(empresaId: number | undefined, dias = 180) {
  return useQuery({
    queryKey: ['estoque-insights-perdas', empresaId, dias],
    queryFn: async () =>
      (await estoqueApi.get<PerdaSuspeita[]>('/api/v1/insights/perdas-suspeitas', { params: { empresaId, dias } })).data,
    placeholderData: keepPreviousData,
    enabled: empresaId !== undefined,
  })
}

export function useEstoqueParado(empresaId: number | undefined, dias = 60) {
  return useQuery({
    queryKey: ['estoque-insights-parado', empresaId, dias],
    queryFn: async () => (await estoqueApi.get<EstoqueParado[]>('/api/v1/insights/estoque-parado', { params: { empresaId, dias } })).data,
    placeholderData: keepPreviousData,
    enabled: empresaId !== undefined,
  })
}
