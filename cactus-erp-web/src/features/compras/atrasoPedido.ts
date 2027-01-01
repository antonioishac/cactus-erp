import dayjs from 'dayjs'
import type { PedidoCompraResponse } from './types'

/** Dias de atraso de um pedido que ainda espera mercadoria; 0 = no prazo, sem previsão ou já encerrado. */
export function diasDeAtraso(
  pedido: Pick<PedidoCompraResponse, 'situacao' | 'dataPrevistaEntrega'>,
  hoje: string = dayjs().format('YYYY-MM-DD'),
): number {
  const aguardando = pedido.situacao === 'ENVIADO' || pedido.situacao === 'PARCIALMENTE_RECEBIDO'
  if (!aguardando || !pedido.dataPrevistaEntrega) return 0
  return Math.max(0, dayjs(hoje).diff(dayjs(pedido.dataPrevistaEntrega), 'day'))
}
