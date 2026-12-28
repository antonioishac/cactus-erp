import { biApi, estoqueApi } from '@shared/api/httpClients'
import { baixarArquivo, type FormatoRelatorio } from '@shared/api/download'
import type { PageResponse } from '@shared/api/pageResponse'
import type {
  ComprasFornecedorFiltro,
  ComprasFornecedorIndicadorResponse,
  CurvaAbcFiltro,
  CurvaAbcIndicadorResponse,
  DepositoResumo,
  EstoqueValorFiltro,
  EstoqueValorIndicadorResponse,
  EtlExecucaoRequest,
  DimensaoFaturamento,
  FaturamentoDimensaoFiltro,
  FaturamentoDimensaoResponse,
  FaturamentoFiltro,
  FaturamentoIndicadorResponse,
  MargemDiariaResponse,
  ComparativoFiliaisResponse,
  PainelVendasResponse,
} from './types'

// --- Indicadores (só leitura, snapshots do ETL) ---

export async function listarEstoqueValor(
  filtro: EstoqueValorFiltro,
  pagina: number,
  tamanho = 10,
): Promise<PageResponse<EstoqueValorIndicadorResponse>> {
  const { data } = await biApi.get<PageResponse<EstoqueValorIndicadorResponse>>('/api/v1/indicadores/estoque-valor', {
    params: { dataReferencia: filtro.dataReferencia, depositoId: filtro.depositoId, page: pagina, size: tamanho },
  })
  return data
}

export async function listarCurvaAbc(
  filtro: CurvaAbcFiltro,
  pagina: number,
  tamanho = 10,
): Promise<PageResponse<CurvaAbcIndicadorResponse>> {
  const { data } = await biApi.get<PageResponse<CurvaAbcIndicadorResponse>>('/api/v1/indicadores/curva-abc', {
    params: { dataReferencia: filtro.dataReferencia, depositoId: filtro.depositoId, page: pagina, size: tamanho },
  })
  return data
}

export async function listarComprasFornecedor(
  filtro: ComprasFornecedorFiltro,
  pagina: number,
  tamanho = 10,
): Promise<PageResponse<ComprasFornecedorIndicadorResponse>> {
  const { data } = await biApi.get<PageResponse<ComprasFornecedorIndicadorResponse>>('/api/v1/indicadores/compras-fornecedor', {
    params: { anoMes: filtro.anoMes, page: pagina, size: tamanho },
  })
  return data
}

export async function exportarEstoqueValor(filtro: EstoqueValorFiltro, formato: FormatoRelatorio): Promise<void> {
  await baixarArquivo(biApi, `/api/v1/indicadores/estoque-valor/${formato}`, `estoque-valor.${formato}`, { ...filtro })
}

export async function exportarCurvaAbc(filtro: CurvaAbcFiltro, formato: FormatoRelatorio): Promise<void> {
  await baixarArquivo(biApi, `/api/v1/indicadores/curva-abc/${formato}`, `curva-abc-historico.${formato}`, { ...filtro })
}

export async function exportarComprasFornecedor(filtro: ComprasFornecedorFiltro, formato: FormatoRelatorio): Promise<void> {
  await baixarArquivo(biApi, `/api/v1/indicadores/compras-fornecedor/${formato}`, `compras-fornecedor.${formato}`, { ...filtro })
}

export async function buscarFaturamento(filtro: FaturamentoFiltro): Promise<FaturamentoIndicadorResponse> {
  const { data } = await biApi.get<FaturamentoIndicadorResponse>('/api/v1/indicadores/faturamento', { params: filtro })
  return data
}

/** Só responde com BI_COMPARAR_FILIAIS (403 sem ela). */
export async function buscarComparativoFiliais(dataInicio: string, dataFim: string): Promise<ComparativoFiliaisResponse> {
  const { data } = await biApi.get<ComparativoFiliaisResponse>('/api/v1/indicadores/filiais', { params: { dataInicio, dataFim } })
  return data
}

/** Só responde com CUSTO_CONSULTAR (403 sem ela). */
export async function buscarMargemDiaria(filtro: FaturamentoFiltro): Promise<MargemDiariaResponse[]> {
  const { data } = await biApi.get<MargemDiariaResponse[]>('/api/v1/indicadores/faturamento/margem-diaria', { params: filtro })
  return data
}

export async function exportarFaturamento(filtro: FaturamentoFiltro, formato: FormatoRelatorio): Promise<void> {
  await baixarArquivo(biApi, `/api/v1/indicadores/faturamento/${formato}`, `faturamento.${formato}`, { ...filtro })
}

export async function buscarFaturamentoDimensao(
  dimensao: DimensaoFaturamento,
  filtro: FaturamentoDimensaoFiltro,
  pagina: number,
  tamanho = 10,
): Promise<FaturamentoDimensaoResponse> {
  const { data } = await biApi.get<FaturamentoDimensaoResponse>(`/api/v1/indicadores/faturamento/${dimensao}`, {
    params: { ...filtro, page: pagina, size: tamanho },
  })
  return data
}

// --- ETL ---

export async function executarEtl(request: EtlExecucaoRequest): Promise<void> {
  await biApi.post('/api/v1/etl/executar', request)
}

// --- Lookup cross-serviço (controle-estoque-service), só pra alimentar o filtro de depósito ---

export async function listarDepositosAtivos(empresaId: number): Promise<DepositoResumo[]> {
  const { data } = await estoqueApi.get<DepositoResumo[]>(`/api/v1/depositos/empresa/${empresaId}/ativos`)
  return data
}

export async function buscarPainelVendas(empresaId: number): Promise<PainelVendasResponse> {
  const { data } = await biApi.get<PainelVendasResponse>('/api/v1/indicadores/painel', { params: { empresaId } })
  return data
}

export async function definirMetaVenda(empresaId: number, mes: string, valor: number): Promise<void> {
  await biApi.put('/api/v1/indicadores/painel/meta', { empresaId, mes, valor })
}
