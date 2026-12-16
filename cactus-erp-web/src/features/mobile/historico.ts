import { useEffect, useRef } from 'react'
import { useMutation, useQuery, useQueryClient, keepPreviousData } from '@tanstack/react-query'
import { mobileApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'
import type { Alerta } from './alertas'
import { montarSincronizacao, type AlertaHistorico, type SincronizarAlertasRequest } from './historicoModelo'

export { TIPO_ALERTA_LABEL, montarSincronizacao } from './historicoModelo'
export type { AlertaHistorico, ItemSincronizacao, SincronizarAlertasRequest } from './historicoModelo'

async function sincronizar(pedido: SincronizarAlertasRequest) {
  await mobileApi.post('/api/v1/alertas/sincronizar', pedido)
}

/**
 * Manda ao servidor o que está em alerta, para formar o histórico. Só envia quando algo mudou desde o último envio
 * e nunca atrapalha a tela: se o serviço estiver fora do ar, o próximo ciclo tenta de novo.
 */
export function useSincronizarHistorico(alertas: Alerta[], avaliados: string[], pronto: boolean, empresaId: number) {
  const ultimo = useRef<string | null>(null)
  const consultas = useQueryClient()
  useEffect(() => {
    if (!pronto || avaliados.length === 0) return
    const pedido = montarSincronizacao(alertas, avaliados)
    const assinatura = `${empresaId}|${JSON.stringify(pedido)}`
    if (assinatura === ultimo.current) return
    ultimo.current = assinatura
    sincronizar(pedido)
      .then(() => consultas.invalidateQueries({ queryKey: ['alertas-historico'] }))
      .catch(() => {
        ultimo.current = null
      })
  }, [alertas, avaliados, pronto, empresaId, consultas])
}

export function useHistoricoAlertas(empresaId: number, pagina: number, incluirResolvidos: boolean) {
  return useQuery({
    queryKey: ['alertas-historico', empresaId, pagina, incluirResolvidos],
    queryFn: async () =>
      (
        await mobileApi.get<PageResponse<AlertaHistorico>>('/api/v1/alertas', {
          params: { page: pagina, size: 10, incluirResolvidos },
        })
      ).data,
    placeholderData: keepPreviousData,
  })
}

export function useMarcarAlertaLido() {
  const consultas = useQueryClient()
  return useMutation({
    mutationFn: async (id: number) => (await mobileApi.patch<AlertaHistorico>(`/api/v1/alertas/${id}/leitura`)).data,
    onSuccess: () => consultas.invalidateQueries({ queryKey: ['alertas-historico'] }),
  })
}
