import { useQuery } from '@tanstack/react-query'
import { Table, Typography } from 'antd'
import dayjs from 'dayjs'
import { moeda } from '@shared/format/moeda'
import { listarHistoricoPrecos, type PrecoHistorico } from './api'

const ORIGEM: Record<PrecoHistorico['origem'], string> = { CADASTRO: 'Cadastro', PRECO: 'Alteração de preço', REAJUSTE: 'Reajuste em massa', CUSTO: 'Custo (produção)', CUSTO_FICHA: 'Custo (ficha técnica)', CUSTO_COMPRA: 'Custo (entrada de compra)', CUSTO_CADASTRO: 'Custo (cadastro)' }
const valor = (v?: number) => (v == null ? '—' : moeda(v))

export default function HistoricoPrecos({ produtoId }: { produtoId: number }) {
  const { data, isLoading } = useQuery({
    queryKey: ['historico-precos', produtoId],
    queryFn: () => listarHistoricoPrecos(produtoId),
  })
  return (
    <>
      <Typography.Title level={5}>Histórico de preço de venda e custo</Typography.Title>
      <Table<PrecoHistorico>
        rowKey="id"
        size="small"
        loading={isLoading}
        dataSource={data}
        pagination={{ pageSize: 8, hideOnSinglePage: true }}
        columns={[
          { title: 'Data', dataIndex: 'data', render: (v: string) => dayjs(v).format('DD/MM/YYYY HH:mm') },
          { title: 'De', dataIndex: 'precoAnterior', align: 'right', render: valor },
          { title: 'Para', dataIndex: 'precoNovo', align: 'right', render: valor },
          { title: 'Origem', dataIndex: 'origem', render: (v: PrecoHistorico['origem']) => ORIGEM[v] },
          { title: 'Usuário', dataIndex: 'usuario', render: (v?: string) => v ?? '—' },
        ]}
      />
    </>
  )
}
