import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { lojaApi } from '@shared/api/httpClients'

const BASE = '/api/v1'

export interface Entregador {
  id: number
  lojaId: number
  nome: string
  telefone: string | null
  ativo: boolean
  linkExpiraEm: string | null
}

export interface EntregadorRequest {
  lojaId?: number
  nome: string
  telefone?: string | null
  ativo: boolean
}

export interface Atribuicao {
  entregadorId: number | null
  entregadorNome: string | null
}

export interface Acerto {
  pedidos: { pedidoId: number; entregueEm: string; formaPagamento: string; taxa: number; dinheiro: number }[]
  totalTaxas: number
  totalDinheiro: number
  saldo: number
}

export function useEntregadores(lojaId: number | undefined) {
  return useQuery({
    queryKey: ['entregadores', lojaId],
    enabled: lojaId != null,
    queryFn: async () => (await lojaApi.get<Entregador[]>(`${BASE}/entregadores`, { params: { lojaId } })).data,
  })
}

function useInvalidar<T, R>(chave: string, fn: (dados: T) => Promise<R>) {
  const client = useQueryClient()
  return useMutation({ mutationFn: fn, onSuccess: () => client.invalidateQueries({ queryKey: [chave] }) })
}

export function useSalvarEntregador() {
  return useInvalidar('entregadores', async ({ id, ...dados }: EntregadorRequest & { id?: number }) =>
    id ? lojaApi.put(`${BASE}/entregadores/${id}`, dados) : lojaApi.post(`${BASE}/entregadores`, dados))
}

export function useGerarLink() {
  return useInvalidar('entregadores', async (id: number) =>
    (await lojaApi.post<{ token: string; expiraEm: string }>(`${BASE}/entregadores/${id}/link`, {})).data)
}

export function useRevogarLink() {
  return useInvalidar('entregadores', async (id: number) => lojaApi.delete(`${BASE}/entregadores/${id}/link`))
}

export function useAtribuicao(pedidoId: number) {
  return useQuery({
    queryKey: ['atribuicao', pedidoId],
    queryFn: async () => (await lojaApi.get<Atribuicao>(`${BASE}/pedidos/${pedidoId}/entregador`)).data,
  })
}

export function useAtribuir(pedidoId: number) {
  return useInvalidar('atribuicao', async (entregadorId: number | null) =>
    lojaApi.put(`${BASE}/pedidos/${pedidoId}/entregador`, { entregadorId }))
}

export function useAcerto(entregadorId: number | undefined) {
  return useQuery({
    queryKey: ['acerto', entregadorId],
    enabled: entregadorId != null,
    queryFn: async () => (await lojaApi.get<Acerto>(`${BASE}/entregadores/${entregadorId}/acerto`)).data,
  })
}

export function useFecharAcerto(entregadorId: number | undefined) {
  return useInvalidar('acerto', async (dados: { pedidoIds: number[]; contaBancariaId?: number; contaTaxaId?: number }) =>
    lojaApi.post(`${BASE}/entregadores/${entregadorId}/acerto`, dados))
}
