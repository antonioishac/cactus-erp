import { useState } from 'react'
import { Alert, Card, DatePicker, Empty, Flex, Segmented, Statistic, Table, Typography } from 'antd'
import { useQuery } from '@tanstack/react-query'
import dayjs, { type Dayjs } from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { biApi } from '@shared/api/httpClients'
import { moeda } from '@shared/format/moeda'
import HistoricoEstoque from './HistoricoEstoque'

const { Title, Text } = Typography

type Periodo = 'SEMANA' | 'MES' | 'ANO'

interface Ruptura {
  produtoId: number
  nome: string
  diasAteRuptura: number
  dataRuptura: string | null
  confianca: string
}
interface Resposta {
  inicio: string
  fim: string
  comCusto: boolean
  truncado: boolean
  cmv: number | null
  produtosVendidosSemCusto: number
  estoqueMedio: number | null
  diasComSnapshot: number
  giro: number | null
  coberturaDias: number | null
  dataValorizacao: string | null
  valorEstoque: number | null
  produtosAvaliados: number
  produtosEmRuptura: number
  produtosRupturaEm7Dias: number
  rupturaPercentual: number | null
  itensContados: number
  acuracidadePercentual: number | null
  perdasMovimentos: number
  perdasQuantidade: number
  perdasValor: number | null
  perdasSemCusto: number
  rupturas: Ruptura[]
}

const SEM_DADO = 'sem dado'
const numero = (v: number | null) => (v == null ? SEM_DADO : v.toLocaleString('pt-BR', { maximumFractionDigits: 2 }))
const valor = (v: number | null) => (v == null ? SEM_DADO : moeda(v))
const data = (v: string | null) => (v ? dayjs(v).format('DD/MM/YYYY') : '—')

export default function IndicadoresEstoquePage() {
  const { empresaAtivaId: empresaId } = useAuth()
  const [periodo, setPeriodo] = useState<Periodo>('MES')
  const [naData, setNaData] = useState<Dayjs | null>(null)
  const dataParam = naData?.format('YYYY-MM-DD')
  const consulta = useQuery({
    queryKey: ['bi-indicadores-estoque', empresaId, periodo, dataParam],
    queryFn: async () =>
      (await biApi.get<Resposta>('/api/v1/indicadores/estoque', { params: { empresaId, periodo, data: dataParam } }))
        .data,
    enabled: empresaId != null,
  })
  const dados = consulta.data

  const cartoes: [string, string, string][] = []
  if (dados) {
    if (dados.comCusto) {
      cartoes.push(
        ['Giro no período', numero(dados.giro), `CMV ${valor(dados.cmv)} / estoque médio ${valor(dados.estoqueMedio)} (${dados.diasComSnapshot} dia(s) com ETL)`],
        ['Cobertura (dias)', numero(dados.coberturaDias), 'Estoque médio sobre o CMV diário'],
        ['Valor do estoque', valor(dados.valorEstoque), dados.dataValorizacao ? `Posição de ${data(dados.dataValorizacao)}` : 'Sem ETL até a data'],
      )
    }
    cartoes.push(
      ['Ruptura (%)', numero(dados.rupturaPercentual), `${dados.produtosEmRuptura} de ${dados.produtosAvaliados} produto(s) com consumo; ${dados.produtosRupturaEm7Dias} acabam em até 7 dias`],
      ['Acuracidade (%)', numero(dados.acuracidadePercentual), `${dados.itensContados} item(ns) em inventários finalizados`],
      ['Perdas (quantidade)', numero(dados.perdasQuantidade), `${dados.perdasMovimentos} lançamento(s)`],
    )
    if (dados.comCusto) {
      cartoes.push(['Perdas (valor)', valor(dados.perdasValor), dados.perdasSemCusto ? `${dados.perdasSemCusto} lançamento(s) sem custo` : ''])
    }
  }

  return (
    <Flex vertical gap={16}>
      <Title level={3}>Indicadores de estoque</Title>
      <Flex gap={8} wrap>
        <Segmented<Periodo>
          value={periodo}
          onChange={setPeriodo}
          options={[
            { value: 'SEMANA', label: 'Semana' },
            { value: 'MES', label: 'Mês' },
            { value: 'ANO', label: 'Ano' },
          ]}
        />
        {dados?.comCusto && <DatePicker value={naData} onChange={setNaData} format="DD/MM/YYYY" placeholder="Valorização em" />}
      </Flex>
      {!empresaId && <Empty description="Selecione uma empresa." />}
      {consulta.isError && <Alert type="error" title="Não foi possível carregar os indicadores de estoque." />}
      {dados?.truncado && <Alert type="warning" title="Há registros demais: os números consideram só os mais recentes." />}
      {!!dados?.produtosVendidosSemCusto && (
        <Alert type="warning" title={`${dados.produtosVendidosSemCusto} produto(s) vendido(s) sem custo ficaram fora do CMV.`} />
      )}
      <Flex gap={12} wrap>
        {cartoes.map(([titulo, numeroFormatado, detalhe]) => (
          <Card key={titulo} size="small" style={{ width: 260 }}>
            <Statistic title={titulo} value={numeroFormatado} />
            <Text type="secondary">{detalhe}</Text>
          </Card>
        ))}
      </Flex>
      {dados?.comCusto && empresaId != null && <HistoricoEstoque empresaId={empresaId} />}
      <Table<Ruptura>
        rowKey="produtoId"
        loading={consulta.isFetching}
        dataSource={dados?.rupturas}
        scroll={{ x: true }}
        title={() => 'Cobertura de até 7 dias'}
        columns={[
          { title: 'Produto', dataIndex: 'nome' },
          { title: 'Dias', dataIndex: 'diasAteRuptura', align: 'right' },
          { title: 'Acaba em', dataIndex: 'dataRuptura', render: data },
          { title: 'Confiança', dataIndex: 'confianca' },
        ]}
      />
    </Flex>
  )
}
