import type { PrecoSugestaoResponse, TipoSugestaoPreco } from './types'

export const ROTULO_TIPO: Record<TipoSugestaoPreco, string> = {
  MARGEM_BAIXA: 'Margem baixa',
  CUSTO_SUBIU: 'Custo subiu',
  ESTOQUE_PARADO: 'Estoque parado',
  MARGEM_FICHA: 'Margem (ficha)',
}

export const COR_TIPO: Record<TipoSugestaoPreco, string> = { MARGEM_BAIXA: 'orange', CUSTO_SUBIU: 'red', ESTOQUE_PARADO: 'blue', MARGEM_FICHA: 'purple' }

/** Margem vem como fração decimal (0,25) e é exibida em % (25,0%). */
export function formatarMargem(m: number | null | undefined): string {
  return m == null ? '—' : `${(m * 100).toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 })}%`
}

/** Variação percentual do preço (positiva = aumento). */
export function variacaoPreco(s: Pick<PrecoSugestaoResponse, 'precoAtual' | 'precoSugerido'>): number | null {
  return s.precoAtual > 0 ? (s.precoSugerido - s.precoAtual) / s.precoAtual : null
}

export function formatarVariacao(v: number | null): string {
  if (v == null) return '—'
  const t = (Math.abs(v) * 100).toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 })
  return `${v >= 0 ? '+' : '−'}${t}%`
}

/** Aceitar/rejeitar só vale para PROPOSTA; o 502 do cadastro mantém PROPOSTA com `erroAplicacao`. */
export function podeDecidirPreco(s: Pick<PrecoSugestaoResponse, 'situacao'>): boolean {
  return s.situacao === 'PROPOSTA'
}
