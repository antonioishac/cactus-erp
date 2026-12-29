import { useState } from 'react'
import { useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Flex, Input, InputNumber, Spin, Typography } from 'antd'
import axios from 'axios'
import dayjs from 'dayjs'
import { env } from '@shared/config/env'

/** Cliente sem o token do ERP: a credencial desta página é o token do link. */
const api = axios.create({ baseURL: env.comprasApiUrl })

interface Cotacao {
  descricao: string | null
  prazoEntrega: string | null
  condicoesPagamento: string | null
  expiraEm: string
  respondidoEm: string | null
  itens: { produtoId: number; produto: string; quantidade: number; valorUnitario: number | null }[]
}

function Formulario({ cotacao, token }: { cotacao: Cotacao; token: string }) {
  const { message } = App.useApp()
  const cliente = useQueryClient()
  const [precos, setPrecos] = useState<Record<number, number | null>>(
    Object.fromEntries(cotacao.itens.map((i) => [i.produtoId, i.valorUnitario])),
  )
  const [prazoEntrega, setPrazo] = useState(cotacao.prazoEntrega ?? '')
  const [condicoesPagamento, setCondicoes] = useState(cotacao.condicoesPagamento ?? '')
  const itens = cotacao.itens.flatMap((i) => {
    const valorUnitario = precos[i.produtoId]
    return valorUnitario ? [{ produtoId: i.produtoId, valorUnitario }] : []
  })
  const enviar = useMutation({
    mutationFn: async () =>
      (await api.post<Cotacao>(`/api/v1/publico/cotacao/${token}`, { prazoEntrega, condicoesPagamento, itens })).data,
    onSuccess: (data) => {
      cliente.setQueryData(['cotacao-publica', token], data)
      message.success('Resposta enviada.')
    },
    onError: () => message.error('Não foi possível enviar. O link pode ter expirado.'),
  })

  return (
    <Flex vertical gap={12}>
      {cotacao.respondidoEm && (
        <Alert type="success" title={`Resposta enviada em ${dayjs(cotacao.respondidoEm).format('DD/MM/YYYY HH:mm')}. Você ainda pode alterar.`} />
      )}
      {cotacao.itens.map((item) => (
        <Card key={item.produtoId} size="small">
          <Typography.Text strong>{item.produto}</Typography.Text>
          <div>Quantidade: {item.quantidade}</div>
          <InputNumber
            style={{ width: '100%', marginTop: 8 }}
            min={0}
            precision={4}
            decimalSeparator=","
            prefix="R$"
            placeholder="Preço unitário (deixe vazio se não fornece)"
            value={precos[item.produtoId]}
            onChange={(v) => setPrecos((p) => ({ ...p, [item.produtoId]: v }))}
          />
        </Card>
      ))}
      <label>
        Prazo de entrega
        <Input maxLength={50} value={prazoEntrega} onChange={(e) => setPrazo(e.target.value)} />
      </label>
      <label>
        Condições de pagamento
        <Input maxLength={50} value={condicoesPagamento} onChange={(e) => setCondicoes(e.target.value)} />
      </label>
      <Button type="primary" size="large" disabled={!itens.length} loading={enviar.isPending} onClick={() => enviar.mutate()}>
        Enviar resposta
      </Button>
    </Flex>
  )
}

export default function CotacaoFornecedorPage() {
  const { token = '' } = useParams()
  const { data, isLoading } = useQuery({
    queryKey: ['cotacao-publica', token],
    queryFn: async () => (await api.get<Cotacao>(`/api/v1/publico/cotacao/${token}`)).data,
    retry: false,
  })

  if (isLoading) return <Spin style={{ display: 'block', marginTop: 48 }} />
  if (!data) return <Alert type="error" style={{ margin: 16 }} title="Link inválido ou expirado. Peça um novo ao comprador." />

  return (
    <div style={{ padding: 16, maxWidth: 560, margin: '0 auto' }}>
      <Typography.Title level={4}>Cotação de preços{data.descricao ? ` — ${data.descricao}` : ''}</Typography.Title>
      <Typography.Paragraph type="secondary">Válida até {dayjs(data.expiraEm).format('DD/MM/YYYY HH:mm')}</Typography.Paragraph>
      <Formulario cotacao={data} token={token} />
    </div>
  )
}
