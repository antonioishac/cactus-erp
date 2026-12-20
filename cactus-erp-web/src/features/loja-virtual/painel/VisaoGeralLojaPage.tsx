import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Alert, Card, Col, DatePicker, Empty, Flex, Row, Skeleton, Table, Tag, Tooltip, Typography } from 'antd'
import { ArrowDownOutlined, ArrowUpOutlined } from '@ant-design/icons'
import dayjs, { type Dayjs } from 'dayjs'
import { moeda } from '@shared/format/moeda'
import SeletorLoja from '../SeletorLoja'
import { useAnalyticsLoja, useTodasLojas } from '../queries'
import { usePainel } from './painelApi'

const { Title, Text } = Typography

function Variacao({ atual, anterior }: { atual: number; anterior: number }) {
  if (!anterior) return <Text type="secondary">sem período anterior para comparar</Text>
  const pct = ((atual - anterior) / anterior) * 100
  const sobe = pct >= 0
  return (
    <Text style={{ color: sobe ? '#1A8754' : '#cf1322' }}>
      {sobe ? <ArrowUpOutlined /> : <ArrowDownOutlined />} {Math.abs(pct).toLocaleString('pt-BR', { maximumFractionDigits: 1 })}% vs. período anterior
    </Text>
  )
}

function Indicador({ titulo, valor, rodape, carregando }: { titulo: string; valor: string; rodape?: React.ReactNode; carregando: boolean }) {
  return (
    <Card styles={{ body: { padding: 16 } }} style={{ height: '100%' }}>
      <Text type="secondary">{titulo}</Text>
      {carregando ? (
        <Skeleton.Input active size="small" style={{ display: 'block', marginTop: 8 }} />
      ) : (
        <div style={{ fontSize: 26, fontWeight: 700, lineHeight: 1.3 }}>{valor}</div>
      )}
      <div style={{ minHeight: 22 }}>{rodape}</div>
    </Card>
  )
}

/** Gráfico de barras em SVG: faturamento por dia, com rótulo no hover (title) e eixo reduzido. */
function GraficoDias({ dias }: { dias: { dia: string; faturamento: number; pedidos: number }[] }) {
  if (dias.length === 0) return <Empty description="Sem vendas no período" />
  const maior = Math.max(...dias.map((d) => d.faturamento), 1)
  const largura = 100 / dias.length
  return (
    <div>
      <svg viewBox="0 0 100 40" preserveAspectRatio="none" style={{ width: '100%', height: 180 }} role="img" aria-label="Faturamento por dia">
        {[0.25, 0.5, 0.75].map((f) => (
          <line key={f} x1="0" x2="100" y1={40 - 38 * f} y2={40 - 38 * f} stroke="#e5e8e2" strokeWidth="0.15" vectorEffect="non-scaling-stroke" />
        ))}
        {dias.map((d, i) => {
          const altura = (d.faturamento / maior) * 38
          return (
            <rect key={d.dia} x={i * largura + largura * 0.15} y={40 - altura} width={largura * 0.7} height={Math.max(altura, 0.4)} rx="0.6" fill="#1A8754">
              <title>{`${dayjs(d.dia).format('DD/MM')}: ${moeda(d.faturamento)} · ${d.pedidos} pedido(s)`}</title>
            </rect>
          )
        })}
      </svg>
      <Flex justify="space-between">
        <Text type="secondary">{dayjs(dias[0]!.dia).format('DD/MM')}</Text>
        <Text type="secondary">pico: {moeda(maior)}</Text>
        <Text type="secondary">{dayjs(dias[dias.length - 1]!.dia).format('DD/MM')}</Text>
      </Flex>
    </div>
  )
}

export default function VisaoGeralLojaPage() {
  const navigate = useNavigate()
  const [escolhida, setEscolhida] = useState<number | undefined>(undefined)
  const [periodo, setPeriodo] = useState<[Dayjs, Dayjs]>([dayjs().subtract(29, 'day'), dayjs()])
  const { data: lojas } = useTodasLojas()
  const lojaId = escolhida ?? (lojas?.length === 1 ? lojas[0]?.id : undefined)
  const de = periodo[0].format('YYYY-MM-DD')
  const ate = periodo[1].format('YYYY-MM-DD')
  const { data, isFetching, error } = useAnalyticsLoja(lojaId, de, ate)
  const { data: painel } = usePainel(lojaId, de, ate)
  const carregando = isFetching && !data

  const filas: { titulo: string; valor: number; cor: string; ir: string; dica: string }[] = painel
    ? [
        { titulo: 'Aguardando pagamento', valor: painel.aguardandoPagamento, cor: 'gold', ir: '/loja-virtual/pedidos/quadro', dica: 'Pedidos que ainda não foram pagos' },
        { titulo: 'Pagos, a separar', valor: painel.aSeparar, cor: 'blue', ir: '/loja-virtual/pedidos/quadro', dica: 'Pagos e aguardando separação' },
        { titulo: 'Em separação', valor: painel.emSeparacao, cor: 'processing', ir: '/loja-virtual/pedidos/quadro', dica: 'Prontos para despachar' },
        { titulo: 'A caminho', valor: painel.aCaminho, cor: 'cyan', ir: '/loja-virtual/pedidos/quadro', dica: 'Enviados, ainda não entregues' },
        { titulo: 'Devoluções a analisar', valor: painel.devolucoesSolicitadas, cor: 'purple', ir: '/loja-virtual/devolucoes', dica: 'Solicitações de devolução abertas' },
        { titulo: 'Avaliações sem resposta', valor: painel.avaliacoesSemResposta, cor: 'magenta', ir: '/loja-virtual/avaliacoes', dica: 'Responda para ganhar confiança' },
      ]
    : []

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap gap={12}>
        <Title level={3} style={{ margin: 0 }}>
          Visão geral da loja
        </Title>
        <Flex gap={12} wrap>
          <SeletorLoja value={lojaId} onChange={setEscolhida} />
          <DatePicker.RangePicker
            allowClear={false}
            format="DD/MM/YYYY"
            value={periodo}
            onChange={(v) => v?.[0] && v[1] && setPeriodo([v[0], v[1]])}
            presets={[
              { label: 'Últimos 7 dias', value: [dayjs().subtract(6, 'day'), dayjs()] },
              { label: 'Últimos 30 dias', value: [dayjs().subtract(29, 'day'), dayjs()] },
              { label: 'Este mês', value: [dayjs().startOf('month'), dayjs()] },
            ]}
          />
        </Flex>
      </Flex>

      {error && <Alert type="error" title={error instanceof Error ? error.message : 'Falha ao carregar.'} />}

      {lojaId === undefined ? (
        <Card>
          <Empty description="Selecione uma loja" />
        </Card>
      ) : (
        <>
          <Row gutter={[16, 16]}>
            <Col xs={12} xl={6}>
              <Indicador
                titulo="Faturamento online"
                valor={moeda(data?.faturamento ?? 0)}
                carregando={carregando}
                rodape={data && painel && <Variacao atual={data.faturamento} anterior={painel.faturamentoAnterior} />}
              />
            </Col>
            <Col xs={12} xl={6}>
              <Indicador
                titulo="Pedidos pagos"
                valor={String(data?.pedidosPagos ?? 0)}
                carregando={carregando}
                rodape={data && painel && <Variacao atual={data.pedidosPagos} anterior={painel.pedidosAnterior} />}
              />
            </Col>
            <Col xs={12} xl={6}>
              <Indicador titulo="Ticket médio" valor={moeda(data?.ticketMedio ?? 0)} carregando={carregando} />
            </Col>
            <Col xs={12} xl={6}>
              <Indicador
                titulo="Conversão de carrinho"
                valor={`${(data?.conversao ?? 0).toLocaleString('pt-BR')}%`}
                carregando={carregando}
                rodape={data && <Text type="secondary">{data.carrinhosFinalizados} de {data.carrinhos} carrinhos viraram pedido</Text>}
              />
            </Col>
          </Row>

          <Card title="O que precisa de você agora">
            <div style={{ display: 'grid', gap: 12, gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))' }}>
              {filas.map((f) => (
                <Tooltip key={f.titulo} title={f.dica}>
                  <Card
                    hoverable
                    size="small"
                    onClick={() => navigate(f.ir)}
                    style={{ borderColor: f.valor > 0 ? undefined : '#e5e8e2' }}
                  >
                    <Text type="secondary">{f.titulo}</Text>
                    <div style={{ fontSize: 24, fontWeight: 700, color: f.valor > 0 ? undefined : '#9aa39b' }}>{f.valor}</div>
                  </Card>
                </Tooltip>
              ))}
            </div>
            {painel && (painel.variantesSemEstoque > 0 || painel.variantesEstoqueBaixo > 0 || painel.produtosSemImagem > 0) && (
              <Flex gap={8} wrap style={{ marginTop: 16 }}>
                {painel.variantesSemEstoque > 0 && <Tag color="error">{painel.variantesSemEstoque} variante(s) sem estoque</Tag>}
                {painel.variantesEstoqueBaixo > 0 && <Tag color="warning">{painel.variantesEstoqueBaixo} variante(s) com estoque baixo (até 5)</Tag>}
                {painel.produtosSemImagem > 0 && <Tag color="orange">{painel.produtosSemImagem} produto(s) ativo(s) sem foto</Tag>}
              </Flex>
            )}
          </Card>

          <Row gutter={[16, 16]}>
            <Col xs={24} xl={14}>
              <Card title="Faturamento por dia">
                <GraficoDias dias={data?.porDia ?? []} />
              </Card>
            </Col>
            <Col xs={24} xl={10}>
              <Card title="Mais vendidos">
                <Table
                  rowKey="sku"
                  size="small"
                  pagination={false}
                  dataSource={data?.maisVendidos ?? []}
                  locale={{ emptyText: 'Sem vendas no período' }}
                  columns={[
                    { title: 'Produto', dataIndex: 'nome', ellipsis: true },
                    { title: 'Qtd.', dataIndex: 'quantidade', align: 'right', width: 70, render: (v: number) => v.toLocaleString('pt-BR') },
                    { title: 'Valor', dataIndex: 'valor', align: 'right', width: 110, render: (v: number) => moeda(v) },
                  ]}
                />
              </Card>
            </Col>
          </Row>
        </>
      )}
    </Flex>
  )
}
