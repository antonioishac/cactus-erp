import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { lojaApi } from '@shared/api/httpClients'
import type { Situacao } from '@shared/domain/situacao'

const BASE = '/api/v1'

// --- Tipos (espelham os DTOs de PainelLojistaController / BannerController) ---

export interface PainelLojaResponse {
  aguardandoPagamento: number
  aSeparar: number
  emSeparacao: number
  aCaminho: number
  devolucoesSolicitadas: number
  avaliacoesSemResposta: number
  variantesEstoqueBaixo: number
  variantesSemEstoque: number
  produtosSemImagem: number
  faturamentoAnterior: number
  pedidosAnterior: number
}

export type SituacaoColuna = 'AGUARDANDO_PAGAMENTO' | 'PAGO' | 'EM_SEPARACAO' | 'ENVIADO' | 'ENTREGUE'

export interface CartaoPedido {
  id: number
  clienteNome: string
  valorTotal: number
  itens: number
  formaPagamento?: string
  codigoRastreio?: string
  dataCriacao: string
  etapa?: EtapaDelivery | null
  retirada?: boolean
  tempoEstimadoMin?: number | null
}

export type EtapaDelivery = 'EM_PREPARO' | 'PRONTO' | 'SAIU_PARA_ENTREGA'

export async function marcarEtapaPedido(id: number, etapa: EtapaDelivery): Promise<void> {
  await lojaApi.post(`${BASE}/pedidos/${id}/etapa`, { etapa })
}

export interface ColunaQuadro {
  situacao: SituacaoColuna
  total: number
  valorTotal: number
  pedidos: CartaoPedido[]
}

export type PosicaoBanner = 'HERO' | 'FAIXA'

export interface BannerRequest {
  lojaId: number
  titulo: string
  subtitulo?: string
  textoBotao?: string
  link?: string
  posicao?: PosicaoBanner
  inicioEm?: string | null
  fimEm?: string | null
}

export interface BannerResponse {
  id: number
  lojaId: number
  titulo: string
  subtitulo?: string
  textoBotao?: string
  link?: string
  posicao: PosicaoBanner
  temImagem: boolean
  ordem: number
  inicioEm?: string
  fimEm?: string
  situacao: Situacao
  vigente: boolean
}

export interface PersonalizacaoDados {
  corPrimaria?: string | null
  corSecundaria?: string | null
  corDestaque?: string | null
  slogan?: string | null
  textoAnuncio?: string | null
  sobre?: string | null
  whatsapp?: string | null
  instagram?: string | null
  facebook?: string | null
  textoRodape?: string | null
}

export interface AtualizacaoLoteRequest {
  produtoIds: number[]
  situacao?: Situacao
  ajustePercentualPreco?: number
  categoriaLojaId?: number
}

export interface AtualizacaoLoteResponse {
  produtosAtualizados: number
  variantesComPrecoAjustado: number
}

// --- Chamadas ---

export async function buscarPainel(lojaId: number, de: string, ate: string): Promise<PainelLojaResponse> {
  const { data } = await lojaApi.get<PainelLojaResponse>(`${BASE}/lojas/${lojaId}/painel`, { params: { de, ate } })
  return data
}

export async function buscarQuadro(lojaId?: number): Promise<ColunaQuadro[]> {
  const { data } = await lojaApi.get<{ colunas: ColunaQuadro[] }>(`${BASE}/pedidos/quadro`, { params: { lojaId } })
  return data.colunas
}

export async function listarBanners(lojaId: number): Promise<BannerResponse[]> {
  const { data } = await lojaApi.get<BannerResponse[]>(`${BASE}/banners`, { params: { lojaId } })
  return data
}

export async function salvarBanner(id: number | undefined, request: BannerRequest): Promise<BannerResponse> {
  const { data } = id ? await lojaApi.put<BannerResponse>(`${BASE}/banners/${id}`, request) : await lojaApi.post<BannerResponse>(`${BASE}/banners`, request)
  return data
}

export async function enviarImagemBanner(id: number, arquivo: File): Promise<BannerResponse> {
  const formulario = new FormData()
  formulario.append('arquivo', arquivo)
  const { data } = await lojaApi.put<BannerResponse>(`${BASE}/banners/${id}/imagem`, formulario)
  return data
}

export async function baixarImagemBanner(id: number): Promise<Blob> {
  const { data } = await lojaApi.get<Blob>(`${BASE}/banners/${id}/imagem`, { responseType: 'blob' })
  return data
}

export async function alterarSituacaoBanner(id: number, situacao: Situacao): Promise<BannerResponse> {
  const { data } = await lojaApi.patch<BannerResponse>(`${BASE}/banners/${id}/situacao`, null, { params: { situacao } })
  return data
}

export async function reordenarBanners(lojaId: number, posicao: PosicaoBanner, ids: number[]): Promise<BannerResponse[]> {
  const { data } = await lojaApi.put<BannerResponse[]>(`${BASE}/banners/ordem`, { ids }, { params: { lojaId, posicao } })
  return data
}

export async function excluirBanner(id: number): Promise<void> {
  await lojaApi.delete(`${BASE}/banners/${id}`)
}

export async function buscarPersonalizacao(lojaId: number): Promise<PersonalizacaoDados> {
  const { data } = await lojaApi.get<PersonalizacaoDados>(`${BASE}/lojas/${lojaId}/personalizacao`)
  return data
}

export async function salvarPersonalizacao(lojaId: number, dados: PersonalizacaoDados): Promise<PersonalizacaoDados> {
  const { data } = await lojaApi.put<PersonalizacaoDados>(`${BASE}/lojas/${lojaId}/personalizacao`, dados)
  return data
}

export async function aplicarLote(request: AtualizacaoLoteRequest): Promise<AtualizacaoLoteResponse> {
  const { data } = await lojaApi.patch<AtualizacaoLoteResponse>(`${BASE}/produtos-loja/lote`, request)
  return data
}

export async function reordenarImagensProduto(produtoId: number, ids: number[]): Promise<void> {
  await lojaApi.put(`${BASE}/produtos-loja/${produtoId}/imagens/ordem`, { ids })
}

// --- Hooks ---

export function usePainel(lojaId: number | undefined, de: string, ate: string) {
  return useQuery({
    queryKey: ['painel-loja', lojaId, de, ate],
    queryFn: () => buscarPainel(lojaId!, de, ate),
    enabled: lojaId !== undefined,
    placeholderData: (anterior) => anterior,
  })
}

export function useQuadro(lojaId?: number) {
  return useQuery({ queryKey: ['quadro-pedidos', lojaId], queryFn: () => buscarQuadro(lojaId), refetchInterval: 10_000, refetchIntervalInBackground: true })
}

export function useBanners(lojaId: number | undefined) {
  return useQuery({ queryKey: ['banners', lojaId], queryFn: () => listarBanners(lojaId!), enabled: lojaId !== undefined })
}

export function useConteudoBanner(id: number, versao: string) {
  return useQuery({ queryKey: ['banner-imagem', id, versao], queryFn: () => baixarImagemBanner(id), staleTime: Infinity })
}

export function usePersonalizacao(lojaId: number | undefined) {
  return useQuery({ queryKey: ['personalizacao', lojaId], queryFn: () => buscarPersonalizacao(lojaId!), enabled: lojaId !== undefined })
}

/** Invalida a lista de banners da loja depois de qualquer mutação. */
export function useMutacaoBanner<V, R = unknown>(lojaId: number | undefined, fn: (v: V) => Promise<R>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: fn,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['banners', lojaId] }),
  })
}
