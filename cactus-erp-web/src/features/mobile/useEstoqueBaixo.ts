import { useMemo } from 'react'
import { useQueries } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useSugestaoReposicao } from '@features/estoque/insights'
import { buscarProduto } from '@features/produtos/api'
import { ordenarPorVendaPerdida } from './estoqueBaixo'
import { lerLimiares } from './limiares'

/** Uma consulta por produto: só os de maior saída recebem preço. */
const MAXIMO_COM_PRECO = 60

export function useEstoqueBaixo() {
  const { empresaAtivaId, authorities } = useAuth()
  const podeVerPreco = hasAuthority(authorities, 'CADASTRO_PRODUTO_CONSULTAR')
  const reposicao = useSugestaoReposicao(empresaAtivaId ?? undefined, lerLimiares().prazoFornecedor)
  const ids = podeVerPreco
    ? [...(reposicao.data ?? [])].sort((a, b) => b.consumoDiario - a.consumoDiario).slice(0, MAXIMO_COM_PRECO).map((s) => s.produtoId)
    : []
  const produtos = useQueries({
    queries: ids.map((id) => ({ queryKey: ['mobile-produto', id], queryFn: () => buscarProduto(id), staleTime: 5 * 60_000 })),
  })
  const chavePrecos = JSON.stringify(ids.map((id, i) => [id, produtos[i]?.data?.valorVenda]))
  const precos = useMemo(() => new Map(JSON.parse(chavePrecos) as [number, number | undefined][]), [chavePrecos])
  return {
    itens: reposicao.data && ordenarPorVendaPerdida(reposicao.data, precos),
    isLoading: reposicao.isLoading,
    error: reposicao.error,
    atualizadoEm: reposicao.dataUpdatedAt,
  }
}
