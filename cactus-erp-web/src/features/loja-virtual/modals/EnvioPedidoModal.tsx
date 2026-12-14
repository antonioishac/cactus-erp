import { App, Form, Input, Modal } from 'antd'
import { useMarcarPedidoEnviado } from '../queries'
import type { EnvioPedidoRequest } from '../types'

export default function EnvioPedidoModal({ open, pedidoId, onClose }: { open: boolean; pedidoId: number; onClose: () => void }) {
  const { message } = App.useApp()
  const [form] = Form.useForm<EnvioPedidoRequest>()
  const marcarEnviado = useMarcarPedidoEnviado(pedidoId)

  async function handleConfirmar() {
    const valores = await form.validateFields()
    try {
      await marcarEnviado.mutateAsync(valores)
      message.success('Pedido enviado.')
      form.resetFields()
      onClose()
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao marcar o envio.')
    }
  }

  return (
    <Modal
      open={open}
      title="Marcar pedido como enviado"
      okText="Confirmar envio"
      cancelText="Voltar"
      confirmLoading={marcarEnviado.isPending}
      onOk={handleConfirmar}
      onCancel={onClose}
    >
      <Form form={form} name="envioPedidoForm" layout="vertical">
        <Form.Item name="transportadora" label="Transportadora (opcional)" rules={[{ max: 60 }]}>
          <Input />
        </Form.Item>
        <Form.Item name="codigoRastreio" label="Código de rastreio (opcional)" rules={[{ max: 40 }]} extra="O comprador vê o código no acompanhamento e no e-mail de envio.">
          <Input />
        </Form.Item>
      </Form>
    </Modal>
  )
}
