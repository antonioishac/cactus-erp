import { useEffect } from 'react'
import { App, Form, Input, InputNumber, Modal, Select, Space } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { criarUsuario } from '@features/seguranca/api'
import LogoLoja from '../LogoLoja'
import { useAtualizarLoja, useCriarLoja } from '../queries'
import { PLANO_ASSINATURA_LABEL } from '../types'
import type { LojaRequest, LojaResponse } from '../types'

/** Campos só da tela: o acesso do lojista é criado no seguranca-service, não faz parte do pedido da loja. */
interface AcessoLojista {
  loginLojista?: string
  senhaLojista?: string
}

interface Props {
  open: boolean
  valorInicial?: LojaResponse
  onClose: () => void
}

export default function LojaModal({ open, valorInicial, onClose }: Props) {
  const { message } = App.useApp()
  const ehLojista = useAuth().lojaId != null
  const [form] = Form.useForm<LojaRequest & AcessoLojista>()
  const criar = useCriarLoja()
  const atualizar = useAtualizarLoja()
  const salvando = criar.isPending || atualizar.isPending

  useEffect(() => {
    if (open) {
      form.setFieldsValue(valorInicial ?? { planoAssinatura: 'BASICO' })
    }
  }, [open, valorInicial, form])

  const handleOk = () => {
    form.validateFields().then(async (valores) => {
      const { loginLojista, senhaLojista, ...request } = valores
      try {
        if (valorInicial) {
          await atualizar.mutateAsync({ id: valorInicial.id, request })
          message.success('Loja atualizada.')
        } else {
          const loja = await criar.mutateAsync(request)
          message.success('Loja criada.')
          if (loginLojista) {
            try {
              await criarUsuario({
                login: loginLojista,
                senha: senhaLojista,
                nome: request.nome,
                email: request.emailContato,
                ativo: true,
                lojaId: loja.id,
              })
              message.success('Acesso do lojista criado.')
            } catch {
              message.warning('A loja foi criada, mas o acesso do lojista não: crie em Segurança > Usuários.')
            }
          }
        }
        form.resetFields()
        onClose()
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao salvar loja.')
      }
    })
  }

  return (
    <Modal
      title={valorInicial ? 'Editar loja' : 'Nova loja'}
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Salvar"
      cancelText="Cancelar"
      confirmLoading={salvando}
      destroyOnHidden
      width={560}
    >
      <Form form={form} name="lojaForm" layout="vertical">
        <Form.Item name="nome" label="Nome" rules={[{ required: true, message: 'Informe o nome' }, { max: 120 }]}>
          <Input />
        </Form.Item>
        <Form.Item name="razaoSocial" label="Razão social" rules={[{ max: 150 }]}>
          <Input />
        </Form.Item>
        <Form.Item name="cnpj" label="CNPJ" rules={[{ max: 14 }]}>
          <Input maxLength={14} />
        </Form.Item>
        <Form.Item
          name="subdominio"
          label="Subdomínio"
          tooltip="Chave de roteamento white-label — só letras minúsculas, números e hífen."
          rules={[
            { required: true, message: 'Informe o subdomínio' },
            { max: 60 },
            { pattern: /^[a-z0-9-]+$/, message: 'Só letras minúsculas, números e hífen' },
          ]}
        >
          <Input disabled={ehLojista} />
        </Form.Item>
        <Form.Item name="emailContato" label="E-mail de contato" rules={[{ type: 'email' }, { max: 120 }]}>
          <Input />
        </Form.Item>
        <Form.Item name="telefone" label="Telefone" rules={[{ max: 20 }]}>
          <Input />
        </Form.Item>
        <Form.Item name="empresaId" label="Empresa fiscal (ERP)" tooltip="Vincula a filial do Cactus ERP responsável pela emissão fiscal desta loja.">
          <InputNumber style={{ width: '100%' }} min={1} disabled={ehLojista} />
        </Form.Item>
        <Form.Item name="planoAssinatura" label="Plano de assinatura">
          <Select disabled={ehLojista} options={Object.entries(PLANO_ASSINATURA_LABEL).map(([value, label]) => ({ value, label }))} />
        </Form.Item>
        <Form.Item
          name="corPrimaria"
          label="Cor da marca na vitrine"
          tooltip="Formato #rrggbb, por exemplo #1f7a4d. Vazio usa a cor padrão."
          normalize={(v: string) => v.trim() || undefined}
          rules={[{ pattern: /^#[0-9a-fA-F]{6}$/, message: 'Use o formato #rrggbb' }]}
        >
          <Input maxLength={7} placeholder="#1f7a4d" />
        </Form.Item>
        {!valorInicial && !ehLojista && (
          <>
            <Form.Item
              name="loginLojista"
              label="Login do lojista (opcional)"
              tooltip="Cria já o acesso do dono da loja ao painel; ele só enxerga esta loja."
              rules={[{ max: 60 }]}
            >
              <Input autoComplete="off" />
            </Form.Item>
            <Form.Item
              name="senhaLojista"
              label="Senha inicial do lojista"
              dependencies={['loginLojista']}
              rules={[
                ({ getFieldValue }) => ({
                  validator: (_, v?: string) =>
                    !getFieldValue('loginLojista') || (v && v.length >= 8)
                      ? Promise.resolve()
                      : Promise.reject(new Error('Informe uma senha de no mínimo 8 caracteres')),
                }),
              ]}
            >
              <Input.Password autoComplete="new-password" />
            </Form.Item>
          </>
        )}
        {valorInicial && (
          <Form.Item label="Logo" extra="Enviado na hora, sem precisar salvar o formulário.">
            <LogoLoja lojaId={valorInicial.id} />
          </Form.Item>
        )}
        <Form.Item
          name="freteGratisAcima"
          label="Frete grátis acima de (R$)"
          tooltip="Subtotal a partir do qual o frete é grátis. Deixe vazio para não oferecer frete grátis."
        >
          <InputNumber style={{ width: '100%' }} min={0} step={10} precision={2} />
        </Form.Item>
        <Form.Item
          name="pesoPadraoKg"
          label="Peso padrão por item (kg)"
          tooltip="Usado no frete quando nem a variante nem o produto informam peso. Vazio = 0,300 kg."
        >
          <InputNumber style={{ width: '100%' }} min={0} precision={3} />
        </Form.Item>
        <Space.Compact block style={{ marginBottom: 24 }}>
          <Form.Item name="comprimentoPadraoCm" noStyle>
            <InputNumber style={{ width: '33%' }} min={0} precision={1} placeholder="Compr. padrão (cm)" />
          </Form.Item>
          <Form.Item name="larguraPadraoCm" noStyle>
            <InputNumber style={{ width: '33%' }} min={0} precision={1} placeholder="Larg. padrão (cm)" />
          </Form.Item>
          <Form.Item name="alturaPadraoCm" noStyle>
            <InputNumber style={{ width: '34%' }} min={0} precision={1} placeholder="Alt. padrão (cm)" />
          </Form.Item>
        </Space.Compact>
      </Form>
    </Modal>
  )
}
