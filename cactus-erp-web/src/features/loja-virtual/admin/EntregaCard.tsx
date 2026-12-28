import { useEffect } from 'react'
import { App, Button, Card, Form, Input, InputNumber, Space, Switch, Typography } from 'antd'
import { MinusCircleOutlined, PlusOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { lojaApi } from '@shared/api/httpClients'

interface Entrega {
  pedidoMinimo?: number | null
  tempoEntregaMin?: number | null
  tempoRetiradaMin?: number | null
  somenteBairro: boolean
  bairros: { bairro: string; taxa: number; tempoMinutos?: number | null }[]
}

export default function EntregaCard({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const url = `/api/v1/lojas/${lojaId}/configuracao/entrega`
  const chave = ['loja-entrega', lojaId]
  const { data, isLoading } = useQuery({ queryKey: chave, queryFn: async () => (await lojaApi.get<Entrega>(url)).data })
  const [form] = Form.useForm<Entrega>()
  useEffect(() => {
    if (data) form.setFieldsValue(data)
  }, [data, form])
  const salvar = useMutation({
    mutationFn: async (v: Entrega) => (await lojaApi.put<Entrega>(url, v)).data,
    onSuccess: (v) => queryClient.setQueryData(chave, v),
  })

  async function enviar() {
    const valores = await form.validateFields()
    try {
      await salvar.mutateAsync(valores)
      message.success('Entrega salva.')
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao salvar.')
    }
  }

  return (
    <Card title="Delivery: entrega e retirada" loading={isLoading} style={{ marginTop: 16 }}>
      <Typography.Paragraph type="secondary">
        Campos vazios não mudam nada. A retirada na loja é ligada no formulário de configuração acima.
      </Typography.Paragraph>
      <Form form={form} name="entregaLojaForm" layout="vertical" disabled={!podeGerenciar}>
        <Space wrap align="start">
          <Form.Item name="pedidoMinimo" label="Pedido mínimo (R$)">
            <InputNumber min={0} precision={2} decimalSeparator="," />
          </Form.Item>
          <Form.Item name="tempoEntregaMin" label="Tempo de entrega (min)">
            <InputNumber min={1} max={10080} precision={0} />
          </Form.Item>
          <Form.Item name="tempoRetiradaMin" label="Tempo para retirada (min)">
            <InputNumber min={1} max={10080} precision={0} />
          </Form.Item>
        </Space>
        <Form.Item name="somenteBairro" label="Entregar somente nos bairros abaixo (sem frete por CEP)" valuePropName="checked">
          <Switch />
        </Form.Item>
        <Form.List name="bairros">
          {(bairros, { add, remove }) => (
            <>
              {bairros.map((b) => (
                <Space key={b.key} style={{ display: 'flex', marginBottom: 8 }} wrap>
                  <Form.Item name={[b.name, 'bairro']} rules={[{ required: true, message: 'Informe o bairro' }]} noStyle>
                    <Input placeholder="Bairro" maxLength={80} />
                  </Form.Item>
                  <Form.Item name={[b.name, 'taxa']} rules={[{ required: true, message: 'Informe a taxa' }]} noStyle>
                    <InputNumber min={0} precision={2} decimalSeparator="," placeholder="Taxa (R$)" />
                  </Form.Item>
                  <Form.Item name={[b.name, 'tempoMinutos']} noStyle>
                    <InputNumber min={1} max={10080} precision={0} placeholder="Minutos" />
                  </Form.Item>
                  <MinusCircleOutlined onClick={() => podeGerenciar && remove(b.name)} />
                </Space>
              ))}
              <Button type="dashed" icon={<PlusOutlined />} onClick={() => add({})}>
                Bairro
              </Button>
            </>
          )}
        </Form.List>
      </Form>
      <Button type="primary" onClick={enviar} loading={salvar.isPending} disabled={!podeGerenciar} style={{ marginTop: 16 }}>
        Salvar entrega
      </Button>
    </Card>
  )
}
