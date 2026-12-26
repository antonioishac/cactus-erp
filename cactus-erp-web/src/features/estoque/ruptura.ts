import { useQuery } from '@tanstack/react-query'
import dayjs from 'dayjs'
import { estoqueApi } from '@shared/api/httpClients'

export interface PrevisaoRuptura {
  produtoId: number
  diasAteRuptura: number | null
  dataRuptura: string | null
  confianca: 'ALTA' | 'MEDIA' | 'BAIXA' | 'INSUFICIENTE'
}

export function useRuptura(empresaId: number | undefined) {
  return useQuery({
    queryKey: ['estoque-insights-ruptura', empresaId],
    queryFn: async () =>
      (await estoqueApi.get<PrevisaoRuptura[]>('/api/v1/insights/ruptura', { params: { empresaId } })).data,
    enabled: empresaId !== undefined,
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
