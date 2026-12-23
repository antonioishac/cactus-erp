import { App, Form, Input, Modal } from 'antd'
import { useManifestarDfe } from '../dfeQueries'
import { JUSTIFICATIVA_MAX, JUSTIFICATIVA_MIN, TIPO_MANIFESTACAO_LABEL, formatarChave } from '../dfeTypes'
import type { DfeDocumentoResponse, TipoManifestacao } from '../dfeTypes'

interface ManifestarDfeModalProps {
  documento: DfeDocumentoResponse | null
  tipo: TipoManifestacao | null
  onClose: () => void
}

interface Valores {
  justificativa?: string
}

/** Envia a manifestação do destinatário. A justificativa só aparece (e é exigida) na operação não realizada. */
export default function ManifestarDfeModal({ documento, tipo, onClose }: ManifestarDfeModalProps) {
  const { message } = App.useApp()
  const [form] = Form.useForm<Valores>()
  const manifestar = useManifestarDfe()
  const exigeJustificativa = tipo === 'NAO_REALIZADA'

  const handleOk = () => {
    form.validateFields().then(async (valores) => {
      if (!documento || !tipo) {
        return
      }
      try {
        const resultado = await manifestar.mutateAsync({
          documentoId: documento.id,
          request: { tipo, justificativa: exigeJustificativa ? valores.justificativa?.trim() : undefined },
        })
        if (resultado.situacao === 'REGISTRADA') {
          message.success(`Manifestação registrada. Protocolo ${resultado.protocolo ?? '—'}.`)
        } else {
          message.warning(`SEFAZ rejeitou a manifestação: ${resultado.mensagemSefaz ?? ''}`)
        }
        form.resetFields()
        onClose()
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao manifestar.')
      }
    })
  }

  return (
    <Modal
      title={tipo ? TIPO_MANIFESTACAO_LABEL[tipo] : 'Manifestação'}
      open={documento != null && tipo != null}
      onCancel={onClose}
      onOk={handleOk}
      okText="Enviar à SEFAZ"
      cancelText="Voltar"
      confirmLoading={manifestar.isPending}
      destroyOnHidden
    >
      <p>NF-e {documento ? formatarChave(documento.chaveAcesso) : ''}</p>
      <Form form={form} name="manifestarDfeForm" layout="vertical">
        {exigeJustificativa ? (
          <Form.Item
            name="justificativa"
            label="Justificativa"
            rules={[
              { required: true, message: 'Informe a justificativa' },
              { min: JUSTIFICATIVA_MIN, message: `Mínimo de ${JUSTIFICATIVA_MIN} caracteres` },
              { max: JUSTIFICATIVA_MAX, message: `Máximo de ${JUSTIFICATIVA_MAX} caracteres` },
            ]}
          >
            <Input.TextArea rows={3} maxLength={JUSTIFICATIVA_MAX} showCount />
          </Form.Item>
        ) : (
          <p>Confirma o envio deste evento à SEFAZ?</p>
        )}
      </Form>
    </Modal>
  )
}
