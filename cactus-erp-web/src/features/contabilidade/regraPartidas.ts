import { BASE_VALOR_PARTIDA_LABEL, TIPO_PARTIDA_LABEL } from './types'
import type { BaseValorPartida, RegraPartidaRequest, TipoPartida } from './types'

/** Linha editável de partida no formulário (campos podem estar incompletos). */
export interface PartidaForm {
  tipoPartida?: TipoPartida
  contaId?: number
  centroCustoId?: number
  baseValor?: BaseValorPartida
  percentual?: number | null
}

/** Coeficientes (principal, juros, multa, desconto) — espelha `BaseValorPartida.java`. */
const COEFICIENTES: Record<BaseValorPartida, [number, number, number, number]> = {
  TOTAL: [1, 1, 1, -1],
  PRINCIPAL: [1, 0, 0, 0],
  JUROS: [0, 1, 0, 0],
  MULTA: [0, 0, 1, 0],
  DESCONTO: [0, 0, 0, 1],
}

const BASE_PADRAO: BaseValorPartida = 'TOTAL'
const PERCENTUAL_PADRAO = 100

function baseDe(p: PartidaForm): BaseValorPartida {
  return p.baseValor ?? BASE_PADRAO
}

function percentualDe(p: PartidaForm): number {
  return p.percentual ?? PERCENTUAL_PADRAO
}

/** Soma em milionésimos para evitar erro de ponto flutuante (percentual tem até 6 casas). */
function somaPercentual(valores: number[]): number {
  return valores.reduce((acc, v) => acc + Math.round(v * 1_000_000), 0) / 1_000_000
}

/** Soma de percentuais por grupo `TIPO/BASE`. */
export function somasPorGrupo(partidas: PartidaForm[]): Map<string, number> {
  const grupos = new Map<string, number[]>()
  for (const p of partidas) {
    if (!p.tipoPartida) continue
    const chave = `${p.tipoPartida}/${baseDe(p)}`
    grupos.set(chave, [...(grupos.get(chave) ?? []), percentualDe(p)])
  }
  return new Map([...grupos].map(([k, v]) => [k, somaPercentual(v)]))
}

function rotuloGrupo(chave: string): string {
  const [tipo, base] = chave.split('/') as [TipoPartida, BaseValorPartida]
  return `${TIPO_PARTIDA_LABEL[tipo]} / ${BASE_VALOR_PARTIDA_LABEL[base]}`
}

function somarCoeficientes(partidas: PartidaForm[], tipo: TipoPartida): number[] {
  const bases = new Set(partidas.filter((p) => p.tipoPartida === tipo).map(baseDe))
  let soma: number[] = [0, 0, 0, 0]
  bases.forEach((b) => {
    soma = soma.map((v, i) => v + (COEFICIENTES[b][i] ?? 0))
  })
  return soma
}

/** Valida as partidas espelhando o backend; devolve lista de mensagens (vazia = válido). */
export function validarPartidas(partidas: PartidaForm[]): string[] {
  const erros: string[] = []
  if (partidas.length === 0) {
    return ['Informe ao menos uma partida de débito e uma de crédito.']
  }
  if (partidas.some((p) => !p.tipoPartida || p.contaId == null)) {
    erros.push('Toda partida precisa de tipo e conta.')
  }
  if (partidas.some((p) => p.percentual != null && (p.percentual <= 0 || p.percentual > 100))) {
    erros.push('O percentual de cada partida deve ser maior que 0 e no máximo 100.')
  }
  const temDebito = partidas.some((p) => p.tipoPartida === 'DEBITO')
  const temCredito = partidas.some((p) => p.tipoPartida === 'CREDITO')
  if (!temDebito || !temCredito) {
    erros.push('A regra precisa de pelo menos uma partida de débito e uma de crédito.')
  }
  somasPorGrupo(partidas).forEach((soma, chave) => {
    if (soma !== 100) {
      erros.push(`Grupo ${rotuloGrupo(chave)} soma ${soma}% (esperado 100%).`)
    }
  })
  if (temDebito && temCredito) {
    const d = somarCoeficientes(partidas, 'DEBITO')
    const c = somarCoeficientes(partidas, 'CREDITO')
    if (d.some((v, i) => v !== c[i])) {
      erros.push('As partidas não fecham: débitos e créditos precisam cobrir os mesmos componentes do valor.')
    }
  }
  return erros
}

/** Converte linhas do formulário em partidas do request (assume validação prévia). */
export function paraRequest(partidas: PartidaForm[]): RegraPartidaRequest[] {
  return partidas.map((p) => ({
    tipoPartida: p.tipoPartida as TipoPartida,
    contaId: p.contaId as number,
    centroCustoId: p.centroCustoId,
    baseValor: baseDe(p),
    percentual: percentualDe(p),
  }))
}
