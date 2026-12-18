/** Paleta dos gráficos: verdes da marca + acentos que continuam distinguíveis no claro e no escuro. */
export const PALETA: string[] = ['#047857', '#10B981', '#A3E635', '#0EA5E9', '#F59E0B', '#8B5CF6', '#EC4899']

const compacto = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 })
export const abreviar = (n: number) => compacto.format(n)
