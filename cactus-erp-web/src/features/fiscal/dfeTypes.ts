import type { AmbienteFiscal } from './types'

export type SituacaoManifestacaoDfe = 'NAO_MANIFESTADA' | 'CIENCIA' | 'CONFIRMADA' | 'DESCONHECIDA' | 'NAO_REALIZADA'
export type TipoManifestacao = 'CIENCIA' | 'CONFIRMACAO' | 'DESCONHECIMENTO' | 'NAO_REALIZADA'
export type SituacaoNfeRecebida = 'AUTORIZADA' | 'DENEGADA' | 'CANCELADA'

export interface DfeDocumentoResponse {
  id: number
  empresaId: number
  ambiente: AmbienteFiscal
  chaveAcesso: string
  nsu: string
  tipoConteudo: 'RESUMO' | 'COMPLETO'
  cnpjEmitente: string | null
  nomeEmitente: string | null
  inscricaoEstadual: string | null
  dataEmissao: string | null
  valorTotal: number | null
  situacaoNfe: SituacaoNfeRecebida | null
  protocolo: string | null
  situacaoManifestacao: SituacaoManifestacaoDfe
  dataCriacao: string
}

export interface DfeControleResponse {
  empresaId: number
  ambiente: AmbienteFiscal
  ultimoNsu: string
  maximoNsu: string | null
  ultimoCodigoStatus: string | null
  ultimoMotivo: string | null
  ultimaConsulta: string | null
  proximaConsultaApos: string | null
  agendamentoAtivo: boolean
}

export interface ConsultaDfeResponse {
  codigoStatus: string
  motivo: string | null
  lotesConsultados: number
  documentosRecebidos: number
  documentosNovos: number
  ultimoNsu: string
  maximoNsu: string | null
  proximaConsultaApos: string | null
}

export interface ManifestarDfeRequest {
  tipo: TipoManifestacao
  justificativa?: string
}

export interface DfeManifestacaoResponse {
  id: number
  documentoId: number
  tipo: TipoManifestacao
  codigoEvento: string
  situacao: 'REGISTRADA' | 'REJEITADA'
  protocolo: string | null
  codigoStatusSefaz: string | null
  mensagemSefaz: string | null
}

export const SITUACAO_MANIFESTACAO_LABEL: Record<SituacaoManifestacaoDfe, string> = {
  NAO_MANIFESTADA: 'Sem manifestação',
  CIENCIA: 'Ciência',
  CONFIRMADA: 'Confirmada',
  DESCONHECIDA: 'Desconhecida',
  NAO_REALIZADA: 'Não realizada',
}

export const TIPO_MANIFESTACAO_LABEL: Record<TipoManifestacao, string> = {
  CIENCIA: 'Ciência da operação (210210)',
  CONFIRMACAO: 'Confirmação da operação (210200)',
  DESCONHECIMENTO: 'Desconhecimento da operação (210220)',
  NAO_REALIZADA: 'Operação não realizada (210240)',
}

export const JUSTIFICATIVA_MIN = 15
export const JUSTIFICATIVA_MAX = 255

const CONCLUSIVAS: SituacaoManifestacaoDfe[] = ['CONFIRMADA', 'DESCONHECIDA', 'NAO_REALIZADA']

/**
 * Quais manifestações a tela oferece. A ciência só vale para quem ainda não manifestou; depois de uma manifestação
 * conclusiva (confirmação/desconhecimento/não realizada) nenhuma outra é aceita pela SEFAZ.
 */
export function manifestacoesDisponiveis(situacao: SituacaoManifestacaoDfe): TipoManifestacao[] {
  if (CONCLUSIVAS.includes(situacao)) {
    return []
  }
  const conclusivas: TipoManifestacao[] = ['CONFIRMACAO', 'DESCONHECIMENTO', 'NAO_REALIZADA']
  return situacao === 'NAO_MANIFESTADA' ? ['CIENCIA', ...conclusivas] : conclusivas
}

export function justificativaValida(texto: string | undefined): boolean {
  const tamanho = (texto ?? '').trim().length
  return tamanho >= JUSTIFICATIVA_MIN && tamanho <= JUSTIFICATIVA_MAX
}

/** A SEFAZ só aceita nova consulta depois deste instante; `agora` é parâmetro para a regra ser testável. */
export function consultaLiberada(proximaConsultaApos: string | null | undefined, agora: number = Date.now()): boolean {
  return !proximaConsultaApos || new Date(proximaConsultaApos).getTime() <= agora
}

export function formatarChave(chave: string): string {
  return chave.replace(/(\d{4})(?=\d)/g, '$1 ')
}
