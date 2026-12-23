import { useEffect } from 'react'
import { App, DatePicker, Form, Input, InputNumber, Modal, Select, Switch } from 'antd'
import type { Dayjs } from 'dayjs'
import { useCriarCupom, useProdutos, useTodasCategorias } from '../queries'
import { TIPO_CUPOM_LABEL } from '../types'
import type { CupomRequest, TipoCupom } from '../types'

interface Props {
  open: boolean
  lojaId: number
  onClose: () => void
}

interface FormValores extends Omit<CupomRequest, 'validoAte' | 'lojaId'> {
  validoAte?: Dayjs
}

export default function CupomModal({ open, lojaId, onClose }: Props) {
  const { message } = App.useApp()
  const [form] = Form.useForm<FormValores>()
  const criar = useCriarCupom()
  const { data: categorias = [] } = useTodasCategorias(open ? lojaId : undefined)
  const { data: produtos } = useProdutos(open ? lojaId : undefined, 0, 200)
  const tipo = Form.useWatch('tipo', form) as TipoCupom | undefined

  useEffect(() => {
    if (open) {
      form.resetFields()
      form.setFieldsValue({ tipo: 'PERCENTUAL' })
    }
  }, [open, form])

  const handleOk = () => {
    form.validateFields().then(async (valores) => {
      try {
        const request: CupomRequest = {
          ...valores,
          valor: valores.tipo === 'FRETE_GRATIS' ? 0 : valores.valor,
          ...(valores.tipo === 'FRETE_GRATIS' ? { categoriaLojaId: undefined, produtoLojaId: undefined } : {}),
          codigo: valores.codigo.trim().toUpperCase(),
          lojaId,
          validoAte: valores.validoAte?.format('YYYY-MM-DD'),
        }
        await criar.mutateAsync(request)
        message.success('Cupom criado.')
        onClose()
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao criar cupom.')
      }
    })
  }

  return (
    <Modal
      title="Novo cupom"
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Salvar"
      cancelText="Cancelar"
      confirmLoading={criar.isPending}
      destroyOnHidden
      width={520}
    >
      <Form form={form} name="cupomForm" layout="vertical">
        <Form.Item
          name="codigo"
          label="Código"
          tooltip="Código que o cliente digita no checkout. Será gravado em maiúsculas."
          rules={[
            { required: true, whitespace: true, message: 'Informe o código' },
            { max: 40 },
            { pattern: /^[A-Za-z0-9_-]+$/, message: 'Só letras, números, hífen e sublinhado' },
          ]}
        >
          <Input style={{ textTransform: 'uppercase' }} />
        </Form.Item>
        <Form.Item
          name="automatico"
          label="Promoção automática"
          valuePropName="checked"
          tooltip="Aplicada no checkout sem o cliente digitar o código. Não soma com outro cupom: vale o maior desconto."
        >
          <Switch />
        </Form.Item>
        <Form.Item name="tipo" label="Tipo de desconto" tooltip="Frete grátis zera o frete do pedido (vale para o pedido todo; o mínimo e a validade continuam valendo)." rules={[{ required: true, message: 'Informe o tipo' }]}>
          <Select options={Object.entries(TIPO_CUPOM_LABEL).map(([value, label]) => ({ value, label }))} />
        </Form.Item>
        {tipo !== 'FRETE_GRATIS' && (<>
        <Form.Item
          name="valor"
          label={tipo === 'VALOR_FIXO' ? 'Valor do desconto (R$)' : 'Percentual de desconto (%)'}
          rules={[
            { required: true, message: 'Informe o valor' },
            {
              validator: (_, v: number | undefined) =>
                v !== undefined && v !== null && v <= 0
                  ? Promise.reject(new Error('O valor deve ser maior que zero'))
                  : tipo === 'PERCENTUAL' && v !== undefined && v !== null && v > 100
                    ? Promise.reject(new Error('O percentual não pode passar de 100'))
                    : Promise.resolve(),
            },
          ]}
        >
          <InputNumber style={{ width: '100%' }} min={0} precision={2} />
        </Form.Item>
        <Form.Item
          name="categoriaLojaId"
          label="Categoria"
          tooltip="Opcional. Vazio = vale para o pedido todo; escolhida = o desconto e o mínimo contam só os itens dessa categoria."
        >
          <Select
            allowClear
            placeholder="Todas as categorias"
            options={categorias.map((c) => ({ value: c.id, label: c.nome }))}
          />
        </Form.Item>
        <Form.Item
          name="produtoLojaId"
          label="Produto"
          tooltip="Opcional. Escolhido = vale só para esse produto (tem prioridade sobre a categoria)."
        >
          <Select
            allowClear
            showSearch
            optionFilterProp="label"
            placeholder="Todos os produtos"
            options={(produtos?.conteudo ?? []).map((p) => ({ value: p.id, label: p.nome }))}
          />
        </Form.Item>
        </>)}
        <Form.Item name="valorMinimo" label="Subtotal mínimo do pedido (R$)" tooltip="Opcional. Vazio = sem mínimo.">
          <InputNumber style={{ width: '100%' }} min={0} precision={2} />
        </Form.Item>
        <Form.Item name="validoAte" label="Válido até" tooltip="Opcional. Vazio = sem data de expiração.">
          <DatePicker style={{ width: '100%' }} format="DD/MM/YYYY" />
        </Form.Item>
        <Form.Item name="usosMaximos" label="Limite de usos" tooltip="Opcional. Vazio = ilimitado.">
          <InputNumber style={{ width: '100%' }} min={1} precision={0} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
