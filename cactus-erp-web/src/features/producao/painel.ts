import type { Ordem } from './ordens'

/** Data de hoje no fuso local, no formato da API (aaaa-mm-dd). */
export const hojeIso = (agora = new Date()) =>
  new Date(agora.getTime() - agora.getTimezoneOffset() * 60_000).toISOString().slice(0, 10)

export const atrasada = (o: Ordem, hoje: string) => !!o.dataPrevista && o.dataPrevista < hoje

/** Mais urgente primeiro; ordens sem data vão para o fim. */
export const porUrgencia = (ordens: Ordem[]) =>
  [...ordens].sort(
    (a, b) => (a.dataPrevista ?? '9999').localeCompare(b.dataPrevista ?? '9999') || a.id - b.id,
  )

/** Boa + refugo sobre o planejado, de 0 a 100. */
export const progresso = (o: Ordem) =>
  o.quantidadePlanejada > 0
    ? Math.min(
        100,
        Math.round(((o.quantidadeProduzida + o.quantidadeRefugo) * 100) / o.quantidadePlanejada),
      )
    : 0
