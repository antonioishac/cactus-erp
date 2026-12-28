import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Flex, Form, Input, InputNumber, Modal, Select, Table, Typography } from 'antd'
import { MinusCircleOutlined, PlusOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { estoqueApi } from '@shared/api/httpClients'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import { useBuscaProdutosParaSelecao, useDepositosAtivos } from './queries'

const { Title, Text } = Typography

interface Transformacao {
  id: number
  depositoId: number
  produtoId: number
  quantidade: number
  custoTotal: number | null
  observacao: string | null
  data: string
  itens: { produtoId: number; quantidade: number; custoUnitario: number | null }[]
}

const moeda = (v: number | null) =>
  v == null ? '—' : v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const erro = (e: unknown) =>
  (e as { response?: { data?: { detail?: string } } }).response?.data?.detail ?? 'Não foi possível concluir.'

function Produto({ value, onChange }: { value?: number; onChange?: (v: number) => void }) {
  const [termo, setTermo] = useState<string>()
  const produtos = useBuscaProdutosParaSelecao(termo)
  return (
    <Select
      showSearch
      filterOption={false}
      value={value}
      onChange={onChange}
      onSearch={setTermo}
      loading={produtos.isFetching}
      placeholder="Digite para buscar"
      style={{ width: '100%' }}
      options={produtos.data?.map((p) => ({ value: p.id, label: p.nome }))}
    />
  )
}

export default function TransformacoesPage() {
  const { empresaAtivaId, authorities } = useAuth()
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const depositos = useDepositosAtivos(empresaAtivaId ?? undefined)
  const [pagina, setPagina] = useState(1)
  const [nova, setNova] = useState(false)
  const [form] = Form.useForm()

  const lista = useQuery({
    queryKey: ['transformacoes', empresaAtivaId, pagina],
    queryFn: async () =>
      (
        await estoqueApi.get<{ conteudo: Transformacao[]; totalRegistros: number }>('/api/v1/transformacoes', {
          params: { page: pagina - 1, size: 20, sort: 'id,desc' },
        })
      ).data,
  })
  const salvar = useMutation({
    mutationFn: (corpo: object) => estoqueApi.post('/api/v1/transformacoes', corpo),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['transformacoes'] })
      setNova(false)
      message.success('Registrado.')
    },
    onError: (e) => message.error(erro(e)),
  })

  const nomeDeposito = (id: number) => depositos.data?.find((d) => d.id === id)?.nome ?? `#${id}`

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap="wrap" gap={12}>
        <Title level={3} style={{ margin: 0 }}>
          Desmontagem e fracionamento
        </Title>
        {hasAuthority(authorities, 'ESTOQUE_MOVIMENTAR') && (
          <Button
            type="primary"
            onClick={() => {
              form.resetFields()
              setNova(true)
            }}
          >
            Nova
          </Button>
        )}
      </Flex>
      <Card>
        <Table<Transformacao>
          rowKey="id"
          loading={lista.isLoading}
          dataSource={lista.data?.conteudo}
          scroll={{ x: true }}
          pagination={{ current: pagina, pageSize: 20, total: lista.data?.totalRegistros, onChange: setPagina }}
          expandable={{
            expandedRowRender: (t) => (
              <Table
                size="small"
                pagination={false}
                rowKey="produtoId"
                dataSource={t.itens}
                columns={[
                  { title: 'Gerado', render: (_, i) => <ProdutoResumoCell produtoId={i.produtoId} /> },
                  { title: 'Quantidade', render: (_, i) => i.quantidade.toLocaleString('pt-BR') },
                  { title: 'Custo unitário', render: (_, i) => moeda(i.custoUnitario) },
                ]}
              />
            ),
          }}
          columns={[
            { title: 'Data', render: (_, t) => new Date(t.data).toLocaleString('pt-BR') },
            { title: 'Depósito', render: (_, t) => nomeDeposito(t.depositoId) },
            { title: 'Origem', render: (_, t) => <ProdutoResumoCell produtoId={t.produtoId} /> },
            { title: 'Quantidade', render: (_, t) => t.quantidade.toLocaleString('pt-BR') },
            { title: 'Custo total', render: (_, t) => moeda(t.custoTotal) },
            { title: 'Observação', dataIndex: 'observacao' },
          ]}
        />
      </Card>
      <Modal
        title="Desmontar ou fracionar"
        open={nova}
        width={720}
        onCancel={() => setNova(false)}
        onOk={() => form.submit()}
        confirmLoading={salvar.isPending}
      >
        <Form form={form} layout="vertical" initialValues={{ itens: [{}] }} onFinish={(v) => salvar.mutate(v)}>
          <Form.Item name="depositoId" label="Depósito" rules={[{ required: true }]}>
            <Select options={depositos.data?.map((d) => ({ value: d.id, label: d.nome }))} />
          </Form.Item>
          <Flex gap={12}>
            <Form.Item name="produtoId" label="Produto de origem" rules={[{ required: true }]} style={{ flex: 1 }}>
              <Produto />
            </Form.Item>
            <Form.Item name="quantidade" label="Quantidade" rules={[{ required: true }]}>
              <InputNumber min={0.000001} decimalSeparator="," />
            </Form.Item>
          </Flex>
          <Text type="secondary">
            Produtos gerados. O custo é rateado pela quantidade, ou pelo percentual (em todos, somando 100).
          </Text>
          <Form.List name="itens">
            {(campos, { add, remove }) => (
              <>
                {campos.map(({ key, name }) => (
                  <Flex key={key} gap={8} align="start" style={{ marginTop: 8 }}>
                    <Form.Item name={[name, 'produtoId']} rules={[{ required: true }]} style={{ flex: 1 }}>
                      <Produto />
                    </Form.Item>
                    <Form.Item name={[name, 'quantidade']} rules={[{ required: true }]}>
                      <InputNumber min={0.000001} decimalSeparator="," placeholder="Qtd." />
                    </Form.Item>
                    <Form.Item name={[name, 'percentualCusto']}>
                      <InputNumber min={0} max={100} decimalSeparator="," placeholder="% custo" />
                    </Form.Item>
                    <Button
                      type="text"
                      aria-label="Remover item"
                      icon={<MinusCircleOutlined />}
                      disabled={campos.length === 1}
                      onClick={() => remove(name)}
                    />
                  </Flex>
                ))}
                <Button icon={<PlusOutlined />} onClick={() => add()} style={{ marginBottom: 16 }}>
                  Adicionar produto
                </Button>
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
