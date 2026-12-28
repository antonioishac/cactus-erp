import { App, Button, Card, Flex, Form, Input, InputNumber, Switch, Typography } from 'antd'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { lojaApi } from '@shared/api/httpClients'

const { Text } = Typography

interface Automacao {
  tipo: string
  ativa: boolean
  titulo: string
  texto: string
  prazo: number
  enviados: number
  abertos: number
}

const TIPOS: Record<string, { nome: string; prazo: string }> = {
  CARRINHO_ABANDONADO: { nome: 'Carrinho abandonado', prazo: 'Horas parado' },
  INATIVO: { nome: 'Cliente sem comprar', prazo: 'Dias sem pedido' },
  BOAS_VINDAS: { nome: 'Boas-vindas (primeira compra)', prazo: 'Horas após a compra' },
  AVALIACAO: { nome: 'Pedir avaliação', prazo: 'Horas após a entrega' },
  CUPOM_VENCENDO: { nome: 'Cupom vencendo', prazo: 'Dias antes de vencer' },
}

export default function AutomacoesPushCard({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const cliente = useQueryClient()
  const url = `/api/v1/lojas/${lojaId}/push/automacoes`
  const { data: automacoes = [], isLoading } = useQuery({
    queryKey: ['push-automacoes', lojaId],
    queryFn: async () => (await lojaApi.get<Automacao[]>(url)).data,
  })
  const salvar = useMutation({
    mutationFn: ({ tipo, ...dados }: Automacao) => lojaApi.put(`${url}/${tipo}`, dados),
    onSuccess: () => {
      message.success('Automação salva.')
      return cliente.invalidateQueries({ queryKey: ['push-automacoes', lojaId] })
    },
    onError: (e) => message.error(e instanceof Error ? e.message : 'Falha na operação.'),
  })

  return (
    <Card title="Automações" loading={isLoading}>
      <Text type="secondary">Começam desligadas. Respeitam o aceite de ofertas, os limites e o horário de silêncio.</Text>
      <Flex vertical gap={12} style={{ marginTop: 12 }}>
        {automacoes.map((a) => (
          <Card key={a.tipo} size="small" title={TIPOS[a.tipo]?.nome ?? a.tipo}
            extra={<Text type="secondary">{a.enviados} enviados · {a.abertos} abertos</Text>}>
            <Form layout="vertical" initialValues={a} disabled={!podeGerenciar}
              onFinish={(v: Automacao) => salvar.mutate({ ...v, tipo: a.tipo })}>
              <Flex gap={12} wrap align="flex-end">
                <Form.Item name="ativa" label="Ligada" valuePropName="checked"><Switch /></Form.Item>
                <Form.Item name="titulo" label="Título" rules={[{ required: true }]} style={{ flex: '1 1 200px' }}>
                  <Input maxLength={100} />
                </Form.Item>
                <Form.Item name="texto" label="Texto" rules={[{ required: true }]} style={{ flex: '2 1 280px' }}>
                  <Input maxLength={250} />
                </Form.Item>
                <Form.Item name="prazo" label={TIPOS[a.tipo]?.prazo ?? 'Prazo'} rules={[{ required: true }]}>
                  <InputNumber min={1} max={365} />
                </Form.Item>
                <Form.Item label=" "><Button htmlType="submit">Salvar</Button></Form.Item>
              </Flex>
            </Form>
          </Card>
        ))}
      </Flex>
    </Card>
  )
}
