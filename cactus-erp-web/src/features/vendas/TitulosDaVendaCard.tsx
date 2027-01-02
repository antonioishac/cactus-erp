import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { Card, Table, Tag } from 'antd'
import dayjs from 'dayjs'
import { moeda } from '@shared/format/moeda'
import { listarTitulosDaVenda } from '@features/financeiro/api'
import { SITUACAO_TITULO_LABEL } from '@features/financeiro/types'
import type { ContaReceberResponse } from '@features/financeiro/types'

/** Atalho da venda para os títulos a receber que ela gerou. */
export default function TitulosDaVendaCard({ vendaId }: { vendaId: number }) {
  const { data, isLoading, isError } = useQuery({
    queryKey: ['financeiro-titulos-da-venda', vendaId],
    queryFn: () => listarTitulosDaVenda(vendaId),
  })
  return (
    <Card title="Títulos a receber">
      <Table<ContaReceberResponse>
        rowKey="id"
        size="small"
        pagination={false}
        loading={isLoading}
        dataSource={data ?? []}
        locale={{ emptyText: isError ? 'Não foi possível consultar o financeiro' : 'Nenhum título gerado por esta venda' }}
        columns={[
          {
            title: 'Documento',
            key: 'documento',
            render: (_, t) => <Link to={`/financeiro/contas-receber/${t.id}`}>{t.numeroDocumento || `Título #${t.id}`}</Link>,
          },
          { title: 'Vencimento', dataIndex: 'dataVencimento', render: (v: string) => dayjs(v).format('DD/MM/YYYY') },
          { title: 'Valor', dataIndex: 'valorOriginal', align: 'right', render: (v: number) => moeda(v) },
          { title: 'Saldo', dataIndex: 'valorSaldo', align: 'right', render: (v: number) => moeda(v) },
          {
            title: 'Situação',
            dataIndex: 'situacao',
            render: (v: ContaReceberResponse['situacao']) => <Tag>{SITUACAO_TITULO_LABEL[v]}</Tag>,
          },
        ]}
      />
    </Card>
  )
}
