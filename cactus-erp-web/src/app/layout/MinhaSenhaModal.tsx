import { App, Form, Input, Modal } from 'antd'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { segurancaApi } from '@shared/api/httpClients'

interface Props {
  open: boolean
  onClose: () => void
  /** Senha provisória: não dá para fechar sem trocar. */
  obrigatorio?: boolean
}

interface Valores {
  senhaAtual: string
  novaSenha: string
  confirmacao: string
}

/** O próprio usuário troca a senha (`POST /api/v1/auth/minha-senha`), provando a atual. */
export default function MinhaSenhaModal({ open, onClose, obrigatorio = false }: Props) {
  const queryClient = useQueryClient()
  const { message } = App.useApp()
  const [form] = Form.useForm<Valores>()
  const alterar = useMutation({
    mutationFn: (v: Valores) =>
      segurancaApi.post('/api/v1/auth/minha-senha', {
        senhaAtual: v.senhaAtual,
        novaSenha: v.novaSenha,
      }),
  })

  const handleOk = () => {
    form.validateFields().then(
      async (valores) => {
        try {
          await alterar.mutateAsync(valores)
          message.success('Senha alterada.')
          queryClient.invalidateQueries({ queryKey: ['auth', 'me'] })
          form.resetFields()
          onClose()
        } catch (erro) {
          message.error(erro instanceof Error ? erro.message : 'Falha ao alterar a senha.')
        }
      },
      () => undefined,
    ) // validação do formulário já mostra o erro no campo
  }

  return (
    <Modal
      title={obrigatorio ? 'Troque a senha provisória para continuar' : 'Alterar minha senha'}
      closable={!obrigatorio}
      mask={{ closable: !obrigatorio }}
      keyboard={!obrigatorio}
      cancelButtonProps={{ style: obrigatorio ? { display: 'none' } : undefined }}
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Alterar"
      cancelText="Cancelar"
      confirmLoading={alterar.isPending}
      destroyOnHidden
    >
      <Form form={form} name="minhaSenhaForm" layout="vertical">
        <Form.Item
          name="senhaAtual"
          label="Senha atual"
          rules={[{ required: true, message: 'Informe a senha atual' }]}
        >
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
