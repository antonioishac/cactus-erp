import { useState } from 'react'
import { Alert, Card, Col, Empty, Flex, Progress, Row, Segmented, Select, Table, Tag, Typography } from 'antd'
import { useQueries, useQuery } from '@tanstack/react-query'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { useEmpresasDisponiveis } from '@features/auth/queries'
import { buscarEmpresa } from '@features/empresas/api'
import { biApi } from '@shared/api/httpClients'
import { baixarArquivo } from '@shared/api/download'
import type { PageResponse } from '@shared/api/pageResponse'
import ExportarRelatorioButtons from '@shared/ui/ExportarRelatorioButtons'
import type { CanalVenda } from './types'

const { Title, Text } = Typography
const URL_API = '/api/v1/indicadores/mais-vendidos'
const TAMANHO_PAGINA = 20
const DIAS = ['Segunda', 'Terça', 'Quarta', 'Quinta', 'Sexta', 'Sábado', 'Domingo']

type Periodo = 'HOJE' | 'SEMANA' | 'MES' | 'ANO'
type Ordem = 'FATURAMENTO' | 'QUANTIDADE' | 'ALTA' | 'QUEDA' | 'MARGEM'

interface Item {
  posicao: number
  produtoId: number
  nome: string
  quantidade: number
  valor: number
  valorAnterior: number
  variacaoPercentual: number | null
  margem: number | null
  margemPercentual: number | null
}
interface Faixa {
  faixa: number
  quantidade: number
  valor: number
}
interface Resposta {
  inicio: string
  fim: string
  inicioAnterior: string
  fimAnterior: string
  valorTotal: number
  valorTotalAnterior: number
  comMargem: boolean
  itens: PageResponse<Item>
  porHora: Faixa[]
  porDiaSemana: Faixa[]
}

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const numero = (v: number) => v.toLocaleString('pt-BR', { maximumFractionDigits: 3 })
const data = (v: string) => dayjs(v).format('DD/MM/YYYY')

function Barras({ titulo, faixas, rotulo }: { titulo: string; faixas: Faixa[]; rotulo: (f: number) => string }) {
  const maior = Math.max(...faixas.map((f) => f.valor), 0)
  return (
    <Card title={titulo} size="small">
      {faixas.length === 0 && <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Sem vendas" />}
      {faixas.map((f) => (
        <Flex key={f.faixa} gap={8} align="center">
          <Text style={{ width: 70 }}>{rotulo(f.faixa)}</Text>
          <Progress percent={maior ? (f.valor / maior) * 100 : 0} showInfo={false} style={{ flex: 1 }} />
          <Text style={{ width: 110, textAlign: 'right' }}>{moeda(f.valor)}</Text>
        </Flex>
      ))}
    </Card>
  )
}

/** Mais vendidos e em alta/queda, ao vivo (PDV + vendas), comparado com o mesmo trecho do período anterior. */
export default function MaisVendidosPage() {
  const { empresaAtivaId } = useAuth()
  const { data: empresas } = useEmpresasDisponiveis()
  const cadastros = useQueries({
    queries: (empresas ?? []).map((e) => ({
      queryKey: ['empresa-nome', e.empresaId],
      queryFn: () => buscarEmpresa(e.empresaId),
      staleTime: 10 * 60_000,
      retry: false,
    })),
  })
  const [periodo, setPeriodo] = useState<Periodo>('HOJE')
  const [ordem, setOrdem] = useState<Ordem>('FATURAMENTO')
  const [canal, setCanal] = useState<CanalVenda | undefined>(undefined)
  // undefined = segue a empresa ativa; 0 = todas
  const [filial, setFilial] = useState<number | undefined>(undefined)
  const [pagina, setPagina] = useState(0)

  const empresaId = (filial ?? empresaAtivaId) || undefined
  const filtro = { periodo, ordem, canal, empresaId }
  const consulta = useQuery({
    queryKey: ['bi-mais-vendidos', filtro, pagina],
    queryFn: async () =>
      (await biApi.get<Resposta>(URL_API, { params: { ...filtro, page: pagina, size: TAMANHO_PAGINA } })).data,
    placeholderData: (anterior) => anterior,
  })
  const r = consulta.data

  const colunas = [
    { title: '#', dataIndex: 'posicao', width: 60 },
    { title: 'Produto', dataIndex: 'nome' },
    { title: 'Quantidade', dataIndex: 'quantidade', align: 'right' as const, render: numero },
    { title: 'Faturamento', dataIndex: 'valor', align: 'right' as const, render: moeda },
    { title: 'Anterior', dataIndex: 'valorAnterior', align: 'right' as const, render: moeda },
    {
      title: 'Variação',
      dataIndex: 'variacaoPercentual',
      align: 'right' as const,
      render: (v: number | null) =>
        v === null ? (
          <Tag color="blue">Novo</Tag>
        ) : (
          <Tag color={v > 0 ? 'green' : v < 0 ? 'red' : 'default'}>{`${v > 0 ? '+' : ''}${numero(v)}%`}</Tag>
        ),
    },
    ...(r?.comMargem
      ? [
          {
            title: 'Margem estimada',
            dataIndex: 'margem',
            align: 'right' as const,
            render: (v: number | null, i: Item) =>
              v === null ? '—' : `${moeda(v)}${i.margemPercentual === null ? '' : ` (${numero(i.margemPercentual)}%)`}`,
          },
        ]
      : []),
  ]

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Mais vendidos
      </Title>

      <Card>
        <Flex gap={12} wrap="wrap" align="center">
          <Segmented<Periodo>
            value={periodo}
            onChange={(v) => {
              setPeriodo(v)
              setPagina(0)
            }}
            options={[
              { value: 'HOJE', label: 'Hoje' },
              { value: 'SEMANA', label: 'Semana' },
              { value: 'MES', label: 'Mês' },
              { value: 'ANO', label: 'Ano' },
            ]}
          />
          <Select<Ordem>
            aria-label="Ordenar por"
            style={{ width: 190 }}
            value={ordem}
            onChange={(v) => {
              setOrdem(v)
              setPagina(0)
            }}
            options={[
              { value: 'FATURAMENTO', label: 'Maior faturamento' },
              { value: 'QUANTIDADE', label: 'Maior quantidade' },
              { value: 'ALTA', label: 'Em alta' },
              { value: 'QUEDA', label: 'Em queda' },
              ...(r?.comMargem ? [{ value: 'MARGEM' as const, label: 'Maior margem' }] : []),
            ]}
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
          <Select<number>
            aria-label="Filial"
            style={{ width: 240 }}
            value={empresaId ?? 0}
            onChange={(v) => {
              setFilial(v)
              setPagina(0)
            }}
            options={[
              { value: 0, label: 'Todas as filiais' },
              ...(empresas ?? []).map((e, i) => {
                const cadastro = cadastros[i]?.data
                return { value: e.empresaId, label: cadastro?.nomeFantasia || cadastro?.razaoSocial || `Empresa #${e.empresaId}` }
              }),
            ]}
          />
          <ExportarRelatorioButtons
            onExportar={(formato) => baixarArquivo(biApi, `${URL_API}/${formato}`, `mais-vendidos.${formato}`, { ...filtro })}
          />
        </Flex>
      </Card>

      {consulta.isError && <Alert type="error" showIcon title="Não foi possível carregar os mais vendidos." />}

      <Card
        title={
          r
            ? `${data(r.inicio)} a ${data(r.fim)}: ${moeda(r.valorTotal)} (anterior, ${data(r.inicioAnterior)} a ${data(r.fimAnterior)}: ${moeda(r.valorTotalAnterior)})`
            : 'Produtos'
        }
      >
        <Table<Item>
          rowKey="produtoId"
          size="small"
          scroll={{ x: 'max-content' }}
          loading={consulta.isLoading || consulta.isPlaceholderData}
          dataSource={r?.itens.conteudo ?? []}
          columns={colunas}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            showSizeChanger: false,
            total: r?.itens.totalRegistros ?? 0,
            onChange: (p) => setPagina(p - 1),
          }}
          locale={{ emptyText: <Empty description="Nenhuma venda no período" /> }}
        />
      </Card>

      <Row gutter={[16, 16]}>
        <Col xs={24} lg={12}>
          <Barras titulo="Por hora (balcão e loja)" faixas={r?.porHora ?? []} rotulo={(h) => `${h}h`} />
        </Col>
        <Col xs={24} lg={12}>
          <Barras titulo="Por dia da semana" faixas={r?.porDiaSemana ?? []} rotulo={(d) => DIAS[d - 1] ?? String(d)} />
        </Col>
      </Row>
    </Flex>
  )
}
