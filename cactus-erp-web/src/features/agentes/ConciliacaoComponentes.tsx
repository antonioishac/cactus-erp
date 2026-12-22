import { useState } from 'react'
import { Input, Modal, Space, Tag, Tooltip, Typography } from 'antd'
import { COR_CRITERIO, criteriosDe, formatarPontos, formatarPontuacao } from './conciliacaoAssistida'
import type { ConciliacaoSugestaoResponse } from './types'

const { Paragraph } = Typography

export function PontuacaoTags({ s }: { s: ConciliacaoSugestaoResponse }) {
  return (
    <Space size={4} wrap>
      <Tag color="blue">{formatarPontuacao(s.pontuacao)}</Tag>
      {criteriosDe(s).map((c) => (
        <Tooltip key={c.rotulo} title={`${formatarPontos(c.pontos)} de ${formatarPontos(c.maximo)}`}>
          <Tag color={COR_CRITERIO[c.nivel]}>
            {c.rotulo} {formatarPontos(c.pontos)}
          </Tag>
        </Tooltip>
      ))}
    </Space>
  )
}

export function RejeitarModal({
  aberto,
  carregando,
  onConfirmar,
  onCancelar,
}: {
  aberto: boolean
  carregando: boolean
  onConfirmar: (motivo: string) => void
  onCancelar: () => void
}) {
  const [motivo, setMotivo] = useState('')
  return (
    <Modal
      title="Rejeitar sugestão"
      open={aberto}
      okText="Rejeitar"
      cancelText="Voltar"
      okButtonProps={{ danger: true, loading: carregando }}
      onOk={() => onConfirmar(motivo.trim())}
      onCancel={onCancelar}
      afterClose={() => setMotivo('')}
    >
      <Paragraph type="secondary">Esta sugestão não será proposta de novo para esta conta. Informe o motivo (opcional).</Paragraph>
      <Input.TextArea aria-label="Motivo da rejeição" rows={3} maxLength={500} showCount value={motivo} onChange={(e) => setMotivo(e.target.value)} />
    </Modal>
  )
}
