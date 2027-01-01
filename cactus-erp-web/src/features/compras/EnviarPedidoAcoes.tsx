import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App, Button, Form, Input, Modal } from 'antd'
import { FilePdfOutlined, MailOutlined } from '@ant-design/icons'
import { comprasApi } from '@shared/api/httpClients'
import { baixarArquivo } from '@shared/api/download'
import type { PedidoCompraResponse } from './types'

/** PDF do pedido e envio por e-mail ao fornecedor. */
export default function EnviarPedidoAcoes({ pedido, podeEnviar }: { pedido: PedidoCompraResponse; podeEnviar: boolean }) {
  const { message } = App.useApp()
  const cliente = useQueryClient()
  const [aberto, setAberto] = useState(false)
  const [baixando, setBaixando] = useState(false)
  const [form] = Form.useForm<{ destinatario?: string; mensagem?: string }>()
  const enviar = useMutation({
    mutationFn: async (corpo: { destinatario?: string; mensagem?: string }) =>
      (await comprasApi.post<PedidoCompraResponse>(`/api/v1/pedidos/${pedido.id}/email`, corpo)).data,
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['compras-pedidos'] }),
  })
  const emAberto = pedido.situacao === 'ENVIADO' || pedido.situacao === 'PARCIALMENTE_RECEBIDO'

  async function baixar() {
    setBaixando(true)
    try {
      await baixarArquivo(comprasApi, `/api/v1/pedidos/${pedido.id}/pdf`, `pedido-compra-${pedido.id}.pdf`)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao gerar o PDF.')
    } finally {
      setBaixando(false)
    }
  }

  async function confirmar() {
    const valores = await form.validateFields()
    try {
      const atualizado = await enviar.mutateAsync(valores)
      message.success(`Pedido enviado para ${atualizado.emailEnviadoPara}.`)
      setAberto(false)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao enviar o e-mail.')
    }
  }

  return (
    <>
      <Button icon={<FilePdfOutlined />} loading={baixando} disabled={pedido.itens.length === 0} onClick={baixar}>
        PDF
      </Button>
      {emAberto && podeEnviar && (
        <Button icon={<MailOutlined />} onClick={() => setAberto(true)}>
          Enviar por e-mail
        </Button>
      )}
      <Modal
        title="Enviar pedido ao fornecedor"
        open={aberto}
        onCancel={() => setAberto(false)}
        onOk={confirmar}
        okText="Enviar"
        cancelText="Voltar"
        confirmLoading={enviar.isPending}
        destroyOnHidden
      >
        <Form form={form} layout="vertical" preserve={false}>
          <Form.Item
            name="destinatario"
            label="Destinatário"
            extra="Em branco, usa o e-mail do cadastro do fornecedor."
            rules={[{ type: 'email', message: 'E-mail inválido' }]}
          >
            <Input maxLength={150} />
          </Form.Item>
          <Form.Item name="mensagem" label="Mensagem">
            <Input.TextArea rows={3} maxLength={1000} />
          </Form.Item>
        </Form>
      </Modal>
    </>
  )
}
