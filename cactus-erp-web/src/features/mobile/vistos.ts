import type { Alerta, AlertaItem } from './alertas'

const chaveDe = (empresaId: number) => `cactus.alertas.vistos.${empresaId}`

export const identificar = (alerta: Alerta, item: AlertaItem) => `${alerta.chave}|${item.titulo}|${item.identidade ?? item.chave}`

export function novos(alertas: Alerta[], vistos: ReadonlySet<string>): Set<string> {
  return new Set(alertas.flatMap((a) => a.itens.map((i) => identificar(a, i))).filter((id) => !vistos.has(id)))
}

export function lerVistos(empresaId: number): Set<string> {
  try {
    const lista: unknown = JSON.parse(localStorage.getItem(chaveDe(empresaId)) ?? '[]')
    return new Set(Array.isArray(lista) ? lista.filter((v): v is string => typeof v === 'string') : [])
  } catch {
    return new Set()
  }
}

/** Guarda só o que está em alerta agora: o que se resolveu volta como novo se acontecer de novo. */
export function marcarVistos(empresaId: number, alertas: Alerta[]): Set<string> {
  const atuais = novos(alertas, new Set())
  try {
    localStorage.setItem(chaveDe(empresaId), JSON.stringify([...atuais]))
  } catch {
    // modo privado: vale só enquanto a tela estiver aberta
  }
  return atuais
}
