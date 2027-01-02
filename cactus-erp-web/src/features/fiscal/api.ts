import { cadastroBaseApi, fiscalApi } from '@shared/api/httpClients'
import { baixarArquivo, type FormatoRelatorio } from '@shared/api/download'
import type { PageResponse } from '@shared/api/pageResponse'
import type {
  CancelarNotaFiscalRequest,
  DadosTransporteNfeRequest,
  CartaCorrecaoRequest,
  CartaCorrecaoResponse,
  InutilizacaoNumeracaoNfeResponse,
  InutilizarNumeracaoNfeRequest,
  ClienteResumo,
  CancelarMdfeRequest,
  CteCabecalhoResponse,
  CteDisponivelMdfe,
  EncerrarMdfeRequest,
  GerarMdfeRequest,
  GerarMdfeCargaPropriaRequest,
  NfeDisponivelMdfe,
  MdfeCabecalhoResponse,
  GerarCteDeVendaRequest,
  GerarNotaServicoRequest,
  ListaServicoMunicipalRequest,
  ListaServicoMunicipalResponse,
  NotaFiscalEletronicaResponse,
  NotaFiscalServicoResponse,
  SituacaoNotaFiscal,
  TransportadoraResumo,
} from './types'

// --- NF-e ---

export async function listarNotasFiscais(pagina: number, tamanho = 10, situacao?: SituacaoNotaFiscal): Promise<PageResponse<NotaFiscalEletronicaResponse>> {
  const { data } = await fiscalApi.get<PageResponse<NotaFiscalEletronicaResponse>>('/api/v1/notas-fiscais', {
    params: { page: pagina, size: tamanho, situacao },
  })
  return data
}

export async function buscarNotaFiscal(id: number): Promise<NotaFiscalEletronicaResponse> {
  const { data } = await fiscalApi.get<NotaFiscalEletronicaResponse>(`/api/v1/notas-fiscais/${id}`)
  return data
}

export async function gerarNotaFiscalDeVenda(vendaId: number): Promise<NotaFiscalEletronicaResponse> {
  const { data } = await fiscalApi.post<NotaFiscalEletronicaResponse>(`/api/v1/notas-fiscais/de-venda/${vendaId}`)
  return data
}

/** nfeProc (NF-e assinada + protocolo) — só existe para nota AUTORIZADA/DENEGADA. */
export async function baixarXmlNotaFiscal(id: number): Promise<void> {
  await baixarArquivo(fiscalApi, `/api/v1/notas-fiscais/${id}/xml`, `nfe-${id}.xml`)
}

/** DANFE simplificado (espelho em PDF) — só NF-e AUTORIZADA/CANCELADA. */
export async function baixarDanfeNotaFiscal(id: number): Promise<void> {
  await baixarArquivo(fiscalApi, `/api/v1/notas-fiscais/${id}/danfe`, `danfe-nfe-${id}.pdf`)
}

export async function devolverNotaFiscal(id: number): Promise<NotaFiscalEletronicaResponse> {
  const { data } = await fiscalApi.post<NotaFiscalEletronicaResponse>(`/api/v1/notas-fiscais/${id}/devolucao`)
  return data
}

export async function cancelarNotaFiscal(id: number, request: CancelarNotaFiscalRequest): Promise<NotaFiscalEletronicaResponse> {
  const { data } = await fiscalApi.post<NotaFiscalEletronicaResponse>(`/api/v1/notas-fiscais/${id}/cancelar`, request)
  return data
}

export async function listarCartasCorrecao(notaId: number): Promise<CartaCorrecaoResponse[]> {
  const { data } = await fiscalApi.get<CartaCorrecaoResponse[]>(`/api/v1/notas-fiscais/${notaId}/cartas-correcao`)
  return data
}

export async function enviarCartaCorrecao(notaId: number, request: CartaCorrecaoRequest): Promise<CartaCorrecaoResponse> {
  const { data } = await fiscalApi.post<CartaCorrecaoResponse>(`/api/v1/notas-fiscais/${notaId}/cartas-correcao`, request)
  return data
}

/** Retorno da SEFAZ do evento 110110. */
export async function baixarXmlCartaCorrecao(notaId: number, cartaId: number): Promise<void> {
  await baixarArquivo(fiscalApi, `/api/v1/notas-fiscais/${notaId}/cartas-correcao/${cartaId}/xml`, `cce-nfe-${notaId}-${cartaId}.xml`)
}

export async function listarInutilizacoesNfe(
  empresaId: number,
  pagina: number,
  tamanho = 10,
): Promise<PageResponse<InutilizacaoNumeracaoNfeResponse>> {
  const { data } = await fiscalApi.get<PageResponse<InutilizacaoNumeracaoNfeResponse>>('/api/v1/inutilizacoes-nfe', {
    params: { empresaId, page: pagina, size: tamanho, sort: 'id,desc' },
  })
  return data
}

export async function inutilizarNumeracaoNfe(request: InutilizarNumeracaoNfeRequest): Promise<InutilizacaoNumeracaoNfeResponse> {
  const { data } = await fiscalApi.post<InutilizacaoNumeracaoNfeResponse>('/api/v1/inutilizacoes-nfe', request)
  return data
}

/** retInutNFe — existe para homologadas e rejeitadas com retorno da SEFAZ. */
export async function baixarXmlInutilizacaoNfe(id: number): Promise<void> {
  await baixarArquivo(fiscalApi, `/api/v1/inutilizacoes-nfe/${id}/xml`, `inutilizacao-nfe-${id}.xml`)
}

export async function reprocessarIntegracaoNotaFiscal(id: number): Promise<NotaFiscalEletronicaResponse> {
  const { data } = await fiscalApi.post<NotaFiscalEletronicaResponse>(`/api/v1/notas-fiscais/${id}/integracao`)
  return data
}

export async function emitirNotaFiscal(id: number): Promise<NotaFiscalEletronicaResponse> {
  const { data } = await fiscalApi.post<NotaFiscalEletronicaResponse>(`/api/v1/notas-fiscais/${id}/emitir`)
  return data
}

export async function informarTransporteNotaFiscal(id: number, request: DadosTransporteNfeRequest): Promise<NotaFiscalEletronicaResponse> {
  const { data } = await fiscalApi.put<NotaFiscalEletronicaResponse>(`/api/v1/notas-fiscais/${id}/transporte`, request)
  return data
}

// --- CT-e ---

export async function listarCtes(pagina: number, tamanho = 10): Promise<PageResponse<CteCabecalhoResponse>> {
  const { data } = await fiscalApi.get<PageResponse<CteCabecalhoResponse>>('/api/v1/ctes', {
    params: { page: pagina, size: tamanho },
  })
  return data
}

export async function buscarCte(id: number): Promise<CteCabecalhoResponse> {
  const { data } = await fiscalApi.get<CteCabecalhoResponse>(`/api/v1/ctes/${id}`)
  return data
}

export async function gerarCteDeVenda(vendaId: number, request: GerarCteDeVendaRequest): Promise<CteCabecalhoResponse> {
  const { data } = await fiscalApi.post<CteCabecalhoResponse>(`/api/v1/ctes/de-venda/${vendaId}`, request)
  return data
}

export async function emitirCte(id: number): Promise<CteCabecalhoResponse> {
  const { data } = await fiscalApi.post<CteCabecalhoResponse>(`/api/v1/ctes/${id}/emitir`)
  return data
}

// --- NFS-e ---

export async function listarNotasServico(pagina: number, tamanho = 10): Promise<PageResponse<NotaFiscalServicoResponse>> {
  const { data } = await fiscalApi.get<PageResponse<NotaFiscalServicoResponse>>('/api/v1/notas-servico', {
    params: { page: pagina, size: tamanho },
  })
  return data
}

export async function buscarNotaServico(id: number): Promise<NotaFiscalServicoResponse> {
  const { data } = await fiscalApi.get<NotaFiscalServicoResponse>(`/api/v1/notas-servico/${id}`)
  return data
}

export async function gerarNotaServicoDeOs(osAberturaId: number, request: GerarNotaServicoRequest): Promise<NotaFiscalServicoResponse> {
  const { data } = await fiscalApi.post<NotaFiscalServicoResponse>(`/api/v1/notas-servico/de-os/${osAberturaId}`, request)
  return data
}

export async function emitirNotaServico(id: number): Promise<NotaFiscalServicoResponse> {
  const { data } = await fiscalApi.post<NotaFiscalServicoResponse>(`/api/v1/notas-servico/${id}/emitir`)
  return data
}

// --- Lista de Serviço Municipal (catálogo) ---

export async function listarListasServico(pagina: number, tamanho = 10): Promise<PageResponse<ListaServicoMunicipalResponse>> {
  const { data } = await fiscalApi.get<PageResponse<ListaServicoMunicipalResponse>>('/api/v1/listas-servico-municipal', {
    params: { page: pagina, size: tamanho },
  })
  return data
}

export async function listarTodasListasServico(): Promise<ListaServicoMunicipalResponse[]> {
  const { data } = await fiscalApi.get<PageResponse<ListaServicoMunicipalResponse>>('/api/v1/listas-servico-municipal', {
    params: { size: 200 },
  })
  return data.conteudo
}

export async function criarListaServico(request: ListaServicoMunicipalRequest): Promise<ListaServicoMunicipalResponse> {
  const { data } = await fiscalApi.post<ListaServicoMunicipalResponse>('/api/v1/listas-servico-municipal', request)
  return data
}

export async function atualizarListaServico(id: number, request: ListaServicoMunicipalRequest): Promise<ListaServicoMunicipalResponse> {
  const { data } = await fiscalApi.put<ListaServicoMunicipalResponse>(`/api/v1/listas-servico-municipal/${id}`, request)
  return data
}

export async function excluirListaServico(id: number): Promise<void> {
  await fiscalApi.delete(`/api/v1/listas-servico-municipal/${id}`)
}

// --- Lookups cross-serviço, só pra alimentar resumo/exibição ---

export async function buscarClienteResumo(id: number): Promise<ClienteResumo> {
  const { data } = await cadastroBaseApi.get<ClienteResumo>(`/api/v1/clientes/${id}`)
  return data
}

export async function buscarTransportadoraResumo(id: number): Promise<TransportadoraResumo> {
  const { data } = await cadastroBaseApi.get<TransportadoraResumo>(`/api/v1/transportadoras/${id}`)
  return data
}

// --- Relatório: Notas Emitidas por Período (unificado NF-e/NFC-e/NFS-e/CT-e) ---

export interface NotaFiscalPeriodoItem {
  tipoDocumento: 'NFE' | 'NFCE' | 'NFSE' | 'CTE'
  numero: string
  serie?: string
  dataEmissao?: string
  situacao: SituacaoNotaFiscal
  valorTotal: number
}

export async function buscarNotasPorPeriodo(
  dataInicio: string,
  dataFim: string,
  empresaId: number | undefined,
): Promise<NotaFiscalPeriodoItem[]> {
  const { data } = await fiscalApi.get<NotaFiscalPeriodoItem[]>('/api/v1/relatorios/notas-periodo', {
    params: { dataInicio, dataFim, empresaId },
  })
  return data
}

export async function exportarNotasPorPeriodo(
  dataInicio: string,
  dataFim: string,
  empresaId: number | undefined,
  formato: FormatoRelatorio,
): Promise<void> {
  await baixarArquivo(fiscalApi, `/api/v1/relatorios/notas-periodo/${formato}`, `notas-periodo.${formato}`, {
    dataInicio,
    dataFim,
    empresaId,
  })
}

// --- MDF-e ---

export async function listarMdfes(pagina: number, tamanho = 10): Promise<PageResponse<MdfeCabecalhoResponse>> {
  const { data } = await fiscalApi.get<PageResponse<MdfeCabecalhoResponse>>('/api/v1/mdfes', {
    params: { page: pagina, size: tamanho, sort: 'id,desc' },
  })
  return data
}

export async function listarCtesDisponiveisParaMdfe(empresaId: number): Promise<CteDisponivelMdfe[]> {
  const { data } = await fiscalApi.get<CteDisponivelMdfe[]>('/api/v1/mdfes/ctes-disponiveis', { params: { empresaId } })
  return data
}

export async function listarNfesDisponiveisParaMdfe(empresaId: number): Promise<NfeDisponivelMdfe[]> {
  const { data } = await fiscalApi.get<NfeDisponivelMdfe[]>('/api/v1/mdfes/nfes-disponiveis', { params: { empresaId } })
  return data
}

export async function gerarMdfeCargaPropria(request: GerarMdfeCargaPropriaRequest): Promise<MdfeCabecalhoResponse> {
  const { data } = await fiscalApi.post<MdfeCabecalhoResponse>('/api/v1/mdfes/carga-propria', request)
  return data
}

export async function buscarMdfe(id: number): Promise<MdfeCabecalhoResponse> {
  const { data } = await fiscalApi.get<MdfeCabecalhoResponse>(`/api/v1/mdfes/${id}`)
  return data
}

export async function gerarMdfe(request: GerarMdfeRequest): Promise<MdfeCabecalhoResponse> {
  const { data } = await fiscalApi.post<MdfeCabecalhoResponse>('/api/v1/mdfes', request)
  return data
}

export async function excluirMdfe(id: number): Promise<void> {
  await fiscalApi.delete(`/api/v1/mdfes/${id}`)
}

export async function emitirMdfe(id: number): Promise<MdfeCabecalhoResponse> {
  const { data } = await fiscalApi.post<MdfeCabecalhoResponse>(`/api/v1/mdfes/${id}/emitir`)
  return data
}

export async function encerrarMdfe(id: number, request: EncerrarMdfeRequest): Promise<MdfeCabecalhoResponse> {
  const { data } = await fiscalApi.post<MdfeCabecalhoResponse>(`/api/v1/mdfes/${id}/encerrar`, request)
  return data
}

export async function cancelarMdfe(id: number, request: CancelarMdfeRequest): Promise<MdfeCabecalhoResponse> {
  const { data } = await fiscalApi.post<MdfeCabecalhoResponse>(`/api/v1/mdfes/${id}/cancelar`, request)
  return data
}

export async function baixarPacoteContador(empresaId: number, dataInicio: string, dataFim: string, danfe: boolean) {
  await baixarArquivo(fiscalApi, '/api/v1/contador/pacote', 'contador.zip', { empresaId, dataInicio, dataFim, danfe })
}

export async function baixarResumoCfop(empresaId: number, dataInicio: string, dataFim: string, formato: 'pdf' | 'xlsx') {
  await baixarArquivo(fiscalApi, `/api/v1/contador/resumo-cfop/${formato}`, `resumo-cfop.${formato}`, { empresaId, dataInicio, dataFim })
}

export interface ValidadeCertificado {
  situacao: 'VALIDO' | 'VENCE_EM_BREVE' | 'VENCIDO' | 'A3_NAO_VERIFICADO' | 'NAO_CONFIGURADO' | 'ILEGIVEL'
  validoAte: string | null
  diasRestantes: number | null
}

export async function consultarCertificado(empresaId: number): Promise<ValidadeCertificado> {
  const { data } = await fiscalApi.get<ValidadeCertificado>('/api/v1/contador/certificado', { params: { empresaId } })
  return data
}

export interface NumeracaoSerie {
  modelo: string
  serie: string
  primeiro: number
  ultimo: number
  buracos: { inicial: number; ultimo: number }[]
  pendentes: { numero: number; situacao: string; notaId: number }[]
}

export async function conferirNumeracao(empresaId: number) {
  const { data } = await fiscalApi.get<NumeracaoSerie[]>('/api/v1/contador/numeracao', { params: { empresaId } })
  return data
}
