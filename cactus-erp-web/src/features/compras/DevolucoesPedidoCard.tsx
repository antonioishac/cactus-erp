import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Col, Form, Input, InputNumber, Modal, Row, Select, Table, Tag, Tooltip } from 'antd'
import dayjs from 'dayjs'
import { comprasApi } from '@shared/api/httpClients'
import { moeda } from '@shared/format/moeda'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import { useDepositosAtivos, useLotesParaSelecao } from './queries'
import type { DepositoResumo, PedidoCompraItemResponse } from './types'

interface Devolucao {
  id: number
  dataDevolucao: string
  motivo: string
  valorTotal: number
  valorAbatido: number
  valorCredito: number
  itens: { pedidoCompraItemId: number; quantidade: number }[]
  estornadaEm?: string
  motivoEstorno?: string
}

interface Linha {
  quantidade?: number
  depositoId?: number
  loteId?: number
}

function LinhaDevolucao(props: { item: PedidoCompraItemResponse; index: number; disponivel: number; depositos?: DepositoResumo[] }) {
  const { item, index, disponivel, depositos } = props
  const { data: lotes } = useLotesParaSelecao(item.produtoId)
  const form = Form.useFormInstance()
  const quantidade = Form.useWatch(['itens', index, 'quantidade'], form)
  return (
    <Row gutter={12} align="middle" style={{ marginBottom: 8 }}>
      <Col span={7}>
        <ProdutoResumoCell produtoId={item.produtoId} />
        <div>Pode devolver: {disponivel}</div>
      </Col>
      <Col span={5}>
        <Form.Item name={['itens', index, 'quantidade']} style={{ marginBottom: 0 }}>
          <InputNumber style={{ width: '100%' }} min={0} max={disponivel} precision={3} disabled={disponivel <= 0} placeholder="Quantidade" />
        </Form.Item>
      </Col>
      <Col span={7}>
        <Form.Item name={['itens', index, 'depositoId']} rules={[{ required: !!quantidade, message: 'Selecione o depósito' }]} style={{ marginBottom: 0 }}>
          <Select placeholder="Depósito" options={depositos?.map((d) => ({ value: d.id, label: d.nome }))} />
        </Form.Item>
      </Col>
      <Col span={5}>
        <Form.Item name={['itens', index, 'loteId']} style={{ marginBottom: 0 }}>
          <Select allowClear placeholder="Lote (opcional)" options={lotes?.map((l) => ({ value: l.id, label: l.codigo }))} />
        </Form.Item>
      </Col>
    </Row>
  )
}

interface Props {
  pedidoId: number
  empresaId: number
  itens: PedidoCompraItemResponse[]
  podeDevolver: boolean
}

export default function DevolucoesPedidoCard({ pedidoId, empresaId, itens, podeDevolver }: Props) {
  const { message } = App.useApp()
  const cliente = useQueryClient()
  const [form] = Form.useForm<{ motivo: string; itens: Linha[] }>()
  // a chave nasce ao abrir o modal: reenviar depois de uma falha de rede não devolve duas vezes
  const [chave, setChave] = useState<string | null>(null)
  const { data: depositos } = useDepositosAtivos(empresaId)
  const url = `/api/v1/pedidos/${pedidoId}/devolucoes`
  const { data, isLoading } = useQuery({
    queryKey: ['compras', 'devolucoes', pedidoId],
    queryFn: async () => (await comprasApi.get<Devolucao[]>(url)).data,
  })
  const registrar = useMutation({
    mutationFn: async (corpo: unknown) => (await comprasApi.post<Devolucao>(url, corpo)).data,
    onSuccess: () => cliente.invalidateQueries({ queryKey: ['compras'] }),
  })

  const [estornando, setEstornando] = useState<Devolucao | null>(null)
  const [motivoEstorno, setMotivoEstorno] = useState('')
  const estornar = useMutation({
    mutationFn: async ({ id, motivo }: { id: number; motivo: string }) => {
      await comprasApi.post(`${url}/${id}/estornar`, { motivo })
    },
    // mesmo em falha o estoque pode já ter voltado: recarrega para o reenvio partir do estado real
    onSettled: () => cliente.invalidateQueries({ queryKey: ['compras'] }),
  })

  async function confirmarEstorno() {
    if (!motivoEstorno.trim()) {
      message.warning('Informe o motivo.')
      return
    }
    try {
      await estornar.mutateAsync({ id: estornando!.id, motivo: motivoEstorno.trim() })
      message.success('Devolução estornada: mercadoria de volta ao estoque e abatimento desfeito.')
      setEstornando(null)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao estornar a devolução.')
    }
  }

  const devolvido = (itemId: number) =>
    (data ?? []).filter((d) => !d.estornadaEm).flatMap((d) => d.itens).filter((i) => i.pedidoCompraItemId === itemId).reduce((s, i) => s + i.quantidade, 0)

  async function confirmar() {
    const valores = await form.validateFields()
    const linhas = (valores.itens ?? [])
      .map((l, i) => ({ ...l, pedidoCompraItemId: itens[i]!.id }))
      .filter((l) => (l.quantidade ?? 0) > 0)
    if (!linhas.length) {
      message.warning('Informe a quantidade de ao menos um item.')
      return
    }
    try {
      const feita = await registrar.mutateAsync({ chave, motivo: valores.motivo, itens: linhas })
      message.success(
        feita.valorCredito > 0
          ? `Devolução registrada. ${moeda(feita.valorCredito)} ficaram como crédito com o fornecedor (título já pago).`
          : 'Devolução registrada: estoque baixado e contas a pagar abatido.',
      )
      setChave(null)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao registrar a devolução.')
    }
  }

  return (
    <Card
      title="Devoluções ao fornecedor"
      extra={podeDevolver && <Button onClick={() => setChave(crypto.randomUUID())}>Devolver itens</Button>}
    >
      <Table<Devolucao>
        rowKey="id"
        loading={isLoading}
        dataSource={data ?? []}
        pagination={false}
        locale={{ emptyText: 'Nenhuma devolução' }}
        columns={[
          { title: 'Data', dataIndex: 'dataDevolucao', render: (v: string) => dayjs(v).format('DD/MM/YYYY') },
          { title: 'Motivo', dataIndex: 'motivo' },
          { title: 'Valor', dataIndex: 'valorTotal', align: 'right', render: (v: number) => moeda(v) },
          { title: 'Abatido', dataIndex: 'valorAbatido', align: 'right', render: (v: number) => moeda(v) },
          { title: 'Crédito', dataIndex: 'valorCredito', align: 'right', render: (v: number) => moeda(v) },
          {
            title: 'Situação',
            key: 'situacao',
            render: (_, d) =>
              d.estornadaEm ? (
                <Tooltip title={d.motivoEstorno}>
                  <Tag color="default">Estornada em {dayjs(d.estornadaEm).format('DD/MM/YYYY')}</Tag>
                </Tooltip>
              ) : podeDevolver ? (
                <Button
                  size="small"
                  danger
                  onClick={() => {
                    setMotivoEstorno('')
                    setEstornando(d)
                  }}
                >
                  Estornar
                </Button>
              ) : (
                <Tag>Registrada</Tag>
              ),
          },
        ]}
      />
      <Modal
        title="Estornar devolução"
        open={estornando !== null}
        onCancel={() => setEstornando(null)}
        onOk={confirmarEstorno}
        okText="Estornar"
        cancelText="Voltar"
        confirmLoading={estornar.isPending}
      >
        <p>A mercadoria volta ao estoque e o abatimento no contas a pagar é desfeito.</p>
        <Input placeholder="Motivo do estorno" maxLength={250} value={motivoEstorno} onChange={(e) => setMotivoEstorno(e.target.value)} />
      </Modal>
      <Modal
        title="Devolver itens (sem NF-e)"
        open={chave !== null}
        onCancel={() => setChave(null)}
        onOk={confirmar}
        okText="Registrar devolução"
        cancelText="Cancelar"
        confirmLoading={registrar.isPending}
        width={780}
        destroyOnHidden
      >
        <Form form={form} layout="vertical" preserve={false}>
          <Form.Item name="motivo" label="Motivo" rules={[{ required: true, whitespace: true, message: 'Informe o motivo' }]}>
            <Input maxLength={250} />
          </Form.Item>
          {itens.map((item, i) => (
            <LinhaDevolucao key={item.id} item={item} index={i} depositos={depositos} disponivel={item.quantidadeRecebida - devolvido(item.id)} />
          ))}
        </Form>
      </Modal>
    </Card>
  )
}
