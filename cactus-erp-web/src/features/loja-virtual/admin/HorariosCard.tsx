import { useEffect } from 'react'
import { App, Button, Card, Form, Input, Select, Space, Switch, Typography } from 'antd'
import { MinusCircleOutlined, PlusOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { lojaApi } from '@shared/api/httpClients'

interface Funcionamento {
  fechadaAgora: boolean
  turnos: { diaSemana: number; abre: string; fecha: string }[]
}

const DIAS = ['Segunda', 'Terça', 'Quarta', 'Quinta', 'Sexta', 'Sábado', 'Domingo'].map((label, i) => ({ value: i + 1, label }))
const obrigatorio = [{ required: true, message: 'Obrigatório' }]

export default function HorariosCard({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const url = `/api/v1/lojas/${lojaId}/configuracao/horarios`
  const chave = ['loja-horarios', lojaId]
  const { data, isLoading } = useQuery({ queryKey: chave, queryFn: async () => (await lojaApi.get<Funcionamento>(url)).data })
  const [form] = Form.useForm<Funcionamento>()
  useEffect(() => {
    // o campo de hora trabalha com HH:mm
    if (data) {
      form.setFieldsValue({ ...data, turnos: data.turnos.map((t) => ({ ...t, abre: t.abre.slice(0, 5), fecha: t.fecha.slice(0, 5) })) })
    }
  }, [data, form])
  const salvar = useMutation({
    mutationFn: async (v: Funcionamento) => (await lojaApi.put<Funcionamento>(url, v)).data,
    onSuccess: (v) => queryClient.setQueryData(chave, v),
  })

  async function enviar() {
    const valores = await form.validateFields()
    try {
      await salvar.mutateAsync(valores)
      message.success('Horários salvos.')
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao salvar.')
    }
  }

  return (
    <Card title="Horário de funcionamento" loading={isLoading} style={{ marginTop: 16 }}>
      <Typography.Paragraph type="secondary">
        Sem nenhum turno, a loja fica sempre aberta. Fechamento menor que a abertura vira a madrugada.
      </Typography.Paragraph>
      <Form form={form} name="horariosLojaForm" layout="vertical" disabled={!podeGerenciar}>
        <Form.Item name="fechadaAgora" label="Fechar agora (não aceita pedidos)" valuePropName="checked">
          <Switch />
        </Form.Item>
        <Form.List name="turnos">
          {(turnos, { add, remove }) => (
            <>
              {turnos.map((t) => (
                <Space key={t.key} style={{ display: 'flex', marginBottom: 8 }}>
                  <Form.Item name={[t.name, 'diaSemana']} rules={obrigatorio} noStyle>
                    <Select options={DIAS} style={{ width: 130 }} placeholder="Dia" />
                  </Form.Item>
                  <Form.Item name={[t.name, 'abre']} rules={obrigatorio} noStyle>
                    <Input type="time" aria-label="Abre" />
                  </Form.Item>
                  <Form.Item name={[t.name, 'fecha']} rules={obrigatorio} noStyle>
                    <Input type="time" aria-label="Fecha" />
                  </Form.Item>
                  <MinusCircleOutlined onClick={() => podeGerenciar && remove(t.name)} />
                </Space>
              ))}
              <Button type="dashed" icon={<PlusOutlined />} onClick={() => add({})}>
                Turno
              </Button>
            </>
          )}
        </Form.List>
      </Form>
      <Button type="primary" onClick={enviar} loading={salvar.isPending} disabled={!podeGerenciar} style={{ marginTop: 16 }}>
        Salvar horários
      </Button>
    </Card>
  )
}
