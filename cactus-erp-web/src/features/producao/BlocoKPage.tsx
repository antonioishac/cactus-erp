import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Alert, Button, Card, DatePicker, Flex, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { producaoApi } from '@shared/api/httpClients'
import type { AppError } from '@shared/api/problemDetail'
import { blocoKParaCsv, type BlocoKPrevia, type LinhaK } from './blocoK'
import { baixarCsv } from './exportar'

const data = (iso: string | null) => (iso ? dayjs(iso).format('DD/MM/YYYY') : 'em aberto')

const COLUNAS_ITEM = [
  { title: 'OP', dataIndex: 'ordemId' },
  { title: 'Código', render: (_: unknown, l: LinhaK) => l.codigo ?? l.produtoId },
  { title: 'Item', dataIndex: 'nome' },
  { title: 'Quantidade', render: (_: unknown, l: LinhaK) => `${l.quantidade} ${l.unidade ?? ''}` },
]

export default function BlocoKPage() {
  const { empresaAtivaId } = useAuth()
  const [mes, setMes] = useState(() => dayjs().subtract(1, 'month'))
  const de = mes.startOf('month').format('YYYY-MM-DD')
  const ate = mes.endOf('month').format('YYYY-MM-DD')
  const {
    data: previa,
    isFetching,
    error,
  } = useQuery({
    queryKey: ['producao', 'bloco-k', empresaAtivaId, de],
    queryFn: async () =>
      (
        await producaoApi.get<BlocoKPrevia>('/api/v1/bloco-k', {
          params: { empresaId: empresaAtivaId, de, ate },
        })
      ).data,
    enabled: empresaAtivaId !== null,
  })

  return (
    <Flex vertical gap={16}>
      <Typography.Title level={3}>Prévia do Bloco K</Typography.Title>
      <Alert
        type="info"
        showIcon
        message="Conferência da produção (K230) e do consumo (K235) do mês. Não gera o arquivo do SPED; obrigatoriedade e leiaute devem ser confirmados com o contador."
      />
      <Flex gap={8}>
        <DatePicker
          picker="month"
          format="MM/YYYY"
          allowClear={false}
          value={mes}
          onChange={(valor) => valor && setMes(valor)}
        />
        <Button
          disabled={!previa}
          onClick={() => baixarCsv(`bloco-k-${mes.format('YYYY-MM')}.csv`, blocoKParaCsv(previa!))}
        >
          Exportar CSV
        </Button>
      </Flex>
      {error && <Alert type="error" message={(error as unknown as AppError).message} />}
      {previa?.avisos.map((aviso) => (
        <Alert key={aviso} type="warning" message={aviso} />
      ))}
      <Card title="Itens produzidos (K230)">
        <Table
          size="small"
          loading={isFetching}
          rowKey="ordemId"
          dataSource={previa?.k230}
          scroll={{ x: true }}
          columns={[
            ...COLUNAS_ITEM,
            { title: 'Início', dataIndex: 'inicio', render: data },
            { title: 'Fim', dataIndex: 'fim', render: data },
          ]}
        />
      </Card>
      <Card title="Insumos consumidos (K235)">
        <Table
          size="small"
          loading={isFetching}
          rowKey={(l) => `${l.ordemId}-${l.data}-${l.produtoId}`}
          dataSource={previa?.k235}
          scroll={{ x: true }}
          columns={[
            ...COLUNAS_ITEM,
            { title: 'Saída', dataIndex: 'data', render: data },
            {
              title: '',
              dataIndex: 'foraDoPlanejado',
              render: (fora: boolean) => fora && <Tag color="orange">fora do planejado</Tag>,
            },
          ]}
        />
      </Card>
    </Flex>
  )
}
