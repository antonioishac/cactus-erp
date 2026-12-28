import { useState } from 'react'
import { Alert, Button, Card, Flex, Empty, Segmented, Statistic, Table, Typography } from 'antd'
import { useQuery } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { baixarCsv } from '@features/producao/exportar'
import { biApi } from '@shared/api/httpClients'

const { Title } = Typography

type Periodo = 'HOJE' | 'SEMANA' | 'MES' | 'ANO'

interface Produto {
  produtoId: number
  nome: string
  quantidadeBoa: number
  quantidadeRefugo: number
  rendimentoPercentual: number | null
  custoPrevisto: number | null
  custoReal: number | null
  desvioPercentual: number | null
  valorVendido: number | null
  cmv: number | null
  margem: number | null
  margemPercentual: number | null
}
interface Resposta {
  comCusto: boolean
  truncado: boolean
  quantidadeBoa: number
  quantidadeRefugo: number
  rendimentoPercentual: number | null
  custoReal: number | null
  desvioPercentual: number | null
  cmv: number | null
  produtos: Produto[]
  aviso: string | null
}

const numero = (v: number | null) => (v == null ? '—' : v.toLocaleString('pt-BR', { maximumFractionDigits: 3 }))
const moeda = (v: number | null) => (v == null ? '—' : v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' }))
const percentual = (v: number | null) => (v == null ? '—' : `${numero(v)}%`)

const COLUNAS: {
  titulo: string
  campo: Exclude<keyof Produto, 'produtoId' | 'nome'>
  formato: (v: number | null) => string
  custo?: boolean
}[] = [
  { titulo: 'Boa', campo: 'quantidadeBoa', formato: numero },
  { titulo: 'Refugo', campo: 'quantidadeRefugo', formato: numero },
  { titulo: 'Rendimento', campo: 'rendimentoPercentual', formato: percentual },
  { titulo: 'Custo previsto', campo: 'custoPrevisto', formato: moeda, custo: true },
  { titulo: 'Custo real', campo: 'custoReal', formato: moeda, custo: true },
  { titulo: 'Desvio', campo: 'desvioPercentual', formato: percentual, custo: true },
  { titulo: 'Vendido', campo: 'valorVendido', formato: moeda },
  { titulo: 'CMV', campo: 'cmv', formato: moeda, custo: true },
  { titulo: 'Margem', campo: 'margem', formato: moeda, custo: true },
  { titulo: 'Margem %', campo: 'margemPercentual', formato: percentual, custo: true },
]

export default function ProducaoIndicadoresPage() {
  const { empresaAtivaId: empresaId } = useAuth()
  const [periodo, setPeriodo] = useState<Periodo>('MES')
  const consulta = useQuery({
    queryKey: ['bi-producao', empresaId, periodo],
    queryFn: async () =>
      (await biApi.get<Resposta>('/api/v1/indicadores/producao', { params: { empresaId, periodo } })).data,
    enabled: empresaId != null,
  })
  const dados = consulta.data
  const visiveis = COLUNAS.filter((c) => dados?.comCusto || !c.custo)

  const exportar = () =>
    baixarCsv(
      'indicadores-producao.csv',
      [
        ['Produto', ...visiveis.map((c) => c.titulo)],
        ...(dados?.produtos ?? []).map((p) => [p.nome, ...visiveis.map((c) => c.formato(p[c.campo]))]),
      ]
        .map((linha) => linha.map((v) => `"${v.replaceAll('"', '""')}"`).join(';'))
        .join('\r\n'),
    )

  const cartoes: [string, string][] = []
  if (dados) {
    cartoes.push(
      ['Quantidade boa', numero(dados.quantidadeBoa)],
      ['Refugo', numero(dados.quantidadeRefugo)],
      ['Rendimento', percentual(dados.rendimentoPercentual)],
    )
    if (dados.comCusto) {
      cartoes.push(
        ['Custo real', moeda(dados.custoReal)],
        ['Desvio previsto x real', percentual(dados.desvioPercentual)],
        ['CMV (todas as vendas)', moeda(dados.cmv)],
      )
    }
  }

  return (
    <Flex vertical gap={16}>
      <Title level={3}>Indicadores de produção</Title>
      <Flex gap={8} wrap>
        <Segmented<Periodo>
          value={periodo}
          onChange={setPeriodo}
          options={[
            { value: 'HOJE', label: 'Hoje' },
            { value: 'SEMANA', label: 'Semana' },
            { value: 'MES', label: 'Mês' },
            { value: 'ANO', label: 'Ano' },
          ]}
        />
        <Button onClick={exportar} disabled={!dados?.produtos.length}>
          CSV
        </Button>
      </Flex>
      {!empresaId && <Empty description="Selecione uma empresa." />}
      {consulta.isError && <Alert type="error" message="Não foi possível carregar os indicadores de produção." />}
      {dados?.aviso && <Alert type="warning" message={dados.aviso} />}
      {dados?.truncado && <Alert type="warning" message="Há ordens demais: os números consideram só as mais recentes." />}
      <Flex gap={12} wrap>
        {cartoes.map(([titulo, valor]) => (
          <Card key={titulo} size="small">
            <Statistic title={titulo} value={valor} />
          </Card>
        ))}
      </Flex>
      <Table<Produto>
        rowKey="produtoId"
        loading={consulta.isFetching}
        dataSource={dados?.produtos}
        scroll={{ x: true }}
        columns={[
          { title: 'Produto', dataIndex: 'nome' },
          ...visiveis.map((c) => ({ title: c.titulo, dataIndex: c.campo, align: 'right' as const, render: c.formato })),
        ]}
      />
    </Flex>
  )
}
