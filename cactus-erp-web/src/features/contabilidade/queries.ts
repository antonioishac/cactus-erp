import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  aplicarPlanoPadrao,
  atualizarCentroCusto,
  atualizarPlanoConta,
  atualizarRegra,
  buscarBalancete,
  buscarLancamento,
  buscarPlanoConta,
  buscarRazao,
  criarCentroCusto,
  criarLancamento,
  criarPlanoConta,
  criarRegra,
  descartarPendencia,
  listarPendencias,
  listarEnvios,
  reenviarEnvio,
  reprocessarPendencia,
  reprocessarPendencias,
  estornarLancamento,
  excluirCentroCusto,
  excluirPlanoConta,
  excluirRegra,
  listarCentrosCusto,
  listarLancamentos,
  listarPlanoContas,
  listarRegras,
  listarTodasContas,
  listarTodosCentrosCusto,
} from './api'
import type {
  CentroCustoRequest,
  EstornarLancamentoRequest,
  LancamentoContabilRequest,
  LancamentosFiltro,
  PlanoContaRequest,
  RegraContabilizacaoRequest,
  RegrasFiltro,
} from './types'

const QUERY_KEY_PLANO_CONTAS = ['plano-contas'] as const
const queryKeyPlanoConta = (id: number) => ['plano-contas', id] as const
const QUERY_KEY_CENTROS_CUSTO = ['centros-custo'] as const
const QUERY_KEY_LANCAMENTOS = ['lancamentos-contabeis'] as const
const queryKeyLancamento = (id: number) => ['lancamentos-contabeis', id] as const

// --- Plano de Contas ---

export function usePlanoContas(empresaId: number, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_PLANO_CONTAS, empresaId, pagina, tamanho],
    queryFn: () => listarPlanoContas(empresaId, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useAplicarPlanoPadrao() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: aplicarPlanoPadrao,
    onSuccess: () => queryClient.invalidateQueries(),
  })
}

export function useTodasContas(empresaId: number) {
  return useQuery({
    queryKey: ['plano-contas-todas', empresaId],
    queryFn: () => listarTodasContas(empresaId),
    staleTime: 2 * 60_000,
  })
}

export function usePlanoConta(id: number | undefined) {
  return useQuery({
    queryKey: queryKeyPlanoConta(id ?? -1),
    queryFn: () => buscarPlanoConta(id as number),
    enabled: id !== undefined,
  })
}

export function useCriarPlanoConta() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: PlanoContaRequest) => criarPlanoConta(request),
    onSuccess: (criada) => {
      queryClient.setQueryData(queryKeyPlanoConta(criada.id), criada)
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_PLANO_CONTAS })
      queryClient.invalidateQueries({ queryKey: ['plano-contas-todas'] })
    },
  })
}

export function useAtualizarPlanoConta() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, request }: { id: number; request: PlanoContaRequest }) => atualizarPlanoConta(id, request),
    onSuccess: (atualizada) => {
      queryClient.setQueryData(queryKeyPlanoConta(atualizada.id), atualizada)
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_PLANO_CONTAS })
      queryClient.invalidateQueries({ queryKey: ['plano-contas-todas'] })
    },
  })
}

export function useExcluirPlanoConta() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => excluirPlanoConta(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_PLANO_CONTAS })
      queryClient.invalidateQueries({ queryKey: ['plano-contas-todas'] })
    },
  })
}

// --- Centro de Custo ---

export function useCentrosCusto(empresaId: number, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_CENTROS_CUSTO, empresaId, pagina, tamanho],
    queryFn: () => listarCentrosCusto(empresaId, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useTodosCentrosCusto(empresaId: number) {
  return useQuery({
    queryKey: ['centros-custo-todos', empresaId],
    queryFn: () => listarTodosCentrosCusto(empresaId),
    staleTime: 2 * 60_000,
  })
}

export function useCriarCentroCusto() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: CentroCustoRequest) => criarCentroCusto(request),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_CENTROS_CUSTO })
      queryClient.invalidateQueries({ queryKey: ['centros-custo-todos'] })
    },
  })
}

export function useAtualizarCentroCusto() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, request }: { id: number; request: CentroCustoRequest }) => atualizarCentroCusto(id, request),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_CENTROS_CUSTO })
      queryClient.invalidateQueries({ queryKey: ['centros-custo-todos'] })
    },
  })
}

export function useExcluirCentroCusto() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => excluirCentroCusto(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_CENTROS_CUSTO })
      queryClient.invalidateQueries({ queryKey: ['centros-custo-todos'] })
    },
  })
}

// --- Lançamento Contábil ---

export function useLancamentos(filtro: LancamentosFiltro, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_LANCAMENTOS, filtro, pagina, tamanho],
    queryFn: () => listarLancamentos(filtro, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useLancamento(id: number | undefined) {
  return useQuery({
    queryKey: queryKeyLancamento(id ?? -1),
    queryFn: () => buscarLancamento(id as number),
    enabled: id !== undefined,
  })
}

export function useCriarLancamento() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: LancamentoContabilRequest) => criarLancamento(request),
    onSuccess: (criado) => {
      queryClient.setQueryData(queryKeyLancamento(criado.id), criado)
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_LANCAMENTOS })
    },
  })
}

export function useEstornarLancamento(id: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: EstornarLancamentoRequest) => estornarLancamento(id, request),
    onSuccess: (estornado) => {
      queryClient.setQueryData(queryKeyLancamento(id), estornado)
      queryClient.invalidateQueries({ queryKey: QUERY_KEY_LANCAMENTOS })
    },
  })
}

// --- Regras de Contabilização ---

const QUERY_KEY_REGRAS = ['regras-contabilizacao'] as const

export function useRegras(empresaId: number, filtro: RegrasFiltro, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...QUERY_KEY_REGRAS, empresaId, filtro, pagina, tamanho],
    queryFn: () => listarRegras(empresaId, filtro, pagina, tamanho),
    placeholderData: (dadosAnteriores) => dadosAnteriores,
  })
}

export function useCriarRegra() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: RegraContabilizacaoRequest) => criarRegra(request),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_REGRAS }),
  })
}

export function useAtualizarRegra() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, request }: { id: number; request: RegraContabilizacaoRequest }) => atualizarRegra(id, request),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_REGRAS }),
  })
}

export function useExcluirRegra() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => excluirRegra(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_REGRAS }),
  })
}

// --- Relatórios ---

export function useBalancete(
  empresaId: number,
  dataInicio: string | undefined,
  dataFim: string | undefined,
) {
  return useQuery({
    queryKey: ['balancete', empresaId, dataInicio, dataFim],
    queryFn: () => buscarBalancete(empresaId, dataInicio as string, dataFim as string),
    enabled: !!dataInicio && !!dataFim,
  })
}

export function useRazao(
  empresaId: number,
  contaId: number | undefined,
  dataInicio: string | undefined,
  dataFim: string | undefined,
) {
  return useQuery({
    queryKey: ['razao', empresaId, contaId, dataInicio, dataFim],
    queryFn: () => buscarRazao(empresaId, contaId as number, dataInicio as string, dataFim as string),
    enabled: !!contaId && !!dataInicio && !!dataFim,
  })
}

// --- Pendências de contabilização ---

const QUERY_KEY_PENDENCIAS = ['pendencias-contabilizacao']

export function usePendencias(
  empresaId: number,
  evento: import('./types').EventoContabil | undefined,
  pagina: number,
  tamanhoPagina: number,
) {
  return useQuery({
    queryKey: [...QUERY_KEY_PENDENCIAS, empresaId, evento, pagina, tamanhoPagina],
    queryFn: () => listarPendencias(empresaId, evento, pagina, tamanhoPagina),
  })
}

function useAcaoPendencia<V, R>(mutationFn: (variaveis: V) => Promise<R>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn,
    onSettled: () => queryClient.invalidateQueries({ queryKey: QUERY_KEY_PENDENCIAS }),
  })
}

export const useReprocessarPendencia = () => useAcaoPendencia(reprocessarPendencia)
export const useReprocessarPendencias = () => useAcaoPendencia(reprocessarPendencias)
export const useDescartarPendencia = () => useAcaoPendencia(descartarPendencia)

// --- Envios à contabilidade ---

export function useEnvios(
  origem: import('./types').OrigemEnvio,
  empresaId: number,
  situacao: import('./types').SituacaoEnvio | undefined,
  pagina: number,
  tamanhoPagina: number,
) {
  return useQuery({
    queryKey: ['envios-contabeis', origem, empresaId, situacao, pagina, tamanhoPagina],
    queryFn: () => listarEnvios(origem, empresaId, situacao, pagina, tamanhoPagina),
  })
}

export function useReenviarEnvio(origem: import('./types').OrigemEnvio) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => reenviarEnvio(origem, id),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['envios-contabeis', origem] }),
  })
}
