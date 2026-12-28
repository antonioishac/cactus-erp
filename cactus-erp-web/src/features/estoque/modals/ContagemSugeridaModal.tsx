import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { App, Modal, Table } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { useAbrirInventario, useContagemSugerida } from '../queries'
import type { ContagemSugerida } from '../types'

interface Props {
  open: boolean
  depositoId: number
  onClose: () => void
}

/** Os produtos com mais chance de erro ou perda no depósito; abre uma contagem cega só com os marcados. */
export default function ContagemSugeridaModal({ open, depositoId, onClose }: Props) {
  const { message } = App.useApp()
  const { empresaAtivaId } = useAuth()
  const navigate = useNavigate()
  const abrir = useAbrirInventario()
  const { data, isLoading, error } = useContagemSugerida(depositoId, open)
  // null = tudo marcado (o padrão)
  const [marcados, setMarcados] = useState<number[] | null>(null)
  const selecionados = marcados ?? data?.map((s) => s.produtoId) ?? []

  const fechar = () => {
    setMarcados(null)
    onClose()
  }

  const contar = async () => {
    try {
      const inventario = await abrir.mutateAsync({
        empresaId: empresaAtivaId ?? 0,
        depositoId,
        tipo: 'CEGA',
        produtoIds: selecionados,
      })
      message.success('Inventário aberto.')
      fechar()
      navigate(`/estoque/inventarios/${inventario.id}`)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao abrir inventário.')
    }
  }

  return (
    <Modal
      title="Contagem sugerida"
      width={720}
      open={open}
      onCancel={fechar}
      onOk={contar}
      okText={`Contar ${selecionados.length} item(ns)`}
      cancelText="Cancelar"
      okButtonProps={{ disabled: selecionados.length === 0 }}
      confirmLoading={abrir.isPending}
      destroyOnHidden
    >
      <Table<ContagemSugerida>
        rowKey="produtoId"
        size="small"
        loading={isLoading}
        dataSource={data ?? []}
        pagination={false}
        scroll={{ y: 360 }}
        locale={{ emptyText: error ? 'Falha ao buscar a sugestão.' : 'Nada com risco para contar agora.' }}
        rowSelection={{
          selectedRowKeys: selecionados,
          onChange: (chaves) => setMarcados(chaves as number[]),
        }}
        columns={[
          { title: 'Produto', dataIndex: 'produtoNome' },
          { title: 'Por quê', dataIndex: 'motivos', render: (m: string[]) => m.join(' · ') },
          { title: 'Risco', dataIndex: 'pontos', width: 70, align: 'right' },
        ]}
      />
    </Modal>
  )
}
