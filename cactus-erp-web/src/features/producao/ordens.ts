import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { producaoApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'

export type SituacaoOrdem = 'PLANEJADA' | 'LIBERADA' | 'EM_PRODUCAO' | 'CONCLUIDA' | 'CANCELADA'
export type SituacaoApontamento = 'PENDENTE' | 'CONCLUIDO' | 'FALHOU' | 'ESTORNANDO' | 'ESTORNADO'

export const SITUACAO_ORDEM: Record<SituacaoOrdem, { label: string; cor: string }> = {
  PLANEJADA: { label: 'Planejada', cor: 'default' },
  LIBERADA: { label: 'Liberada', cor: 'blue' },
  EM_PRODUCAO: { label: 'Em produção', cor: 'processing' },
  CONCLUIDA: { label: 'Concluída', cor: 'success' },
  CANCELADA: { label: 'Cancelada', cor: 'error' },
}

export const SITUACAO_APONTAMENTO: Record<SituacaoApontamento, { label: string; cor: string }> = {
  PENDENTE: { label: 'Pendente no estoque', cor: 'warning' },
  CONCLUIDO: { label: 'Concluído', cor: 'success' },
  FALHOU: { label: 'Recusado', cor: 'error' },
  ESTORNANDO: { label: 'Estorno pendente', cor: 'warning' },
  ESTORNADO: { label: 'Estornado', cor: 'default' },
}

export interface Apontamento {
  id: number
  quantidadeBoa: number
  quantidadeRefugo: number
  motivoRefugo: string | null
  custoMaterial: number
  custoCompleto: boolean
  custoOperacao?: number
  lote?: string | null
  validade?: string | null
  consumos?: { produtoId: number; lotes?: string | null }[]
  situacao: SituacaoApontamento
  mensagem: string | null
  avisoContabil?: string | null
  dataCriacao: string
  coprodutos?: { produtoId: number; quantidade: number; percentualCusto: number }[]
}

export interface Material {
  produtoId: number
  quantidadePrevista: number
  quantidadeConsumida: number
  custoConsumido: number
  empenhado: number
}

export interface Ordem {
  id: number
  produtoId: number
  quantidadePlanejada: number
  quantidadeProduzida: number
  quantidadeRefugo: number
  situacao: SituacaoOrdem
  dataPrevista: string | null
  observacao: string | null
  materiais: Material[] | null
  apontamentos: Apontamento[] | null
  custo: {
    previstoUnitario: number | null
    materialReal: number
    unitarioReal: number | null
    variacaoPercentual: number | null
    completo: boolean
    operacaoReal?: number
    componentes?: {
      componente: 'MATERIAL' | 'MAO_DE_OBRA' | 'MAQUINA' | 'INDIRETOS'
      previstoUnitario: number | null
      realTotal: number
      realUnitario: number | null
      variacaoPercentual: number | null
    }[]
  } | null
  operacoes?:
    | { centroId: number; centro: string; minutosPrevistos: number; minutosApontados: number }[]
    | null
}

export interface OrdemRequest {
  fichaId: number
  quantidade: number
  depositoInsumoId: number
  depositoAcabadoId: number
  dataPrevista?: string | null
  observacao?: string
}

export interface ApontamentoRequest {
  chave: string
  lote?: string
  validade?: string
  quantidadeBoa: number
  quantidadeRefugo: number
  motivoRefugo?: string
  consumos?: { produtoId: number; quantidade: number }[]
  horas?: { centroId: number; minutos: number }[]
  coprodutos?: { produtoId: number; quantidade: number; percentualCusto?: number }[]
}

export type AcaoOrdem = 'liberar' | 'concluir' | 'cancelar'

export interface Disponibilidade {
  produtoId: number
  necessario: number
  disponivel: number
  falta: number
}

export function useDisponibilidade(id: number, ativo: boolean) {
  return useQuery({
    queryKey: ['producao', 'disponibilidade', id],
    queryFn: async () =>
      (await producaoApi.get<Disponibilidade[]>(`/api/v1/ordens/${id}/disponibilidade`)).data,
    enabled: ativo,
  })
}

export function useOrdens(
  empresaId: number | null,
  situacao: SituacaoOrdem | undefined,
  page: number,
  size: number,
  atualizarACadaMs?: number,
) {
  return useQuery({
    queryKey: ['producao', 'ordens', empresaId, situacao, page, size],
    queryFn: async () => {
      const { data } = await producaoApi.get<PageResponse<Ordem>>('/api/v1/ordens', {
        params: { empresaId, situacao, page, size },
      })
      return data
    },
    enabled: empresaId !== null,
    placeholderData: keepPreviousData,
    refetchInterval: atualizarACadaMs,
  })
}

export function useOrdem(id: number) {
  return useQuery({
    queryKey: ['producao', 'ordem', id],
    queryFn: async () => (await producaoApi.get<Ordem>(`/api/v1/ordens/${id}`)).data,
  })
}

export async function criarOrdem(request: OrdemRequest) {
  return (await producaoApi.post<Ordem>('/api/v1/ordens', request)).data
}

export async function mudarOrdem({ id, acao }: { id: number; acao: AcaoOrdem }) {
  await producaoApi.post(`/api/v1/ordens/${id}/${acao}`)
}

export async function apontar({ id, request }: { id: number; request: ApontamentoRequest }) {
  return (await producaoApi.post<Apontamento>(`/api/v1/ordens/${id}/apontamentos`, request)).data
}

export async function acaoApontamento(valor: {
  id: number
  apontamentoId: number
  acao: 'reprocessar' | 'estornar'
}) {
  const { data } = await producaoApi.post<Apontamento>(
    `/api/v1/ordens/${valor.id}/apontamentos/${valor.apontamentoId}/${valor.acao}`,
  )
  return data
}
