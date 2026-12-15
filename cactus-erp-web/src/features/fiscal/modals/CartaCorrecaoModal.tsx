import { Alert, App, Form, Input, Modal } from 'antd'
import { useEnviarCartaCorrecao } from '../queries'

interface CartaCorrecaoModalProps {
  open: boolean
  notaId: number
  onClose: () => void
}

/**
 * Evento 110110 na SEFAZ. Texto de 15 a 1000 caracteres (revalidado pelo backend). A carta não altera a nota e a SEFAZ
 * recusa correção de valor, destinatário, data ou quantidade — a rejeição volta registrada, com o cStat.
 */
export default function CartaCorrecaoModal({ open, notaId, onClose }: CartaCorrecaoModalProps) {
  const { message } = App.useApp()
  const [form] = Form.useForm<{ texto: string }>()
  const enviar = useEnviarCartaCorrecao(notaId)

  const handleOk = () => {
    form.validateFields().then(
      async ({ texto }) => {
        try {
          const carta = await enviar.mutateAsync({ texto: texto.trim() })
          if (carta.situacao === 'HOMOLOGADA') {
            message.success('Carta de correção registrada na SEFAZ.')
            form.resetFields()
            onClose()
          } else {
            message.error(`A SEFAZ rejeitou a carta: ${carta.mensagemSefaz ?? carta.codigoStatusSefaz}`)
          }
        } catch (erro) {
          message.error(erro instanceof Error ? erro.message : 'Falha ao enviar a carta de correção.')
        }
      },
      () => undefined,
    )
  }

  return (
    <Modal
      title="Carta de correção"
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Enviar à SEFAZ"
      cancelText="Voltar"
      confirmLoading={enviar.isPending}
      destroyOnHidden
    >
      <Alert
        type="info"
        showIcon
        style={{ marginBottom: 16 }}
        title="O que a carta pode corrigir"
        description="Erros que não mudam valor, destinatário, data de emissão ou quantidade (ex.: complemento do endereço, dados do transportador). Até 20 cartas por nota; a última prevalece sobre as anteriores nos mesmos campos."
      />
      <Form form={form} name="cartaCorrecaoForm" layout="vertical">
        <Form.Item
          name="texto"
          label="Correção"
          rules={[
            { required: true, whitespace: true, message: 'Descreva a correção' },
            { min: 15, max: 1000, message: 'Entre 15 e 1000 caracteres' },
          ]}
        >
          <Input.TextArea rows={4} maxLength={1000} showCount />
        </Form.Item>
      </Form>
    </Modal>
  )
}
