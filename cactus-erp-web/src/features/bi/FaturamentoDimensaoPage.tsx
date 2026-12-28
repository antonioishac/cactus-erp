import { useState } from 'react'
import { Alert, Card, DatePicker, Empty, Flex, Progress, Select, Switch, Table, Tabs, Tag, Typography } from 'antd'
import { ArrowDownOutlined, ArrowUpOutlined, MinusOutlined } from '@ant-design/icons'
import dayjs, { type Dayjs } from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { useFaturamentoDimensao } from './queries'
import {
  DIMENSAO_FATURAMENTO_LABEL,
  formatarPercentualVariacao,
  sentidoVariacao,
  type CanalVenda,
  type DimensaoFaturamento,
  type FaturamentoDimensaoFiltro,
  type FaturamentoDimensaoItemResponse,
  type Variacao,
} from './types'

const { Title, Text } = Typography
const { RangePicker } = DatePicker
const TAMANHO_PAGINA = 10

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })

const SENTIDO_UI = {
  alta: { cor: 'green', icone: <ArrowUpOutlined />, texto: 'Alta' },
  queda: { cor: 'red', icone: <ArrowDownOutlined />, texto: 'Queda' },
  estavel: { cor: 'default', icone: <MinusOutlined />, texto: 'Estável' },
} as const

/** Seta + sinal + texto acessível: a informação não depende só da cor. */
function VariacaoTag({ variacao }: { variacao: Variacao | null }) {
  const ui = SENTIDO_UI[sentidoVariacao(variacao)]
  return (
    <Tag color={ui.cor} icon={ui.icone} aria-label={`${ui.texto}: ${formatarPercentualVariacao(variacao)}`}>
      {formatarPercentualVariacao(variacao)}
    </Tag>
  )
}

/**
 * Faturamento por vendedor / produto / forma de pagamento — snapshot do ETL
 * (janela móvel de dias). No balcão o vendedor é o operador de caixa.
 */
export default function FaturamentoDimensaoPage() {
  const { empresaAtivaId } = useAuth()
  const [dimensao, setDimensao] = useState<DimensaoFaturamento>('por-vendedor')
  const [periodo, setPeriodo] = useState<[Dayjs, Dayjs]>([dayjs().startOf('month'), dayjs()])
  const [canal, setCanal] = useState<CanalVenda | undefined>(undefined)
  const [comparar, setComparar] = useState(false)
  const [pagina, setPagina] = useState(0)

  const filtro: FaturamentoDimensaoFiltro = {
    dataInicio: periodo[0].format('YYYY-MM-DD'),
    dataFim: periodo[1].format('YYYY-MM-DD'),
    empresaId: empresaAtivaId ?? undefined,
    canal,
    comparar,
  }
  const { data, isLoading, isError, isPlaceholderData } = useFaturamentoDimensao(dimensao, filtro, pagina, TAMANHO_PAGINA)
  const itens = data?.itens.conteudo ?? []
  const rotulo = DIMENSAO_FATURAMENTO_LABEL[dimensao]

  const colunas = [
    {
      title: rotulo,
      key: 'nome',
      render: (_: unknown, item: FaturamentoDimensaoItemResponse) => item.nome ?? `#${item.chave}`,
    },
    { title: 'Vendas', dataIndex: 'quantidadeVendas', align: 'right' as const },
    ...(dimensao === 'por-produto' ? [{ title: 'Qtd. de itens', dataIndex: 'quantidadeItens', align: 'right' as const }] : []),
    { title: 'Valor', dataIndex: 'valor', align: 'right' as const, render: (v: number) => <Text strong>{moeda(v)}</Text> },
    { title: 'Ticket médio', dataIndex: 'ticketMedio', align: 'right' as const, render: moeda },
    {
      title: 'Participação',
      dataIndex: 'participacaoPercentual',
      width: 180,
      render: (v: number) => (
        <Progress
          percent={Math.min(100, Math.round(v))}
          size="small"
          format={() => `${v.toLocaleString('pt-BR', { maximumFractionDigits: 1 })}%`}
        />
      ),
    },
    ...(dimensao !== 'por-forma-pagamento' && itens.some((i) => i.margem !== null)
      ? [
          {
            title: 'Margem bruta',
            key: 'margem',
            align: 'right' as const,
            render: (_: unknown, i: FaturamentoDimensaoItemResponse) =>
              i.margem === null
                ? '—'
                : `${moeda(i.margem)}${i.margemPercentual === null ? '' : ` (${i.margemPercentual.toLocaleString('pt-BR')}%)`}`,
          },
        ]
      : []),
    ...(comparar
      ? [
          {
            title: 'Período anterior',
            dataIndex: 'valorAnterior',
            align: 'right' as const,
            render: (v: number | null) => (v === null ? '—' : moeda(v)),
          },
          {
            title: 'Variação',
            key: 'variacao',
            align: 'right' as const,
            render: (_: unknown, item: FaturamentoDimensaoItemResponse) => <VariacaoTag variacao={item.variacao} />,
          },
        ]
      : []),
  ]

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Faturamento por dimensão
      </Title>

      <Card>
        <Flex gap={12} wrap="wrap" align="center">
          <RangePicker
            value={periodo}
            format="DD/MM/YYYY"
            allowClear={false}
            onChange={(datas) => {
              if (datas?.[0] && datas[1]) {
                setPeriodo([datas[0], datas[1]])
                setPagina(0)
              }
            }}
          />
          <Select<CanalVenda>
            allowClear
            placeholder="Todos os canais"
            style={{ width: 180 }}
            value={canal}
            onChange={(v) => {
              setCanal(v)
              setPagina(0)
            }}
            options={[
              { value: 'B2B', label: 'B2B (Vendas)' },
              { value: 'PDV', label: 'PDV (Balcão)' },
              { value: 'LOJA', label: 'Loja online/app' },
            ]}
          />
          <Flex align="center" gap={8}>
            <Switch
              checked={comparar}
              onChange={(v) => {
                setComparar(v)
                setPagina(0)
              }}
              aria-label="Comparar com o período anterior"
            />
            <Text>Comparar com período anterior</Text>
          </Flex>
        </Flex>
      </Card>

      <Tabs
        activeKey={dimensao}
        onChange={(chave) => {
          setDimensao(chave as DimensaoFaturamento)
          setPagina(0)
        }}
        items={(Object.keys(DIMENSAO_FATURAMENTO_LABEL) as DimensaoFaturamento[]).map((chave) => ({
          key: chave,
          label: DIMENSAO_FATURAMENTO_LABEL[chave],
        }))}
      />

      {dimensao === 'por-vendedor' && (
        <Alert type="info" showIcon title="No balcão (PDV) o vendedor é o operador de caixa. A loja online não tem vendedor." />
      )}

      {isError && <Alert type="error" showIcon title={`Não foi possível carregar o faturamento por ${rotulo.toLowerCase()}.`} />}

      <Card
        title={
          data ? (
            <Flex gap={12} align="center" wrap="wrap">
              <span>Total: {moeda(data.valorTotal)}</span>
              {comparar && data.valorTotalAnterior !== null && (
                <>
                  <Text type="secondary">anterior: {moeda(data.valorTotalAnterior)}</Text>
                  <VariacaoTag variacao={data.variacaoTotal} />
                </>
              )}
            </Flex>
          ) : (
            `Por ${rotulo.toLowerCase()}`
          )
        }
      >
        <Table<FaturamentoDimensaoItemResponse>
          rowKey="chave"
          size="small"
          loading={isLoading || isPlaceholderData}
          dataSource={itens}
          columns={colunas}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.itens.totalRegistros ?? 0,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} registro(s)`,
          }}
          locale={{
            emptyText: <Empty description="Nenhuma venda no período. Se houver, rode o ETL em Business Intelligence > Execução do ETL" />,
          }}
        />
      </Card>
    </Flex>
  )
}
