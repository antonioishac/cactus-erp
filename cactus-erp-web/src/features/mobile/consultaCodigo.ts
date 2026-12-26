import type { ProdutoResponse, ProdutosFiltro } from '@features/produtos/types'

export interface LeituraProduto {
  produto: ProdutoResponse
  /** Unidades de estoque que o código lido representa (embalagem). */
  fator: number
}

type Listar = (filtro: ProdutosFiltro) => Promise<ProdutoResponse[]>

/** Procura pelo código de barras (unidade ou embalagem) e, se não achar, pelo código interno. */
export async function buscarPorCodigo(codigo: string, listar: Listar): Promise<LeituraProduto | null> {
  const lido = codigo.trim()
  if (!lido) return null
  const produto = (await listar({ gtin: lido }))[0] ?? (await listar({ codigoInterno: lido }))[0]
  if (!produto) return null
  return { produto, fator: produto.codigosBarras?.find((c) => c.codigo === lido)?.fator ?? 1 }
}
