import type { Situacao } from '@shared/domain/situacao'

// --- Enums ---

export type PlanoAssinatura = 'BASICO' | 'INTERMEDIARIO' | 'PREMIUM'
export const PLANO_ASSINATURA_LABEL: Record<PlanoAssinatura, string> = {
  BASICO: 'Básico',
  INTERMEDIARIO: 'Intermediário',
  PREMIUM: 'Premium',
}

export type SituacaoAssinatura = 'ATIVA' | 'INADIMPLENTE' | 'CANCELADA'
export const SITUACAO_ASSINATURA_LABEL: Record<SituacaoAssinatura, string> = {
  ATIVA: 'Ativa',
  INADIMPLENTE: 'Inadimplente',
  CANCELADA: 'Cancelada',
}

/** `LISTA` exige opções pré-cadastradas; `TEXTO`/`NUMERO` aceitam qualquer valor digitado na variante. */
export type TipoAtributo = 'TEXTO' | 'NUMERO' | 'LISTA'
export const TIPO_ATRIBUTO_LABEL: Record<TipoAtributo, string> = {
  TEXTO: 'Texto',
  NUMERO: 'Número',
  LISTA: 'Lista (opções fixas)',
}

export type FormaPagamentoLoja = 'PIX' | 'CARTAO_CREDITO' | 'BOLETO' | 'DINHEIRO' | 'MAQUININHA'
export const FORMA_PAGAMENTO_LOJA_LABEL: Record<FormaPagamentoLoja, string> = {
  PIX: 'Pix',
  CARTAO_CREDITO: 'Cartão de Crédito',
  DINHEIRO: 'Dinheiro na entrega',
  MAQUININHA: 'Maquininha na entrega',
  BOLETO: 'Boleto',
}

/** AGUARDANDO_PAGAMENTO→PAGO→EM_SEPARACAO→ENVIADO→ENTREGUE; CANCELADO só antes de ENVIADO. */
export type SituacaoPedido = 'AGUARDANDO_PAGAMENTO' | 'PAGO' | 'EM_SEPARACAO' | 'ENVIADO' | 'ENTREGUE' | 'CANCELADO' | 'DEVOLVIDO'
export const SITUACAO_PEDIDO_LABEL: Record<SituacaoPedido, string> = {
  AGUARDANDO_PAGAMENTO: 'Aguardando pagamento',
  PAGO: 'Pago',
  EM_SEPARACAO: 'Em separação',
  ENVIADO: 'Enviado',
  ENTREGUE: 'Entregue',
  CANCELADO: 'Cancelado',
  DEVOLVIDO: 'Devolvido',
}

export type SituacaoDevolucao = 'SOLICITADA' | 'APROVADA' | 'RECUSADA' | 'CONCLUIDA'
export const SITUACAO_DEVOLUCAO_LABEL: Record<SituacaoDevolucao, string> = {
  SOLICITADA: 'Solicitada',
  APROVADA: 'Aprovada',
  RECUSADA: 'Recusada',
  CONCLUIDA: 'Concluída',
}

export interface DevolucaoResponse {
  valorDevolucao: number
  itens: { nome: string; quantidade: number; trocaPor?: string | null }[]
  id: number
  pedidoId: number
  lojaId: number
  clienteNome: string
  valorPedido: number
  situacao: SituacaoDevolucao
  motivo: string
  resposta?: string
  valorReembolsado?: number
  formaReembolso?: FormaReembolso
  /** Código do cupom, quando a devolução virou vale-troca. */
  codigoVale?: string
  codigoRastreioTroca?: string
  dataCriacao: string
}

export interface RespostaDevolucaoRequest {
  resposta?: string
}

export type FormaReembolso = 'DINHEIRO' | 'VALE_TROCA' | 'TROCA'

export interface ConcluirDevolucaoRequest {
  reporEstoque: boolean
  /** Omitido = DINHEIRO. */
  formaReembolso?: FormaReembolso
  codigoRastreioTroca?: string
}

// --- Loja ---

export interface LojaRequest {
  nome: string
  razaoSocial?: string
  cnpj?: string
  empresaId?: number
  subdominio: string
  emailContato?: string
  telefone?: string
  planoAssinatura?: PlanoAssinatura
  freteGratisAcima?: number
  pesoPadraoKg?: number
  comprimentoPadraoCm?: number
  larguraPadraoCm?: number
  alturaPadraoCm?: number
  corPrimaria?: string
}

export interface AvaliacaoResponse {
  id: number
  lojaId: number
  produtoLojaId: number
  produtoNome: string
  clienteNome: string
  pedidoId: number
  nota: number
  comentario?: string
  oculta: boolean
  resposta?: string
  dataCriacao: string
  aguardandoAprovacao?: boolean
}

export interface ModerarAvaliacaoRequest {
  oculta: boolean
  resposta?: string
}

export interface SituacaoErpResponse {
  depositoErpId?: number
  clienteErpId?: number
  variantesVinculadas: number
  lancamentosPendentes: number
  pendencias: {
    pedidoId: number
    tipo: 'SAIDA' | 'ENTRADA' | 'TITULO' | 'CANCELAMENTO_TITULO' | 'RECEBIMENTO' | 'TAXA_ENTREGADOR'
    quantidade: number
    situacao: 'PENDENTE' | 'REJEITADO'
    tentativas: number
    ultimoErro?: string
  }[]
}

export interface VinculoDepositoRequest {
  depositoErpId?: number
}

export interface VinculoClienteRequest {
  clienteErpId?: number
}

export interface VinculoProdutoRequest {
  produtoErpId?: number
}

export interface LojaResponse {
  depositoErpId?: number
  logoChave?: string | null
  id: number
  nome: string
  razaoSocial?: string
  cnpj?: string
  empresaId?: number
  subdominio: string
  emailContato?: string
  telefone?: string
  planoAssinatura: PlanoAssinatura
  situacaoAssinatura: SituacaoAssinatura
  dataInicioAssinatura?: string
  freteGratisAcima?: number
  pesoPadraoKg?: number
  comprimentoPadraoCm?: number
  larguraPadraoCm?: number
  alturaPadraoCm?: number
  corPrimaria?: string
  situacao: Situacao
}

// --- Categoria da Loja ---

export interface CategoriaLojaRequest {
  lojaId: number
  categoriaPaiId?: number
  nome: string
  ordem?: number
}

export interface CategoriaLojaResponse {
  id: number
  lojaId: number
  categoriaPaiId?: number
  nome: string
  ordem: number
  situacao: Situacao
}

// --- Atributo de Categoria ---

export interface AtributoCategoriaOpcaoRequest {
  valor: string
  ordem?: number
}

export interface AtributoCategoriaOpcaoResponse {
  id: number
  valor: string
  ordem: number
}

export interface AtributoCategoriaRequest {
  categoriaLojaId: number
  nome: string
  tipo: TipoAtributo
  obrigatorio: boolean
  geraVariacao: boolean
  ordem?: number
  opcoes?: AtributoCategoriaOpcaoRequest[]
}

export interface AtributoCategoriaResponse {
  id: number
  categoriaLojaId: number
  nome: string
  tipo: TipoAtributo
  obrigatorio: boolean
  geraVariacao: boolean
  ordem: number
  opcoes: AtributoCategoriaOpcaoResponse[]
}

// --- Produto da Loja ---

export interface ProdutoLojaRequest {
  lojaId: number
  categoriaLojaId: number
  nome: string
  descricao?: string
  marca?: string
  /** Peso/dimensões unitários (frete); a variante pode sobrescrever. */
  pesoKg?: number
  comprimentoCm?: number
  larguraCm?: number
  alturaCm?: number
}

export interface ProdutoLojaResponse {
  id: number
  lojaId: number
  categoriaLojaId: number
  categoriaLojaNome: string
  nome: string
  descricao?: string
  marca?: string
  pesoKg?: number
  comprimentoCm?: number
  larguraCm?: number
  alturaCm?: number
  situacao: Situacao
  variantes: VarianteProdutoLojaResponse[]
}

// --- Variante do Produto ---

export interface ValorAtributoRequest {
  atributoCategoriaId: number
  valor: string
}

export interface ValorAtributoResponse {
  atributoCategoriaId: number
  atributoCategoriaNome: string
  valor: string
}

export interface VarianteProdutoLojaRequest {
  sku: string
  gtin?: string
  precoVenda: number
  precoPromocional?: number
  estoqueQuantidade?: number
  pesoKg?: number
  comprimentoCm?: number
  larguraCm?: number
  alturaCm?: number
  ncm?: string
  csosn?: string
  valoresAtributos?: ValorAtributoRequest[]
}

export interface VarianteProdutoLojaResponse {
  produtoErpId?: number
  id: number
  produtoLojaId: number
  sku: string
  gtin?: string
  precoVenda: number
  precoPromocional?: number
  estoqueQuantidade: number
  estoqueReservado: number
  estoqueDisponivel: number
  pesoKg?: number
  comprimentoCm?: number
  larguraCm?: number
  alturaCm?: number
  ncm?: string
  csosn?: string
  situacao: Situacao
  valoresAtributos: ValorAtributoResponse[]
}

// --- Pedido ---

export interface ImagemProdutoResponse {
  id: number
  contentType: string
}

export interface EnvioPedidoRequest {
  transportadora?: string
  codigoRastreio?: string
}

export interface ItemPedidoResponse {
  opcoes?: { grupo: string; nome: string; preco: number }[]
  observacao?: string
  id: number
  varianteProdutoLojaId: number
  skuSnapshot: string
  nomeSnapshot: string
  ncmSnapshot?: string
  csosnSnapshot?: string
  quantidade: number
  precoUnitario: number
  valorTotal: number
}

export interface PedidoResponse {
  transportadora?: string
  codigoRastreio?: string
  id: number
  lojaId: number
  clienteLojaId: number
  clienteNome: string
  clienteEmail: string
  clienteCpf?: string
  carrinhoId: number
  logradouroEntrega?: string
  numeroEntrega?: string
  complementoEntrega?: string
  bairroEntrega?: string
  cepEntrega?: string
  municipioEntrega?: string
  ufEntrega?: string
  formaPagamento: FormaPagamentoLoja
  trocoPara?: number | null
  valorSubtotal: number
  valorFrete: number
  valorDesconto?: number
  cupomCodigo?: string
  servicoFrete?: string
  prazoFreteDias?: number
  valorTotal: number
  situacao: SituacaoPedido
  dataPagamento?: string
  motivoCancelamento?: string
  itens: ItemPedidoResponse[]
  dataCriacao: string
}

export interface CancelarPedidoRequest {
  motivo: string
}

export interface PedidosFiltro {
  lojaId?: number
}

// --- Cupom ---

export type TipoCupom = 'PERCENTUAL' | 'VALOR_FIXO' | 'FRETE_GRATIS'
export const TIPO_CUPOM_LABEL: Record<TipoCupom, string> = {
  PERCENTUAL: 'Percentual (%)',
  VALOR_FIXO: 'Valor fixo (R$)',
  FRETE_GRATIS: 'Frete grátis',
}

export interface CupomRequest {
  lojaId: number
  codigo: string
  tipo: TipoCupom
  valor: number
  valorMinimo?: number
  /** yyyy-MM-dd */
  validoAte?: string
  usosMaximos?: number
  automatico?: boolean
  /** Vazio = vale para o pedido todo; preenchido = só para os itens dessa categoria. */
  categoriaLojaId?: number
  /** Só os itens desse produto; vale mais que a categoria. */
  produtoLojaId?: number
}

export interface CupomResponse {
  id: number
  lojaId: number
  codigo: string
  tipo: TipoCupom
  valor: number
  valorMinimo?: number
  validoAte?: string
  usosMaximos?: number
  usosRealizados: number
  situacao: Situacao
  automatico: boolean
  categoriaLojaId?: number
  /** Só os itens desse produto; vale mais que a categoria. */
  produtoLojaId?: number
}

export interface AnalyticsLojaResponse {
  de: string
  ate: string
  faturamento: number
  pedidosPagos: number
  ticketMedio: number
  pedidosCancelados: number
  pedidosDevolvidos: number
  carrinhos: number
  carrinhosFinalizados: number
  conversao: number
  porDia: { dia: string; faturamento: number; pedidos: number }[]
  maisVendidos: { sku: string; nome: string; quantidade: number; valor: number }[]
}

export interface ImportarProdutosResponse {
  importados: number
  ignorados: { produtoId: number; motivo: string }[]
}

/** Quanto do plano a loja já usou; `limiteProdutos` nulo = sem limite. */
export interface UsoPlanoResponse {
  plano: string
  limiteProdutos: number | null
  produtos: number
  mensalidadesVencidas: number
}

export type SituacaoMensalidade = 'ABERTA' | 'PAGA' | 'CANCELADA'

export const SITUACAO_MENSALIDADE_LABEL: Record<SituacaoMensalidade, string> = {
  ABERTA: 'Aberta',
  PAGA: 'Paga',
  CANCELADA: 'Cancelada',
}

export interface MensalidadeResponse {
  id: number
  lojaId: number
  competencia: string
  plano: PlanoAssinatura
  valor: number
  vencimento: string
  situacaoCobranca: SituacaoMensalidade
  dataPagamento?: string
}

export interface GerarMensalidadesResponse {
  competencia: string
  geradas: number
}
