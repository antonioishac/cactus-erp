import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Alert, Modal, Segmented, Table, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { comprasApi } from '@shared/api/httpClients'
import { duasCasas } from '@shared/format/moeda'
import { FornecedorResumoCell } from './ResumoCells'

interface Avaliacao {
  fornecedorId: number
  pedidos: number
  pedidosComPrazo: number
  pedidosAtrasados: number
  atrasoMedioDias: number
  percentualAtendido: number
}

export default function AvaliacaoFornecedoresModal({ onClose }: { onClose: () => void }) {
  const { empresaAtivaId } = useAuth()
  const [meses, setMeses] = useState(12)
  const { data, isLoading, error } = useQuery({
    queryKey: ['avaliacao-fornecedores', empresaAtivaId, meses],
    queryFn: async () =>
      (await comprasApi.get<Avaliacao[]>('/api/v1/pedidos/avaliacao-fornecedores', { params: { empresaId: empresaAtivaId, meses } }))
        .data,
    enabled: empresaAtivaId != null,
  })

  return (
    <Modal open width={820} title="Avaliação de fornecedores" footer={null} onCancel={onClose}>
      <Typography.Paragraph type="secondary">
        Pedidos já recebidos por inteiro ou com a entrega prevista vencida. Sem data prevista não há medida de atraso.
      </Typography.Paragraph>
      <Segmented
        value={meses}
        onChange={setMeses}
        options={[3, 6, 12, 24].map((m) => ({ value: m, label: `${m} meses` }))}
        style={{ marginBottom: 12 }}
      />
      {error && <Alert type="error" showIcon title="Não foi possível calcular a avaliação." />}
      <Table<Avaliacao>
        rowKey="fornecedorId"
        size="small"
        loading={isLoading}
        dataSource={data}
        pagination={{ pageSize: 10, hideOnSinglePage: true }}
        columns={[
          { title: 'Fornecedor', dataIndex: 'fornecedorId', render: (id: number) => <FornecedorResumoCell fornecedorId={id} /> },
          { title: 'Pedidos', dataIndex: 'pedidos', align: 'right' },
          {
            title: 'Atrasados',
            align: 'right',
            render: (_, a) => (a.pedidosComPrazo ? `${a.pedidosAtrasados} de ${a.pedidosComPrazo}` : '—'),
          },
          {
            title: 'Atraso médio',
            dataIndex: 'atrasoMedioDias',
            align: 'right',
            render: (v: number, a) => (a.pedidosAtrasados ? `${duasCasas(v)} dia(s)` : '—'),
          },
          { title: 'Atendido', dataIndex: 'percentualAtendido', align: 'right', render: (v: number) => `${duasCasas(v)}%` },
        ]}
      />
    </Modal>
  )
}
