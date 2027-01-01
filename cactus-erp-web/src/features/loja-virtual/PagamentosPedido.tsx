import { useState } from 'react'
import { App, Button, Card, Form, Input, InputNumber, Modal, Space, Table, Tag } from 'antd'
import dayjs from 'dayjs'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { lojaApi } from '@shared/api/httpClients'
import { moeda } from '@shared/format/moeda'
import { FORMA_PAGAMENTO_LOJA_LABEL } from './types'
import type { FormaPagamentoLoja } from './types'

export interface PagamentoPedidoResponse {
  id: number
  gateway: string
  formaPagamento: FormaPagamentoLoja
  valor: number
  situacao:
    'PENDENTE' | 'EM_ANALISE' | 'APROVADO' | 'RECUSADO' | 'EXPIRADO' | 'CANCELADO' | 'REEMBOLSADO'
  expiraEm?: string | null
  motivoRecusa?: string | null
  valorReembolsado: number
}

const SITUACAO: Record<PagamentoPedidoResponse['situacao'], [string, string]> = {
  PENDENTE: ['Aguardando', 'gold'],
  EM_ANALISE: ['Em análise', 'orange'],
  APROVADO: ['Aprovado', 'success'],
  RECUSADO: ['Recusado', 'error'],
  EXPIRADO: ['Expirado', 'default'],
  CANCELADO: ['Cancelado', 'default'],
  REEMBOLSADO: ['Reembolsado', 'purple'],
}

/** Cobranças do pedido no gateway: reembolso (total ou parcial) e decisão dos pagamentos retidos pelo antifraude. */
export default function PagamentosPedido({
  pedidoId,
  podeGerenciar,
}: {
  pedidoId: number
  podeGerenciar: boolean
}) {
  const { message, modal } = App.useApp()
  const queryClient = useQueryClient()
  const chave = ['loja-pagamentos-pedido', pedidoId]
  const { data, isLoading, error } = useQuery({
    queryKey: chave,
    queryFn: async () =>
      (await lojaApi.get<PagamentoPedidoResponse[]>(`/api/v1/pagamentos/pedido/${pedidoId}`)).data,
  })
  const [reembolsando, setReembolsando] = useState<PagamentoPedidoResponse>()
  const [form] = Form.useForm<{ valor: number }>()

  // o pedido também muda (análise aprovada o paga), por isso tudo é recarregado, com erro ou não
  const atualizar = () => queryClient.invalidateQueries()
  const reembolsar = useMutation({
    mutationFn: (v: { pagamento: PagamentoPedidoResponse; valor: number }) =>
      // jaReembolsado: o servidor recusa se outro reembolso já saiu desde que a tela foi carregada
      lojaApi.post(`/api/v1/pagamentos/${v.pagamento.id}/reembolso`, {
        valor: v.valor,
        jaReembolsado: v.pagamento.valorReembolsado,
      }),
    onSettled: atualizar,
  })
  const decidir = useMutation({
    mutationFn: (v: { id: number; aprovar: boolean; motivo?: string }) =>
      lojaApi.post(`/api/v1/pagamentos/${v.id}/analise`, { aprovar: v.aprovar, motivo: v.motivo }),
    onSettled: atualizar,
  })

  async function executar(acao: () => Promise<unknown>, sucesso: string) {
    try {
      await acao()
      message.success(sucesso)
      return true
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha na operação.')
      return false
    }
  }

  const saldo = (p: PagamentoPedidoResponse) =>
    Math.round((p.valor - p.valorReembolsado) * 100) / 100

  async function confirmarReembolso() {
    if (!reembolsando) return
    const { valor } = await form.validateFields()
    if (
      await executar(
        () => reembolsar.mutateAsync({ pagamento: reembolsando, valor }),
        'Reembolso enviado ao comprador.',
      )
    ) {
      setReembolsando(undefined)
    }
  }

  function decisao(p: PagamentoPedidoResponse, aprovar: boolean) {
    let motivo = ''
    modal.confirm({
      title: aprovar ? 'Aprovar o pagamento?' : 'Recusar o pagamento?',
      content: aprovar ? (
        'O pedido será marcado como pago.'
      ) : (
        <Input.TextArea
          rows={3}
          maxLength={200}
          placeholder="Motivo (opcional)"
          onChange={(e) => (motivo = e.target.value)}
        />
      ),
      okText: aprovar ? 'Aprovar' : 'Recusar',
      okButtonProps: { danger: !aprovar },
      cancelText: 'Voltar',
      onOk: () =>
        executar(() => decidir.mutateAsync({ id: p.id, aprovar, motivo }), 'Decisão registrada.'),
    })
  }

  if (!error && !isLoading && !data?.length) return null

  return (
    <Card title="Pagamentos">
      {error ? (
        'Não foi possível carregar os pagamentos.'
      ) : (
        <Table<PagamentoPedidoResponse>
          rowKey="id"
          loading={isLoading}
          dataSource={data}
          pagination={false}
          scroll={{ x: true }}
          columns={[
            {
              title: 'Forma',
              dataIndex: 'formaPagamento',
              render: (f: FormaPagamentoLoja) => FORMA_PAGAMENTO_LOJA_LABEL[f],
            },
            { title: 'Valor', dataIndex: 'valor', align: 'right', render: (v: number) => moeda(v) },
            {
              title: 'Reembolsado',
              dataIndex: 'valorReembolsado',
              align: 'right',
              render: (v: number) => (v ? moeda(v) : '—'),
            },
            {
              title: 'Situação',
              render: (_, p) => (
                <>
                  <Tag color={SITUACAO[p.situacao][1]}>{SITUACAO[p.situacao][0]}</Tag>
                  {p.situacao === 'PENDENTE' && p.expiraEm && (
                    <div>vence {dayjs(p.expiraEm).format('DD/MM HH:mm')}</div>
                  )}
                  {p.motivoRecusa && <div>{p.motivoRecusa}</div>}
                </>
              ),
            },
            { title: 'Gateway', dataIndex: 'gateway' },
            {
              title: '',
              align: 'right',
              render: (_, p) =>
                podeGerenciar && (
                  <Space>
                    {p.situacao === 'EM_ANALISE' && (
                      <>
                        <Button size="small" onClick={() => decisao(p, true)}>
                          Aprovar
                        </Button>
                        <Button size="small" danger onClick={() => decisao(p, false)}>
                          Recusar
                        </Button>
                      </>
                    )}
                    {p.situacao === 'APROVADO' && (
                      <Button
                        size="small"
                        danger
                        onClick={() => {
                          form.setFieldsValue({ valor: saldo(p) })
                          setReembolsando(p)
                        }}
                      >
                        Reembolsar
                      </Button>
                    )}
                  </Space>
                ),
            },
          ]}
        />
      )}
      <Modal
        title="Reembolsar pagamento"
        open={!!reembolsando}
        onCancel={() => setReembolsando(undefined)}
        onOk={confirmarReembolso}
        okText="Reembolsar"
        okButtonProps={{ danger: true }}
        cancelText="Voltar"
        confirmLoading={reembolsar.isPending}
        forceRender
      >
        <p>
          O dinheiro volta ao comprador pelo gateway. O pedido não é cancelado nem o estoque é
          devolvido.
        </p>
        <Form form={form} name="reembolsoForm" layout="vertical">
          <Form.Item
            name="valor"
            label={reembolsando ? `Valor (saldo ${moeda(saldo(reembolsando))})` : 'Valor'}
            rules={[{ required: true, message: 'Informe o valor' }]}
          >
            <InputNumber
              min={0.01}
              max={reembolsando ? saldo(reembolsando) : undefined}
              precision={2}
              decimalSeparator=","
              prefix="R$"
              style={{ width: 200 }}
            />
          </Form.Item>
        </Form>
      </Modal>
    </Card>
  )
}
