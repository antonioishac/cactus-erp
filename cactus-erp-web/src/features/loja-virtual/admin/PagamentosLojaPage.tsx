import { useEffect } from 'react'
import { Alert, App, Button, Card, Col, Form, InputNumber, Row, Switch } from 'antd'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import LojaShell from './LojaShell'
import { salvarConfigPagamento, useConfigPagamento, type ConfigPagamento } from './adminApi'

function Formulario({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const { data, isLoading } = useConfigPagamento(lojaId)
  const [form] = Form.useForm<ConfigPagamento>()
  useEffect(() => {
    if (data) form.setFieldsValue(data)
  }, [data, form])
  const salvar = useMutation({
    mutationFn: (v: Omit<ConfigPagamento, 'lojaId'>) => salvarConfigPagamento(lojaId, v),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['loja-config-pag', lojaId] }),
  })
  async function enviar() {
    const v = await form.validateFields()
    try {
      await salvar.mutateAsync(v)
      message.success('Pagamentos atualizados.')
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao salvar.')
    }
  }
  const sw = { valuePropName: 'checked' as const }
  return (
    <Card loading={isLoading}>
      <Form form={form} name="pagamentosForm" layout="vertical" disabled={!podeGerenciar}>
        <Alert type="info" showIcon style={{ marginBottom: 16 }} title="Ao menos uma forma de pagamento precisa ficar ligada." />
        <Row gutter={16}>
          <Col xs={24} md={8}>
            <Form.Item name="pixAtivo" label="PIX" {...sw}>
              <Switch />
            </Form.Item>
            <Form.Item name="naEntregaAtivo" label="Pagar na entrega (dinheiro ou maquininha)" extra="O pedido já entra confirmado, sem pagamento online." {...sw}>
              <Switch />
            </Form.Item>
            <Form.Item name="pixExpiracaoMinutos" label="PIX expira em (minutos)">
              <InputNumber min={5} max={1440} />
            </Form.Item>
          </Col>
          <Col xs={24} md={8}>
            <Form.Item name="cartaoAtivo" label="Cartão de crédito" {...sw}>
              <Switch />
            </Form.Item>
            <Form.Item name="parcelasMax" label="Máximo de parcelas">
              <InputNumber min={1} max={24} />
            </Form.Item>
            <Form.Item name="parcelasSemJuros" label="Parcelas sem juros">
              <InputNumber min={1} max={24} />
            </Form.Item>
            <Form.Item name="jurosMensalPercent" label="Juros mensal acima disso (%)">
              <InputNumber min={0} max={20} step={0.1} />
            </Form.Item>
            <Form.Item name="parcelaMinima" label="Parcela mínima (R$)">
              <InputNumber min={1} step={1} />
            </Form.Item>
          </Col>
          <Col xs={24} md={8}>
            <Form.Item name="boletoAtivo" label="Boleto" {...sw}>
              <Switch />
            </Form.Item>
            <Form.Item name="boletoVencimentoDias" label="Vencimento do boleto (dias)">
              <InputNumber min={1} max={30} />
            </Form.Item>
            <Form.Item name="antifraudeValorAnalise" label="Antifraude: enviar para análise a partir de (R$)">
              <InputNumber min={0.01} />
            </Form.Item>
            <Form.Item name="antifraudeValorRecusa" label="Antifraude: recusar a partir de (R$)">
              <InputNumber min={0.01} />
            </Form.Item>
          </Col>
        </Row>
        <Button type="primary" onClick={enviar} loading={salvar.isPending} disabled={!podeGerenciar}>
          Salvar pagamentos
        </Button>
      </Form>
    </Card>
  )
}

export default function PagamentosLojaPage() {
  return (
    <LojaShell titulo="Formas de pagamento" descricao="Ligue ou desligue PIX, cartão e boleto e defina parcelas e juros.">
      {(ctx) => <Formulario {...ctx} />}
    </LojaShell>
  )
}
