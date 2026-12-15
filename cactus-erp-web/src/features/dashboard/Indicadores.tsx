import dayjs from 'dayjs'
import { useQuery } from '@tanstack/react-query'
import { AccountBookOutlined, BarChartOutlined, DatabaseOutlined, DollarOutlined, TeamOutlined } from '@ant-design/icons'
import { useFaturamento } from '@features/bi/queries'
import { listarClientes } from '@features/clientes/api'
import { useSugestaoReposicao } from '@features/estoque/insights'
import { useTitulosEmAberto } from '@features/financeiro/queries'
import type { TipoTituloRelatorio } from '@features/financeiro/types'
import { moeda } from '@shared/format/moeda'
import KpiCard from './KpiCard'

export function FaturamentoDoMes({ empresaId }: { empresaId: number }) {
  const hoje = dayjs()
  const { data, isLoading, isError } = useFaturamento({
    dataInicio: hoje.startOf('month').format('YYYY-MM-DD'),
    dataFim: hoje.format('YYYY-MM-DD'),
    empresaId,
  })
  return (
    <KpiCard
      titulo="Faturamento do mês"
      valor={data && moeda(data.valorLiquido)}
      detalhe={data && `${data.quantidadeVendas} venda(s), pela última carga do BI`}
      icone={<BarChartOutlined />}
      cor="#1A8754"
      rota="/bi/faturamento"
      carregando={isLoading}
      falhou={isError}
    />
  )
}

export function ClientesAtivos() {
  const { data, isLoading, isError } = useQuery({
    queryKey: ['inicio-clientes-ativos'],
    queryFn: () => listarClientes({ situacao: 'ATIVO' }, 0, 1),
  })
  return (
    <KpiCard
      titulo="Clientes ativos"
      valor={data?.totalRegistros}
      icone={<TeamOutlined />}
      rota="/cadastro-base/clientes"
      carregando={isLoading}
      falhou={isError}
    />
  )
}

export function ProdutosAcabando({ empresaId }: { empresaId: number }) {
  const { data, isLoading, error } = useSugestaoReposicao(empresaId)
  return (
    <KpiCard
      titulo="Produtos acabando"
      valor={data?.filter((r) => r.urgencia === 'REPOR_AGORA').length}
      detalhe="Precisam de compra agora"
      icone={<DatabaseOutlined />}
      cor="#2FA36B"
      rota="/estoque/reposicao"
      carregando={isLoading}
      falhou={!!error}
    />
  )
}

export function Vencidos({ empresaId, tipo }: { empresaId: number; tipo: TipoTituloRelatorio }) {
  const ontem = dayjs().subtract(1, 'day').format('YYYY-MM-DD')
  const { data, isLoading, isError } = useTitulosEmAberto({ tipo, empresaId, dataFim: ontem })
  const receber = tipo === 'RECEBER'
  return (
    <KpiCard
      titulo={receber ? 'A receber vencido' : 'A pagar vencido'}
      valor={data && moeda(data.reduce((soma, t) => soma + t.valorSaldo, 0))}
      detalhe={data && `${data.length} título(s) em atraso`}
      icone={receber ? <DollarOutlined /> : <AccountBookOutlined />}
      cor={receber ? '#fa8c16' : '#f5222d'}
      rota="/financeiro/titulos-em-aberto"
      carregando={isLoading}
      falhou={isError}
    />
  )
}
