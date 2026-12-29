import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { atualizarCredencial, criarCredencial, listarCredenciais, removerCredencial, testarCredencial, obterCustosIa, removerPrecoModelo, salvarPrecoModelo } from './credenciaisApi'
import type { CredencialRequest, PrecoModeloRequest } from './credenciaisTypes'

// mesma raiz das demais queries de agentes: a chave própria muda também "modelo de nuvem disponível" da empresa
const CHAVE = ['agentes'] as const

export function useCredenciais() {
  return useQuery({ queryKey: [...CHAVE, 'credenciais'], queryFn: listarCredenciais })
}

function useInvalidandoCredenciais<A, R>(fn: (a: A) => Promise<R>) {
  const qc = useQueryClient()
  return useMutation({ mutationFn: fn, onSettled: () => qc.invalidateQueries({ queryKey: CHAVE }) })
}

export const useCriarCredencial = () => useInvalidandoCredenciais((p: CredencialRequest) => criarCredencial(p))
export const useAtualizarCredencial = () =>
  useInvalidandoCredenciais((a: { id: number; pedido: CredencialRequest }) => atualizarCredencial(a.id, a.pedido))
export const useRemoverCredencial = () => useInvalidandoCredenciais((id: number) => removerCredencial(id))
export const useTestarCredencial = () => useInvalidandoCredenciais((id: number) => testarCredencial(id))

export const useCustosIa = (habilitado: boolean) => useQuery({ queryKey: [...CHAVE, 'custos'], queryFn: obterCustosIa, enabled: habilitado })
export const useSalvarPrecoModelo = () => useInvalidandoCredenciais((p: PrecoModeloRequest) => salvarPrecoModelo(p))
export const useRemoverPrecoModelo = () => useInvalidandoCredenciais((id: number) => removerPrecoModelo(id))
