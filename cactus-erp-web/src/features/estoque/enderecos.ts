import { useQuery } from '@tanstack/react-query'
import { estoqueApi } from '@shared/api/httpClients'

export const TIPOS_ENDERECO = {
  PICKING: 'Picking',
  PULMAO: 'Pulmão',
  RECEBIMENTO: 'Recebimento',
  EXPEDICAO: 'Expedição',
  AVARIA: 'Avaria',
}

export interface Endereco {
  id: number
  depositoId: number
  codigo: string
  rua: string
  predio: string
  nivel: string
  posicao: string
  tipo: keyof typeof TIPOS_ENDERECO
  capacidade?: number
  ativo: boolean
}

export const useEnderecos = (depositoId: number) =>
  useQuery({
    queryKey: ['estoque', 'enderecos', depositoId],
    queryFn: async () => (await estoqueApi.get<Endereco[]>('/api/v1/enderecos', { params: { depositoId } })).data,
  })

export const useLocalizacoes = (empresaId: number | null | undefined, produtoIds: number[]) =>
  useQuery({
    queryKey: ['estoque', 'saldo-endereco', 'localizacoes', empresaId, produtoIds],
    enabled: !!empresaId && produtoIds.length > 0,
    queryFn: async () =>
      (
        await estoqueApi.get<{ produtoId: number; depositoNome: string; codigo: string }[]>(
          '/api/v1/enderecos/localizacoes',
          { params: { empresaId, produtoIds: produtoIds.join(',') } },
        )
      ).data,
  }).data ?? []

export const detalheDoErro = (erro: unknown) =>
  (erro as { response?: { data?: { detail?: string } } }).response?.data?.detail ?? 'Não foi possível concluir a operação'
