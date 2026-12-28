import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { App, Button, Card, Flex, Input, Select, Table, Typography, theme } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { moeda } from '@shared/format/moeda'
import { buscarDre, exportarDre, listarTodosCentrosCusto } from './api'
import type { DreLinha } from './types'

const { Title, Text } = Typography

/** DRE gerencial: receitas e despesas lançadas na contabilidade, contra o período anterior. */
export default function DrePage() {
  const { token } = theme.useToken()
  const { empresaAtivaId } = useAuth()
  const [dataInicio, setDataInicio] = useState(dayjs().startOf('month').format('YYYY-MM-DD'))
  const [dataFim, setDataFim] = useState(dayjs().endOf('month').format('YYYY-MM-DD'))

  const [centroCustoId, setCentroCustoId] = useState<number | undefined>(undefined)
  const { message } = App.useApp()
  const centros = useQuery({
    queryKey: ['centros-custo-todos', empresaAtivaId],
    queryFn: () => listarTodosCentrosCusto(empresaAtivaId as number),
    enabled: !!empresaAtivaId,
  })
  const exportar = (formato: 'pdf' | 'xlsx') =>
    exportarDre(formato, { empresaId: empresaAtivaId as number, dataInicio, dataFim, centroCustoId }).catch(() =>
      message.error('Falha ao exportar a DRE.'),
    )

  const { data, isLoading } = useQuery({
    queryKey: ['dre', empresaAtivaId, dataInicio, dataFim, centroCustoId],
    queryFn: () => buscarDre(empresaAtivaId as number, dataInicio, dataFim, centroCustoId),
    enabled: !!empresaAtivaId && !!dataInicio && !!dataFim,
  })

  const tabela = (titulo: string, linhas: DreLinha[], total: number, anterior: number) => (
    <Table<DreLinha>
      rowKey="contaId"
      size="small"
      loading={isLoading}
      dataSource={linhas}
      pagination={false}
      locale={{ emptyText: 'Sem lançamentos no período' }}
      columns={[
        { title: titulo, render: (_, l) => `${l.codigo} - ${l.nome}` },
        { title: 'Grupo', dataIndex: 'grupo' },
        { title: 'Período', dataIndex: 'valor', align: 'right', width: 160, render: moeda },
        { title: 'Período anterior', dataIndex: 'valorAnterior', align: 'right', width: 160, render: moeda },
      ]}
      summary={() => (
        <Table.Summary.Row>
          <Table.Summary.Cell index={0} colSpan={2}>
            <Text strong>Total de {titulo.toLowerCase()}</Text>
          </Table.Summary.Cell>
          <Table.Summary.Cell index={2} align="right">
            <Text strong>{moeda(total)}</Text>
          </Table.Summary.Cell>
          <Table.Summary.Cell index={3} align="right">
            <Text strong>{moeda(anterior)}</Text>
          </Table.Summary.Cell>
        </Table.Summary.Row>
      )}
    />
  )

  const resultado = data?.resultado ?? 0
  const margem = data && data.totalReceitas > 0 ? (resultado / data.totalReceitas) * 100 : null

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        DRE Gerencial
      </Title>

      <Card>
        <Flex gap={12} align="center" wrap="wrap" style={{ marginBottom: 16 }}>
          <Input type="date" value={dataInicio} onChange={(e) => setDataInicio(e.target.value)} style={{ width: 160 }} />
          <span>até</span>
          <Input type="date" value={dataFim} onChange={(e) => setDataFim(e.target.value)} style={{ width: 160 }} />
          <Select
            allowClear
            placeholder="Todos os centros de custo"
            value={centroCustoId}
            onChange={setCentroCustoId}
            options={centros.data?.map((c) => ({ value: c.id, label: `${c.codigo} - ${c.nome}` }))}
            style={{ minWidth: 240 }}
          />
          <Button onClick={() => exportar('pdf')}>PDF</Button>
          <Button onClick={() => exportar('xlsx')}>Excel</Button>
          {data && (
            <Text type="secondary">
              Comparado com {dayjs(data.inicioAnterior).format('DD/MM/YYYY')} a {dayjs(data.fimAnterior).format('DD/MM/YYYY')}
            </Text>
          )}
        </Flex>

        <Flex vertical gap={16}>
          {tabela('Receitas', data?.receitas ?? [], data?.totalReceitas ?? 0, data?.totalReceitasAnterior ?? 0)}
          {tabela('Despesas', data?.despesas ?? [], data?.totalDespesas ?? 0, data?.totalDespesasAnterior ?? 0)}
          <Title level={4} style={{ margin: 0, color: resultado >= 0 ? token.colorSuccess : token.colorError }}>
            Resultado: {moeda(resultado)}
            {margem !== null && ` (margem ${margem.toFixed(1)}%)`}
          </Title>
          <Text type="secondary">Resultado do período anterior: {moeda(data?.resultadoAnterior ?? 0)}</Text>
        </Flex>
      </Card>
    </Flex>
  )
}
