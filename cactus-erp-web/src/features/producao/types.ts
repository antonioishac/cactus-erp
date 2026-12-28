export interface AlertaMargem {
  avaliadas: number
  naoAvaliadas: number
  truncado: boolean
  itens: {
    fichaId: number
    descricao: string
    produtoId: number
    custoUnitario: number
    precoAtual: number
    precoSugerido: number
    margemAtualPercentual: number
    lucroAlvoPercentual: number
  }[]
}

export type TipoFicha = 'PRODUCAO' | 'MONTAGEM_VENDA'
export type SituacaoFicha = 'ATIVO' | 'INATIVO'

export const TIPO_FICHA_LABEL: Record<TipoFicha, string> = {
  PRODUCAO: 'Produção',
  MONTAGEM_VENDA: 'Montagem na venda',
}

export type OrigemCusto =
  'FICHA' | 'ESTOQUE_MEDIO' | 'CADASTRO_CUSTO' | 'CADASTRO_COMPRA' | 'SEM_CUSTO'

export const ORIGEM_CUSTO_LABEL: Record<OrigemCusto, string> = {
  FICHA: 'Subficha',
  ESTOQUE_MEDIO: 'Custo médio do estoque',
  CADASTRO_CUSTO: 'Custo do cadastro',
  CADASTRO_COMPRA: 'Última compra (cadastro)',
  SEM_CUSTO: 'Sem custo',
}

export interface FichaItem {
  id?: number
  produtoId: number
  quantidade: number
  unidade?: string
  fatorConversao?: number | null
  perdaPercentual?: number
}

export interface CentroTrabalho {
  id: number
  empresaId: number
  nome: string
  capacidadeHorasDia: number
  custoHora: number
  /** Parcelas de custoHora; o restante é mão de obra. */
  custoMaquinaHora?: number
  custoIndiretoHora?: number
  situacao: SituacaoFicha
}

export interface Operacao {
  centroId: number
  descricao: string
  tempoPreparacaoMin?: number
  tempoExecucaoMin: number
}

export interface OperacaoCusto {
  descricao: string
  centro: string
  minutos: number
  custoHora: number
  custoTotal: number
}

export interface FichaRequest {
  empresaId: number
  produtoId: number
  descricao: string
  tipo: TipoFicha
  rendimento: number
  vigenciaInicio?: string | null
  vigenciaFim?: string | null
  observacao?: string | null
  situacao: SituacaoFicha
  itens: FichaItem[]
  operacoes?: Operacao[]
}

export interface Ficha extends Omit<FichaRequest, 'itens'> {
  id: number
  versao: number
  unidade: string
  itens: FichaItem[] | null
}

export interface CustoNo {
  produtoId: number
  codigoInterno: string
  nome: string
  unidade: string
  quantidade: number
  perdaPercentual: number
  custoUnitario: number | null
  custoTotal: number | null
  origem: OrigemCusto
  completo: boolean
  fichaId: number | null
  componentes: CustoNo[]
}

export interface Custo {
  fichaId: number
  produtoId: number
  codigoInterno: string
  nome: string
  unidade: string
  quantidade: number
  custoTotal: number
  custoUnitario: number
  completo: boolean
  semCusto: string[]
  componentes: CustoNo[]
  custoOperacoes?: number
  operacoes?: OperacaoCusto[]
}

export interface Ajuste {
  produtoId: number
  percentual: number
}

export interface Simulacao {
  atual: Custo
  simulado: Custo
  variacaoUnitaria: number
  variacaoPercentual: number | null
}

export interface CustoHistorico {
  id: number
  data: string
  quantidade: number
  custoTotal: number
  custoUnitario: number
  completo: boolean
  registradoPor: string | null
}

export interface PerfilPrecoRequest {
  empresaId: number
  nome: string
  impostosPercentual: number
  taxasPercentual: number
  despesasPercentual: number
  lucroPercentual: number
  situacao: SituacaoFicha
}

export interface PerfilPreco extends PerfilPrecoRequest {
  id: number
}

export interface Preco {
  custoUnitario: number
  produtoId: number
  completo: boolean
  semCusto: string[]
  precoSugerido: number | null
  precoAtual: number | null
  diferenca: number | null
  margemAtualPercentual: number | null
  lucroAlvoPercentual: number
}

export interface ProdutoOpcao {
  id: number
  codigoInterno: string
  nome: string
  produtoUnidadeSigla: string | null
}
