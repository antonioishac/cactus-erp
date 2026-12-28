import { useQuery } from '@tanstack/react-query'
import { Card, Table, Tag } from 'antd'
import dayjs from 'dayjs'
import { comprasApi, financeiroApi } from '@shared/api/httpClients'
import { moeda } from '@shared/format/moeda'

interface Titulo {
  id: number
  numeroDocumento?: string
  dataVencimento: string
  valorOriginal: number
  valorSaldo: number
  situacao: string
}

export default function ContasPagarPedidoCard({ pedidoId }: { pedidoId: number }) {
  const { data, isLoading, isError } = useQuery({
    queryKey: ['compras', 'pedido-contas-pagar', pedidoId],
    queryFn: async () => {
      const importacoes = (await comprasApi.get<number[]>(`/api/v1/pedidos/${pedidoId}/importacoes-nfe`)).data
      const { data } = await financeiroApi.get<Titulo[]>(`/api/v1/contas-pagar/de-pedido/${pedidoId}`, {
        params: { importacaoIds: importacoes.join(',') || undefined },
      })
      return data
    },
  })

  return (
    <Card title="Contas a pagar">
      <Table<Titulo>
        rowKey="id"
        loading={isLoading}
        dataSource={data ?? []}
        pagination={false}
        locale={{ emptyText: isError ? 'Não foi possível consultar o financeiro' : 'Nenhum título gerado para este pedido' }}
        columns={[
          { title: 'Documento', dataIndex: 'numeroDocumento', render: (v, t) => v || `Título #${t.id}` },
          { title: 'Vencimento', dataIndex: 'dataVencimento', render: (v: string) => dayjs(v).format('DD/MM/YYYY') },
          { title: 'Valor', dataIndex: 'valorOriginal', align: 'right', render: (v: number) => moeda(v) },
          { title: 'Saldo', dataIndex: 'valorSaldo', align: 'right', render: (v: number) => moeda(v) },
          { title: 'Situação', dataIndex: 'situacao', render: (v: string) => <Tag>{v}</Tag> },
        ]}
      />
    </Card>
  )
}
