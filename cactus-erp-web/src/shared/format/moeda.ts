const REAIS = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })
const DUAS_CASAS = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

/** Valor em reais no padrão brasileiro (R$ 1.234,56); "—" quando não há valor. */
export function moeda(valor: number | null | undefined): string {
  return valor == null ? '—' : REAIS.format(valor)
}

/** Número com duas casas e vírgula (percentuais, pesos). */
export function duasCasas(valor: number | null | undefined): string {
  return valor == null ? '—' : DUAS_CASAS.format(valor)
}
