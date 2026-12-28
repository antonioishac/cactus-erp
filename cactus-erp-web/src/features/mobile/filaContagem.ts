import { create } from 'zustand'
import { persist } from 'zustand/middleware'
import type { InventarioFisicoResponse } from '@features/estoque/types'
import type { ProdutoIdentificacao } from '@features/produtos/api'

/**
 * Contagem sem rede (MOB-03). A fila guarda a quantidade TOTAL contada por linha do inventário (não o incremento):
 * reenviar repete o mesmo valor, então não duplica lançamento. A última leitura da linha substitui a anterior.
 */
export interface Pendente {
  usuarioId: string
  empresaId: number
  inventarioId: number
  itemId: number
  quantidade: number
  /** Preenchido quando o servidor recusa (inventário finalizado etc.); não é reenviado sozinho. */
  erro?: string
}

export interface CodigoSalvo {
  produtoId: number
  fator: number
  nome: string
}

/** Cópia do último inventário aberto, para continuar contando sem rede. */
export interface InventarioSalvo {
  inventario: InventarioFisicoResponse
  codigos: Record<string, CodigoSalvo>
}

interface Estado {
  fila: Record<string, Pendente>
  salvos: Record<string, InventarioSalvo>
}

export const useFilaContagem = create<Estado>()(
  persist((): Estado => ({ fila: {}, salvos: {} }), { name: 'cactus.contagem' }),
)

export const chavePendente = (p: Pick<Pendente, 'usuarioId' | 'inventarioId' | 'itemId'>) =>
  `${p.usuarioId}:${p.inventarioId}:${p.itemId}`

export function enfileirar(p: Pendente) {
  useFilaContagem.setState((s) => ({ fila: { ...s.fila, [chavePendente(p)]: p } }))
}

export function descartar(chave: string) {
  useFilaContagem.setState((s) => {
    const fila = { ...s.fila }
    delete fila[chave]
    return { fila }
  })
}

const RECUSA = [400, 404, 409, 422]
let enviando = false

/** Envia um por vez, só o que é do usuário e da empresa ativos. Falha de rede/sessão/servidor mantém na fila. */
export async function sincronizar(
  usuarioId: string,
  empresaId: number,
  enviar: (p: Pendente) => Promise<void>,
  aoEnviar: (p: Pendente) => void = () => {},
) {
  if (enviando) return
  enviando = true
  try {
    for (;;) {
      const proximo = Object.values(useFilaContagem.getState().fila).find(
        (p) => p.usuarioId === usuarioId && p.empresaId === empresaId && !p.erro,
      )
      if (!proximo) return
      const chave = chavePendente(proximo)
      try {
        await enviar(proximo)
      } catch (erro) {
        const { status, message } = erro as { status?: number; message?: string }
        if (!status || !RECUSA.includes(status)) return
        // se a linha foi recontada durante o envio, o valor novo ainda será tentado
        if (useFilaContagem.getState().fila[chave] === proximo)
          enfileirar({ ...proximo, erro: message ?? 'Recusado pelo servidor.' })
        continue
      }
      aoEnviar(proximo)
      if (useFilaContagem.getState().fila[chave] === proximo) descartar(chave)
    }
  } finally {
    enviando = false
  }
}

export function codigosDoProduto(produto: ProdutoIdentificacao): Record<string, CodigoSalvo> {
  const salvo = (fator: number): CodigoSalvo => ({
    produtoId: produto.id,
    fator,
    nome: `${produto.codigoInterno} — ${produto.nome}`,
  })
  const codigos: Record<string, CodigoSalvo> = {}
  if (produto.codigoInterno) codigos[produto.codigoInterno] = salvo(1)
  if (produto.gtin) codigos[produto.gtin] = salvo(1)
  for (const c of produto.codigosBarras ?? []) codigos[c.codigo] = salvo(c.fator ?? 1)
  return codigos
}
