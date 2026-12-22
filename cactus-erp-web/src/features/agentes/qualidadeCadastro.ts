import type { QualidadeSugestaoResponse, TipoProblemaQualidade } from './types'

export const ROTULO_PROBLEMA: Record<TipoProblemaQualidade, string> = {
  NCM_INVALIDO: 'NCM inválido',
  GTIN_INVALIDO: 'GTIN inválido',
  DESCRICAO_FORA_PADRAO: 'Descrição fora do padrão',
  UNIDADE_INCOERENTE: 'Unidade incoerente',
  DUPLICADO_PROVAVEL: 'Duplicado provável',
  SEM_CATEGORIA: 'Sem categoria',
  SEM_MARCA: 'Sem marca',
}

export const COR_PROBLEMA: Record<TipoProblemaQualidade, string> = {
  NCM_INVALIDO: 'red',
  GTIN_INVALIDO: 'red',
  DESCRICAO_FORA_PADRAO: 'gold',
  UNIDADE_INCOERENTE: 'orange',
  DUPLICADO_PROVAVEL: 'purple',
  SEM_CATEGORIA: 'blue',
  SEM_MARCA: 'blue',
}

/** Aceitar/rejeitar só vale para PROPOSTA; o 502 do cadastro mantém PROPOSTA com `erroAplicacao`. */
export function podeDecidirQualidade(s: Pick<QualidadeSugestaoResponse, 'situacao'>): boolean {
  return s.situacao === 'PROPOSTA'
}

/** Só alerta (duplicado, GTIN sem conserto): não há o que aceitar, apenas dispensar. */
export function soAlerta(s: Pick<QualidadeSugestaoResponse, 'aplicavel'>): boolean {
  return !s.aplicavel
}

/** Ids dos produtos parecidos, na ordem em que o agente listou. */
export function idsRelacionados(relacionados: string | null | undefined): number[] {
  return (relacionados ?? '')
    .split(',')
    .map((x) => Number(x.trim()))
    .filter((n) => Number.isInteger(n) && n > 0)
}
