export type SituacaoNotaFiscal = 'RASCUNHO' | 'ENVIADA' | 'AUTORIZADA' | 'DENEGADA' | 'REJEITADA' | 'ERRO' | 'CANCELADA' | 'ENCERRADA'
export type AmbienteFiscal = 'PRODUCAO' | 'HOMOLOGACAO'
export type TipoTomadorCte = 'REMETENTE' | 'EXPEDIDOR' | 'RECEBEDOR' | 'DESTINATARIO' | 'OUTROS'

export const SITUACAO_NOTA_FISCAL_LABEL: Record<SituacaoNotaFiscal, string> = {
  RASCUNHO: 'Rascunho',
  ENVIADA: 'Enviada',
  AUTORIZADA: 'Autorizada',
  REJEITADA: 'Rejeitada',
  DENEGADA: 'Denegada',
  ERRO: 'Erro',
  CANCELADA: 'Cancelada',
  ENCERRADA: 'Encerrada',
}

export const AMBIENTE_FISCAL_LABEL: Record<AmbienteFiscal, string> = {
  PRODUCAO: 'Produção',
  HOMOLOGACAO: 'Homologação',
}

export const TIPO_TOMADOR_CTE_LABEL: Record<TipoTomadorCte, string> = {
  REMETENTE: 'Remetente',
  EXPEDIDOR: 'Expedidor',
  RECEBEDOR: 'Recebedor',
  DESTINATARIO: 'Destinatário',
  OUTROS: 'Outros',
}

// --- NF-e ---

export interface NotaFiscalEletronicaItemResponse {
  id: number
  numeroItem: number
  produtoId: number
  descricao: string
  gtin?: string
  ncm?: string
  cfop?: string
  unidade?: string
  quantidade: number
  valorUnitario: number
  valorTotal: number
  valorDesconto?: number
  cstIcms?: string
  csosn?: string
  aliquotaIcms?: number
  valorIcms?: number
  aliquotaIpi?: number
  valorIpi?: number
  aliquotaPis?: number
  valorPis?: number
  aliquotaCofins?: number
  valorCofins?: number
}

/** Orientação amigável por cStat (catálogo de rejeições do fiscal-service). */
export interface OrientacaoSefaz {
  codigo?: string
  descricaoOficial?: string | null
  categoria?: 'SUCESSO' | 'CORRIGIR_DADOS' | 'AGUARDAR' | 'CONTINGENCIA' | 'DEFINITIVA'
  mensagemAmigavel?: string
  acaoSugerida?: string
  reprocessavel?: boolean
}

export interface NotaFiscalEletronicaResponse {
  pedidoId?: number
  notaOrigemId?: number
  chaveReferenciada?: string
  orientacao?: OrientacaoSefaz | null
  integradoEm?: string | null
  /** Estoque/financeiro da NF-e que falharam depois do retorno da SEFAZ. */
  integracaoErro?: string | null
  id: number
  vendaId: number
  empresaId: number
  clienteId: number
  transportadoraId?: number
  modelo?: string
  serie?: string
  numero?: number
  chaveAcesso?: string
  protocoloAutorizacao?: string
  protocoloCancelamento?: string | null
  dataCancelamento?: string | null
  justificativaCancelamento?: string | null
  dataEmissao?: string
  ambiente?: AmbienteFiscal
  valorTotal: number
  situacao: SituacaoNotaFiscal
  mensagemSefaz?: string
  /** cStat do último retorno da SEFAZ (100 = autorizada). */
  codigoStatusSefaz?: string | null
  itens: NotaFiscalEletronicaItemResponse[]
  dataSaida?: string | null
  volumesQuantidade?: number | null
  volumesEspecie?: string | null
  pesoLiquido?: number | null
  pesoBruto?: number | null
}

export type DadosTransporteNfeRequest = Pick<
  NotaFiscalEletronicaResponse,
  'dataSaida' | 'volumesQuantidade' | 'volumesEspecie' | 'pesoLiquido' | 'pesoBruto'
>

// --- CT-e ---

export interface CteComponenteResponse {
  id: number
  nome: string
  valor: number
}

export interface CteCabecalhoResponse {
  id: number
  vendaId: number
  empresaId: number
  clienteId: number
  transportadoraId?: number
  modelo?: string
  modal?: string
  serie?: string
  numero?: number
  chaveAcesso?: string
  protocoloAutorizacao?: string
  dataEmissao?: string
  ambiente?: AmbienteFiscal
  tomador: TipoTomadorCte
  naturezaOperacao?: string
  cfop?: string
  produtoPredominante?: string
  observacoesGerais?: string
  rntrc?: string
  dataPrevistaEntrega?: string
  indicadorLotacao?: string
  ciot?: string
  placa?: string
  ufPlaca?: string
  pesoBruto?: number
  quantidadeVolume?: number
  valorTotalServico: number
  valorReceber?: number
  valorTotalCarga?: number
  cst?: string
  baseCalculoIcms?: number
  aliquotaIcms?: number
  valorIcms?: number
  situacao: SituacaoNotaFiscal
  mensagemSefaz?: string
  componentes: CteComponenteResponse[]
  expedidorClienteId?: number
  recebedorClienteId?: number
  tomadorClienteId?: number
  faturaNumero?: string
  faturaValorOriginal?: number
  faturaValorDesconto?: number
  duplicatas?: { id: number; numero: string; dataVencimento: string; valor: number }[]
}

export interface GerarCteComponenteRequest {
  nome: string
  valor: number
}

export interface GerarCteDeVendaRequest {
  tomador: TipoTomadorCte
  valorTotalServico: number
  aliquotaIcms?: number
  produtoPredominante?: string
  observacoesGerais?: string
  indicadorLotacao?: string
  dataPrevistaEntrega?: string
  ciot?: string
  componentes?: GerarCteComponenteRequest[]
  expedidorClienteId?: number
  recebedorClienteId?: number
  tomadorClienteId?: number
  /** DIFAL: só prestação interestadual a não contribuinte, regime normal. */
  aliquotaInternaUfFim?: number
  percentualFcpUfFim?: number
  cobranca?: {
    numeroFatura: string
    valorOriginal: number
    valorDesconto?: number
    duplicatas: { numero: string; dataVencimento: string; valor: number }[]
  }
}

// --- NFS-e ---

export interface ListaServicoMunicipalRequest {
  codigo: string
  descricao: string
  codigoTributacaoMunicipio?: string
  aliquotaIssPadrao?: number
}

export interface ListaServicoMunicipalResponse {
  id: number
  codigo: string
  descricao: string
  codigoTributacaoMunicipio?: string
  aliquotaIssPadrao?: number
}

export interface NotaFiscalServicoItemResponse {
  id: number
  listaServicoId: number
  listaServicoDescricao: string
  discriminacao?: string
  codigoTributacaoMunicipio?: string
  valorServicos: number
  aliquotaIss?: number
  valorIss?: number
}

export interface NotaFiscalServicoResponse {
  id: number
  osAberturaId: number
  empresaId: number
  clienteId: number
  numeroRps?: string
  serieRps?: string
  numero?: string
  codigoVerificacao?: string
  competencia?: string
  dataEmissao?: string
  ambiente?: AmbienteFiscal
  valorServicos: number
  valorIss: number
  valorLiquido?: number
  situacao: SituacaoNotaFiscal
  mensagemSefaz?: string
  itens: NotaFiscalServicoItemResponse[]
}

/** `listaServicoId` é aplicado a TODOS os itens SERVICO da OS de origem (simplificação deliberada, ver Javadoc do backend). */
export interface GerarNotaServicoRequest {
  numeroRps?: string
  serieRps?: string
  competencia: string
  listaServicoId: number
}

// --- Lookups cross-serviço ---

export interface ClienteResumo {
  id: number
  nome: string
}

export interface TransportadoraResumo {
  id: number
  nome: string
}

// --- MDF-e ---

export interface MdfeDocumentoVinculadoResponse {
  id: number
  cteCabecalhoId?: number
  cteSerie?: string
  cteNumero?: number
  cteChaveAcesso?: string
  notaFiscalId?: number
  nfeSerie?: string
  nfeNumero?: number
  nfeChaveAcesso?: string
  municipioDescargaCodigoIbge?: number
  municipioDescargaNome?: string
}

export interface MdfeCabecalhoResponse {
  id: number
  empresaId: number
  /** tpEmit: '1' prestador de serviço (CT-e), '2' carga própria (NF-e). */
  tipoEmitente: string
  modelo: string
  modal: string
  serie?: string
  numero?: number
  chaveAcesso?: string
  protocoloAutorizacao?: string
  dataEmissao?: string
  ambiente?: AmbienteFiscal
  uf: string
  rntrc?: string
  veiculoPlaca?: string
  veiculoUf?: string
  veiculoRenavam?: string
  veiculoTaraKg?: number
  veiculoCapacidadeKg?: number
  condutorNome?: string
  condutorCpf?: string
  municipioCarregamentoCodigoIbge?: number
  municipioCarregamentoNome?: string
  dataInicioViagem?: string
  valorTotalCarga?: number
  pesoBrutoTotal?: number
  unidadeMedidaCarga: string
  situacao: SituacaoNotaFiscal
  mensagemSefaz?: string
  dataEncerramento?: string
  municipioEncerramentoCodigoIbge?: number
  protocoloEncerramento?: string
  dataCancelamento?: string
  justificativaCancelamento?: string
  protocoloCancelamento?: string
  documentos: MdfeDocumentoVinculadoResponse[]
}

export interface CteDisponivelMdfe {
  id: number
  serie?: string
  numero?: number
  vendaId: number
  valorTotalCarga?: number
  pesoBruto?: number
}

export interface GerarMdfeRequest {
  empresaId: number
  cteIds: number[]
  veiculoPlaca: string
  veiculoUf?: string
  veiculoRenavam?: string
  veiculoTaraKg: number
  veiculoCapacidadeKg?: number
  condutorNome: string
  condutorCpf: string
  rntrc?: string
  dataInicioViagem?: string
  seguro: {
    responsavel: 'EMITENTE' | 'CONTRATANTE'
    seguradoraNome: string
    seguradoraCnpj: string
    apolice: string
    averbacao: string
  }
  produto: { tipoCarga: string; descricao: string; ncm?: string }
  ciot: string
  ciotResponsavelDocumento?: string
  /** Obrigatório quando o manifesto tem um único CT-e (carga lotação). */
  pagamento?: { pix?: string; banco?: string; agencia?: string; ipefCnpj?: string }
  /** tpRod 01 a 06 (vazio = 06, outros). */
  tipoRodado?: string
  /** tpCar 00 a 05 (vazio = 02, fechada/baú). */
  tipoCarroceria?: string
}

export interface NfeDisponivelMdfe {
  id: number
  serie?: string
  numero?: number
  vendaId?: number
  valorTotal?: number
  pesoBruto?: number
}

export interface GerarMdfeCargaPropriaRequest {
  empresaId: number
  nfeIds: number[]
  veiculoPlaca: string
  veiculoUf?: string
  veiculoRenavam?: string
  veiculoTaraKg: number
  veiculoCapacidadeKg?: number
  tipoRodado?: string
  tipoCarroceria?: string
  condutorNome: string
  condutorCpf: string
  rntrc?: string
  dataInicioViagem?: string
  pesoBrutoKg?: number
  produto?: { tipoCarga?: string; descricao?: string; ncm?: string }
}

export interface EncerrarMdfeRequest {
  dataEncerramento?: string
  municipioCodigoIbge?: number
}

export interface CancelarMdfeRequest {
  justificativa: string
}

export const COR_SITUACAO_MDFE: Record<SituacaoNotaFiscal, string> = {
  RASCUNHO: 'default',
  ENVIADA: 'processing',
  AUTORIZADA: 'success',
  REJEITADA: 'error',
  DENEGADA: 'error',
  ERRO: 'error',
  CANCELADA: 'default',
  ENCERRADA: 'blue',
}

// --- Cancelamento e inutilização de NF-e (emissão direta à SEFAZ) ---

export type SituacaoCartaCorrecao = 'HOMOLOGADA' | 'REJEITADA'

/** Texto da carta de correção (evento 110110): 15 a 1000 caracteres. */
export interface CartaCorrecaoRequest {
  texto: string
}

export interface CartaCorrecaoResponse {
  id: number
  notaFiscalId: number
  sequencia: number
  texto: string
  situacao: SituacaoCartaCorrecao
  protocolo?: string
  codigoStatusSefaz?: string
  mensagemSefaz?: string
  dataRegistro?: string
  dataCriacao: string
}

/** Justificativa do evento de cancelamento (110111): 15 a 255 caracteres. */
export interface CancelarNotaFiscalRequest {
  justificativa: string
}

/** DISPENSADA: AC/BA/SP desde 01/11/2026 (Ajuste SINIEF 40/2026) — nada vai à SEFAZ, o salto só é registrado. */
export type SituacaoInutilizacao = 'HOMOLOGADA' | 'REJEITADA' | 'DISPENSADA'

export const SITUACAO_INUTILIZACAO_LABEL: Record<SituacaoInutilizacao, string> = {
  HOMOLOGADA: 'Homologada',
  REJEITADA: 'Rejeitada',
  DISPENSADA: 'Dispensada (UF)',
}

/** `serie` omitida = série de NF-e configurada na empresa. */
export interface InutilizarNumeracaoNfeRequest {
  empresaId: number
  serie?: string
  numeroInicial: number
  numeroFinal: number
  justificativa: string
}

export interface InutilizacaoNumeracaoNfeResponse {
  id: number
  empresaId: number
  modelo: string
  serie: string
  numeroInicial: number
  numeroFinal: number
  ano: number
  ambiente: AmbienteFiscal
  justificativa: string
  situacao: SituacaoInutilizacao
  protocolo: string | null
  codigoStatusSefaz: string | null
  mensagemSefaz: string | null
  dataHomologacao: string | null
  dataCriacao: string
}
