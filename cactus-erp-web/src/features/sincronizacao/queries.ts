import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { criarClienteLoja, listarClientesLoja, listarIncidentesPdv, listarIntervencoesPdv, listarLotes, listarRegistros, reprocessarRegistro } from './api'
import type { ClienteLojaRequest, IncidentesFiltro, LotesFiltro, RegistrosFiltro } from './types'

const QUERY_KEY_LOTES = ['sincronizacao-lotes'] as const
const QUERY_KEY_REGISTROS = ['sincronizacao-registros'] as const
const QUERY_KEY_CLIENTES_LOJA = ['sincronizacao-clientes-loja'] as const

export function useLotesSincronizacao(filtro: LotesFiltro, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_LOTES, filtro, pagina, tamanho],
    queryFn: () => listarLotes(filtro, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useRegistrosSincronizacao(filtro: RegistrosFiltro, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_REGISTROS, filtro, pagina, tamanho],
    queryFn: () => listarRegistros(filtro, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useReprocessarRegistro() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => reprocessarRegistro(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_REGISTROS }),
  })
}

export function useClientesLoja() {
  return useQuery({ queryKey: QUERY_KEY_CLIENTES_LOJA, queryFn: listarClientesLoja })
}

export function useCriarClienteLoja() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: ClienteLojaRequest) => criarClienteLoja(request),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_CLIENTES_LOJA }),
  })
}

export function useIncidentesPdv(filtro: IncidentesFiltro, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: ['sincronizacao-incidentes-pdv', filtro, pagina, tamanho],
    queryFn: () => listarIncidentesPdv(filtro, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
    refetchInterval: 30_000,
  })
}

export function useIntervencoesPdv(filtro: IncidentesFiltro, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: ['sincronizacao-intervencoes-pdv', filtro, pagina, tamanho],
    queryFn: () => listarIntervencoesPdv(filtro, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
    refetchInterval: 30_000,
  })
}
