import { useCallback, useEffect, useSyncExternalStore } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { lancarContagemInventario } from '@features/estoque/api'
import type { InventarioFisicoResponse } from '@features/estoque/types'
import { useAuth } from '@features/auth/useAuth'
import { sincronizar, useFilaContagem, type Pendente } from './filaContagem'

const assinar = (avisar: () => void) => {
  window.addEventListener('online', avisar)
  window.addEventListener('offline', avisar)
  return () => {
    window.removeEventListener('online', avisar)
    window.removeEventListener('offline', avisar)
  }
}

export const useOnline = () => useSyncExternalStore(assinar, () => navigator.onLine)

/** Envia a fila ao abrir, ao reconectar e a cada 30 s (o aparelho pode dizer "online" sem chegar no servidor). */
export function useSincronizarContagem() {
  const { usuarioId, empresaAtivaId } = useAuth()
  const queryClient = useQueryClient()
  const online = useOnline()

  const enviarAgora = useCallback(async () => {
    if (!usuarioId || !empresaAtivaId || !navigator.onLine) return
    const aplicar = (inventario: InventarioFisicoResponse, p: Pendente) => ({
      ...inventario,
      itens: inventario.itens.map((i) =>
        i.id === p.itemId ? { ...i, quantidadeContada: p.quantidade } : i,
      ),
    })
    await sincronizar(
      String(usuarioId),
      empresaAtivaId,
      (p) =>
        lancarContagemInventario(p.inventarioId, p.itemId, { quantidadeContada: p.quantidade }),
      (p) => {
        queryClient.setQueryData<InventarioFisicoResponse>(
          ['inventarios', p.inventarioId],
          (v) => v && aplicar(v, p),
        )
        const chave = `${p.usuarioId}:${p.empresaId}`
        useFilaContagem.setState((s) => {
          const salvo = s.salvos[chave]
          if (salvo?.inventario.id !== p.inventarioId) return s
          return {
            salvos: {
              ...s.salvos,
              [chave]: { ...salvo, inventario: aplicar(salvo.inventario, p) },
            },
          }
        })
      },
    )
  }, [usuarioId, empresaAtivaId, queryClient])

  useEffect(() => {
    if (!online) return
    void enviarAgora()
    const timer = setInterval(() => void enviarAgora(), 30_000)
    return () => clearInterval(timer)
  }, [online, enviarAgora])

  return enviarAgora
}
