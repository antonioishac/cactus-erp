import { useQuery } from '@tanstack/react-query'
import dayjs from 'dayjs'
import { comprasApi, estoqueApi } from '@shared/api/httpClients'
import type { ProdutoEmPedido } from './pedidosPendentes'

export interface PrevisaoRuptura {
  produtoId: number
  diasAteRuptura: number | null
  dataRuptura: string | null
  confianca: 'ALTA' | 'MEDIA' | 'BAIXA' | 'INSUFICIENTE'
}

/** A previsão já soma os pedidos de compra em aberto; sem o serviço de compras, sai só com o disponível. */
export function useRuptura(empresaId: number | undefined) {
  const pendentes = useQuery({
    queryKey: ['compras-pendentes', empresaId],
    queryFn: async () => (await comprasApi.get<ProdutoEmPedido[]>('/api/v1/pedidos/pendentes', { params: { empresaId } })).data,
    enabled: empresaId !== undefined,
    retry: false,
  })
  return useQuery({
    queryKey: ['estoque-insights-ruptura', empresaId, pendentes.data],
    queryFn: async () =>
      (await estoqueApi.post<PrevisaoRuptura[]>('/api/v1/insights/ruptura', {
        empresaId,
        aCaminho: (pendentes.data ?? []).filter((p) => p.quantidade > 0),
      })).data,
    enabled: empresaId !== undefined && !pendentes.isLoading,
  })
}

const SEMANA = ['domingo', 'segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado']

/** Último dia para pedir: a data da ruptura menos o prazo de entrega. */
export function pecaAte(dataRuptura: string, prazoDias: number): string {
  const limite = dayjs(dataRuptura).subtract(Math.ceil(prazoDias), 'day')
  const dias = limite.diff(dayjs().startOf('day'), 'day')
  if (dias < 0) return 'atrasado, peça já'
  if (dias === 0) return 'hoje'
  return `${SEMANA[limite.day()]}, ${limite.format('DD/MM')}`
}

export function textoPedido(dataRuptura: string, prazoDias: number): string {
  const limite = pecaAte(dataRuptura, prazoDias)
  return limite.startsWith('atrasado') ? 'pedido atrasado, peça já' : `peça até ${limite}`
}
