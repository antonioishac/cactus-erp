import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Flex, Form, Input, InputNumber, Modal, Select, Table, Tabs, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { estoqueApi } from '@shared/api/httpClients'
import { useBuscaProdutosParaSelecao, useDepositosAtivos } from './queries'

const { Title } = Typography

type Tipo = 'ENVIADA' | 'RECEBIDA'

interface Consignacao {
  id: number
  produtoId: number
  depositoId: number
  parceiroNome: string
  quantidade: number
  quantidadeDevolvida: number
  quantidadeAcertada: number
  quantidadePendente: number
  valorUnitario: number | null
  situacao: 'ABERTA' | 'ENCERRADA'
}

interface Baixa {
  item: Consignacao
  acao: 'devolver' | 'acertar'
  quantidade: number | null
}

const numero = (v: number | null) => (v == null ? '—' : v.toLocaleString('pt-BR'))
const erro = (e: unknown) =>
  (e as { response?: { data?: { detail?: string } } }).response?.data?.detail ?? 'Não foi possível concluir.'

export default function ConsignacoesPage() {
  const { empresaAtivaId } = useAuth()
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const depositos = useDepositosAtivos(empresaAtivaId ?? undefined)
  const [tipo, setTipo] = useState<Tipo>('ENVIADA')
  const [pagina, setPagina] = useState(1)
  const [novo, setNovo] = useState(false)
  const [baixa, setBaixa] = useState<Baixa>()
  const [termo, setTermo] = useState<string>()
  const produtos = useBuscaProdutosParaSelecao(termo)
  const [form] = Form.useForm()

  const lista = useQuery({
    queryKey: ['consignacoes', empresaAtivaId, tipo, pagina],
    queryFn: async () =>
      (
        await estoqueApi.get<{ conteudo: Consignacao[]; totalElementos: number }>('/api/v1/consignacoes', {
          params: { tipo, page: pagina - 1, size: 20, sort: 'id,desc' },
        })
      ).data,
  })
  const enviar = useMutation({
    mutationFn: ({ url, corpo }: { url: string; corpo: object }) => estoqueApi.post(url, corpo),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['consignacoes'] })
      setNovo(false)
      setBaixa(undefined)
      message.success('Registrado.')
    },
    onError: (e) => message.error(erro(e)),
  })

  const nomeDeposito = (id: number) => depositos.data?.find((d) => d.id === id)?.nome ?? `#${id}`

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap="wrap" gap={12}>
        <Title level={3} style={{ margin: 0 }}>
          Consignação
        </Title>
        <Button
          type="primary"
          onClick={() => {
            form.resetFields()
            setNovo(true)
          }}
        >
          {tipo === 'ENVIADA' ? 'Nova remessa' : 'Novo recebimento'}
        </Button>
      </Flex>
      <Card>
        <Tabs
          activeKey={tipo}
          onChange={(k) => {
            setTipo(k as Tipo)
            setPagina(1)
          }}
          items={[
            { key: 'ENVIADA', label: 'Em poder de terceiros' },
            { key: 'RECEBIDA', label: 'De terceiros conosco' },
          ]}
        />
        <Table<Consignacao>
          rowKey="id"
          loading={lista.isLoading}
          dataSource={lista.data?.conteudo ?? []}
          scroll={{ x: true }}
          pagination={{ current: pagina, pageSize: 20, total: lista.data?.totalElementos, onChange: setPagina }}
          columns={[
            { title: 'Parceiro', dataIndex: 'parceiroNome' },
            { title: 'Produto', dataIndex: 'produtoId', render: (v: number) => `#${v}` },
            { title: 'Depósito', dataIndex: 'depositoId', render: nomeDeposito },
            { title: 'Quantidade', dataIndex: 'quantidade', align: 'right', render: numero },
            { title: 'Devolvida', dataIndex: 'quantidadeDevolvida', align: 'right', render: numero },
            { title: 'Acertada', dataIndex: 'quantidadeAcertada', align: 'right', render: numero },
            { title: 'Pendente', dataIndex: 'quantidadePendente', align: 'right', render: numero },
            { title: 'Valor unitário', dataIndex: 'valorUnitario', align: 'right', render: numero },
            {
              title: 'Ações',
              render: (_, c) =>
                c.situacao === 'ABERTA' && (
                  <Flex gap={8}>
                    <Button type="link" onClick={() => setBaixa({ item: c, acao: 'devolver', quantidade: c.quantidadePendente })}>
                      Devolver
                    </Button>
                    <Button type="link" onClick={() => setBaixa({ item: c, acao: 'acertar', quantidade: c.quantidadePendente })}>
                      Acertar
                    </Button>
                  </Flex>
                ),
            },
          ]}
        />
      </Card>

      <Modal
        title={tipo === 'ENVIADA' ? 'Remessa a terceiro' : 'Recebimento em consignação'}
        open={novo}
        okText="Salvar"
        confirmLoading={enviar.isPending}
        onOk={() => form.submit()}
        onCancel={() => setNovo(false)}
      >
        <Form form={form} layout="vertical" onFinish={(v) => enviar.mutate({ url: '/api/v1/consignacoes', corpo: { ...v, tipo } })}>
          <Form.Item name="parceiroNome" label="Parceiro" rules={[{ required: true }]}>
            <Input maxLength={150} />
          </Form.Item>
          <Form.Item name="produtoId" label="Produto" rules={[{ required: true }]}>
            <Select
              showSearch
              filterOption={false}
              placeholder="Digite o nome"
              onSearch={setTermo}
              options={produtos.data?.map((p) => ({ value: p.id, label: p.nome }))}
            />
          </Form.Item>
          <Form.Item name="depositoId" label="Depósito" rules={[{ required: true }]}>
            <Select options={depositos.data?.map((d) => ({ value: d.id, label: d.nome }))} />
          </Form.Item>
          <Form.Item name="quantidade" label="Quantidade" rules={[{ required: true }]}>
            <InputNumber min={0.000001} style={{ width: '100%' }} />
          </Form.Item>
          {tipo === 'RECEBIDA' && (
            <Form.Item name="valorUnitario" label="Preço combinado (unitário)" rules={[{ required: true }]}>
              <InputNumber min={0} style={{ width: '100%' }} />
            </Form.Item>
          )}
          <Form.Item name="observacao" label="Observação">
            <Input maxLength={200} />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title={baixa?.acao === 'devolver' ? 'Devolução' : 'Acerto'}
        open={!!baixa}
        okText="Confirmar"
        okButtonProps={{ disabled: !baixa?.quantidade }}
        confirmLoading={enviar.isPending}
        onOk={() =>
          enviar.mutate({
            url: `/api/v1/consignacoes/${baixa!.item.id}/${baixa!.acao}`,
            corpo: { quantidade: baixa!.quantidade },
          })
        }
        onCancel={() => setBaixa(undefined)}
      >
        <InputNumber
          min={0.000001}
          max={baixa?.item.quantidadePendente}
          value={baixa?.quantidade}
          onChange={(v) => setBaixa((b) => b && { ...b, quantidade: v })}
          style={{ width: '100%' }}
        />
      </Modal>
    </Flex>
  )
}
