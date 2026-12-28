import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Alert, Card, Checkbox, Flex, Select, Statistic, Table } from 'antd'
import dayjs from 'dayjs'
import { moeda } from '@shared/format/moeda'
import { buscarProjecaoCaixa } from './api'
import type { ProjecaoCaixaDia } from './types'

const data = (v: string) => dayjs(v).format('DD/MM/YYYY')

/** Saldo atual das contas mais os títulos em aberto, dia a dia, com alerta de caixa negativo. */
export default function ProjecaoCaixaCard({ empresaId }: { empresaId: number | undefined }) {
  const [dias, setDias] = useState(90)
  const [incluirVencidos, setIncluirVencidos] = useState(false)
  const { data: projecao, isLoading } = useQuery({
    queryKey: ['financeiro-fluxo-caixa', 'projecao', empresaId, dias, incluirVencidos],
    queryFn: () => buscarProjecaoCaixa(empresaId as number, dias, incluirVencidos),
    enabled: empresaId !== undefined,
  })

  return (
    <Card title="Projeção a partir do saldo atual">
      <Flex vertical gap={16}>
        <Flex gap={16} align="center" wrap="wrap">
          <Select
            value={dias}
            onChange={setDias}
            style={{ width: 160 }}
            options={[30, 60, 90, 180, 365].map((n) => ({ value: n, label: `Próximos ${n} dias` }))}
          />
          <Checkbox checked={incluirVencidos} onChange={(e) => setIncluirVencidos(e.target.checked)}>
            Contar vencidos a receber como entrada hoje
          </Checkbox>
        </Flex>

        {projecao?.primeiraDataNegativa && (
          <Alert
            type="error"
            showIcon
            title={`Caixa fica negativo em ${data(projecao.primeiraDataNegativa)}; menor saldo ${moeda(projecao.menorSaldo)} em ${data(projecao.dataMenorSaldo)}`}
          />
        )}

        <Flex gap={32} wrap="wrap">
          <Statistic title="Saldo atual" value={moeda(projecao?.saldoAtual ?? 0)} />
          <Statistic title="Saldo ao fim do período" value={moeda(projecao?.saldoFinal ?? 0)} />
          <Statistic title="Vencido a receber" value={moeda(projecao?.vencidoAReceber ?? 0)} />
          <Statistic title="Vencido a pagar" value={moeda(projecao?.vencidoAPagar ?? 0)} />
        </Flex>

        <Table<ProjecaoCaixaDia>
          rowKey="data"
          size="small"
          loading={isLoading}
          dataSource={projecao?.dias ?? []}
          columns={[
            { title: 'Data', dataIndex: 'data', render: data },
            { title: 'Entradas', dataIndex: 'entradas', align: 'right', render: moeda },
            { title: 'Saídas', dataIndex: 'saidas', align: 'right', render: moeda },
            { title: 'Saldo projetado', dataIndex: 'saldo', align: 'right', render: (v: number) => <strong>{moeda(v)}</strong> },
          ]}
        />
      </Flex>
    </Card>
  )
}
