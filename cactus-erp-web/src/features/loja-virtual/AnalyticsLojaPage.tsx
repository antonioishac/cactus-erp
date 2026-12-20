import { useState } from 'react'
import { App, Alert, Button, Dropdown, Card, Col, DatePicker, Empty, Flex, Progress, Row, Statistic, Table, Typography } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { DownloadOutlined } from '@ant-design/icons'
import SeletorLoja from './SeletorLoja'
import { exportarPedidosLojaPeriodo } from './api'
import { useAnalyticsLoja, useTodasLojas } from './queries'
import type { AnalyticsLojaResponse } from './types'

const { Title, Text } = Typography

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })

export default function AnalyticsLojaPage() {
  const { message } = App.useApp()
  const [exportando, setExportando] = useState(false)
  const [escolhida, setEscolhida] = useState<number | undefined>(undefined)
  const [periodo, setPeriodo] = useState<[Dayjs, Dayjs]>([dayjs().subtract(29, 'day'), dayjs()])
  const { data: lojas } = useTodasLojas()
  // Lojista só tem a própria loja: já entra selecionada.
  const lojaId = escolhida ?? ((lojas?.length === 1 ? lojas[0]?.id : undefined))
  const { data, isFetching, error } = useAnalyticsLoja(
    lojaId,
    periodo[0].format('YYYY-MM-DD'),
    periodo[1].format('YYYY-MM-DD'),
  )
  async function exportar(formato: 'pdf' | 'xlsx') {
    setExportando(true)
    try {
      await exportarPedidosLojaPeriodo(periodo[0].format('YYYY-MM-DD'), periodo[1].format('YYYY-MM-DD'), lojaId, undefined, formato)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao exportar.')
    } finally {
      setExportando(false)
    }
  }
  const maiorDia = Math.max(...(data?.porDia.map((d) => d.faturamento) ?? []), 0)

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Desempenho da loja
      </Title>

      <Flex gap={12} wrap>
        <SeletorLoja value={lojaId} onChange={setEscolhida} />
        <DatePicker.RangePicker
          allowClear={false}
          format="DD/MM/YYYY"
          value={periodo}
          onChange={(v) => v?.[0] && v[1] && setPeriodo([v[0], v[1]])}
        />
        <Dropdown
          disabled={lojaId === undefined}
          menu={{ items: [{ key: 'pdf', label: 'PDF' }, { key: 'xlsx', label: 'Excel (XLSX)' }], onClick: ({ key }) => exportar(key as 'pdf' | 'xlsx') }}
        >
          <Button icon={<DownloadOutlined />} loading={exportando} disabled={lojaId === undefined}>
            Exportar pedidos
          </Button>
        </Dropdown>
      </Flex>

      {error && <Alert type="error" title={error instanceof Error ? error.message : 'Falha ao carregar.'} />}

      {!data || lojaId === undefined ? (
        <Card loading={isFetching}>
          <Empty description="Selecione uma loja" />
        </Card>
      ) : (
        <>
          <Row gutter={[16, 16]}>
            {[
              { titulo: 'Faturamento', valor: moeda(data.faturamento) },
              { titulo: 'Pedidos pagos', valor: data.pedidosPagos },
              { titulo: 'Ticket médio', valor: moeda(data.ticketMedio) },
              { titulo: 'Conversão de carrinho', valor: `${data.conversao.toLocaleString('pt-BR')}%` },
              { titulo: 'Cancelados', valor: data.pedidosCancelados },
              { titulo: 'Devolvidos', valor: data.pedidosDevolvidos },
            ].map((c) => (
              <Col key={c.titulo} xs={12} md={8} xl={4}>
                <Card>
                  <Statistic title={c.titulo} value={c.valor} loading={isFetching} />
                </Card>
              </Col>
            ))}
          </Row>
          <Text type="secondary">
            {data.carrinhosFinalizados} de {data.carrinhos} carrinhos com itens viraram pedido.
          </Text>

          <Card title="Vendas por dia">
            {data.porDia.length === 0 && <Empty description="Sem vendas no período" />}
            {data.porDia.map((d) => (
              <Flex key={d.dia} gap={12} align="center">
                <Text style={{ width: 90 }}>{dayjs(d.dia).format('DD/MM')}</Text>
                <Progress percent={maiorDia ? (d.faturamento / maiorDia) * 100 : 0} showInfo={false} style={{ flex: 1 }} />
                <Text style={{ width: 170, textAlign: 'right' }}>
                  {moeda(d.faturamento)} · {d.pedidos} ped.
                </Text>
              </Flex>
            ))}
          </Card>

          <Card title="Mais vendidos">
            <Table<AnalyticsLojaResponse['maisVendidos'][number]>
              rowKey="sku"
              pagination={false}
              dataSource={data.maisVendidos}
              locale={{ emptyText: 'Sem vendas no período' }}
              scroll={{ x: 600 }}
              columns={[
                { title: 'Produto', dataIndex: 'nome' },
                { title: 'SKU', dataIndex: 'sku' },
                { title: 'Quantidade', dataIndex: 'quantidade', render: (v: number) => v.toLocaleString('pt-BR') },
                { title: 'Valor', dataIndex: 'valor', render: (v: number) => moeda(v) },
              ]}
            />
          </Card>
        </>
      )}
    </Flex>
  )
}
