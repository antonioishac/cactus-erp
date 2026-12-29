import { create } from 'zustand'
import { persist } from 'zustand/middleware'
import { sincronizarFila, type CodigoSalvo, type Fila, type ItemDeFila } from './filaContagem'
import type { Separacao } from './separacao'
import type { Conclusao, Tarefa } from './tarefas'

/**
 * Tarefas e conferência sem rede (MOB-03). Cada tarefa/venda tem uma única entrada e a conferência guarda o TOTAL
 * conferido por item; o servidor aceita o reenvio idêntico, então nada é lançado em dobro.
 */
export type Operacao = ItemDeFila &
  (
    | { tipo: 'tarefa'; id: number; conclusao: Conclusao }
    | { tipo: 'conferencia'; id: number; itens: Record<number, number>; concluir: boolean }
  )

interface Estado {
  fila: Record<string, Operacao>
  /** Cópia das listas abertas por último, por usuário e empresa. */
  tarefas: Record<string, Tarefa[]>
  separacoes: Record<string, { vendas: Separacao[]; codigos: Record<string, CodigoSalvo> }>
}

export const useFilaOffline = create<Estado>()(
  persist((): Estado => ({ fila: {}, tarefas: {}, separacoes: {} }), { name: 'cactus.offline' }),
)

export const chaveOperacao = (p: Pick<Operacao, 'usuarioId' | 'tipo' | 'id'>) => `${p.usuarioId}:${p.tipo}:${p.id}`

export function descartarOperacao(chave: string) {
  useFilaOffline.setState((s) => {
    const fila = { ...s.fila }
    delete fila[chave]
    return { fila }
  })
}

const gravar = (chave: string, p: Operacao) => useFilaOffline.setState((s) => ({ fila: { ...s.fila, [chave]: p } }))

/** Se o armazenamento do aparelho encher (fotos), desfaz e avisa em vez de fingir que guardou. */
export function enfileirarTarefa(usuarioId: string, empresaId: number, id: number, conclusao: Conclusao) {
  const p: Operacao = { usuarioId, empresaId, tipo: 'tarefa', id, conclusao }
  try {
    gravar(chaveOperacao(p), p)
  } catch {
    descartarOperacao(chaveOperacao(p))
    throw new Error('Sem espaço no aparelho. Tire a foto depois ou conclua quando houver rede.')
  }
}

export function enfileirarConferencia(
  usuarioId: string,
  empresaId: number,
  id: number,
  itens: { itemId: number; quantidade: number }[],
  concluir: boolean,
) {
  const chave = chaveOperacao({ usuarioId, tipo: 'conferencia', id })
  const anterior = useFilaOffline.getState().fila[chave]
  const base = anterior?.tipo === 'conferencia' ? anterior : undefined
  gravar(chave, {
    usuarioId,
    empresaId,
    tipo: 'conferencia',
    id,
    itens: { ...base?.itens, ...Object.fromEntries(itens.map((i) => [i.itemId, i.quantidade])) },
    concluir,
  })
}

/** Lista com as quantidades ainda não enviadas por cima. */
export function comPendencias(venda: Separacao, p: Operacao | undefined): Separacao {
  if (p?.tipo !== 'conferencia') return venda
  return {
    ...venda,
    itens: venda.itens.map((i) => ({ ...i, quantidadeConferida: p.itens[i.itemId] ?? i.quantidadeConferida })),
  }
}

const filaDeOperacoes: Fila<Operacao> = {
  ler: () => useFilaOffline.getState().fila,
  gravar,
  descartar: descartarOperacao,
}

export const sincronizarOperacoes = (
  usuarioId: string,
  empresaId: number,
  enviar: (p: Operacao) => Promise<void>,
  aoEnviar?: (p: Operacao) => void,
) => sincronizarFila(filaDeOperacoes, usuarioId, empresaId, enviar, aoEnviar)
