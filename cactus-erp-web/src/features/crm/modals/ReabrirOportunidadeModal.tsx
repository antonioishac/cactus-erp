import { useState } from 'react'
import { App, Modal, Select, Typography } from 'antd'
import { useEstagiosFunilOrdenado, useReabrirOportunidade } from '../queries'

export default function ReabrirOportunidadeModal({ oportunidadeId, onClose }: { oportunidadeId?: number; onClose: () => void }) {
  const { message } = App.useApp()
  const [estagioFunilId, setEstagioFunilId] = useState<number | undefined>(undefined)
  const { data: estagios } = useEstagiosFunilOrdenado()
  const reabrir = useReabrirOportunidade()

  function fechar() {
    setEstagioFunilId(undefined)
    onClose()
  }

  async function handleOk() {
    if (!oportunidadeId || !estagioFunilId) return
    try {
      await reabrir.mutateAsync({ id: oportunidadeId, estagioFunilId })
      message.success('Oportunidade reaberta.')
      fechar()
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao reabrir oportunidade.')
    }
  }

  return (
    <Modal
      title="Reabrir oportunidade"
      open={oportunidadeId !== undefined}
      onCancel={fechar}
      onOk={handleOk}
      okText="Reabrir"
      cancelText="Cancelar"
      okButtonProps={{ disabled: !estagioFunilId }}
      confirmLoading={reabrir.isPending}
    >
      <Typography.Paragraph>Escolha o estágio para onde a oportunidade volta.</Typography.Paragraph>
      <Select
        style={{ width: '100%' }}
        placeholder="Estágio"
        value={estagioFunilId}
        onChange={setEstagioFunilId}
        options={estagios?.filter((e) => e.tipoEncerramento === 'ABERTO').map((e) => ({ value: e.id, label: e.nome }))}
      />
    </Modal>
  )
}
