import { useMemo } from 'react'
import { useQueries } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useSugestaoReposicao } from '@features/estoque/insights'
import { buscarProduto } from '@features/produtos/api'
import { ordenarPorLucroPerdido } from './estoqueBaixo'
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
  // sem CUSTO_CONSULTAR a API devolve o custo nulo e a ordem fica pela venda
  const chavePrecos = JSON.stringify(ids.map((id, i) => [id, produtos[i]?.data?.valorVenda, produtos[i]?.data?.valorCusto]))
  const [precos, custos] = useMemo(() => {
    const linhas = JSON.parse(chavePrecos) as [number, number | null, number | null][]
    return [new Map(linhas.map((l) => [l[0], l[1] ?? undefined])), new Map(linhas.map((l) => [l[0], l[2] ?? undefined]))]
  }, [chavePrecos])
  return {
    itens: reposicao.data && ordenarPorLucroPerdido(reposicao.data, precos, custos),
    isLoading: reposicao.isLoading,
    error: reposicao.error,
    atualizadoEm: reposicao.dataUpdatedAt,
  }
}
