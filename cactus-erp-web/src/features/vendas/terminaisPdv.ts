import type { TerminalPdv } from './vendasPdv'

/** Terminais do dispositivo escolhido (ou todos, sem dispositivo). */
export function terminaisDoDispositivo(terminais: TerminalPdv[], dispositivo?: string | null): TerminalPdv[] {
  return dispositivo ? terminais.filter((t) => t.pdvDispositivoId === dispositivo) : terminais
}

export function dispositivosDistintos(terminais: TerminalPdv[]): string[] {
  return [...new Set(terminais.map((t) => t.pdvDispositivoId))]
}
