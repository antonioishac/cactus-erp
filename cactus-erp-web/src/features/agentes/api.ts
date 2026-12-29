import { agentesApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'
import type {
  AgenteConfigRequest,
  AgenteEmpresaRequest,
  AgenteEmpresaResponse,
  AgenteResponse,
  ConciliacaoRodadaResponse,
  ConciliacaoSugestaoResponse,
  PrecoRodadaResponse,
  PrecoSugestaoResponse,
  QualidadeRodadaResponse,
  QualidadeSugestaoResponse,
  TipoProblemaQualidade,
  SituacaoSugestao,
  TipoSugestaoPreco,
  ExecucaoResponse,
  LoteResultado,
  PropostaResponse,
  RespostaPergunta,
  SituacaoProposta,
} from './types'

const BASE = '/api/v1/agentes'

export async function obterEmpresa(): Promise<AgenteEmpresaResponse> {
  return (await agentesApi.get<AgenteEmpresaResponse>(`${BASE}/empresa`)).data
}

export async function atualizarEmpresa(pedido: AgenteEmpresaRequest): Promise<AgenteEmpresaResponse> {
  return (await agentesApi.put<AgenteEmpresaResponse>(`${BASE}/empresa`, pedido)).data
}

export async function listarAgentes(): Promise<AgenteResponse[]> {
  return (await agentesApi.get<AgenteResponse[]>(BASE)).data
}

export async function ajustarAgente(codigo: string, pedido: AgenteConfigRequest): Promise<AgenteResponse> {
  return (await agentesApi.put<AgenteResponse>(`${BASE}/${codigo}/config`, pedido)).data
}

export async function executarAgente(codigo: string): Promise<ExecucaoResponse> {
  return (await agentesApi.post<ExecucaoResponse>(`${BASE}/${codigo}/executar`, {})).data
}

export async function listarPropostas(
  situacao: SituacaoProposta | undefined,
  agente: string | undefined,
  pagina: number,
  tamanho = 10,
): Promise<PageResponse<PropostaResponse>> {
  const { data } = await agentesApi.get<PageResponse<PropostaResponse>>(`${BASE}/propostas`, {
    params: { situacao, agente, page: pagina, size: tamanho, sort: 'dataCriacao,desc' },
  })
  return data
}

export async function listarExecucoes(pagina: number, tamanho = 10): Promise<PageResponse<ExecucaoResponse>> {
  const { data } = await agentesApi.get<PageResponse<ExecucaoResponse>>(`${BASE}/execucoes`, {
    params: { page: pagina, size: tamanho },
  })
  return data
}

export async function aprovarProposta(id: number): Promise<PropostaResponse> {
  return (await agentesApi.post<PropostaResponse>(`${BASE}/propostas/${id}/aprovar`, {})).data
}

export async function rejeitarProposta(id: number, motivo?: string): Promise<PropostaResponse> {
  return (await agentesApi.post<PropostaResponse>(`${BASE}/propostas/${id}/rejeitar`, { motivo })).data
}

export async function reverterProposta(id: number, motivo?: string): Promise<PropostaResponse> {
  return (await agentesApi.post<PropostaResponse>(`${BASE}/propostas/${id}/reverter`, { motivo })).data
}

export async function aprovarLote(ids: number[]): Promise<LoteResultado> {
  return (await agentesApi.post<LoteResultado>(`${BASE}/propostas/aprovar-lote`, { ids })).data
}

export async function perguntarAoErp(pergunta: string): Promise<RespostaPergunta> {
  // o modelo local pode levar minutos: sem o limite padrão de tempo
  return (await agentesApi.post<RespostaPergunta>(`${BASE}/perguntar`, { pergunta }, { timeout: 0 })).data
}

export async function perguntarAoEstoque(pergunta: string): Promise<RespostaPergunta & { aviso: string | null }> {
  return (await agentesApi.post<RespostaPergunta & { aviso: string | null }>(`${BASE}/perguntar/estoque`, { pergunta }, { timeout: 0 })).data
}

/** A imagem proposta exige o token: baixa como blob e o chamador cria o object URL. */
export async function baixarAnexo(id: number): Promise<Blob> {
  return (await agentesApi.get<Blob>(`${BASE}/propostas/${id}/anexo`, { responseType: 'blob' })).data
}

const CONCILIACAO = `${BASE}/conciliacao/sugestoes`

export async function gerarSugestoesConciliacao(contaBancariaId: number): Promise<ConciliacaoRodadaResponse> {
  // o desempate pelo modelo local pode demorar: sem o limite padrão de tempo
  return (await agentesApi.post<ConciliacaoRodadaResponse>(`${CONCILIACAO}/gerar`, {}, { params: { contaBancariaId }, timeout: 0 })).data
}

export async function listarSugestoesConciliacao(
  contaBancariaId: number,
  situacao: SituacaoSugestao | undefined,
  pagina: number,
  tamanho = 20,
): Promise<PageResponse<ConciliacaoSugestaoResponse>> {
  const { data } = await agentesApi.get<PageResponse<ConciliacaoSugestaoResponse>>(CONCILIACAO, {
    params: { contaBancariaId, situacao, page: pagina, size: tamanho },
  })
  return data
}

export async function aceitarSugestaoConciliacao(id: number): Promise<ConciliacaoSugestaoResponse> {
  return (await agentesApi.post<ConciliacaoSugestaoResponse>(`${CONCILIACAO}/${id}/aceitar`, {})).data
}

export async function rejeitarSugestaoConciliacao(id: number, motivo?: string): Promise<ConciliacaoSugestaoResponse> {
  return (await agentesApi.post<ConciliacaoSugestaoResponse>(`${CONCILIACAO}/${id}/rejeitar`, { motivo })).data
}

const PRECO = `${BASE}/preco/sugestoes`

export async function gerarSugestoesPreco(): Promise<PrecoRodadaResponse> {
  // o comentário do modelo local pode demorar: sem o limite padrão de tempo
  return (await agentesApi.post<PrecoRodadaResponse>(`${PRECO}/gerar`, {}, { timeout: 0 })).data
}

export async function gerarSugestoesPrecoPorFicha(perfilId: number): Promise<PrecoRodadaResponse> {
  return (await agentesApi.post<PrecoRodadaResponse>(`${PRECO}/gerar-por-ficha`, {}, { params: { perfilId }, timeout: 0 })).data
}

export async function listarSugestoesPreco(
  situacao: SituacaoSugestao | undefined,
  tipo: TipoSugestaoPreco | undefined,
  pagina: number,
  tamanho = 20,
): Promise<PageResponse<PrecoSugestaoResponse>> {
  const { data } = await agentesApi.get<PageResponse<PrecoSugestaoResponse>>(PRECO, {
    params: { situacao, tipo, page: pagina, size: tamanho },
  })
  return data
}

export async function aceitarSugestaoPreco(id: number): Promise<PrecoSugestaoResponse> {
  return (await agentesApi.post<PrecoSugestaoResponse>(`${PRECO}/${id}/aceitar`, {})).data
}

export async function rejeitarSugestaoPreco(id: number, motivo?: string): Promise<PrecoSugestaoResponse> {
  return (await agentesApi.post<PrecoSugestaoResponse>(`${PRECO}/${id}/rejeitar`, { motivo })).data
}

const QUALIDADE = `${BASE}/qualidade-cadastro/sugestoes`

export async function gerarSugestoesQualidade(): Promise<QualidadeRodadaResponse> {
  // varredura do catálogo e perguntas ao modelo local podem demorar: sem o limite padrão de tempo
  return (await agentesApi.post<QualidadeRodadaResponse>(`${QUALIDADE}/gerar`, {}, { timeout: 0 })).data
}

export async function listarSugestoesQualidade(
  situacao: SituacaoSugestao | undefined,
  tipo: TipoProblemaQualidade | undefined,
  pagina: number,
  tamanho = 20,
): Promise<PageResponse<QualidadeSugestaoResponse>> {
  const { data } = await agentesApi.get<PageResponse<QualidadeSugestaoResponse>>(QUALIDADE, {
    params: { situacao, tipo, page: pagina, size: tamanho },
  })
  return data
}

export async function aceitarSugestaoQualidade(id: number): Promise<QualidadeSugestaoResponse> {
  return (await agentesApi.post<QualidadeSugestaoResponse>(`${QUALIDADE}/${id}/aceitar`, {})).data
}

export async function rejeitarSugestaoQualidade(id: number, motivo?: string): Promise<QualidadeSugestaoResponse> {
  return (await agentesApi.post<QualidadeSugestaoResponse>(`${QUALIDADE}/${id}/rejeitar`, { motivo })).data
}
