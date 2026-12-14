import { useState } from 'react'
import { Input, Modal } from 'antd'

interface Props {
  aberto: boolean
  salvando: boolean
  onConfirmar: (motivo: string) => void
  onFechar: () => void
}

export default function ReabrirOsModal({ aberto, salvando, onConfirmar, onFechar }: Props) {
  const [motivo, setMotivo] = useState('')

  return (
    <Modal
      title="Reabrir ordem de serviço"
      open={aberto}
      okText="Reabrir"
      cancelText="Cancelar"
      okButtonProps={{ disabled: !motivo.trim(), loading: salvando }}
      onOk={() => onConfirmar(motivo.trim())}
      onCancel={onFechar}
      afterClose={() => setMotivo('')}
    >
      <Input.TextArea
        aria-label="Motivo da reabertura"
        placeholder="Motivo da reabertura (fica registrado na evolução)"
        rows={3}
        maxLength={450}
        value={motivo}
        onChange={(e) => setMotivo(e.target.value)}
      />
    </Modal>
  )
}
