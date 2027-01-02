import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { App, Button, Form, Input, Modal, Space, Tooltip } from 'antd'
import { MailOutlined, WhatsAppOutlined } from '@ant-design/icons'
import { cadastroBaseApi } from '@shared/api/httpClients'
import { linkWhatsApp, telefoneParaWhatsApp } from '@shared/lib/whatsapp'

interface Contato {
  nome: string
  email?: string
  telefones?: { tipoTelefone?: string; numero: string; principal?: boolean }[]
}

interface Props {
  clienteId: number
  /** Texto do WhatsApp (sem a saudação). */
  textoWhatsApp: string
  /** Sem ele o botão de e-mail não aparece (ex.: falta permissão). */
  enviarEmail?: (destinatario: string, mensagem?: string) => Promise<unknown>
}

/** Botões de WhatsApp (link do aplicativo) e e-mail (servidor) para falar com o cliente. */
export default function ContatoClienteAcoes({ clienteId, textoWhatsApp, enviarEmail }: Props) {
  const { message } = App.useApp()
  const [aberto, setAberto] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [form] = Form.useForm<{ destinatario: string; mensagem?: string }>()
  const { data: cliente } = useQuery({
    queryKey: ['cliente-contato', clienteId],
    queryFn: async () => (await cadastroBaseApi.get<Contato>(`/api/v1/clientes/${clienteId}`)).data,
    retry: false,
  })

  const link = linkWhatsApp(telefoneParaWhatsApp(cliente?.telefones), `Olá, ${cliente?.nome ?? ''}! ${textoWhatsApp}`)

  async function enviar(v: { destinatario: string; mensagem?: string }) {
    setEnviando(true)
    try {
      await enviarEmail!(v.destinatario, v.mensagem)
      message.success('E-mail enviado.')
      setAberto(false)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao enviar o e-mail.')
    } finally {
      setEnviando(false)
    }
  }

  return (
    <Space wrap>
      <Tooltip title={link ? undefined : 'O cliente não tem telefone com DDD no cadastro'}>
        <Button icon={<WhatsAppOutlined />} disabled={!link} href={link ?? undefined} target="_blank" rel="noreferrer">
          WhatsApp
        </Button>
      </Tooltip>
      {enviarEmail && (
        <Button
          icon={<MailOutlined />}
          onClick={() => {
            form.setFieldsValue({ destinatario: cliente?.email ?? '', mensagem: '' })
            setAberto(true)
          }}
        >
          E-mail
        </Button>
      )}
      <Modal
        title="Enviar por e-mail"
        open={aberto}
        onCancel={() => setAberto(false)}
        onOk={() => form.submit()}
        okText="Enviar"
        cancelText="Fechar"
        confirmLoading={enviando}
        forceRender
      >
        <Form form={form} name="emailClienteForm" layout="vertical" onFinish={enviar}>
          <Form.Item name="destinatario" label="Para" rules={[{ required: true, type: 'email', message: 'Informe um e-mail válido' }]}>
            <Input maxLength={150} />
          </Form.Item>
          <Form.Item name="mensagem" label="Mensagem (opcional)">
            <Input.TextArea rows={3} maxLength={1000} />
          </Form.Item>
        </Form>
      </Modal>
    </Space>
  )
}
