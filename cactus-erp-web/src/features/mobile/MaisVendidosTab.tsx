import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Alert, Card, Flex, Segmented, Spin, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { biApi } from '@shared/api/httpClients'
import Linha from './Linha'

const { Text } = Typography

const PERIODOS = [
  { value: 'HOJE', label: 'Hoje' },
  { value: 'SEMANA', label: 'Semana' },
  { value: 'MES', label: 'Mês' },
  { value: 'ANO', label: 'Ano' },
]

interface Item {
  produtoId: number
  posicao: number
  nome: string
  quantidade: number
  valor: number
  variacaoPercentual: number | null
}
interface Resposta {
  valorTotal: number
  itens: { conteudo: Item[] }
}

const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const numero = (v: number) => v.toLocaleString('pt-BR', { maximumFractionDigits: 3 })
const variacao = (v: number | null) => (v === null ? 'novo' : `${v > 0 ? '+' : ''}${numero(v)}%`)

/** Os 30 mais vendidos da filial ativa, por faturamento. */
export default function MaisVendidosTab() {
  const { empresaAtivaId } = useAuth()
  const [periodo, setPeriodo] = useState('HOJE')
  const empresaId = empresaAtivaId || undefined
  const consulta = useQuery({
    queryKey: ['mobile-mais-vendidos', periodo, empresaId],
    queryFn: async () =>
      (await biApi.get<Resposta>('/api/v1/indicadores/mais-vendidos', { params: { periodo, empresaId, size: 30 } })).data,
  })
  const itens = consulta.data?.itens.conteudo ?? []

  return (
    <Flex vertical gap={12}>
      <Segmented block options={PERIODOS} value={periodo} onChange={setPeriodo} />
      {consulta.isError && <Alert type="error" showIcon title="Não foi possível carregar as vendas." />}
      {consulta.isLoading && <Spin />}
      {consulta.data && (
        <Card size="small" title={`Total vendido: ${moeda(consulta.data.valorTotal)}`}>
          {itens.length === 0 && <Text type="secondary">Sem vendas no período</Text>}
          {itens.map((i) => (
            <Linha
              key={i.produtoId}
              titulo={`${i.posicao}. ${i.nome}`}
              detalhe={`Qtd. ${numero(i.quantidade)} · ${variacao(i.variacaoPercentual)}`}
              valor={moeda(i.valor)}
            />
          ))}
        </Card>
      )}
    </Flex>
  )
}
