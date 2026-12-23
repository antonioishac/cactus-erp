import { fiscalApi } from '@shared/api/httpClients'
import { baixarArquivo } from '@shared/api/download'
import type { PageResponse } from '@shared/api/pageResponse'
import type {
  ConsultaDfeResponse,
  DfeControleResponse,
  DfeDocumentoResponse,
  DfeManifestacaoResponse,
  ManifestarDfeRequest,
  SituacaoManifestacaoDfe,
} from './dfeTypes'

export async function listarDfeDocumentos(
  empresaId: number,
  pagina: number,
  tamanho = 10,
  situacaoManifestacao?: SituacaoManifestacaoDfe,
  busca?: string,
): Promise<PageResponse<DfeDocumentoResponse>> {
  const { data } = await fiscalApi.get<PageResponse<DfeDocumentoResponse>>('/api/v1/dfe/documentos', {
    params: { empresaId, page: pagina, size: tamanho, situacaoManifestacao, busca: busca || undefined, sort: 'id,desc' },
  })
  return data
}

export async function buscarDfeControle(empresaId: number): Promise<DfeControleResponse> {
  const { data } = await fiscalApi.get<DfeControleResponse>('/api/v1/dfe/controle', { params: { empresaId } })
  return data
}

/** distNSU. A SEFAZ só aceita nova consulta depois do intervalo mínimo; antes disso o backend responde 429 sem consultar. */
export async function consultarDfeNovos(empresaId: number): Promise<ConsultaDfeResponse> {
  const { data } = await fiscalApi.post<ConsultaDfeResponse>('/api/v1/dfe/consultas', { empresaId })
  return data
}

export async function manifestarDfe(documentoId: number, request: ManifestarDfeRequest): Promise<DfeManifestacaoResponse> {
  const { data } = await fiscalApi.post<DfeManifestacaoResponse>(`/api/v1/dfe/documentos/${documentoId}/manifestacoes`, request)
  return data
}

export async function baixarXmlDfe(id: number): Promise<void> {
  await baixarArquivo(fiscalApi, `/api/v1/dfe/documentos/${id}/xml`, `dfe-${id}.xml`)
}
