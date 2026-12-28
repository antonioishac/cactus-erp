import type { PageResponse } from '@shared/api/pageResponse'

/**
 * Schema de leitura do BI — tudo aqui é snapshot gerado pelo ETL, não
 * calculado em tempo real (ver Javadoc de `IndicadoresController.java`).
 * Diferente de todo outro módulo do sistema, os nomes já vêm denormalizados
 * (`produtoNome`/`depositoNome`/`fornecedorNome`) — decisão deliberada de
 * arquitetura do BI (ver ANÁLISE no CLAUDE.md raiz, "dimensões denormalizadas
 * são deliberadas aqui"), então não existe lookup cross-serviço nesta
 * feature como em Estoque/Compras. `null` num desses campos = id "órfão"
 * (produto/fornecedor usado em Estoque/Compras mas nunca cadastrado de fato
 * no cadastro-base) — comportamento esperado, não bug, exibir como `#id`.
 */

export interface EstoqueValorIndicadorResponse {
  dataReferencia: string
  depositoId: number
  depositoNome: string
  produtoId: number
  produtoNome: string | null
  quantidade: number
  custoMedioPonderado: number | null
  valorTotal: number | null
}

/** `classificacao`: A (≤80% acumulado) | B (≤95%) | C (resto) — ver `EtlService.java`. */
export type ClassificacaoAbc = 'A' | 'B' | 'C'

export interface CurvaAbcIndicadorResponse {
  dataReferencia: string
  depositoId: number
  depositoNome: string
  produtoId: number
  produtoNome: string | null
  valorMovimentado: number | null
  percentualParticipacao: number
  percentualAcumulado: number
  classificacao: ClassificacaoAbc
}

export interface ComprasFornecedorIndicadorResponse {
  anoMes: string
  fornecedorId: number
  fornecedorNome: string | null
  quantidadePedidos: number
  valorTotalComprado: number
}

export interface EstoqueValorFiltro {
  dataReferencia?: string // ISO yyyy-MM-dd, default hoje (aplicado pelo backend)
  depositoId?: number
}

export interface CurvaAbcFiltro {
  dataReferencia?: string
  depositoId?: number
}

/** `anoMes` no formato YYYY-MM — default mês atual (aplicado pelo backend). */
export interface ComprasFornecedorFiltro {
  anoMes?: string
}

/** `B2B` = venda do vendas-service; `PDV` = venda de balcão sincronizada do cactus-pdv. */
export type CanalVenda = 'B2B' | 'PDV' | 'LOJA'

/** Uma linha por dia × empresa × canal. Valores do PDV já são líquidos de devolução. */
export interface FaturamentoDiarioIndicadorResponse {
  dataReferencia: string
  empresaId: number
  canal: CanalVenda
  quantidadeVendas: number
  valorBruto: number
  valorDevolvido: number
  valorLiquido: number
  ticketMedio: number
}

/** `ticketMedio` do total = líquido do período / vendas do período (não a média das médias diárias). */
export interface FaturamentoIndicadorResponse {
  quantidadeVendas: number
  valorBruto: number
  valorDevolvido: number
  valorLiquido: number
  ticketMedio: number
  dias: FaturamentoDiarioIndicadorResponse[]
}

export interface FaturamentoFiltro {
  dataInicio: string
  dataFim: string
  empresaId?: number
  canal?: CanalVenda
}

export type DimensaoFaturamento = 'por-vendedor' | 'por-produto' | 'por-forma-pagamento'

export const DIMENSAO_FATURAMENTO_LABEL: Record<DimensaoFaturamento, string> = {
  'por-vendedor': 'Vendedor',
  'por-produto': 'Produto',
  'por-forma-pagamento': 'Forma de pagamento',
}

/** `percentual` é null quando o período anterior é zero (sem base pra percentual). */
export interface Variacao {
  absoluta: number
  percentual: number | null
}

export interface PeriodoResponse {
  inicio: string
  fim: string
}

/** `valorAnterior`/`variacao` só vêm com `comparar=true`; `quantidadeItens` só faz sentido para produto. */
export interface FaturamentoDimensaoItemResponse {
  chave: string
  nome: string | null
  quantidadeVendas: number
  quantidadeItens: number
  valor: number
  ticketMedio: number
  participacaoPercentual: number
  valorAnterior: number | null
  variacao: Variacao | null
  /** Só com CUSTO_CONSULTAR, em produto e vendedor. */
  margem: number | null
  margemPercentual: number | null
}

export interface FaturamentoDimensaoResponse {
  periodo: PeriodoResponse
  periodoAnterior: PeriodoResponse | null
  valorTotal: number
  valorTotalAnterior: number | null
  variacaoTotal: Variacao | null
  itens: PageResponse<FaturamentoDimensaoItemResponse>
}

export interface FaturamentoDimensaoFiltro {
  dataInicio: string
  dataFim: string
  empresaId?: number
  canal?: CanalVenda
  comparar: boolean
}

export interface MargemDiariaResponse {
  data: string
  valor: number
  valorCusteado: number | null
  custo: number | null
  margem: number | null
  margemPercentual: number | null
}

export interface ComparativoFiliaisResponse {
  filiais: {
    empresaId: number
    nome: string
    quantidadeVendas: number
    valorLiquido: number
    ticketMedio: number
    valorAnterior: number
    variacao: Variacao
    margemPercentual: number | null
  }[]
}

export type SentidoVariacao = 'alta' | 'queda' | 'estavel'

export function sentidoVariacao(variacao: Variacao | null): SentidoVariacao {
  if (!variacao || variacao.absoluta === 0) return 'estavel'
  return variacao.absoluta > 0 ? 'alta' : 'queda'
}

/** Ex.: "+12,50%", "-3,00%", "novo" (base zero, percentual nulo) ou "—" sem variação. */
export function formatarPercentualVariacao(variacao: Variacao | null): string {
  if (!variacao) return '—'
  if (variacao.percentual === null) return variacao.absoluta === 0 ? '0,00%' : 'novo'
  const sinal = variacao.percentual > 0 ? '+' : ''
  return `${sinal}${variacao.percentual.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}%`
}

/** `dataReferencia` nula assume hoje — ver Javadoc de `EtlExecucaoRequest.java`. */
export interface EtlExecucaoRequest {
  dataReferencia?: string
}

/** Lookup cross-serviço só pra alimentar o filtro de depósito (feature-local, mesmo padrão de Estoque/Compras). */
export interface DepositoResumo {
  id: number
  nome: string
}

/** `meta`, `percentualAtingido` e `necessarioPorDia` vêm nulos sem meta cadastrada. */
export interface PainelVendasResponse {
  dataReferencia: string
  vendidoNoDia: number
  vendasNoDia: number
  vendidoNoMes: number
  mesAnteriorMesmoPeriodo: number
  variacaoMes: { absoluta: number; percentual: number | null }
  projecaoMes: number
  meta: number | null
  percentualAtingido: number | null
  necessarioPorDia: number | null
}
