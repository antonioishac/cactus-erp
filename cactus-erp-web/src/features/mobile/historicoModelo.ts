import type { Alerta } from './alertas'

/** Nome de cada tipo de alerta, para o histórico (o servidor guarda só a chave). */
export const TIPO_ALERTA_LABEL: Record<string, string> = {
  'nfe-rejeitada': 'NF-e rejeitada',
  'sync-erro': 'Registro do PDV com erro',
  'sync-parada': 'Fila do PDV parada',
  'pagar-vencidos': 'Conta a pagar vencida',
  'pagar-hoje': 'A pagar hoje',
  reposicao: 'Produto acabando',
  'margem-baixa': 'Margem abaixo do alvo',
  'validade-lote': 'Validade de lote',
  'faltas-caixa': 'Falta de caixa',
  'estoque-negativo': 'Estoque negativo',
  operadores: 'Operador fora do padrão',
  precos: 'Preço fora do padrão',
  'receber-vencidos': 'A receber vencido',
  parados: 'Estoque parado',
}

export interface ItemSincronizacao {
  tipo: string
  chave: string
  titulo: string
  detalhe?: string
  grave: boolean
}

export interface SincronizarAlertasRequest {
  tiposAvaliados: string[]
  itens: ItemSincronizacao[]
}

export interface AlertaHistorico {
  id: number
  tipo: string
  chave: string
  titulo: string
  detalhe: string | null
  grave: boolean
  primeiraOcorrencia: string
  ultimaOcorrencia: string
  resolvidoEm: string | null
  lido: boolean
}

// mesmos limites do servidor (SincronizarAlertasRequest)
const MAX_ITENS = 500

/** Converte o que está na tela no pedido do servidor; a chave do item é a mesma usada para "novo" no navegador. */
export function montarSincronizacao(alertas: Alerta[], avaliados: string[]): SincronizarAlertasRequest {
  const itens: ItemSincronizacao[] = alertas
    .flatMap((a) =>
      a.itens.map((i) => ({
        tipo: a.chave,
        chave: `${i.titulo}|${i.identidade ?? i.chave}`.slice(0, 120),
        titulo: i.titulo.slice(0, 200),
        detalhe: [i.detalhe, i.valor].filter(Boolean).join(' · ').slice(0, 500) || undefined,
        grave: a.grave,
      })),
    )
    .slice(0, MAX_ITENS)
  return { tiposAvaliados: [...new Set(avaliados)], itens }
}
