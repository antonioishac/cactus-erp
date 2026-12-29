export interface PrecoModeloRequest {
  modelo: string
  precoEntradaMilhao: number
  precoSaidaMilhao: number
}

export interface CustosIaResponse {
  mes: string
  consumo: { modelo: string; tokensEntrada: number; tokensSaida: number; custo: number | null }[]
  custoTotal: number | null
  haModeloSemPreco: boolean
  precos: (PrecoModeloRequest & { id: number })[]
}

export type ProvedorIa = 'ANTHROPIC' | 'OPENAI_COMPATIVEL'

export interface CredencialResponse {
  id: number
  provedor: ProvedorIa
  urlBase: string | null
  modelo: string
  /** Só os 4 últimos caracteres: a chave nunca volta da API. */
  chaveMascarada: string
  ativa: boolean
  tokensEntradaMes: number
  tokensSaidaMes: number
  ultimoTesteEm: string | null
  ultimoTesteOk: boolean | null
}

export interface CredenciaisResponse {
  byokHabilitado: boolean
  credenciais: CredencialResponse[]
}

export interface CredencialRequest {
  provedor: ProvedorIa
  urlBase?: string
  modelo: string
  /** Obrigatória ao cadastrar; vazia/ausente ao alterar mantém a atual. */
  chave?: string
  ativa?: boolean
}

export interface TesteConexaoResponse {
  ok: boolean
  mensagem: string
}
