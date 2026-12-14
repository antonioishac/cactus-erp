import { useQuery } from '@tanstack/react-query'
import { estoqueApi } from '@shared/api/httpClients'

export interface SugestaoReposicao {
  produtoId: number
  produtoNome: string
  quantidadeDisponivel: number
  consumoDiario: number
  diasCobertura: number
  quantidadeSugerida: number
  urgencia: 'REPOR_AGORA' | 'ATENCAO'
}

export interface EstoqueParado {
  produtoId: number
  produtoNome: string
  quantidade: number
  valorImobilizado: number
  ultimaSaida: string | null
}

export function useSugestaoReposicao(empresaId: number | undefined, prazoDias = 7, coberturaDias = 30) {
  return useQuery({
    queryKey: ['estoque-insights-reposicao', empresaId, prazoDias, coberturaDias],
    queryFn: async () =>
      (await estoqueApi.get<SugestaoReposicao[]>('/api/v1/insights/reposicao', { params: { empresaId, prazoDias, coberturaDias } })).data,
    enabled: empresaId !== undefined,
  })
}

export function useEstoqueParado(empresaId: number | undefined, dias = 60) {
  return useQuery({
    queryKey: ['estoque-insights-parado', empresaId, dias],
    queryFn: async () => (await estoqueApi.get<EstoqueParado[]>('/api/v1/insights/estoque-parado', { params: { empresaId, dias } })).data,
    enabled: empresaId !== undefined,
  })
}
