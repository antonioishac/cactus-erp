import type { CredencialRequest, CredencialResponse, ProvedorIa } from './credenciaisTypes'

export const ROTULO_PROVEDOR: Record<ProvedorIa, string> = {
  ANTHROPIC: 'Anthropic (Claude)',
  OPENAI_COMPATIVEL: 'OpenAI ou compatível',
}

export const MODELO_SUGERIDO: Record<ProvedorIa, string> = {
  ANTHROPIC: 'claude-sonnet-5-5',
  OPENAI_COMPATIVEL: '',
}

export interface FormularioCredencial {
  provedor: ProvedorIa
  urlBase: string
  modelo: string
  chave: string
  ativa: boolean
}

export type ErrosCredencial = Partial<Record<'urlBase' | 'modelo' | 'chave', string>>

export function urlHttpsValida(url: string): boolean {
  try {
    const u = new URL(url.trim())
    return u.protocol === 'https:' && (u.port === '' || u.port === '443') && !u.username && !u.password && !u.search && !u.hash
  } catch {
    return false
  }
}

/** Mesmas regras do servidor (o servidor continua sendo a palavra final, inclusive contra SSRF). */
export function validarCredencial(f: FormularioCredencial, editando: boolean): ErrosCredencial {
  const erros: ErrosCredencial = {}
  if (!f.modelo.trim()) erros.modelo = 'Informe o modelo.'
  const chave = f.chave.trim()
  if (!editando && !chave) erros.chave = 'Informe a chave do provedor.'
  else if (chave && (chave.length < 8 || chave.length > 512)) erros.chave = 'A chave deve ter de 8 a 512 caracteres.'
  else if (chave && !/^[\x21-\x7E]+$/.test(chave)) erros.chave = 'A chave não pode ter espaços nem caracteres especiais.'
  if (f.provedor === 'OPENAI_COMPATIVEL') {
    if (!f.urlBase.trim()) erros.urlBase = 'Informe a URL base do provedor.'
    else if (!urlHttpsValida(f.urlBase)) erros.urlBase = 'Use uma URL https (porta 443), sem usuário/senha nem parâmetros.'
  }
  return erros
}

/** Corpo do pedido: chave em branco ao alterar não é enviada (o servidor mantém a atual); URL só vale para OPENAI_COMPATIVEL. */
export function montarPedido(f: FormularioCredencial): CredencialRequest {
  const chave = f.chave.trim()
  return {
    provedor: f.provedor,
    urlBase: f.provedor === 'OPENAI_COMPATIVEL' ? f.urlBase.trim() : undefined,
    modelo: f.modelo.trim(),
    chave: chave || undefined,
    ativa: f.ativa,
  }
}

export function totalTokens(c: Pick<CredencialResponse, 'tokensEntradaMes' | 'tokensSaidaMes'>): number {
  return c.tokensEntradaMes + c.tokensSaidaMes
}

/** Parte do limite mensal da empresa já consumida (0 a 100); sem limite não há barra. */
export function percentualDoLimite(tokensNoMes: number, limite: number | null): number | null {
  return limite && limite > 0 ? Math.min(100, Math.round((tokensNoMes / limite) * 100)) : null
}
