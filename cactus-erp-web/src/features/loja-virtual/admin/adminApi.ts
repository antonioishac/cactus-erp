import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { lojaApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'
import type { Situacao } from '@shared/domain/situacao'

const BASE = '/api/v1'

// --- Configuração (SEO, domínio, retirada, e-mails) ---

export interface ConfiguracaoLoja {
  seoTitulo?: string | null
  seoDescricao?: string | null
  seoPalavras?: string | null
  indexavel: boolean
  googleAnalyticsId?: string | null
  metaPixelId?: string | null
  dominioProprio?: string | null
  retiradaAtiva: boolean
  retiradaEndereco?: string | null
  retiradaPrazoHoras: number
  retiradaInstrucoes?: string | null
  emailRemetenteNome?: string | null
  emailResponderPara?: string | null
  emailCopiaLojista?: string | null
  emailAssinatura?: string | null
  emailAvisoNovoPedido: boolean
  emailConfirmacaoCliente: boolean
  emailEnvioCliente: boolean
  emailCarrinhoAbandonado: boolean
  avaliacaoExigeAprovacao?: boolean
}

export interface ConfigPagamento {
  lojaId: number
  parcelasMax: number
  parcelasSemJuros: number
  jurosMensalPercent: number
  parcelaMinima: number
  pixExpiracaoMinutos: number
  boletoVencimentoDias: number
  antifraudeValorAnalise: number
  antifraudeValorRecusa: number
  pixAtivo: boolean
  cartaoAtivo: boolean
  naEntregaAtivo: boolean
  boletoAtivo: boolean
}

export interface PaginaRequest {
  lojaId: number
  slug: string
  titulo: string
  conteudo: string
  situacao?: Situacao
}
export interface PaginaResponse extends PaginaRequest {
  id: number
  situacao: Situacao
  dataAtualizacao?: string
}

export type PosicaoMenu = 'CABECALHO' | 'RODAPE'
export interface MenuRequest {
  lojaId: number
  posicao: PosicaoMenu
  rotulo: string
  url: string
  situacao?: Situacao
}
export interface MenuResponse extends MenuRequest {
  id: number
  ordem: number
  situacao: Situacao
}

export interface FreteRegraRequest {
  lojaId: number
  nome: string
  cepInicio: string
  cepFim: string
  pesoMaxKg?: number | null
  valorBase: number
  valorPorKg?: number | null
  prazoDias: number
  gratisAcima?: number | null
  situacao?: Situacao
}
export interface FreteRegraResponse extends FreteRegraRequest {
  id: number
  situacao: Situacao
}

export type PapelUsuarioLoja = 'ADMINISTRADOR' | 'GERENTE' | 'PEDIDOS' | 'CATALOGO' | 'MARKETING'
export interface UsuarioLojaRequest {
  lojaId: number
  nome: string
  email: string
  papel: PapelUsuarioLoja
  situacao?: Situacao
}
export interface UsuarioLojaResponse extends UsuarioLojaRequest {
  id: number
  situacao: Situacao
}
export interface PapelInfo {
  papel: PapelUsuarioLoja
  descricao: string
}

export interface ClienteResumo {
  id: number
  nome: string
  email: string
  telefone?: string
  pedidos: number
  totalGasto: number
  ultimaCompra?: string
  dataCriacao: string
}
export interface CarrinhoAbandonadoResumo {
  id: number
  email?: string
  itens: number
  valor: number
  lembreteEnviado: boolean
  situacaoLembrete: 'ENVIADO' | 'PENDENTE' | 'SEM_CONSENTIMENTO' | 'DESCADASTRADO'
  dataAtualizacao: string
}
export interface EstoqueLinha {
  varianteId: number
  produtoId: number
  produto: string
  sku: string
  quantidade: number
  reservado: number
  disponivel: number
  situacao: Situacao
}

// --- Tema (contrato do backend white label) ---

export interface TemaRequest {
  corPrimaria?: string | null
  corSecundaria?: string | null
  corDestaque?: string | null
  corFundo?: string | null
  corTexto?: string | null
  corFundoEscuro?: string | null
  corTextoEscuro?: string | null
  fonte?: string | null
  raioBorda?: number | null
  estiloBotao?: string | null
  estiloCard?: string | null
  densidade?: string | null
  modoTema?: string | null
  colunasGrade?: number | null
  homeSecoes?: { secao: string; ativa: boolean }[]
  cssCustomizado?: string | null
  moeda?: string | null
  idioma?: string | null
  textoParcelamento?: string | null
  avisoTopo?: string | null
  avisoLink?: string | null
}

export interface TemaResponse {
  loja: { id: number; nome: string; subdominio: string; dominioProprio?: string | null }
  marca: { logoClaroUrl?: string | null; logoEscuroUrl?: string | null; faviconUrl?: string | null; imagemSocialUrl?: string | null }
  cores: {
    primaria?: string | null
    secundaria?: string | null
    destaque?: string | null
    fundo?: string | null
    texto?: string | null
    fundoEscuro?: string | null
    textoEscuro?: string | null
  }
  estilo: {
    fonte: string
    fonteUrl?: string | null
    raioBorda: number
    estiloBotao: string
    estiloCard: string
    densidade: string
    modoTema: string
    colunasGrade: number
  }
  homeSecoes: { secao: string; ativa: boolean }[]
  cssCustomizado?: string | null
  localizacao: { moeda: string; idioma: string }
  textos: { slogan?: string | null; avisoTopo?: string | null; avisoLink?: string | null; textoParcelamento?: string | null }
}

export type TipoImagemMarca = 'logo-escuro' | 'favicon' | 'imagem-social'

// --- Chamadas ---

export interface ModeloEmail {
  evento: string
  assunto?: string | null
  texto?: string | null
  assuntoPadrao: string
  textoPadrao: string
}
export async function buscarModelosEmail(lojaId: number): Promise<ModeloEmail[]> {
  return (await lojaApi.get<ModeloEmail[]>(`${BASE}/lojas/${lojaId}/configuracao/modelos-email`)).data
}
export async function salvarModelosEmail(lojaId: number, body: Pick<ModeloEmail, 'evento' | 'assunto' | 'texto'>[]): Promise<ModeloEmail[]> {
  return (await lojaApi.put<ModeloEmail[]>(`${BASE}/lojas/${lojaId}/configuracao/modelos-email`, body)).data
}

export async function buscarConfiguracao(lojaId: number): Promise<ConfiguracaoLoja> {
  return (await lojaApi.get<ConfiguracaoLoja>(`${BASE}/lojas/${lojaId}/configuracao`)).data
}
export async function salvarConfiguracao(lojaId: number, body: ConfiguracaoLoja): Promise<ConfiguracaoLoja> {
  return (await lojaApi.put<ConfiguracaoLoja>(`${BASE}/lojas/${lojaId}/configuracao`, body)).data
}
export async function buscarConfigPagamento(lojaId: number): Promise<ConfigPagamento> {
  return (await lojaApi.get<ConfigPagamento>(`${BASE}/lojas/${lojaId}/config-pagamento`)).data
}
export async function salvarConfigPagamento(lojaId: number, body: Omit<ConfigPagamento, 'lojaId'>): Promise<ConfigPagamento> {
  return (await lojaApi.put<ConfigPagamento>(`${BASE}/lojas/${lojaId}/config-pagamento`, body)).data
}
export async function buscarTema(lojaId: number): Promise<TemaResponse> {
  return (await lojaApi.get<TemaResponse>(`${BASE}/lojas/${lojaId}/tema`)).data
}
export async function salvarTema(lojaId: number, body: TemaRequest): Promise<TemaResponse> {
  return (await lojaApi.put<TemaResponse>(`${BASE}/lojas/${lojaId}/tema`, body)).data
}
export async function enviarImagemMarca(lojaId: number, tipo: TipoImagemMarca, arquivo: File): Promise<void> {
  const f = new FormData()
  f.append('arquivo', arquivo)
  await lojaApi.put(`${BASE}/lojas/${lojaId}/marca/${tipo}`, f)
}
export async function removerImagemMarca(lojaId: number, tipo: TipoImagemMarca): Promise<void> {
  await lojaApi.delete(`${BASE}/lojas/${lojaId}/marca/${tipo}`)
}
export async function baixarImagemMarca(lojaId: number, tipo: TipoImagemMarca): Promise<Blob> {
  return (await lojaApi.get<Blob>(`${BASE}/lojas/${lojaId}/marca/${tipo}`, { responseType: 'blob' })).data
}

function crud<Req, Res>(caminho: string) {
  return {
    listar: async (lojaId: number) => (await lojaApi.get<Res[]>(`${BASE}/${caminho}`, { params: { lojaId } })).data,
    salvar: async (id: number | undefined, body: Req) =>
      (id ? await lojaApi.put<Res>(`${BASE}/${caminho}/${id}`, body) : await lojaApi.post<Res>(`${BASE}/${caminho}`, body)).data,
    excluir: async (id: number) => {
      await lojaApi.delete(`${BASE}/${caminho}/${id}`)
    },
  }
}
export const paginasApi = crud<PaginaRequest, PaginaResponse>('paginas-loja')
export const menusApi = crud<MenuRequest, MenuResponse>('menus-loja')
export const freteApi = crud<FreteRegraRequest, FreteRegraResponse>('fretes-loja')
export const equipeApi = crud<UsuarioLojaRequest, UsuarioLojaResponse>('usuarios-loja')

export async function reordenarMenu(lojaId: number, posicao: PosicaoMenu, ids: number[]): Promise<MenuResponse[]> {
  return (await lojaApi.put<MenuResponse[]>(`${BASE}/menus-loja/ordem`, { ids }, { params: { lojaId, posicao } })).data
}
export async function listarPapeis(): Promise<PapelInfo[]> {
  return (await lojaApi.get<PapelInfo[]>(`${BASE}/usuarios-loja/papeis`)).data
}
export async function listarClientes(lojaId: number, q: string, page: number): Promise<PageResponse<ClienteResumo>> {
  return (await lojaApi.get<PageResponse<ClienteResumo>>(`${BASE}/lojas/${lojaId}/clientes`, { params: { q: q || undefined, page, size: 20 } })).data
}
export async function listarCarrinhosAbandonados(lojaId: number, page: number): Promise<PageResponse<CarrinhoAbandonadoResumo>> {
  return (await lojaApi.get<PageResponse<CarrinhoAbandonadoResumo>>(`${BASE}/lojas/${lojaId}/carrinhos-abandonados`, { params: { page, size: 20 } })).data
}
export async function listarEstoque(lojaId: number, q: string, apenasBaixo: boolean, page: number): Promise<PageResponse<EstoqueLinha>> {
  return (
    await lojaApi.get<PageResponse<EstoqueLinha>>(`${BASE}/lojas/${lojaId}/estoque`, { params: { q: q || undefined, apenasBaixo, page, size: 20 } })
  ).data
}
export async function ajustarEstoque(varianteId: number, quantidade: number): Promise<EstoqueLinha> {
  return (await lojaApi.patch<EstoqueLinha>(`${BASE}/variantes-produto-loja/${varianteId}/estoque`, { quantidade })).data
}

// --- Hooks ---

export function useConfiguracao(lojaId?: number) {
  return useQuery({ queryKey: ['loja-config', lojaId], queryFn: () => buscarConfiguracao(lojaId as number), enabled: lojaId !== undefined })
}
export function useConfigPagamento(lojaId?: number) {
  return useQuery({ queryKey: ['loja-config-pag', lojaId], queryFn: () => buscarConfigPagamento(lojaId as number), enabled: lojaId !== undefined })
}
export function useTema(lojaId?: number) {
  return useQuery({ queryKey: ['loja-tema', lojaId], queryFn: () => buscarTema(lojaId as number), enabled: lojaId !== undefined, retry: false })
}

/** Lista simples de um CRUD por loja + mutações que invalidam a lista. */
export function useLista<Req, Res>(chave: string, api: ReturnType<typeof crud<Req, Res>>, lojaId?: number) {
  const queryClient = useQueryClient()
  const query = useQuery({ queryKey: [chave, lojaId], queryFn: () => api.listar(lojaId as number), enabled: lojaId !== undefined })
  const invalidar = () => queryClient.invalidateQueries({ queryKey: [chave, lojaId] })
  const salvar = useMutation({ mutationFn: ({ id, body }: { id?: number; body: Req }) => api.salvar(id, body), onSuccess: invalidar })
  const excluir = useMutation({ mutationFn: (id: number) => api.excluir(id), onSuccess: invalidar })
  return { ...query, salvar, excluir, invalidar }
}
