import type { ConciliacaoSugestaoResponse, SituacaoSugestao } from './types'

/** Pesos máximos de cada critério no agente (CombinadorExtrato): valor 0,55, data 0,25, texto 0,20. */
export const PESO_VALOR = 0.55
export const PESO_DATA = 0.25
export const PESO_TEXTO = 0.2

export interface CriterioPontuacao {
  rotulo: string
  pontos: number
  maximo: number
  /** 'ok' = pontuou cheio, 'parcial', 'zero' */
  nivel: 'ok' | 'parcial' | 'zero'
}

function nivelDe(pontos: number, maximo: number): CriterioPontuacao['nivel'] {
  if (pontos <= 0) return 'zero'
  return pontos >= maximo - 1e-9 ? 'ok' : 'parcial'
}

export function criteriosDe(s: Pick<ConciliacaoSugestaoResponse, 'pontuacaoValor' | 'pontuacaoData' | 'pontuacaoTexto'>): CriterioPontuacao[] {
  return [
    { rotulo: 'Valor', pontos: s.pontuacaoValor, maximo: PESO_VALOR, nivel: nivelDe(s.pontuacaoValor, PESO_VALOR) },
    { rotulo: 'Data', pontos: s.pontuacaoData, maximo: PESO_DATA, nivel: nivelDe(s.pontuacaoData, PESO_DATA) },
    { rotulo: 'Descrição', pontos: s.pontuacaoTexto, maximo: PESO_TEXTO, nivel: nivelDe(s.pontuacaoTexto, PESO_TEXTO) },
  ]
}

export function formatarPontos(p: number): string {
  return p.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

export function formatarPontuacao(p: number): string {
  return `${Math.round(p * 100)}%`
}

/** Aceitar/rejeitar só vale para PROPOSTA; o 502 do financeiro mantém PROPOSTA com `erroAplicacao`. */
export function podeDecidir(s: Pick<ConciliacaoSugestaoResponse, 'situacao'>): boolean {
  return s.situacao === 'PROPOSTA'
}

export const COR_SUGESTAO: Record<SituacaoSugestao, string> = { PROPOSTA: 'gold', ACEITA: 'green', REJEITADA: 'default' }

export const COR_CRITERIO: Record<CriterioPontuacao['nivel'], string> = { ok: 'green', parcial: 'gold', zero: 'default' }

export const AVISO_DESEMPATE = 'O modelo desempatou entre duas opções muito próximas — confira antes de aceitar.'
