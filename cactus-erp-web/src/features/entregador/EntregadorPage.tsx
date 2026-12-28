import { useState } from 'react'
import { useParams } from 'react-router-dom'
import { useMutation, useQuery } from '@tanstack/react-query'
import { Alert, App, Button, Card, Empty, Flex, Input, Spin, Typography } from 'antd'
import axios from 'axios'
import { env } from '@shared/config/env'
import { moeda } from '@shared/format/moeda'

/** Cliente sem o token do ERP: a credencial desta página é o token do link. */
const api = axios.create({ baseURL: env.lojaApiUrl })

interface Entrega {
  pedidoId: number
  situacao: string
  cliente: string
  telefone: string | null
  endereco: string
  formaPagamento: string
  valorTotal: number
  trocoPara: number | null
  itens: { nome: string; quantidade: number; opcoes: string[]; observacao: string | null }[]
}

export default function EntregadorPage() {
  const { token } = useParams()
  const { data, isLoading, isError, refetch } = useQuery({
    queryKey: ['entregas', token],
    queryFn: async () =>
      (await api.get<{ entregador: string; loja: string; entregas: Entrega[] }>(`/api/v1/entregas/${token}`)).data,
    refetchInterval: 30_000,
    retry: false,
  })

  if (isLoading) return <Spin style={{ display: 'block', marginTop: 48 }} />
  if (isError || !data) {
    return <Alert type="error" style={{ margin: 16 }} title="Link inválido ou expirado. Peça um novo à loja." />
  }

  return (
    <Flex vertical gap={12} style={{ padding: 12, maxWidth: 520, margin: '0 auto' }}>
      <Typography.Title level={4} style={{ margin: 0 }}>
        {data.loja} · {data.entregador}
      </Typography.Title>
      {data.entregas.length === 0 && <Empty description="Nenhuma entrega no momento" />}
      {data.entregas.map((e) => (
        <CartaoEntrega key={e.pedidoId} token={token!} entrega={e} aoMudar={refetch} />
      ))}
    </Flex>
  )
}

function CartaoEntrega({ token, entrega: e, aoMudar }: { token: string; entrega: Entrega; aoMudar: () => unknown }) {
  const { message } = App.useApp()
  const [codigo, setCodigo] = useState('')
  const acao = useMutation({
    mutationFn: async (caminho: 'saiu' | 'entregue') =>
      api.post(`/api/v1/entregas/${token}/pedidos/${e.pedidoId}/${caminho}`, caminho === 'entregue' ? { codigo } : undefined),
    onSuccess: () => aoMudar(),
    onError: (erro) =>
      message.error((axios.isAxiosError<{ detail?: string }>(erro) && erro.response?.data.detail) || 'Falha. Tente de novo.'),
  })
  const naEntrega = e.formaPagamento === 'DINHEIRO' || e.formaPagamento === 'MAQUININHA'

  return (
    <Card title={`Pedido #${e.pedidoId}`}>
      <p>
        <strong>{e.cliente}</strong>
        {e.telefone && (
          <>
            {' · '}
            <a href={`tel:${e.telefone}`}>{e.telefone}</a>
          </>
        )}
      </p>
      <p>
        <a href={`https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(e.endereco)}`} target="_blank" rel="noreferrer">
          {e.endereco}
        </a>
      </p>
      {e.itens.map((i, n) => (
        <div key={n}>
          {Number(i.quantidade)}x {i.nome}
          {i.opcoes.length > 0 && ` (${i.opcoes.join(', ')})`}
          {i.observacao && ` · ${i.observacao}`}
        </div>
      ))}
      <p>
        {naEntrega
          ? `Cobrar ${moeda(e.valorTotal)} ${e.formaPagamento === 'DINHEIRO' ? 'em dinheiro' : 'na maquininha'}`
          : 'Já pago'}
        {e.trocoPara ? ` · troco para ${moeda(e.trocoPara)}` : ''}
      </p>
      {e.situacao !== 'ENVIADO' ? (
        <Button block type="primary" size="large" loading={acao.isPending} onClick={() => acao.mutate('saiu')}>
          Saí para entrega
        </Button>
      ) : (
        <Flex gap={8}>
          <Input
            size="large"
            inputMode="numeric"
            maxLength={4}
            placeholder="Código do cliente"
            value={codigo}
            onChange={(ev) => setCodigo(ev.target.value)}
          />
          <Button type="primary" size="large" disabled={codigo.length < 4} loading={acao.isPending} onClick={() => acao.mutate('entregue')}>
            Entregue
          </Button>
        </Flex>
      )}
    </Card>
  )
}
