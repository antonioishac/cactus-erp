import { comprasApi, contabilidadeApi, financeiroApi, vendasApi } from '@shared/api/httpClients'
import { baixarArquivo, type FormatoRelatorio } from '@shared/api/download'
import type { PageResponse } from '@shared/api/pageResponse'
import type {
  AplicacaoPlanoPadraoResponse,
  BalanceteItemResponse,
  DreResponse,
  CentroCustoRequest,
  CentroCustoResponse,
  EstornarLancamentoRequest,
  LancamentoContabilRequest,
  LancamentoContabilResponse,
  LancamentosFiltro,
  PlanoContaRequest,
  PlanoContaResponse,
  RazaoItemResponse,
  RegraContabilizacaoRequest,
  RegraContabilizacaoResponse,
  RegrasFiltro,
} from './types'

const BASE = '/api/v1'

// --- Plano de Contas ---

export async function listarPlanoContas(
  empresaId: number,
  pagina: number,
  tamanhoPagina: number,
): Promise<PageResponse<PlanoContaResponse>> {
  const { data } = await contabilidadeApi.get<PageResponse<PlanoContaResponse>>(`${BASE}/plano-contas`, {
    params: { empresaId, page: pagina, size: tamanhoPagina, sort: 'codigo,asc' },
  })
  return data
}

export async function listarTodasContas(empresaId: number): Promise<PlanoContaResponse[]> {
  const { data } = await contabilidadeApi.get<PlanoContaResponse[]>(`${BASE}/plano-contas/todas`, {
    params: { empresaId },
  })
  return data
}

export async function buscarPlanoConta(id: number): Promise<PlanoContaResponse> {
  const { data } = await contabilidadeApi.get<PlanoContaResponse>(`${BASE}/plano-contas/${id}`)
  return data
}

export async function criarPlanoConta(request: PlanoContaRequest): Promise<PlanoContaResponse> {
  const { data } = await contabilidadeApi.post<PlanoContaResponse>(`${BASE}/plano-contas`, request)
  return data
}

export async function atualizarPlanoConta(id: number, request: PlanoContaRequest): Promise<PlanoContaResponse> {
  const { data } = await contabilidadeApi.put<PlanoContaResponse>(`${BASE}/plano-contas/${id}`, request)
  return data
}

export async function excluirPlanoConta(id: number): Promise<void> {
  await contabilidadeApi.delete(`${BASE}/plano-contas/${id}`)
}

// --- Centro de Custo ---

export async function listarCentrosCusto(
  empresaId: number,
  pagina: number,
  tamanhoPagina: number,
): Promise<PageResponse<CentroCustoResponse>> {
  const { data } = await contabilidadeApi.get<PageResponse<CentroCustoResponse>>(`${BASE}/centros-custo`, {
    params: { empresaId, page: pagina, size: tamanhoPagina, sort: 'codigo,asc' },
  })
  return data
}

export async function listarTodosCentrosCusto(empresaId: number): Promise<CentroCustoResponse[]> {
  const { data } = await contabilidadeApi.get<CentroCustoResponse[]>(`${BASE}/centros-custo/todos`, {
    params: { empresaId },
  })
  return data
}

export async function criarCentroCusto(request: CentroCustoRequest): Promise<CentroCustoResponse> {
  const { data } = await contabilidadeApi.post<CentroCustoResponse>(`${BASE}/centros-custo`, request)
  return data
}

export async function atualizarCentroCusto(id: number, request: CentroCustoRequest): Promise<CentroCustoResponse> {
  const { data } = await contabilidadeApi.put<CentroCustoResponse>(`${BASE}/centros-custo/${id}`, request)
  return data
}

export async function excluirCentroCusto(id: number): Promise<void> {
  await contabilidadeApi.delete(`${BASE}/centros-custo/${id}`)
}

// --- Lançamento Contábil ---

export async function listarLancamentos(
  filtro: LancamentosFiltro,
  pagina: number,
  tamanhoPagina: number,
): Promise<PageResponse<LancamentoContabilResponse>> {
  const { data } = await contabilidadeApi.get<PageResponse<LancamentoContabilResponse>>(
    `${BASE}/lancamentos-contabeis`,
    { params: { ...filtro, page: pagina, size: tamanhoPagina, sort: 'dataLancamento,desc' } },
  )
  return data
}

export async function buscarLancamento(id: number): Promise<LancamentoContabilResponse> {
  const { data } = await contabilidadeApi.get<LancamentoContabilResponse>(`${BASE}/lancamentos-contabeis/${id}`)
  return data
}

export async function criarLancamento(request: LancamentoContabilRequest): Promise<LancamentoContabilResponse> {
  const { data } = await contabilidadeApi.post<LancamentoContabilResponse>(`${BASE}/lancamentos-contabeis`, request)
  return data
}

export async function estornarLancamento(
  id: number,
  request: EstornarLancamentoRequest,
): Promise<LancamentoContabilResponse> {
  const { data } = await contabilidadeApi.post<LancamentoContabilResponse>(
    `${BASE}/lancamentos-contabeis/${id}/estornar`,
    request,
  )
  return data
}

// --- Regras de Contabilização ---

export async function listarRegras(
  empresaId: number,
  filtro: RegrasFiltro,
  pagina: number,
  tamanhoPagina: number,
): Promise<PageResponse<RegraContabilizacaoResponse>> {
  const { data } = await contabilidadeApi.get<PageResponse<RegraContabilizacaoResponse>>(
    `${BASE}/regras-contabilizacao`,
    { params: { empresaId, ...filtro, page: pagina, size: tamanhoPagina, sort: 'evento,asc' } },
  )
  return data
}

export async function criarRegra(request: RegraContabilizacaoRequest): Promise<RegraContabilizacaoResponse> {
  const { data } = await contabilidadeApi.post<RegraContabilizacaoResponse>(`${BASE}/regras-contabilizacao`, request)
  return data
}

export async function atualizarRegra(
  id: number,
  request: RegraContabilizacaoRequest,
): Promise<RegraContabilizacaoResponse> {
  const { data } = await contabilidadeApi.put<RegraContabilizacaoResponse>(
    `${BASE}/regras-contabilizacao/${id}`,
    request,
  )
  return data
}

export async function aplicarPlanoPadrao(empresaId: number): Promise<AplicacaoPlanoPadraoResponse> {
  const { data } = await contabilidadeApi.post<AplicacaoPlanoPadraoResponse>(
    `${BASE}/plano-contas/aplicar-padrao`,
    null,
    { params: { empresaId } },
  )
  return data
}

export async function excluirRegra(id: number): Promise<void> {
  await contabilidadeApi.delete(`${BASE}/regras-contabilizacao/${id}`)
}

// --- Relatórios ---

export async function buscarDre(
  empresaId: number,
  dataInicio: string,
  dataFim: string,
  centroCustoId?: number,
): Promise<DreResponse> {
  const { data } = await contabilidadeApi.get<DreResponse>(`${BASE}/relatorios/dre`, {
    params: { empresaId, dataInicio, dataFim, centroCustoId },
  })
  return data
}

export async function exportarDre(
  formato: 'pdf' | 'xlsx',
  params: { empresaId: number; dataInicio: string; dataFim: string; centroCustoId?: number },
): Promise<void> {
  const { baixarArquivo } = await import('@shared/api/download')
  await baixarArquivo(contabilidadeApi, `${BASE}/relatorios/dre/${formato}`, `dre.${formato}`, params)
}

export async function buscarBalancete(
  empresaId: number,
  dataInicio: string,
  dataFim: string,
): Promise<BalanceteItemResponse[]> {
  const { data } = await contabilidadeApi.get<BalanceteItemResponse[]>(`${BASE}/relatorios/balancete`, {
    params: { empresaId, dataInicio, dataFim },
  })
  return data
}

export async function exportarBalancete(
  empresaId: number,
  dataInicio: string,
  dataFim: string,
  formato: FormatoRelatorio,
): Promise<void> {
  await baixarArquivo(contabilidadeApi, `${BASE}/relatorios/balancete/${formato}`, `balancete.${formato}`, {
    empresaId,
    dataInicio,
    dataFim,
  })
}

export async function buscarRazao(
  empresaId: number,
  contaId: number,
  dataInicio: string,
  dataFim: string,
): Promise<RazaoItemResponse[]> {
  const { data } = await contabilidadeApi.get<RazaoItemResponse[]>(`${BASE}/relatorios/razao`, {
    params: { empresaId, contaId, dataInicio, dataFim },
  })
  return data
}

export async function exportarRazao(
  empresaId: number,
  contaId: number,
  dataInicio: string,
  dataFim: string,
  formato: FormatoRelatorio,
): Promise<void> {
  await baixarArquivo(contabilidadeApi, `${BASE}/relatorios/razao/${formato}`, `razao.${formato}`, {
    empresaId,
    contaId,
    dataInicio,
    dataFim,
  })
}

// --- Orçamento ---

export async function compararOrcamento(
  empresaId: number,
  mesInicio: string,
  mesFim: string,
  centroCustoId?: number,
): Promise<import('./types').OrcamentoLinha[]> {
  const { data } = await contabilidadeApi.get(`${BASE}/orcamentos/comparativo`, {
    params: { empresaId, mesInicio, mesFim, centroCustoId },
  })
  return data
}

export async function definirOrcamento(request: import('./types').OrcamentoRequest): Promise<void> {
  await contabilidadeApi.put(`${BASE}/orcamentos`, request)
}

export async function baixarLancamentosCsv(empresaId: number, dataInicio: string, dataFim: string) {
  await baixarArquivo(contabilidadeApi, '/api/v1/lancamentos-contabeis/exportar-csv', 'lancamentos.csv', { empresaId, dataInicio, dataFim })
}

// --- Pendências de contabilização ---

export async function listarPendencias(
  empresaId: number,
  evento: import('./types').EventoContabil | undefined,
  pagina: number,
  tamanhoPagina: number,
): Promise<PageResponse<import('./types').EventoPendenteResponse>> {
  const { data } = await contabilidadeApi.get(`${BASE}/contabilizacao/pendencias`, {
    params: { empresaId, evento, page: pagina, size: tamanhoPagina },
  })
  return data
}

export async function reprocessarPendencia(id: number): Promise<void> {
  await contabilidadeApi.post(`${BASE}/contabilizacao/pendencias/${id}/reprocessar`)
}

export async function reprocessarPendencias(
  empresaId: number,
): Promise<{ contabilizados: number; aindaPendentes: number }> {
  const { data } = await contabilidadeApi.post(`${BASE}/contabilizacao/pendencias/reprocessar`, null, {
    params: { empresaId },
  })
  return data
}

export async function descartarPendencia(id: number): Promise<void> {
  await contabilidadeApi.delete(`${BASE}/contabilizacao/pendencias/${id}`)
}

// --- Envios à contabilidade: cada serviço de origem publica a própria fila ---

const ORIGENS_ENVIO = { vendas: vendasApi, financeiro: financeiroApi, compras: comprasApi }

export async function listarEnvios(
  origem: import('./types').OrigemEnvio,
  empresaId: number,
  situacao: import('./types').SituacaoEnvio | undefined,
  pagina: number,
  tamanhoPagina: number,
): Promise<PageResponse<import('./types').EnvioContabilResponse>> {
  const { data } = await ORIGENS_ENVIO[origem].get(`${BASE}/envios-contabeis`, {
    params: { empresaId, situacao, page: pagina, size: tamanhoPagina },
  })
  return data
}

export async function reenviarEnvio(
  origem: import('./types').OrigemEnvio,
  id: number,
): Promise<import('./types').EnvioContabilResponse> {
  const { data } = await ORIGENS_ENVIO[origem].post(`${BASE}/envios-contabeis/${id}/reenviar`)
  return data
}
