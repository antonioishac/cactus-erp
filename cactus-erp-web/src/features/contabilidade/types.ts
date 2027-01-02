import type { Situacao } from '@shared/domain/situacao'

// --- Enums ---

/** Decide como o Balancete calcula o saldo (débito−crédito ou crédito−débito) — convenção contábil universal, não decisão de projeto. */
export type NaturezaConta = 'DEVEDORA' | 'CREDORA'
export const NATUREZA_CONTA_LABEL: Record<NaturezaConta, string> = {
  DEVEDORA: 'Devedora (débito aumenta)',
  CREDORA: 'Credora (crédito aumenta)',
}

/** Grupo patrimonial/resultado — mesma classificação usada no referencial da RFB (Bloco I da ECD, registro I050). */
export type TipoContaContabil = 'ATIVO' | 'PASSIVO' | 'PATRIMONIO_LIQUIDO' | 'RECEITA' | 'DESPESA' | 'RESULTADO'
export const TIPO_CONTA_CONTABIL_LABEL: Record<TipoContaContabil, string> = {
  ATIVO: 'Ativo',
  PASSIVO: 'Passivo',
  PATRIMONIO_LIQUIDO: 'Patrimônio Líquido',
  RECEITA: 'Receita',
  DESPESA: 'Despesa',
  RESULTADO: 'Resultado',
}

export type TipoPartida = 'DEBITO' | 'CREDITO'
export const TIPO_PARTIDA_LABEL: Record<TipoPartida, string> = { DEBITO: 'Débito', CREDITO: 'Crédito' }

/** `MANUAL` é o único caminho exercitado hoje — contabilização automática por evento de negócio é sub-fase futura. */
export type OrigemLancamentoContabil = 'MANUAL' | 'VENDA' | 'COMPRA' | 'FINANCEIRO' | 'PRODUCAO'
export const ORIGEM_LANCAMENTO_LABEL: Record<OrigemLancamentoContabil, string> = {
  MANUAL: 'Manual',
  VENDA: 'Venda',
  COMPRA: 'Compra',
  FINANCEIRO: 'Financeiro',
  PRODUCAO: 'Produção',
}

/** Lançamento é imutável depois de lançado — a única forma de desfazer é um segundo lançamento ESTORNADO com as partidas invertidas. */
export type SituacaoLancamentoContabil = 'LANCADO' | 'ESTORNADO'
export const SITUACAO_LANCAMENTO_LABEL: Record<SituacaoLancamentoContabil, string> = {
  LANCADO: 'Lançado',
  ESTORNADO: 'Estornado',
}

// --- Plano de Contas ---

export interface PlanoContaRequest {
  empresaId: number
  codigo: string
  nome: string
  contaPaiId?: number
  tipo: TipoContaContabil
  natureza: NaturezaConta
  contaAnalitica: boolean
  codigoReferencialRfb?: string
  situacao?: Situacao
}

export interface PlanoContaResponse {
  id: number
  empresaId: number
  codigo: string
  nome: string
  contaPaiId?: number
  contaPaiNome?: string
  tipo: TipoContaContabil
  natureza: NaturezaConta
  contaAnalitica: boolean
  codigoReferencialRfb?: string
  situacao: Situacao
}

// --- Centro de Custo ---

export interface CentroCustoRequest {
  empresaId: number
  codigo: string
  nome: string
  situacao?: Situacao
}

export interface CentroCustoResponse {
  id: number
  empresaId: number
  codigo: string
  nome: string
  situacao: Situacao
}

// --- Lançamento Contábil ---

export interface PartidaContabilRequest {
  contaId: number
  centroCustoId?: number
  tipoPartida: TipoPartida
  valor: number
  historicoComplementar?: string
}

export interface PartidaContabilResponse {
  id: number
  contaId: number
  contaCodigo: string
  contaNome: string
  centroCustoId?: number
  centroCustoNome?: string
  tipoPartida: TipoPartida
  valor: number
  historicoComplementar?: string
}

/** `origemTipo`/`origemId` não são campos do request — todo lançamento criado por esta API nasce MANUAL. */
export interface LancamentoContabilRequest {
  empresaId: number
  dataLancamento: string
  historico: string
  numeroDocumento?: string
  partidas: PartidaContabilRequest[]
}

export interface LancamentoContabilResponse {
  id: number
  empresaId: number
  dataLancamento: string
  historico: string
  numeroDocumento?: string
  origemTipo: OrigemLancamentoContabil
  origemId?: number
  situacao: SituacaoLancamentoContabil
  estornoDeId?: number
  estornadoPorId?: number
  partidas: PartidaContabilResponse[]
}

export interface EstornarLancamentoRequest {
  motivo: string
}

// --- Relatórios ---

export interface DreLinha {
  contaId: number
  codigo: string
  nome: string
  grupo: string | null
  valor: number
  valorAnterior: number
}

export interface DreResponse {
  inicioAnterior: string
  fimAnterior: string
  receitas: DreLinha[]
  despesas: DreLinha[]
  totalReceitas: number
  totalReceitasAnterior: number
  totalDespesas: number
  totalDespesasAnterior: number
  resultado: number
  resultadoAnterior: number
}

export interface BalanceteItemResponse {
  contaId: number
  contaCodigo: string
  contaNome: string
  tipo: TipoContaContabil
  natureza: NaturezaConta
  totalDebito: number
  totalCredito: number
  saldo: number
}

export interface RazaoItemResponse {
  lancamentoContabilId: number
  dataLancamento: string
  historico: string
  tipoPartida: TipoPartida
  valor: number
  saldoCorrido: number
}

export interface LancamentosFiltro {
  empresaId: number
  dataInicio?: string
  dataFim?: string
}

// --- Regras de Contabilização ---

export type EventoContabil = 'VENDA_FATURADA' | 'PDV_VENDA_FATURADA' | 'COMPRA_RECEBIDA' | 'COMPRA_DEVOLVIDA' | 'CONTA_RECEBER_BAIXADA' | 'CONTA_PAGAR_BAIXADA' | 'RECEBIVEL_CARTAO_BAIXADO' | 'PRODUCAO_CONSUMO' | 'PRODUCAO_TRANSFORMACAO' | 'PRODUCAO_ENTRADA'
export const EVENTO_CONTABIL_LABEL: Record<EventoContabil, string> = {
  VENDA_FATURADA: 'Venda faturada',
  PDV_VENDA_FATURADA: 'Venda no PDV',
  COMPRA_RECEBIDA: 'Compra recebida',
  COMPRA_DEVOLVIDA: 'Devolução de compra',
  CONTA_RECEBER_BAIXADA: 'Conta a receber baixada',
  CONTA_PAGAR_BAIXADA: 'Conta a pagar baixada',
  RECEBIVEL_CARTAO_BAIXADO: 'Recebível de cartão/PIX baixado',
  PRODUCAO_CONSUMO: 'Produção: consumo (matéria-prima → em processo)',
  PRODUCAO_TRANSFORMACAO: 'Produção: transformação (mão de obra/máquina → em processo)',
  PRODUCAO_ENTRADA: 'Produção: entrada do acabado (em processo → acabado)',
}

/** Marcadores aceitos pelo backend em `historicoModelo`. */
export const MARCADORES_HISTORICO = ['{evento}', '{origemId}', '{documento}'] as const

/** Devolve os marcadores desconhecidos (ex.: `{foo}`) encontrados no modelo de histórico. */
export function marcadoresInvalidos(modelo: string): string[] {
  const encontrados = modelo.match(/\{[^{}]*\}/g) ?? []
  return encontrados.filter((m) => !(MARCADORES_HISTORICO as readonly string[]).includes(m))
}

/** Rótulo amigável da origem do lançamento, ex.: "Venda #13"; lançamentos manuais ficam só "Manual". */
export function formatarOrigem(origemTipo: OrigemLancamentoContabil, origemId?: number): string {
  const rotulo = ORIGEM_LANCAMENTO_LABEL[origemTipo] ?? origemTipo
  return origemId != null && origemTipo !== 'MANUAL' ? `${rotulo} #${origemId}` : rotulo
}

export type BaseValorPartida = 'TOTAL' | 'PRINCIPAL' | 'JUROS' | 'MULTA' | 'DESCONTO'
export const BASE_VALOR_PARTIDA_LABEL: Record<BaseValorPartida, string> = {
  TOTAL: 'Total',
  PRINCIPAL: 'Principal',
  JUROS: 'Juros',
  MULTA: 'Multa',
  DESCONTO: 'Desconto',
}

export interface RegraPartidaRequest {
  tipoPartida: TipoPartida
  contaId: number
  centroCustoId?: number
  baseValor?: BaseValorPartida
  percentual?: number
}

export interface RegraPartidaResponse {
  id: number
  ordem: number
  tipoPartida: TipoPartida
  contaId: number
  contaCodigo: string
  contaNome: string
  centroCustoId?: number
  centroCustoNome?: string
  baseValor: BaseValorPartida
  percentual: number
}

export interface RegraContabilizacaoRequest {
  empresaId: number
  evento: EventoContabil
  descricao?: string
  /** Modo simples: par débito/crédito (exclusivo com `partidas`). */
  contaDebitoId?: number
  contaCreditoId?: number
  centroCustoId?: number
  historicoModelo: string
  situacao?: Situacao
  /** Modo de várias partidas/rateio. */
  partidas?: RegraPartidaRequest[]
}

export interface RegraContabilizacaoResponse {
  id: number
  empresaId: number
  evento: EventoContabil
  descricao?: string
  contaDebitoId?: number
  contaDebitoCodigo?: string
  contaDebitoNome?: string
  contaCreditoId?: number
  contaCreditoCodigo?: string
  contaCreditoNome?: string
  centroCustoId?: number
  centroCustoNome?: string
  historicoModelo: string
  situacao: Situacao
  partidas?: RegraPartidaResponse[]
}

export interface RegrasFiltro {
  evento?: EventoContabil
  situacao?: Situacao
}

export interface OrcamentoRequest {
  empresaId: number
  competencia: string
  contaId: number
  centroCustoId?: number
  valor: number
}

export interface OrcamentoLinha {
  contaId: number
  codigo: string
  nome: string
  tipo: 'RECEITA' | 'DESPESA'
  orcado: number
  realizado: number
  desvio: number
  percentual: number | null
}

export interface EventoPendenteResponse {
  id: number
  empresaId: number
  evento: EventoContabil
  origemId: number
  valor: number
  dataLancamento: string
  numeroDocumento?: string
  motivo: string
  tentativas: number
}

// --- Envios à contabilidade (outbox dos serviços de origem) ---

export type OrigemEnvio = 'vendas' | 'financeiro' | 'compras'
export type SituacaoEnvio = 'PENDENTE' | 'ENVIADO' | 'RECUSADO'

export interface EnvioContabilResponse {
  id: number
  operacao: 'CONTABILIZAR' | 'ESTORNAR' | 'AJUSTAR'
  empresaId: number
  evento: EventoContabil
  origemId: number
  situacao: SituacaoEnvio
  tentativas: number
  proximaTentativa?: string | null
  ultimoErro?: string | null
  criadoEm: string
  enviadoEm?: string | null
}

export interface AplicacaoPlanoPadraoResponse {
  contasCriadas: number
  contasExistentes: number
  regrasCriadas: number
  regrasMantidas: number
  avisos: string[]
}
