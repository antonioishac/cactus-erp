import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  ajustarAgente,
  aceitarSugestaoConciliacao,
  aceitarSugestaoPreco,
  aceitarSugestaoQualidade,
  gerarSugestoesQualidade,
  listarSugestoesQualidade,
  rejeitarSugestaoQualidade,
  gerarSugestoesPreco,
  gerarSugestoesPrecoPorFicha,
  listarSugestoesPreco,
  rejeitarSugestaoPreco,
  aprovarLote,
  aprovarProposta,
  atualizarEmpresa,
  baixarAnexo,
  executarAgente,
  gerarSugestoesConciliacao,
  listarSugestoesConciliacao,
  rejeitarSugestaoConciliacao,
  listarAgentes,
  listarExecucoes,
  listarPropostas,
  obterEmpresa,
  perguntarAoErp,
  rejeitarProposta,
  reverterProposta,
} from './api'
import type { AgenteConfigRequest, AgenteEmpresaRequest, SituacaoProposta, SituacaoSugestao, TipoProblemaQualidade, TipoSugestaoPreco } from './types'

const CHAVE = ['agentes'] as const

export function useAgenteEmpresa() {
  return useQuery({ queryKey: [...CHAVE, 'empresa'], queryFn: obterEmpresa })
}

export function useAgentes() {
  return useQuery({ queryKey: [...CHAVE, 'catalogo'], queryFn: listarAgentes })
}

export function usePropostas(situacao: SituacaoProposta | undefined, agente: string | undefined, pagina: number) {
  return useQuery({
    queryKey: [...CHAVE, 'propostas', situacao, agente, pagina],
    queryFn: () => listarPropostas(situacao, agente, pagina),
    placeholderData: (anterior) => anterior,
  })
}

export function useExecucoes(pagina: number) {
  return useQuery({
    queryKey: [...CHAVE, 'execucoes', pagina],
    queryFn: () => listarExecucoes(pagina),
    placeholderData: (anterior) => anterior,
    // enquanto há rodada em andamento a tela se atualiza sozinha
    refetchInterval: (q) => (q.state.data?.conteudo.some((e) => e.situacao === 'EXECUTANDO') ? 5000 : false),
  })
}

export function useAnexo(id: number, ativo: boolean) {
  return useQuery({ queryKey: [...CHAVE, 'anexo', id], queryFn: () => baixarAnexo(id), enabled: ativo, staleTime: Infinity })
}

function useInvalidando<A, R>(fn: (a: A) => Promise<R>) {
  const qc = useQueryClient()
  return useMutation({ mutationFn: fn, onSuccess: () => qc.invalidateQueries({ queryKey: CHAVE }) })
}

export const useAtualizarEmpresa = () => useInvalidando((p: AgenteEmpresaRequest) => atualizarEmpresa(p))
export const useAjustarAgente = () =>
  useInvalidando((a: { codigo: string; pedido: AgenteConfigRequest }) => ajustarAgente(a.codigo, a.pedido))
export const useExecutarAgente = () => useInvalidando((codigo: string) => executarAgente(codigo))
export const useAprovarProposta = () => useInvalidando((id: number) => aprovarProposta(id))
export const useRejeitarProposta = () => useInvalidando((a: { id: number; motivo?: string }) => rejeitarProposta(a.id, a.motivo))
export const useReverterProposta = () => useInvalidando((a: { id: number; motivo?: string }) => reverterProposta(a.id, a.motivo))
export const useAprovarLote = () => useInvalidando((ids: number[]) => aprovarLote(ids))
export const usePerguntarAoErp = () => useInvalidando((pergunta: string) => perguntarAoErp(pergunta))

export function useSugestoesConciliacao(contaBancariaId: number | undefined, situacao: SituacaoSugestao | undefined, pagina: number) {
  return useQuery({
    queryKey: [...CHAVE, 'conciliacao', contaBancariaId, situacao, pagina],
    queryFn: () => listarSugestoesConciliacao(contaBancariaId as number, situacao, pagina),
    enabled: contaBancariaId !== undefined,
    placeholderData: (anterior) => anterior,
  })
}

function useInvalidandoConciliacao<A, R>(fn: (a: A) => Promise<R>) {
  const qc = useQueryClient()
  // invalida também no erro: o 502 deixa a sugestão PROPOSTA com `erroAplicacao` preenchido
  return useMutation({ mutationFn: fn, onSettled: () => qc.invalidateQueries({ queryKey: [...CHAVE, 'conciliacao'] }) })
}

export const useGerarSugestoesConciliacao = () => useInvalidandoConciliacao((contaId: number) => gerarSugestoesConciliacao(contaId))
export const useAceitarSugestaoConciliacao = () => useInvalidandoConciliacao((id: number) => aceitarSugestaoConciliacao(id))
export const useRejeitarSugestaoConciliacao = () =>
  useInvalidandoConciliacao((a: { id: number; motivo?: string }) => rejeitarSugestaoConciliacao(a.id, a.motivo))

export function useSugestoesPreco(situacao: SituacaoSugestao | undefined, tipo: TipoSugestaoPreco | undefined, pagina: number) {
  return useQuery({
    queryKey: [...CHAVE, 'preco', situacao, tipo, pagina],
    queryFn: () => listarSugestoesPreco(situacao, tipo, pagina),
    placeholderData: (anterior) => anterior,
  })
}

function useInvalidandoPreco<A, R>(fn: (a: A) => Promise<R>) {
  const qc = useQueryClient()
  // invalida também no erro: o 502 deixa a sugestão PROPOSTA com `erroAplicacao` preenchido
  return useMutation({ mutationFn: fn, onSettled: () => qc.invalidateQueries({ queryKey: [...CHAVE, 'preco'] }) })
}

export const useGerarSugestoesPreco = () => useInvalidandoPreco(() => gerarSugestoesPreco())
export const useGerarSugestoesPrecoPorFicha = () => useInvalidandoPreco((perfilId: number) => gerarSugestoesPrecoPorFicha(perfilId))
export const useAceitarSugestaoPreco = () => useInvalidandoPreco((id: number) => aceitarSugestaoPreco(id))
export const useRejeitarSugestaoPreco = () =>
  useInvalidandoPreco((a: { id: number; motivo?: string }) => rejeitarSugestaoPreco(a.id, a.motivo))

export function useSugestoesQualidade(situacao: SituacaoSugestao | undefined, tipo: TipoProblemaQualidade | undefined, pagina: number) {
  return useQuery({
    queryKey: [...CHAVE, 'qualidade', situacao, tipo, pagina],
    queryFn: () => listarSugestoesQualidade(situacao, tipo, pagina),
    placeholderData: (anterior) => anterior,
  })
}

function useInvalidandoQualidade<A, R>(fn: (a: A) => Promise<R>) {
  const qc = useQueryClient()
  // invalida também no erro: o 502 deixa a sugestão PROPOSTA com `erroAplicacao` preenchido
  return useMutation({ mutationFn: fn, onSettled: () => qc.invalidateQueries({ queryKey: [...CHAVE, 'qualidade'] }) })
}

export const useGerarSugestoesQualidade = () => useInvalidandoQualidade(() => gerarSugestoesQualidade())
export const useAceitarSugestaoQualidade = () => useInvalidandoQualidade((id: number) => aceitarSugestaoQualidade(id))
export const useRejeitarSugestaoQualidade = () =>
  useInvalidandoQualidade((a: { id: number; motivo?: string }) => rejeitarSugestaoQualidade(a.id, a.motivo))
