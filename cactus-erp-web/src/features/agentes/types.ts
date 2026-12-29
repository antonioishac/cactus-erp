export type PoliticaAgente = 'REVISAO' | 'AUTO' | 'SOMENTE_SUGERIR'
export type PerfilModelo = 'LOCAL' | 'NUVEM'
export type SituacaoProposta = 'PENDENTE' | 'APROVADA' | 'REJEITADA' | 'APLICADA' | 'FALHOU' | 'REVERTIDA'
export type SituacaoExecucao = 'EXECUTANDO' | 'CONCLUIDA' | 'FALHOU' | 'BLOQUEADA'

export interface AgenteEmpresaResponse {
  iaHabilitada: boolean
  perfilPadrao: PerfilModelo
  limiteMensalTokens: number | null
  tokensNoMes: number
  modeloNuvemDisponivel: boolean
}

export interface AgenteEmpresaRequest {
  iaHabilitada: boolean
  perfilPadrao: PerfilModelo
  limiteMensalTokens: number | null
}

export interface AgenteResponse {
  codigo: string
  nome: string
  descricao: string
  ativo: boolean
  politica: PoliticaAgente
  confiancaMinima: number
  perfilModelo: PerfilModelo | null
  pendentes: number
  aplicadas: number
  rejeitadas: number
}

export interface AgenteConfigRequest {
  ativo: boolean
  politica: PoliticaAgente
  confiancaMinima: number
  perfilModelo: PerfilModelo | null
}

export interface PropostaResponse {
  id: number
  agente: string
  tipo: string
  referenciaTipo: string
  referenciaId: number
  titulo: string
  descricao: string | null
  payload: string | null
  evidencia: string | null
  confianca: number
  aplicavel: boolean
  temAnexo: boolean
  situacao: SituacaoProposta
  decididoPor: string | null
  decididoEm: string | null
  aplicadoEm: string | null
  motivo: string | null
  criadaEm: string
}

export interface ExecucaoResponse {
  id: number
  agente: string
  situacao: SituacaoExecucao
  origem: string
  perfilModelo: PerfilModelo
  inicio: string
  fim: string | null
  itensAnalisados: number
  propostasGeradas: number
  tokensEntrada: number
  tokensSaida: number
  resumo: string | null
  erro: string | null
}

export interface RespostaPergunta {
  resposta: string
  ferramentasUsadas: string[]
  tokensEntrada: number
  tokensSaida: number
}

export interface LoteResultado {
  aplicadas: number
  falhas: number
  propostas: PropostaResponse[]
}

export type SituacaoSugestao = 'PROPOSTA' | 'ACEITA' | 'REJEITADA'

export interface ConciliacaoSugestaoResponse {
  id: number
  contaBancariaId: number
  extratoItemId: number
  movimentoId: number
  dataExtrato: string
  historicoExtrato: string | null
  valorExtrato: number
  dataMovimento: string
  historicoMovimento: string | null
  valorMovimento: number
  pontuacao: number
  pontuacaoValor: number
  pontuacaoData: number
  pontuacaoTexto: number
  justificativa: string | null
  desempateModelo: boolean
  situacao: SituacaoSugestao
  decididoPor: string | null
  decididoEm: string | null
  motivo: string | null
  erroAplicacao: string | null
}

export interface ConciliacaoRodadaResponse {
  execucaoId: number
  itensExtratoAnalisados: number
  sugestoesGeradas: number
  desempatesModelo: number
  tokensEntrada: number
  tokensSaida: number
  sugestoes: ConciliacaoSugestaoResponse[]
}

export type TipoSugestaoPreco = 'MARGEM_BAIXA' | 'CUSTO_SUBIU' | 'ESTOQUE_PARADO' | 'MARGEM_FICHA'

export interface PrecoSugestaoResponse {
  id: number
  produtoId: number
  produtoNome: string | null
  tipo: TipoSugestaoPreco
  custoEfetivo: number
  precoAtual: number
  precoSugerido: number
  /** fração decimal: 0,25 = 25% */
  margemAtual: number
  margemSugerida: number
  quantidadeParada: number | null
  justificativa: string | null
  comentarioModelo: string | null
  situacao: SituacaoSugestao
  decididoPor: string | null
  decididoEm: string | null
  motivo: string | null
  erroAplicacao: string | null
}

export interface PrecoRodadaResponse {
  execucaoId: number
  produtosAnalisados: number
  produtosSemCustoOuPreco: number
  sugestoesGeradas: number
  comentariosModelo: number
  tokensEntrada: number
  tokensSaida: number
  sugestoes: PrecoSugestaoResponse[]
}

export type TipoProblemaQualidade =
  | 'NCM_INVALIDO'
  | 'GTIN_INVALIDO'
  | 'DESCRICAO_FORA_PADRAO'
  | 'UNIDADE_INCOERENTE'
  | 'DUPLICADO_PROVAVEL'
  | 'SEM_CATEGORIA'
  | 'SEM_MARCA'

export type CampoQualidade = 'NCM' | 'GTIN' | 'NOME' | 'UNIDADE' | 'MARCA' | 'SUBGRUPO'

export interface QualidadeSugestaoResponse {
  id: number
  produtoId: number
  produtoNome: string | null
  tipo: TipoProblemaQualidade
  /** campo do cadastro que a correção altera; nulo quando só há alerta (duplicados, GTIN sem conserto) */
  campo: CampoQualidade | null
  valorAtual: string | null
  valorSugerido: string | null
  /** REGRA = determinístico; MODELO = escolhido/reescrito pelo modelo (conferir antes de aceitar) */
  origem: 'REGRA' | 'MODELO'
  /** ids de produtos parecidos (duplicados), separados por vírgula */
  relacionados: string | null
  justificativa: string | null
  /** há correção para aplicar no cadastro; falso = só dá para dispensar */
  aplicavel: boolean
  situacao: SituacaoSugestao
  decididoPor: string | null
  decididoEm: string | null
  motivo: string | null
  erroAplicacao: string | null
}

export interface QualidadeRodadaResponse {
  execucaoId: number
  produtosAnalisados: number
  sugestoesGeradas: number
  resolvidasPeloModelo: number
  tokensEntrada: number
  tokensSaida: number
  sugestoes: QualidadeSugestaoResponse[]
}
