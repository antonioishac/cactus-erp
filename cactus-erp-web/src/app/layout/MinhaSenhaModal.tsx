import { App, Form, Input, Modal } from 'antd'
import { useMutation } from '@tanstack/react-query'
import { segurancaApi } from '@shared/api/httpClients'

interface Props {
  open: boolean
  onClose: () => void
}

interface Valores {
  senhaAtual: string
  novaSenha: string
  confirmacao: string
}

/** O próprio usuário troca a senha (`POST /api/v1/auth/minha-senha`), provando a atual. */
export default function MinhaSenhaModal({ open, onClose }: Props) {
  const { message } = App.useApp()
  const [form] = Form.useForm<Valores>()
  const alterar = useMutation({
    mutationFn: (v: Valores) =>
      segurancaApi.post('/api/v1/auth/minha-senha', { senhaAtual: v.senhaAtual, novaSenha: v.novaSenha }),
  })

  const handleOk = () => {
    form.validateFields().then(async (valores) => {
      try {
        await alterar.mutateAsync(valores)
        message.success('Senha alterada.')
        form.resetFields()
        onClose()
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao alterar a senha.')
      }
    })
  }

  return (
    <Modal
      title="Alterar minha senha"
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Alterar"
      cancelText="Cancelar"
      confirmLoading={alterar.isPending}
      destroyOnHidden
    >
      <Form form={form} name="minhaSenhaForm" layout="vertical">
        <Form.Item name="senhaAtual" label="Senha atual" rules={[{ required: true, message: 'Informe a senha atual' }]}>
          <Input.Password autoComplete="current-password" />
        </Form.Item>
        <Form.Item
          name="novaSenha"
          label="Nova senha"
          rules={[
            { required: true, message: 'Informe a nova senha' },
            { min: 8, message: 'A senha precisa ter pelo menos 8 caracteres' },
          ]}
        >
          <Input.Password autoComplete="new-password" />
        </Form.Item>
        <Form.Item
          name="confirmacao"
          label="Confirmar nova senha"
          dependencies={['novaSenha']}
          rules={[
            { required: true, message: 'Confirme a nova senha' },
            ({ getFieldValue }) => ({
              validator: (_, value) =>
                !value || value === getFieldValue('novaSenha')
                  ? Promise.resolve()
                  : Promise.reject(new Error('As senhas não coincidem')),
            }),
          ]}
        >
          <Input.Password autoComplete="new-password" />
        </Form.Item>
      </Form>
    </Modal>
  )
}
