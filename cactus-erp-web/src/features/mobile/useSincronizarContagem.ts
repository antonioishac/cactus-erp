import { useCallback, useEffect, useSyncExternalStore } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { lancarContagemInventario } from '@features/estoque/api'
import type { InventarioFisicoResponse } from '@features/estoque/types'
import { useAuth } from '@features/auth/useAuth'
import { vendasApi } from '@shared/api/httpClients'
import { sincronizar, useFilaContagem, type Pendente } from './filaContagem'
import { comPendencias, sincronizarOperacoes, useFilaOffline } from './filaOffline'
import type { Separacao } from './separacao'
import { concluirTarefa } from './tarefas'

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
    const operacoes = sincronizarOperacoes(
      String(usuarioId),
      empresaAtivaId,
      async (p) => {
        if (p.tipo === 'tarefa') await concluirTarefa(p.id, p.conclusao)
        else
          await vendasApi.put(`/api/v1/vendas/${p.id}/conferencia`, {
            itens: Object.entries(p.itens).map(([itemId, quantidade]) => ({ itemId: Number(itemId), quantidade })),
            concluir: p.concluir,
          })
      },
      (p) => {
        const chave = `${p.usuarioId}:${p.empresaId}`
        // a cópia do aparelho e a tela passam a refletir o que o servidor já aceitou
        const atualizar = (vendas: Separacao[]) =>
          p.tipo === 'conferencia' && p.concluir
            ? vendas.filter((v) => v.vendaId !== p.id)
            : vendas.map((v) => (v.vendaId === p.id ? comPendencias(v, p) : v))
        useFilaOffline.setState((s) => {
          if (p.tipo === 'tarefa')
            return { tarefas: { ...s.tarefas, [chave]: (s.tarefas[chave] ?? []).filter((t) => t.id !== p.id) } }
          const salvo = s.separacoes[chave]
          return salvo ? { separacoes: { ...s.separacoes, [chave]: { ...salvo, vendas: atualizar(salvo.vendas) } } } : s
        })
        if (p.tipo === 'tarefa') void queryClient.invalidateQueries({ queryKey: ['mobile', 'tarefas', p.empresaId] })
        else queryClient.setQueryData<Separacao[]>(['separacao', p.empresaId], (lista) => lista && atualizar(lista))
      },
    )
    await sincronizar(
      String(usuarioId),
      empresaAtivaId,
      (p) =>
        lancarContagemInventario(p.inventarioId, p.itemId, { quantidadeContada: p.quantidade, contadoEm: p.contadoEm }),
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
    await operacoes
  }, [usuarioId, empresaAtivaId, queryClient])

  useEffect(() => {
    if (!online) return
    void enviarAgora()
    const timer = setInterval(() => void enviarAgora(), 30_000)
    return () => clearInterval(timer)
  }, [online, enviarAgora])

  return enviarAgora
}
