import { useState } from 'react'
import {
  App,
  Button,
  Card,
  Flex,
  Form,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Select,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { listarTodosCentrosCusto } from '@features/contabilidade/api'
import ProdutoSelect from '@features/producao/ProdutoSelect'
import { estoqueApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'
import type { AppError } from '@shared/api/problemDetail'
import { moeda } from '@shared/format/moeda'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import { listarDepositosAtivos } from './api'

interface Requisicao {
  id: number
  depositoId: number
  centroCustoNome: string
  situacao: 'SOLICITADA' | 'ATENDIDA' | 'CANCELADA'
  observacao: string | null
  custoTotal: number | null
  dataCriacao: string
  criadoPor: string | null
  itens: { produtoId: number; quantidade: number }[]
}

interface Resumo {
  centroCustoId: number
  centroCustoNome: string
  requisicoes: number
  custoTotal: number | null
}

interface Campos {
  depositoId: number
  centroCustoId: number
  observacao?: string
  itens: { produtoId: number; quantidade: number }[]
}

const COR = { SOLICITADA: 'blue', ATENDIDA: 'green', CANCELADA: 'default' }
const BASE = '/api/v1/requisicoes-consumo'
const hoje = () => new Date().toLocaleDateString('en-CA')

export default function ConsumoInternoPage() {
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const empresaId = empresaAtivaId ?? 0
  const podeAtender = hasAuthority(authorities, 'ESTOQUE_MOVIMENTAR')
  const cache = useQueryClient()
  const [form] = Form.useForm<Campos>()
  const [aberto, setAberto] = useState(false)
  const [pagina, setPagina] = useState(1)
  const [de, setDe] = useState(() => `${hoje().slice(0, 8)}01`)
  const [ate, setAte] = useState(hoje)

  const lista = useQuery({
    queryKey: ['estoque', 'consumo', empresaId, pagina],
    queryFn: async () =>
      (
        await estoqueApi.get<PageResponse<Requisicao>>(BASE, {
          params: { empresaId, page: pagina - 1, size: 20 },
        })
      ).data,
    enabled: !!empresaId,
  })
  const resumo = useQuery({
    queryKey: ['estoque', 'consumo', empresaId, 'resumo', de, ate],
    queryFn: async () =>
      (await estoqueApi.get<Resumo[]>(`${BASE}/resumo`, { params: { empresaId, de, ate } })).data,
    enabled: !!empresaId && !!de && !!ate,
  })
  const depositos = useQuery({
    queryKey: ['estoque', 'consumo', empresaId, 'depositos'],
    queryFn: () => listarDepositosAtivos(empresaId),
    enabled: !!empresaId,
  })
  const centros = useQuery({
    queryKey: ['estoque', 'consumo', empresaId, 'centros'],
    queryFn: () => listarTodosCentrosCusto(empresaId),
    enabled: !!empresaId && aberto,
  })
  const agir = useMutation({
    mutationFn: ({ url, corpo }: { url: string; corpo?: object }) => estoqueApi.post(url, corpo),
    onSuccess: () => cache.invalidateQueries({ queryKey: ['estoque'] }),
    onError: (erro) => message.error((erro as unknown as AppError).message),
  })

  function solicitar(c: Campos) {
    const centro = centros.data?.find((x) => x.id === c.centroCustoId)
    agir.mutate(
      { url: BASE, corpo: { ...c, centroCustoNome: centro?.nome } },
      {
        onSuccess: () => {
          setAberto(false)
          form.resetFields()
        },
      },
    )
  }

  const nomeDeposito = (id: number) => depositos.data?.find((d) => d.id === id)?.nome ?? id

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Typography.Title level={3} style={{ margin: 0 }}>
          Consumo interno
        </Typography.Title>
        <Button type="primary" onClick={() => setAberto(true)}>
          Nova requisição
        </Button>
      </Flex>

      <Card>
        <Table<Requisicao>
          rowKey="id"
          size="small"
          loading={lista.isLoading}
          scroll={{ x: 'max-content' }}
          dataSource={lista.data?.conteudo ?? []}
          pagination={{
            current: pagina,
            pageSize: 20,
            total: lista.data?.totalRegistros,
            onChange: setPagina,
            showSizeChanger: false,
          }}
          expandable={{
            expandedRowRender: (r) => (
              <>
                {r.itens.map((i, n) => (
                  <div key={n}>
                    <ProdutoResumoCell produtoId={i.produtoId} /> — {i.quantidade}
                  </div>
                ))}
                {r.observacao}
              </>
            ),
          }}
          columns={[
            { title: 'Nº', dataIndex: 'id' },
            {
              title: 'Pedida em',
              dataIndex: 'dataCriacao',
              render: (d: string) => new Date(d).toLocaleString('pt-BR'),
            },
            { title: 'Por', dataIndex: 'criadoPor' },
            { title: 'Depósito', dataIndex: 'depositoId', render: nomeDeposito },
            { title: 'Centro de custo', dataIndex: 'centroCustoNome' },
            {
              title: 'Situação',
              dataIndex: 'situacao',
              render: (s: Requisicao['situacao']) => <Tag color={COR[s]}>{s}</Tag>,
            },
            {
              title: 'Custo',
              key: 'custo',
              align: 'right',
              render: (_, r) =>
                r.situacao === 'ATENDIDA' && r.custoTotal != null ? moeda(r.custoTotal) : '—',
            },
            {
              title: '',
              key: 'acao',
              render: (_, r) =>
                podeAtender && r.situacao === 'SOLICITADA' ? (
                  <Space>
                    <Popconfirm
                      title="Baixar os itens do estoque?"
                      onConfirm={() => agir.mutate({ url: `${BASE}/${r.id}/atender` })}
                    >
                      <Button size="small" type="primary">
                        Atender
                      </Button>
                    </Popconfirm>
                    <Popconfirm
                      title="Cancelar a requisição?"
                      onConfirm={() => agir.mutate({ url: `${BASE}/${r.id}/cancelar` })}
                    >
                      <Button size="small">Cancelar</Button>
                    </Popconfirm>
                  </Space>
                ) : null,
            },
          ]}
        />
      </Card>

      <Card
        title="Consumo por centro de custo"
        extra={
          <Space>
            <Input type="date" aria-label="De" value={de} onChange={(e) => setDe(e.target.value)} />
            <Input
              type="date"
              aria-label="Até"
              value={ate}
              onChange={(e) => setAte(e.target.value)}
            />
          </Space>
        }
      >
        <Table<Resumo>
          rowKey="centroCustoId"
          size="small"
          pagination={false}
          dataSource={resumo.data ?? []}
          columns={[
            { title: 'Centro de custo', dataIndex: 'centroCustoNome' },
            { title: 'Requisições', dataIndex: 'requisicoes', align: 'right' },
            {
              title: 'Custo',
              dataIndex: 'custoTotal',
              align: 'right',
              render: (v: number | null) => (v != null ? moeda(v) : '—'),
            },
          ]}
        />
      </Card>

      <Modal
        open={aberto}
        title="Nova requisição"
        okText="Solicitar"
        confirmLoading={agir.isPending}
        onOk={() => form.submit()}
        onCancel={() => setAberto(false)}
      >
        <Form form={form} layout="vertical" onFinish={solicitar} initialValues={{ itens: [{}] }}>
          <Form.Item name="depositoId" label="Depósito" rules={[{ required: true }]}>
            <Select options={depositos.data?.map((d) => ({ value: d.id, label: d.nome }))} />
          </Form.Item>
          <Form.Item
            name="centroCustoId"
            label="Centro de custo"
            rules={[{ required: true }]}
            extra={centros.error ? 'Não foi possível carregar os centros de custo.' : undefined}
          >
            <Select
              loading={centros.isLoading}
              options={centros.data?.map((c) => ({
                value: c.id,
                label: `${c.codigo} — ${c.nome}`,
              }))}
            />
          </Form.Item>
          <Form.List name="itens">
            {(campos, { add, remove }) => (
              <>
                {campos.map((campo) => (
                  <Space key={campo.key} align="start" wrap>
                    <Form.Item
                      name={[campo.name, 'produtoId']}
                      rules={[{ required: true }]}
                      style={{ width: 260 }}
                    >
                      <ProdutoSelect placeholder="Produto" />
                    </Form.Item>
                    <Form.Item name={[campo.name, 'quantidade']} rules={[{ required: true }]}>
                      <InputNumber min={0.000001} decimalSeparator="," placeholder="Quantidade" />
                    </Form.Item>
                    {campos.length > 1 && (
                      <Button onClick={() => remove(campo.name)}>Remover</Button>
                    )}
                  </Space>
                ))}
                <Form.Item>
                  <Button onClick={() => add()}>Adicionar item</Button>
                </Form.Item>
              </>
            )}
          </Form.List>
          <Form.Item name="observacao" label="Observação">
            <Input maxLength={200} />
          </Form.Item>
        </Form>
      </Modal>
    </Flex>
  )
}
