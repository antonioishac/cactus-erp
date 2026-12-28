import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { comprasApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'

export type SituacaoImportacaoNfe = 'PENDENTE' | 'CONFIRMADA' | 'ESTORNADA' | 'DESCARTADA'

export const SITUACAO_IMPORTACAO_LABEL: Record<SituacaoImportacaoNfe, string> = {
  PENDENTE: 'Em conferência',
  CONFIRMADA: 'Entrada confirmada',
  ESTORNADA: 'Estornada',
  DESCARTADA: 'Descartada',
}

export const COR_SITUACAO_IMPORTACAO: Record<SituacaoImportacaoNfe, string> = {
  PENDENTE: 'processing',
  CONFIRMADA: 'success',
  ESTORNADA: 'warning',
  DESCARTADA: 'default',
}

export interface ImportacaoNfeResumo {
  id: number
  empresaId: number
  numero: string
  serie: string | null
  dataEmissao: string | null
  emitenteNome: string | null
  emitenteDocumento: string
  valorTotal: number
  situacao: SituacaoImportacaoNfe
  pedidoId: number | null
}

export interface ItemImportacaoNfe {
  id: number
  numeroItem: number
  codigoFornecedor: string
  gtin: string | null
  descricao: string
  ncm: string | null
  cest: string | null
  unidade: string
  quantidade: number
  valorUnitario: number
  valorProduto: number
  produtoId: number | null
  fatorConversao: number
  vinculo: 'DE_PARA' | 'GTIN' | 'MANUAL' | null
  quantidadeEstoque: number
  custoUnitario: number
  lotes: { codigo: string; quantidade: number; dataValidade: string | null }[]
}

export interface ImportacaoNfe {
  id: number
  empresaId: number
  chaveAcesso: string
  numero: string
  serie: string | null
  ambiente: string | null
  dataEmissao: string | null
  situacao: SituacaoImportacaoNfe
  dfeDocumentoId: number | null
  emitente: {
    documento: string
    nome: string | null
    fantasia: string | null
    ie: string | null
    logradouro: string | null
    numero: string | null
    bairro: string | null
    municipio: string | null
    codigoIbge: string | null
    uf: string | null
    cep: string | null
  }
  fornecedorId: number | null
  pedidoId: number | null
  valorTotal: number
  itens: ItemImportacaoNfe[]
  duplicatas: { numero: string | null; dataVencimento: string; valor: number }[]
  divergencias: { tipo: string; itemId: number; mensagem: string; esperado: number | null; informado: number | null }[]
}

export interface ConfirmarImportacaoRequest {
  depositoId: number
  dataRecebimento: string
  gerarContasPagar: boolean
  parcelas?: { dataVencimento: string; valor: number }[]
  incluirIpiNoCusto: boolean
  incluirStNoCusto: boolean
  atualizarPrecoCompra: boolean
  aceitarDivergencias: boolean
}

const BASE = '/api/v1/importacoes-nfe'
const CHAVE = ['compras-importacoes-nfe'] as const

export interface FiltroImportacoes {
  situacao?: SituacaoImportacaoNfe
  busca?: string
}

export function useImportacoesNfe(filtro: FiltroImportacoes, pagina: number, tamanho = 10) {
  return useQuery({
    queryKey: [...CHAVE, filtro, pagina, tamanho],
    queryFn: async () => {
      const { data } = await comprasApi.get<PageResponse<ImportacaoNfeResumo>>(BASE, {
        params: { ...filtro, busca: filtro.busca || undefined, page: pagina, size: tamanho },
      })
      return data
    },
  })
}

export function useImportacaoNfe(id: number) {
  return useQuery({
    queryKey: [...CHAVE, id],
    queryFn: async () => (await comprasApi.get<ImportacaoNfe>(`${BASE}/${id}`)).data,
  })
}

/** Toda escrita devolve a conferência atualizada, que substitui a do cache. */
function useAcao<V>(acao: (variaveis: V) => Promise<ImportacaoNfe | void>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: acao,
    onSuccess: (importacao) => {
      queryClient.invalidateQueries({ queryKey: CHAVE })
      if (importacao) queryClient.setQueryData([...CHAVE, importacao.id], importacao)
    },
  })
}

export function useEnviarXml() {
  return useAcao(async ({ empresaId, arquivo }: { empresaId: number; arquivo: File }) => {
    const corpo = new FormData()
    corpo.append('arquivo', arquivo)
    const { data } = await comprasApi.post<ImportacaoNfe>(BASE, corpo, {
      params: { empresaId },
      headers: { 'Content-Type': 'multipart/form-data' },
    })
    return data
  })
}

export function useImportarDoDfe() {
  return useAcao(async (documentoId: number) => (await comprasApi.post<ImportacaoNfe>(`${BASE}/dfe/${documentoId}`)).data)
}

export function useRevincular(id: number) {
  return useAcao(async () => (await comprasApi.post<ImportacaoNfe>(`${BASE}/${id}/revincular`)).data)
}

export function useVincularItem(id: number) {
  return useAcao(async ({ itemId, produtoId, fatorConversao }: { itemId: number; produtoId: number; fatorConversao: number }) => {
    const { data } = await comprasApi.put<ImportacaoNfe>(`${BASE}/${id}/itens/${itemId}`, { produtoId, fatorConversao })
    return data
  })
}

export interface LoteInformado {
  codigo: string
  quantidade: number
  dataValidade?: string
}

export function useInformarLotes(id: number) {
  return useAcao(async ({ itemId, lotes }: { itemId: number; lotes: LoteInformado[] }) =>
    (await comprasApi.put<ImportacaoNfe>(`${BASE}/${id}/itens/${itemId}/lotes`, { lotes })).data,
  )
}

export function useVincularPedido(id: number) {
  return useAcao(async (pedidoId: number | null) => (await comprasApi.put<ImportacaoNfe>(`${BASE}/${id}/pedido`, { pedidoId })).data)
}

export function useDescartarImportacao(id: number) {
  return useAcao(async () => {
    await comprasApi.delete(`${BASE}/${id}`)
  })
}

export function useConfirmarImportacao(id: number) {
  return useAcao(
    async (request: ConfirmarImportacaoRequest) => (await comprasApi.post<ImportacaoNfe>(`${BASE}/${id}/confirmar`, request)).data,
  )
}

export function useEstornarImportacao(id: number) {
  return useAcao(async () => (await comprasApi.post<ImportacaoNfe>(`${BASE}/${id}/estornar`)).data)
}
