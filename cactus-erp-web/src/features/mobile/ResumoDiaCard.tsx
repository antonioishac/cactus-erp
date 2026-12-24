import { useQuery } from '@tanstack/react-query'
import { Card, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useFaturamento } from '@features/bi/queries'
import { useSugestaoReposicao } from '@features/estoque/insights'
import { estoqueApi } from '@shared/api/httpClients'
import { lerLimiares } from './limiares'
import Linha from './Linha'
import { reais } from './resumo'

const { Text } = Typography

/** Resumo do dono: cada bloco só aparece se houver permissão e dado. Validade fica de fora (não há saldo por lote). */
export default function ResumoDiaCard() {
  const { empresaAtivaId, authorities } = useAuth()
  const veBi = hasAuthority(authorities, 'BI_CONSULTAR')
  const veEstoque = hasAuthority(authorities, 'ESTOQUE_CONSULTAR')
  const ontem = dayjs().subtract(1, 'day').format('YYYY-MM-DD')

  const faturamento = useFaturamento(
    veBi && empresaAtivaId ? { dataInicio: ontem, dataFim: ontem, empresaId: empresaAtivaId } : undefined,
  )
  const reposicao = useSugestaoReposicao(veEstoque ? (empresaAtivaId ?? undefined) : undefined, lerLimiares().prazoFornecedor)
  const negativos = useQuery({
    queryKey: ['alertas-estoque-negativo', empresaAtivaId],
    queryFn: async () =>
      (await estoqueApi.get<unknown[]>('/api/v1/insights/estoque-negativo', { params: { empresaId: empresaAtivaId } })).data,
    enabled: veEstoque && !!empresaAtivaId,
  })

  // placeholderData do BI pode trazer a empresa anterior; só vale o dado do filtro atual.
  const vendas = faturamento.isPlaceholderData ? undefined : faturamento.data
  const rupturas = reposicao.data?.filter((s) => s.diasCobertura <= 0).length
  const divergencias = negativos.data?.length
  const temVendas = !!vendas && vendas.quantidadeVendas > 0

  if (!temVendas && rupturas === undefined && divergencias === undefined) return null
  return (
    <Card size="small" title="Resumo do dia">
      {temVendas && (
        <Linha titulo="Vendas de ontem" detalhe={`${vendas.quantidadeVendas} venda(s)`} valor={reais(vendas.valorLiquido)} />
      )}
      {rupturas !== undefined && (
        <Linha titulo="Rupturas" detalhe="produtos sem cobertura" valor={String(rupturas)} alerta={rupturas > 0} />
      )}
      {divergencias !== undefined && (
        <Linha titulo="Divergências" detalhe="saldos negativos" valor={String(divergencias)} alerta={divergencias > 0} />
      )}
      {veBi && vendas && !temVendas && <Text type="secondary">Sem vendas de ontem na carga do BI.</Text>}
    </Card>
  )
}
