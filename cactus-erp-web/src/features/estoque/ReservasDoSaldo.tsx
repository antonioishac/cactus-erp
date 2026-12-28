import { useQuery } from '@tanstack/react-query'
import { Table } from 'antd'
import dayjs from 'dayjs'
import { estoqueApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'

interface Reserva {
  id: number
  origemTipo: 'VENDA' | 'ORDEM_PRODUCAO' | 'PEDIDO_LOJA' | 'TRANSFERENCIA' | 'MANUAL'
  origemId: number
  quantidadePendente: number
  expiraEm?: string
}

const ORIGENS = { VENDA: 'Venda', ORDEM_PRODUCAO: 'Ordem de produção', PEDIDO_LOJA: 'Pedido da loja', TRANSFERENCIA: 'Transferência', MANUAL: 'Manual' }

/** Quem está segurando o saldo reservado de um produto num depósito. */
export default function ReservasDoSaldo({ produtoId, depositoId }: { produtoId: number; depositoId: number }) {
  const { data, isLoading } = useQuery({
    queryKey: ['estoque', 'reservas', produtoId, depositoId],
    queryFn: async () =>
      (await estoqueApi.get<PageResponse<Reserva>>('/api/v1/reservas', { params: { produtoId, depositoId, size: 100 } }))
        .data,
  })

  return (
    <Table<Reserva>
      rowKey="id"
      size="small"
      pagination={false}
      loading={isLoading}
      dataSource={data?.conteudo ?? []}
      columns={[
        { title: 'Reservado para', key: 'origem', render: (_, r) => `${ORIGENS[r.origemTipo]} #${r.origemId}` },
        { title: 'Quantidade', dataIndex: 'quantidadePendente', align: 'right' },
        {
          title: 'Válida até',
          dataIndex: 'expiraEm',
          render: (v?: string) => (v ? dayjs(v).format('DD/MM/YYYY HH:mm') : '—'),
        },
      ]}
    />
  )
}
