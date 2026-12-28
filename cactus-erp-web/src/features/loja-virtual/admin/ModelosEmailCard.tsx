import { useEffect, useState } from 'react'
import { App, Button, Card, Form, Input, Select } from 'antd'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { buscarModelosEmail, salvarModelosEmail } from './adminApi'

const ROTULOS: Record<string, string> = {
  PEDIDO_CRIADO: 'Pedido recebido',
  PEDIDO_PAGO: 'Pagamento confirmado',
  PEDIDO_ENVIADO: 'Pedido enviado',
  PEDIDO_ENTREGUE: 'Pedido entregue',
  PEDIDO_CANCELADO: 'Pedido cancelado',
  DEVOLUCAO_SOLICITADA: 'Devolução solicitada',
  DEVOLUCAO_APROVADA: 'Devolução aprovada',
  DEVOLUCAO_RECUSADA: 'Devolução não aprovada',
  DEVOLUCAO_CONCLUIDA: 'Devolução concluída',
  CARRINHO_ABANDONADO: 'Carrinho abandonado',
}

export default function ModelosEmailCard({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const chave = ['loja-modelos-email', lojaId]
  const { data, isLoading } = useQuery({ queryKey: chave, queryFn: () => buscarModelosEmail(lojaId) })
  const [evento, setEvento] = useState('PEDIDO_CRIADO')
  const [form] = Form.useForm<{ assunto?: string; texto?: string }>()
  const modelo = data?.find((m) => m.evento === evento)
  useEffect(() => {
    form.setFieldsValue({ assunto: modelo?.assunto ?? '', texto: modelo?.texto ?? '' })
  }, [modelo, form])
  const salvar = useMutation({
    mutationFn: (v: { assunto?: string; texto?: string }) => salvarModelosEmail(lojaId, [{ evento, ...v }]),
    onSuccess: (lista) => {
      queryClient.setQueryData(chave, lista)
      message.success('Texto do e-mail salvo.')
    },
    onError: (e) => message.error(e instanceof Error ? e.message : 'Falha ao salvar.'),
  })
  return (
    <Card title="Textos dos e-mails" loading={isLoading} style={{ marginTop: 16 }}>
      <Select
        aria-label="Evento do e-mail"
        value={evento}
        onChange={setEvento}
        style={{ width: '100%', maxWidth: 360, marginBottom: 16 }}
        options={data?.map((m) => ({ value: m.evento, label: ROTULOS[m.evento] ?? m.evento }))}
      />
      <Form form={form} name="modeloEmailForm" layout="vertical" disabled={!podeGerenciar} onFinish={(v) => salvar.mutate(v)}>
        <Form.Item name="assunto" label="Assunto" extra="Deixe vazio para usar o padrão.">
          <Input maxLength={150} placeholder={modelo?.assuntoPadrao} />
        </Form.Item>
        <Form.Item
          name="texto"
          label="Texto de abertura"
          extra="Texto puro. Variáveis: {nome}, {pedido} e {loja} (no carrinho abandonado, só {loja}). Itens, totais e botão entram automaticamente."
        >
          <Input.TextArea rows={5} maxLength={2000} showCount placeholder={modelo?.textoPadrao} />
        </Form.Item>
        <Button type="primary" htmlType="submit" loading={salvar.isPending}>
          Salvar texto
        </Button>
      </Form>
    </Card>
  )
}
