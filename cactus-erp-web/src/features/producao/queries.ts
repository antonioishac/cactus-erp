import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import * as api from './api'

const CHAVE = 'producao'

export function useFichas(filtro: api.FiltroFichas | undefined, page: number, size: number) {
  return useQuery({
    queryKey: [CHAVE, 'fichas', filtro, page, size],
    queryFn: () => api.listarFichas(filtro as api.FiltroFichas, page, size),
    enabled: filtro !== undefined,
    placeholderData: keepPreviousData,
  })
}

export function useFicha(id: number | undefined) {
  return useQuery({
    queryKey: [CHAVE, 'ficha', id],
    queryFn: () => api.buscarFicha(id as number),
    enabled: id !== undefined,
  })
}

export function useCusto(id: number, quantidade: number | undefined) {
  return useQuery({
    queryKey: [CHAVE, 'custo', id, quantidade],
    queryFn: () => api.buscarCusto(id, quantidade),
    placeholderData: keepPreviousData,
  })
}

export function useHistorico(id: number) {
  return useQuery({ queryKey: [CHAVE, 'historico', id], queryFn: () => api.listarHistorico(id) })
}

export function usePerfis(empresaId: number | null) {
  return useQuery({
    queryKey: [CHAVE, 'perfis', empresaId],
    queryFn: () => api.listarPerfis(empresaId as number),
    enabled: empresaId !== null,
  })
}

export function useCargaCentros(empresaId: number | null | undefined) {
  return useQuery({
    queryKey: [CHAVE, 'centros-carga', empresaId],
    queryFn: () => api.listarCargaCentros(empresaId as number),
    enabled: !!empresaId,
  })
}

export function useCentros(empresaId: number | null | undefined) {
  return useQuery({
    queryKey: [CHAVE, 'centros', empresaId],
    queryFn: () => api.listarCentros(empresaId as number),
    enabled: !!empresaId,
  })
}

export function usePreco(fichaId: number, perfilId: number | undefined) {
  return useQuery({
    queryKey: [CHAVE, 'preco', fichaId, perfilId],
    queryFn: () => api.calcularPreco(fichaId, perfilId as number),
    enabled: perfilId !== undefined,
  })
}

export function useBuscaProdutos(nome: string | undefined) {
  return useQuery({
    queryKey: [CHAVE, 'produtos', nome],
    queryFn: () => api.buscarProdutos(nome as string),
    enabled: nome !== undefined && nome.length >= 2,
  })
}

/** Toda escrita invalida a feature inteira: custo e preço dependem de fichas e perfis. */
export function useAcao<V, R>(acao: (valor: V) => Promise<R>) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: acao,
    onSettled: () => client.invalidateQueries({ queryKey: [CHAVE] }),
  })
}

export function useAlertasMargem(perfilId: number | undefined) {
  return useQuery({
    queryKey: [CHAVE, 'alertas-margem', perfilId],
    queryFn: () => api.alertasMargem(perfilId as number),
    enabled: perfilId !== undefined,
  })
}
