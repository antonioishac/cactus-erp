/** Único status que permite reprocessar — os outros 3 são etapas normais do fluxo. */
export type StatusRegistroSincronizacao = 'RECEBIDO' | 'PUBLICADO' | 'PROCESSADO' | 'ERRO'
export const STATUS_REGISTRO_LABEL: Record<StatusRegistroSincronizacao, string> = {
  RECEBIDO: 'Recebido (aguardando publicação)',
  PUBLICADO: 'Publicado (na fila)',
  PROCESSADO: 'Processado com sucesso',
  ERRO: 'Erro (esgotou tentativas)',
}

/** `ESTOQUE_MOVIMENTO` vai pro estoque; os 5 de caixa/fiado vão pro financeiro; venda/devolução vão pro vendas (Fase 6-B). */
export type TipoRegistroSincronizacao =
  | 'ESTOQUE_MOVIMENTO'
  | 'SANGRIA'
  | 'SUPRIMENTO'
  | 'ABERTURA_CAIXA'
  | 'FECHAMENTO_CAIXA'
  | 'LOG_ERRO_PDV'
  | 'INTERVENCAO_PDV'
  | 'CONFERENCIA_CAIXA'
  | 'FIADO_LANCAMENTO'
  | 'VENDA_PDV'
  | 'DEVOLUCAO_PDV'
export const TIPO_REGISTRO_LABEL: Record<TipoRegistroSincronizacao, string> = {
  ESTOQUE_MOVIMENTO: 'Movimento de estoque',
  SANGRIA: 'Sangria',
  SUPRIMENTO: 'Suprimento',
  ABERTURA_CAIXA: 'Abertura de caixa',
  FECHAMENTO_CAIXA: 'Fechamento de caixa',
  LOG_ERRO_PDV: 'Incidente do PDV',
  INTERVENCAO_PDV: 'Liberação do autoatendimento',
  CONFERENCIA_CAIXA: 'Conferência de caixa',
  FIADO_LANCAMENTO: 'Fiado',
  VENDA_PDV: 'Venda',
  DEVOLUCAO_PDV: 'Devolução',
}

export interface RegistroSincronizacaoResponse {
  id: number
  loteId: number
  lojaId: number
  dispositivoId: string
  tipoRegistro: TipoRegistroSincronizacao
  idOrigem: string
  chaveIdempotencia: string
  status: StatusRegistroSincronizacao
  tentativas: number
  motivoErro?: string
  dataCriacao: string
  dataAtualizacao: string
}

export interface LoteSincronizacaoResumoResponse {
  id: number
  lojaId: number
  dispositivoId: string
  tipoRegistro: TipoRegistroSincronizacao
  totalRegistros: number
  totalAceitos: number
  totalRejeitados: number
  dataCriacao: string
}

export interface RegistrosFiltro {
  status?: StatusRegistroSincronizacao
  lojaId?: number
}

export interface LotesFiltro {
  lojaId?: number
}

// --- Clientes de Loja (client OAuth2 por loja — vive no seguranca-service) ---

export interface ClienteLojaRequest {
  empresaId: number
  descricao: string
}

/** `clientSecret` só aparece nesta resposta, na criação — nunca mais recuperável depois. */
export interface ClienteLojaResponse {
  clientId: string
  clientSecret: string
  empresaId: number
  descricao: string
}

export interface ClienteLojaResumoResponse {
  clientId: string
  empresaId: number
  descricao: string
}

/** Erro/alerta enviado por um terminal do PDV (protocolo PDV-AAAAMMDD-XXXXXX). */
export interface IncidentePdvResponse {
  id: number
  lojaId: number
  dispositivoId: string
  codigo: string
  dataHora: string
  nivel: 'ERRO' | 'ALERTA' | string
  modulo: string
  mensagem: string
  detalhe?: string | null
  operador?: string | null
  caixa?: string | null
  versao?: string | null
  recebidoEm: string
}

export interface IncidentesFiltro {
  lojaId?: number
  dispositivoId?: string
}

export interface IntervencaoPdvResponse {
  id: number
  lojaId: number
  dispositivoId: string
  dataSolicitacao: string
  tipo: string
  motivo: string
  resultado: 'L' | 'N' | string
  operadorLiberador?: string | null
  caixa?: string | null
  tempoEsperaMs?: number | null
  recebidoEm: string
}

export const TIPO_INTERVENCAO_LABEL: Record<string, string> = {
  IDADE: 'Conferência de idade',
  REMOVER_ITEM: 'Remover item',
  CANCELAR_COMPRA: 'Cancelar compra',
  SAIR_MODO: 'Sair do autoatendimento',
  OUTRO: 'Outro',
}
