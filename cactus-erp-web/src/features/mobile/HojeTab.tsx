import { Alert, Card, Flex, Skeleton, Statistic, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { useFaturamento } from '@features/bi/queries'
import PainelMetaCard from '@features/bi/PainelMetaCard'
import { reais, totalDoDia, variacao } from './resumo'

const { Text } = Typography

function Comparacao({ rotulo, atual, anterior }: { rotulo: string; atual: number; anterior: number }) {
  const v = variacao(atual, anterior)
  return (
    <Text type={v === null ? 'secondary' : v >= 0 ? 'success' : 'danger'}>
      {v === null ? '—' : `${v >= 0 ? '▲ +' : '▼ '}${v.toFixed(1).replace('.', ',')}%`} {rotulo} ({reais(anterior)})
    </Text>
  )
}

export default function HojeTab() {
  const { empresaAtivaId } = useAuth()
  const hoje = dayjs()
  const dia = (atras: number) => hoje.subtract(atras, 'day').format('YYYY-MM-DD')
  const { data, isLoading, error } = useFaturamento(
    empresaAtivaId ? { dataInicio: dia(7), dataFim: dia(0), empresaId: empresaAtivaId } : undefined,
  )

  if (error) return <Alert type="error" showIcon title="Não foi possível carregar o faturamento." />
  if (isLoading || !data) return <Skeleton active paragraph={{ rows: 6 }} />

  const atual = totalDoDia(data.dias, dia(0))
  return (
    <Flex vertical gap={12}>
      <Card>
        <Statistic title="Faturamento de hoje" value={reais(atual.liquido)} />
        <Flex vertical>
          <Comparacao rotulo="vs. ontem" atual={atual.liquido} anterior={totalDoDia(data.dias, dia(1)).liquido} />
          <Comparacao rotulo="vs. semana passada" atual={atual.liquido} anterior={totalDoDia(data.dias, dia(7)).liquido} />
        </Flex>
      </Card>
      <PainelMetaCard somenteLeitura />
      <Flex gap={12}>
        <Card style={{ flex: 1 }}>
          <Statistic title="Vendas hoje" value={atual.vendas} />
        </Card>
        <Card style={{ flex: 1 }}>
          <Statistic title="Ticket médio" value={reais(atual.ticketMedio)} />
        </Card>
      </Flex>
      <Card>
        <Statistic title="Últimos 8 dias" value={reais(data.valorLiquido)} />
        <Text type="secondary">{data.quantidadeVendas} venda(s)</Text>
      </Card>
      <Text type="secondary">Os números vêm do BI e refletem a última carga de indicadores.</Text>
    </Flex>
  )
}
