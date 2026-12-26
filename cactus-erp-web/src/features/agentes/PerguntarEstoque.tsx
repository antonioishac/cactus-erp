import { useMutation } from '@tanstack/react-query'
import { Alert, App, Card, Input, Typography } from 'antd'
import { perguntarAoEstoque } from './api'

/** Pergunta em texto sobre o estoque; sem IA o serviço responde por regras e avisa. */
export function PerguntarEstoque() {
  const { message } = App.useApp()
  const perguntar = useMutation({
    mutationFn: perguntarAoEstoque,
    onError: () => message.error('Não foi possível responder agora.'),
  })
  return (
    <Card>
      <Typography.Paragraph type="secondary">
        Pergunte sobre saldo, disponível, mais vendidos, ponto de pedido ou vencimentos. Só consulta, com as suas permissões.
      </Typography.Paragraph>
      <Input.Search
        maxLength={300}
        enterButton="Perguntar"
        loading={perguntar.isPending}
        placeholder="Ex.: o que vence em 15 dias?"
        onSearch={(texto) => texto.trim() && perguntar.mutate(texto.trim())}
      />
      {perguntar.data && (
        <>
          {perguntar.data.aviso && <Alert type="info" showIcon style={{ marginTop: 12 }} title={perguntar.data.aviso} />}
          <Typography.Paragraph style={{ whiteSpace: 'pre-wrap', marginTop: 12 }}>{perguntar.data.resposta}</Typography.Paragraph>
        </>
      )}
    </Card>
  )
}
