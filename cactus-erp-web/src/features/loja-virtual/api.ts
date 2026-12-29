import { lojaApi } from '@shared/api/httpClients'
import { baixarArquivo, type FormatoRelatorio } from '@shared/api/download'
import type { PageResponse } from '@shared/api/pageResponse'
import type { Situacao } from '@shared/domain/situacao'
import type {
  GerarMensalidadesResponse,
  MensalidadeResponse,
  SituacaoMensalidade,
  UsoPlanoResponse,
  AvaliacaoResponse,
  ModerarAvaliacaoRequest,
  AtributoCategoriaOpcaoRequest,
  AtributoCategoriaOpcaoResponse,
  AtributoCategoriaRequest,
  AtributoCategoriaResponse,
  CancelarPedidoRequest,
  CategoriaLojaRequest,
  CategoriaLojaResponse,
  ConcluirDevolucaoRequest,
  DevolucaoResponse,
  RespostaDevolucaoRequest,
  SituacaoErpResponse,
  VinculoClienteRequest,
  VinculoDepositoRequest,
  VinculoProdutoRequest,
  SituacaoDevolucao,
  CupomRequest,
  CupomResponse,
  EnvioPedidoRequest,
  ImagemProdutoResponse,
  LojaRequest,
  LojaResponse,
  PedidoResponse,
  PedidosFiltro,
  ProdutoLojaRequest,
  ProdutoLojaResponse,
  VarianteProdutoLojaRequest,
  VarianteProdutoLojaResponse,
} from './types'

const BASE = '/api/v1'
/** Backend não tem endpoint "listar todos" pra nenhum catálogo deste módulo — usado como teto prático pra popular Select (volume esperado: dezenas de lojas/categorias por plataforma). */
const SEM_PAGINACAO = 1000

// --- Loja ---

export async function listarLojas(pagina: number, tamanho = 10): Promise<PageResponse<LojaResponse>> {
  const { data } = await lojaApi.get<PageResponse<LojaResponse>>(`${BASE}/lojas`, { params: { page: pagina, size: tamanho } })
  return data
}

export async function listarTodasLojas(): Promise<LojaResponse[]> {
  const { data } = await lojaApi.get<PageResponse<LojaResponse>>(`${BASE}/lojas`, { params: { size: SEM_PAGINACAO } })
  return data.conteudo
}

export async function buscarLoja(id: number): Promise<LojaResponse> {
  const { data } = await lojaApi.get<LojaResponse>(`${BASE}/lojas/${id}`)
  return data
}

export async function buscarUsoPlano(id: number): Promise<UsoPlanoResponse> {
  const { data } = await lojaApi.get<UsoPlanoResponse>(`${BASE}/lojas/${id}/uso-plano`)
  return data
}

export async function criarLoja(request: LojaRequest): Promise<LojaResponse> {
  const { data } = await lojaApi.post<LojaResponse>(`${BASE}/lojas`, request)
  return data
}

export async function atualizarLoja(id: number, request: LojaRequest): Promise<LojaResponse> {
  const { data } = await lojaApi.put<LojaResponse>(`${BASE}/lojas/${id}`, request)
  return data
}

export async function cancelarAssinaturaLoja(id: number): Promise<LojaResponse> {
  const { data } = await lojaApi.post<LojaResponse>(`${BASE}/lojas/${id}/cancelar-assinatura`)
  return data
}

export async function reativarAssinaturaLoja(id: number): Promise<LojaResponse> {
  const { data } = await lojaApi.post<LojaResponse>(`${BASE}/lojas/${id}/reativar-assinatura`)
  return data
}

// --- Categoria da Loja ---

export async function listarCategorias(
  lojaId: number | undefined,
  pagina: number,
  tamanho = 10,
): Promise<PageResponse<CategoriaLojaResponse>> {
  const { data } = await lojaApi.get<PageResponse<CategoriaLojaResponse>>(`${BASE}/categorias-loja`, {
    params: { lojaId, page: pagina, size: tamanho },
  })
  return data
}

export async function listarTodasCategorias(lojaId: number): Promise<CategoriaLojaResponse[]> {
  const { data } = await lojaApi.get<PageResponse<CategoriaLojaResponse>>(`${BASE}/categorias-loja`, {
    params: { lojaId, size: SEM_PAGINACAO },
  })
  return data.conteudo
}

export async function criarCategoria(request: CategoriaLojaRequest): Promise<CategoriaLojaResponse> {
  const { data } = await lojaApi.post<CategoriaLojaResponse>(`${BASE}/categorias-loja`, request)
  return data
}

export async function atualizarCategoria(id: number, request: CategoriaLojaRequest): Promise<CategoriaLojaResponse> {
  const { data } = await lojaApi.put<CategoriaLojaResponse>(`${BASE}/categorias-loja/${id}`, request)
  return data
}

export async function excluirCategoria(id: number): Promise<void> {
  await lojaApi.delete(`${BASE}/categorias-loja/${id}`)
}

// --- Atributo de Categoria ---

export async function listarAtributos(
  categoriaLojaId: number | undefined,
  pagina: number,
  tamanho = 10,
): Promise<PageResponse<AtributoCategoriaResponse>> {
  const { data } = await lojaApi.get<PageResponse<AtributoCategoriaResponse>>(`${BASE}/atributos-categoria`, {
    params: { categoriaLojaId, page: pagina, size: tamanho },
  })
  return data
}

export async function listarTodosAtributos(categoriaLojaId: number): Promise<AtributoCategoriaResponse[]> {
  const { data } = await lojaApi.get<PageResponse<AtributoCategoriaResponse>>(`${BASE}/atributos-categoria`, {
    params: { categoriaLojaId, size: SEM_PAGINACAO },
  })
  return data.conteudo
}

export async function criarAtributo(request: AtributoCategoriaRequest): Promise<AtributoCategoriaResponse> {
  const { data } = await lojaApi.post<AtributoCategoriaResponse>(`${BASE}/atributos-categoria`, request)
  return data
}

export async function atualizarAtributo(id: number, request: AtributoCategoriaRequest): Promise<AtributoCategoriaResponse> {
  const { data } = await lojaApi.put<AtributoCategoriaResponse>(`${BASE}/atributos-categoria/${id}`, request)
  return data
}

export async function excluirAtributo(id: number): Promise<void> {
  await lojaApi.delete(`${BASE}/atributos-categoria/${id}`)
}

export async function adicionarOpcaoAtributo(
  atributoId: number,
  request: AtributoCategoriaOpcaoRequest,
): Promise<AtributoCategoriaOpcaoResponse> {
  const { data } = await lojaApi.post<AtributoCategoriaOpcaoResponse>(`${BASE}/atributos-categoria/${atributoId}/opcoes`, request)
  return data
}

export async function excluirOpcaoAtributo(atributoId: number, opcaoId: number): Promise<void> {
  await lojaApi.delete(`${BASE}/atributos-categoria/${atributoId}/opcoes/${opcaoId}`)
}

// --- Produto da Loja ---

export async function listarProdutos(
  lojaId: number | undefined,
  pagina: number,
  tamanho = 10,
): Promise<PageResponse<ProdutoLojaResponse>> {
  const { data } = await lojaApi.get<PageResponse<ProdutoLojaResponse>>(`${BASE}/produtos-loja`, {
    params: { lojaId, page: pagina, size: tamanho },
  })
  return data
}

export async function buscarProduto(id: number): Promise<ProdutoLojaResponse> {
  const { data } = await lojaApi.get<ProdutoLojaResponse>(`${BASE}/produtos-loja/${id}`)
  return data
}

export async function criarProduto(request: ProdutoLojaRequest): Promise<ProdutoLojaResponse> {
  const { data } = await lojaApi.post<ProdutoLojaResponse>(`${BASE}/produtos-loja`, request)
  return data
}

export async function atualizarProduto(id: number, request: ProdutoLojaRequest): Promise<ProdutoLojaResponse> {
  const { data } = await lojaApi.put<ProdutoLojaResponse>(`${BASE}/produtos-loja/${id}`, request)
  return data
}

export async function excluirProduto(id: number): Promise<void> {
  await lojaApi.delete(`${BASE}/produtos-loja/${id}`)
}

export async function criarVariante(produtoId: number, request: VarianteProdutoLojaRequest): Promise<VarianteProdutoLojaResponse> {
  const { data } = await lojaApi.post<VarianteProdutoLojaResponse>(`${BASE}/produtos-loja/${produtoId}/variantes`, request)
  return data
}

export async function atualizarVariante(id: number, request: VarianteProdutoLojaRequest): Promise<VarianteProdutoLojaResponse> {
  const { data } = await lojaApi.put<VarianteProdutoLojaResponse>(`${BASE}/variantes-produto-loja/${id}`, request)
  return data
}

export async function excluirVariante(id: number): Promise<void> {
  await lojaApi.delete(`${BASE}/variantes-produto-loja/${id}`)
}

// --- Logo da loja ---

export async function baixarLogo(lojaId: number): Promise<Blob> {
  const { data } = await lojaApi.get<Blob>(`${BASE}/lojas/${lojaId}/logo`, { responseType: 'blob' })
  return data
}

export async function enviarLogo(lojaId: number, arquivo: File): Promise<void> {
  const formulario = new FormData()
  formulario.append('arquivo', arquivo)
  await lojaApi.put(`${BASE}/lojas/${lojaId}/logo`, formulario)
}

export async function excluirLogo(lojaId: number): Promise<void> {
  await lojaApi.delete(`${BASE}/lojas/${lojaId}/logo`)
}

// --- Imagens do produto ---

export async function listarImagens(produtoId: number): Promise<ImagemProdutoResponse[]> {
  const { data } = await lojaApi.get<ImagemProdutoResponse[]>(`${BASE}/produtos-loja/${produtoId}/imagens`)
  return data
}

export async function baixarImagem(produtoId: number, imagemId: number): Promise<Blob> {
  const { data } = await lojaApi.get<Blob>(`${BASE}/produtos-loja/${produtoId}/imagens/${imagemId}/conteudo`, { responseType: 'blob' })
  return data
}

export async function enviarImagem(produtoId: number, arquivo: File): Promise<ImagemProdutoResponse> {
  const formulario = new FormData()
  formulario.append('arquivo', arquivo)
  const { data } = await lojaApi.post<ImagemProdutoResponse>(`${BASE}/produtos-loja/${produtoId}/imagens`, formulario)
  return data
}

export async function tornarImagemPrincipal(produtoId: number, imagemId: number): Promise<void> {
  await lojaApi.put(`${BASE}/produtos-loja/${produtoId}/imagens/${imagemId}/principal`)
}

export async function excluirImagem(produtoId: number, imagemId: number): Promise<void> {
  await lojaApi.delete(`${BASE}/produtos-loja/${produtoId}/imagens/${imagemId}`)
}

// --- Pedido ---

export async function listarPedidos(filtro: PedidosFiltro, pagina: number, tamanho = 10): Promise<PageResponse<PedidoResponse>> {
  const { data } = await lojaApi.get<PageResponse<PedidoResponse>>(`${BASE}/pedidos`, {
    params: { ...filtro, page: pagina, size: tamanho },
  })
  return data
}

export async function buscarPedido(id: number): Promise<PedidoResponse> {
  const { data } = await lojaApi.get<PedidoResponse>(`${BASE}/pedidos/${id}`)
  return data
}

export async function confirmarPagamentoPedido(id: number): Promise<PedidoResponse> {
  const { data } = await lojaApi.post<PedidoResponse>(`${BASE}/pedidos/${id}/confirmar-pagamento`)
  return data
}

export async function marcarPedidoEmSeparacao(id: number): Promise<PedidoResponse> {
  const { data } = await lojaApi.post<PedidoResponse>(`${BASE}/pedidos/${id}/marcar-em-separacao`)
  return data
}

export async function marcarPedidoEnviado(id: number, request: EnvioPedidoRequest): Promise<PedidoResponse> {
  const { data } = await lojaApi.post<PedidoResponse>(`${BASE}/pedidos/${id}/marcar-enviado`, request)
  return data
}

export async function marcarPedidoEntregue(id: number): Promise<PedidoResponse> {
  const { data } = await lojaApi.post<PedidoResponse>(`${BASE}/pedidos/${id}/marcar-entregue`)
  return data
}

export async function cancelarPedido(id: number, request: CancelarPedidoRequest): Promise<PedidoResponse> {
  const { data } = await lojaApi.post<PedidoResponse>(`${BASE}/pedidos/${id}/cancelar`, request)
  return data
}

// --- Relatório: Pedidos da Loja por Período ---

export async function exportarPedidosLojaPeriodo(
  dataInicio: string,
  dataFim: string,
  lojaId: number | undefined,
  situacao: string | undefined,
  formato: FormatoRelatorio,
): Promise<void> {
  await baixarArquivo(lojaApi, `${BASE}/relatorios/pedidos-loja-periodo/${formato}`, `pedidos-loja-periodo.${formato}`, {
    dataInicio,
    dataFim,
    lojaId,
    situacao,
  })
}

// --- Modo canal (ERP) ---

export async function buscarSituacaoErp(lojaId: number): Promise<SituacaoErpResponse> {
  const { data } = await lojaApi.get<SituacaoErpResponse>(`${BASE}/lojas/${lojaId}/erp`)
  return data
}

export async function sincronizarErp(lojaId: number): Promise<SituacaoErpResponse> {
  const { data } = await lojaApi.post<SituacaoErpResponse>(`${BASE}/lojas/${lojaId}/erp/sincronizar`)
  return data
}

export interface VinculoEmLoteResponse {
  vinculadas: number
  semVinculo: { sku: string; motivo: string }[]
}

export async function vincularEmLoteErp(lojaId: number): Promise<VinculoEmLoteResponse> {
  const { data } = await lojaApi.post<VinculoEmLoteResponse>(`${BASE}/lojas/${lojaId}/erp/vincular-em-lote`)
  return data
}

export async function vincularDepositoErp(lojaId: number, request: VinculoDepositoRequest): Promise<void> {
  await lojaApi.put(`${BASE}/lojas/${lojaId}/erp`, request)
}

export async function vincularClienteErp(lojaId: number, request: VinculoClienteRequest): Promise<void> {
  await lojaApi.put(`${BASE}/lojas/${lojaId}/erp/cliente`, request)
}

export async function vincularProdutoErp(varianteId: number, request: VinculoProdutoRequest): Promise<void> {
  await lojaApi.put(`${BASE}/variantes/${varianteId}/erp`, request)
}

// --- Avaliações ---

export async function listarAvaliacoes(lojaId: number | undefined, pagina: number, tamanho = 10): Promise<PageResponse<AvaliacaoResponse>> {
  const { data } = await lojaApi.get<PageResponse<AvaliacaoResponse>>(`${BASE}/avaliacoes`, {
    params: { lojaId, page: pagina, size: tamanho },
  })
  return data
}

export async function moderarAvaliacao(id: number, request: ModerarAvaliacaoRequest): Promise<AvaliacaoResponse> {
  const { data } = await lojaApi.put<AvaliacaoResponse>(`${BASE}/avaliacoes/${id}`, request)
  return data
}

// --- Devolução ---

export async function listarDevolucoes(
  lojaId: number | undefined,
  situacao: SituacaoDevolucao | undefined,
  pagina: number,
  tamanho = 10,
): Promise<PageResponse<DevolucaoResponse>> {
  const { data } = await lojaApi.get<PageResponse<DevolucaoResponse>>(`${BASE}/devolucoes`, {
    params: { lojaId, situacao, page: pagina, size: tamanho },
  })
  return data
}

export async function aprovarDevolucao(id: number, request: RespostaDevolucaoRequest): Promise<DevolucaoResponse> {
  const { data } = await lojaApi.post<DevolucaoResponse>(`${BASE}/devolucoes/${id}/aprovar`, request)
  return data
}

export async function recusarDevolucao(id: number, request: RespostaDevolucaoRequest): Promise<DevolucaoResponse> {
  const { data } = await lojaApi.post<DevolucaoResponse>(`${BASE}/devolucoes/${id}/recusar`, request)
  return data
}

export async function concluirDevolucao(id: number, request: ConcluirDevolucaoRequest): Promise<DevolucaoResponse> {
  const { data } = await lojaApi.post<DevolucaoResponse>(`${BASE}/devolucoes/${id}/concluir`, request)
  return data
}

// --- Cupom ---

export async function listarCupons(lojaId: number | undefined, pagina: number, tamanho = 10): Promise<PageResponse<CupomResponse>> {
  const { data } = await lojaApi.get<PageResponse<CupomResponse>>(`${BASE}/cupons`, { params: { lojaId, page: pagina, size: tamanho } })
  return data
}

export interface OfertaRequest {
  lojaId: number
  tipo: 'HORARIO' | 'COMBO' | 'LEVE_PAGUE'
  pagueQuantidade?: number
  nome: string
  diasSemana?: number[]
  horaInicio?: string
  horaFim?: string
  dataInicio?: string
  dataFim?: string
  descontoPercentual?: number
  precoCombo?: number
  produtoLojaId?: number
  categoriaLojaId?: number
  itens?: { varianteId: number; quantidade: number }[]
}

export interface OfertaResponse extends OfertaRequest {
  id: number
  situacao: Situacao
}

export async function listarOfertas(lojaId: number): Promise<OfertaResponse[]> {
  const { data } = await lojaApi.get<OfertaResponse[]>(`${BASE}/ofertas`, { params: { lojaId } })
  return data
}

export async function criarOferta(request: OfertaRequest): Promise<OfertaResponse> {
  const { data } = await lojaApi.post<OfertaResponse>(`${BASE}/ofertas`, request)
  return data
}

export async function alterarSituacaoOferta(id: number, situacao: Situacao): Promise<OfertaResponse> {
  const { data } = await lojaApi.patch<OfertaResponse>(`${BASE}/ofertas/${id}/situacao`, null, { params: { situacao } })
  return data
}

export async function criarCupom(request: CupomRequest): Promise<CupomResponse> {
  const { data } = await lojaApi.post<CupomResponse>(`${BASE}/cupons`, request)
  return data
}

export async function alterarSituacaoCupom(id: number, situacao: Situacao): Promise<CupomResponse> {
  const { data } = await lojaApi.patch<CupomResponse>(`${BASE}/cupons/${id}/situacao`, null, { params: { situacao } })
  return data
}

export async function buscarAnalytics(lojaId: number, de: string, ate: string): Promise<import('./types').AnalyticsLojaResponse> {
  const { data } = await lojaApi.get(`${BASE}/lojas/${lojaId}/analytics`, { params: { de, ate } })
  return data
}

export async function importarDoErp(
  lojaId: number,
  categoriaId: number,
  produtoIds: number[],
): Promise<import('./types').ImportarProdutosResponse> {
  const { data } = await lojaApi.post(`${BASE}/lojas/${lojaId}/erp/importar`, { categoriaId, produtoIds })
  return data
}

// --- Mensalidade do plano ---

export async function listarMensalidades(
  lojaId: number | undefined,
  situacao: SituacaoMensalidade | undefined,
  pagina: number,
  tamanho = 10,
): Promise<PageResponse<MensalidadeResponse>> {
  const { data } = await lojaApi.get<PageResponse<MensalidadeResponse>>(`${BASE}/mensalidades`, {
    params: { lojaId, situacao, page: pagina, size: tamanho },
  })
  return data
}

export async function gerarMensalidades(competencia: string): Promise<GerarMensalidadesResponse> {
  const { data } = await lojaApi.post<GerarMensalidadesResponse>(`${BASE}/mensalidades/gerar`, null, { params: { competencia } })
  return data
}

export async function baixarMensalidade(id: number): Promise<MensalidadeResponse> {
  const { data } = await lojaApi.patch<MensalidadeResponse>(`${BASE}/mensalidades/${id}/pagamento`)
  return data
}

export async function cancelarMensalidade(id: number): Promise<MensalidadeResponse> {
  const { data } = await lojaApi.patch<MensalidadeResponse>(`${BASE}/mensalidades/${id}/cancelamento`)
  return data
}
