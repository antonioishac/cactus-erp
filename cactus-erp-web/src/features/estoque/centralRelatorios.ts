import { estoqueApi } from '@shared/api/httpClients'
import { baixarArquivo } from '@shared/api/download'

export interface Coluna {
  chave: string
  titulo: string
  tipo: 'TEXTO' | 'NUMERO' | 'MOEDA' | 'DATA'
}

export interface Modelo {
  codigo: string
  grupo: string
  titulo: string
  usaPeriodo: boolean
  usaDataBase: boolean
  colunas: Coluna[]
}

export type Operador = 'IGUAL' | 'CONTEM' | 'MAIOR_IGUAL' | 'MENOR_IGUAL'

export interface FiltroColuna {
  campo?: string
  operador: Operador
  valor?: string
}

export interface Pedido {
  dataInicio?: string
  dataFim?: string
  depositoId?: number
  produtoId?: number
  consulta: {
    colunas: string[]
    agrupar: string[]
    ordem: { campo: string; decrescente: boolean }[]
    filtros: { campo: string; operador: Operador; valores: string[] }[]
  }
  pagina?: number
  tamanho?: number
}

export interface Linha {
  tipo: 'GRUPO' | 'DETALHE' | 'SUBTOTAL' | 'TOTAL'
  nivel: number
  rotulo: string
  valores: Record<string, string | number | null>
}

export interface Pagina {
  colunas: Coluna[]
  linhas: Linha[]
  totalLinhas: number
  totalRegistros: number
}

/** O que uma visão salva guarda. O período não entra: cada emissão escolhe o seu. */
export interface Configuracao {
  depositoId?: number
  colunas: string[]
  agrupar: string[]
  ordemCampo?: string
  decrescente: boolean
  filtros: FiltroColuna[]
}

export interface Visao {
  id: number
  modelo: string
  nome: string
  compartilhada: boolean
  favorita: boolean
  configuracao: string
  minha: boolean
}

export type VisaoRequest = Omit<Visao, 'id' | 'minha'>

const BASE = '/api/v1/relatorios'

export const listarModelos = async () => (await estoqueApi.get<Modelo[]>(`${BASE}/central`)).data

export const consultarRelatorio = async (modelo: string, pedido: Pedido) =>
  (await estoqueApi.post<Pagina>(`${BASE}/central/${modelo}`, pedido)).data

export const exportarRelatorio = (modelo: string, pedido: Pedido, formato: 'PDF' | 'XLSX' | 'CSV') =>
  baixarArquivo(
    estoqueApi,
    `${BASE}/central/${modelo}/exportar`,
    `${modelo.toLowerCase()}.${formato.toLowerCase()}`,
    { formato },
    pedido,
  )

export const listarVisoes = async () => (await estoqueApi.get<Visao[]>(`${BASE}/visoes`)).data

export const salvarVisao = async (visao: VisaoRequest, id?: number) =>
  (id
    ? await estoqueApi.put<Visao>(`${BASE}/visoes/${id}`, visao)
    : await estoqueApi.post<Visao>(`${BASE}/visoes`, visao)
  ).data

export const excluirVisao = async (id: number) => {
  await estoqueApi.delete(`${BASE}/visoes/${id}`)
}

export interface Exportacao {
  id: number
  modelo: string
  formato: 'PDF' | 'XLSX' | 'CSV'
  frequencia: Frequencia | null
  situacao: 'PENDENTE' | 'CONCLUIDO' | 'ERRO'
  geradoEm: string | null
  proximaExecucao: string | null
  erro: string | null
}

export type Frequencia = 'DIARIA' | 'SEMANAL' | 'MENSAL'

export const listarExportacoes = async () => (await estoqueApi.get<Exportacao[]>(`${BASE}/exportacoes`)).data

export const pedirExportacao = async (pedido: {
  modelo: string
  formato: Exportacao['formato']
  pedido: Pedido
  frequencia?: Frequencia
}) => {
  await estoqueApi.post(`${BASE}/exportacoes`, pedido)
}

export const baixarExportacao = (e: Exportacao) =>
  baixarArquivo(estoqueApi, `${BASE}/exportacoes/${e.id}/arquivo`, `${e.modelo.toLowerCase()}.${e.formato.toLowerCase()}`)

export const excluirExportacao = async (id: number) => {
  await estoqueApi.delete(`${BASE}/exportacoes/${id}`)
}
