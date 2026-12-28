import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Space, App, Button, Card, Checkbox, Flex, Form, Input, InputNumber, Modal, Select, Table, Tabs, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { estoqueApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'
import { useBuscaProdutosParaSelecao } from './queries'

const SITUACOES = { PENDENTE: 'Pendente', APROVADA: 'Aprovada', REPROVADA: 'Reprovada', CANCELADA: 'Cancelada' }
const ORIGENS: Record<string, string> = { PRODUCAO_ENTRADA: 'Produção', COMPRA: 'Compra', COMPRA_NFE: 'NF-e de compra' }

type Situacao = keyof typeof SITUACOES

interface Inspecao {
  id: number
  produtoNome: string
  origemTipo: string
  origemId?: number
  quantidade: number
  situacao: Situacao
  instrucoes?: string
  itensChecklist: string[]
  quantidadeAmostra?: number
  resultadoChecklist?: string
  parecer?: string
  dataCriacao: string
}

interface Plano {
  id?: number
  produtoId: number
  produtoNome?: string
  instrucoes: string
  inspecionarProducao: boolean
  inspecionarCompra: boolean
  ativo: boolean
  amostraPercentual?: number | null
  exigirChecklist?: boolean
}

const erro = (e: unknown) =>
  (e as { response?: { data?: { detail?: string } } }).response?.data?.detail ?? 'Não foi possível concluir.'

export default function QualidadePage() {
  const { empresaAtivaId: empresaId } = useAuth()
  const { message } = App.useApp()
  const cliente = useQueryClient()
  const [situacao, setSituacao] = useState<Situacao | undefined>('PENDENTE')
  const [pagina, setPagina] = useState(1)
  const [paginaPlanos, setPaginaPlanos] = useState(1)
  const [decisao, setDecisao] = useState<{ inspecao: Inspecao; tipo: 'aprovar' | 'reprovar' }>()
  const [plano, setPlano] = useState<Partial<Plano>>()
  const [termo, setTermo] = useState<string>()
  const produtos = useBuscaProdutosParaSelecao(termo)
  const [form] = Form.useForm()

  const inspecoes = useQuery({
    queryKey: ['qualidade', 'inspecoes', empresaId, situacao, pagina],
    queryFn: async () =>
      (
        await estoqueApi.get<PageResponse<Inspecao>>('/api/v1/qualidade/inspecoes', {
          params: { empresaId, situacao, page: pagina - 1, size: 20 },
        })
      ).data,
    enabled: empresaId != null,
  })
  const planos = useQuery({
    queryKey: ['qualidade', 'planos', empresaId, paginaPlanos],
    queryFn: async () =>
      (
        await estoqueApi.get<PageResponse<Plano>>('/api/v1/qualidade/planos', {
          params: { empresaId, page: paginaPlanos - 1, size: 20 },
        })
      ).data,
    enabled: empresaId != null,
  })
  const acao = useMutation({
    mutationFn: ({ metodo, url, corpo }: { metodo: 'post' | 'put'; url: string; corpo: object }) =>
      estoqueApi[metodo](url, corpo),
    onSuccess: () => {
      setDecisao(undefined)
      setPlano(undefined)
      cliente.invalidateQueries({ queryKey: ['estoque'] })
      return cliente.invalidateQueries({ queryKey: ['qualidade'] })
    },
    onError: (e) => message.error(erro(e)),
  })

  const decidir = async () => {
    const valores = await form.validateFields()
    const itens = decisao!.inspecao.itensChecklist
    const corpo = { ...valores, conformidade: itens.map((_, n) => !!valores.conformidade?.[n]) }
    acao.mutate({ metodo: 'post', url: `/api/v1/qualidade/inspecoes/${decisao!.inspecao.id}/${decisao!.tipo}`, corpo })
  }
  const marcar = (nome: 'inspecionarProducao' | 'inspecionarCompra' | 'ativo' | 'exigirChecklist', rotulo: string) => (
    <Checkbox checked={plano?.[nome]} onChange={(e) => setPlano((p) => ({ ...p, [nome]: e.target.checked }))}>
      {rotulo}
    </Checkbox>
  )

  return (
    <Flex vertical gap={16}>
      <Typography.Title level={3} style={{ margin: 0 }}>
        Controle de qualidade
      </Typography.Title>
      <Card>
        <Tabs
          items={[
            {
              key: 'inspecoes',
              label: 'Inspeções',
              children: (
                <Flex vertical gap={12} align="start">
                  <Select
                    allowClear
                    placeholder="Todas as situações"
                    style={{ width: 220 }}
                    value={situacao}
                    onChange={(v) => {
                      setSituacao(v)
                      setPagina(1)
                    }}
                    options={Object.entries(SITUACOES).map(([value, label]) => ({ value, label }))}
                  />
                  <Table<Inspecao>
                    rowKey="id"
                    style={{ width: '100%' }}
                    scroll={{ x: true }}
                    loading={inspecoes.isLoading}
                    dataSource={inspecoes.data?.conteudo ?? []}
                    locale={{ emptyText: 'Nenhuma inspeção' }}
                    pagination={{ current: pagina, pageSize: 20, total: inspecoes.data?.totalRegistros, onChange: setPagina }}
                    expandable={{
                      expandedRowRender: (i) => (
                        <Typography.Paragraph style={{ whiteSpace: 'pre-line', margin: 0 }}>
                          {i.instrucoes}
                          {i.resultadoChecklist && `\n\nChecklist:\n${i.resultadoChecklist}`}
                          {i.parecer && `\n\nParecer: ${i.parecer}`}
                        </Typography.Paragraph>
                      ),
                    }}
                    columns={[
                      { title: 'Produto', dataIndex: 'produtoNome' },
                      { title: 'Origem', render: (_, i) => `${ORIGENS[i.origemTipo] ?? i.origemTipo} #${i.origemId ?? '—'}` },
                      { title: 'Quantidade', dataIndex: 'quantidade', align: 'right' },
                      { title: 'Amostra', dataIndex: 'quantidadeAmostra', align: 'right', render: (v?: number) => v ?? 'Tudo' },
                      { title: 'Entrada', dataIndex: 'dataCriacao', render: (v: string) => dayjs(v).format('DD/MM/YYYY HH:mm') },
                      { title: 'Situação', dataIndex: 'situacao', render: (v: Situacao) => <Tag>{SITUACOES[v]}</Tag> },
                      {
                        title: 'Ações',
                        render: (_, i) =>
                          i.situacao === 'PENDENTE' && (
                            <Flex gap={8}>
                              <Button size="small" onClick={() => setDecisao({ inspecao: i, tipo: 'aprovar' })}>
                                Aprovar
                              </Button>
                              <Button size="small" danger onClick={() => setDecisao({ inspecao: i, tipo: 'reprovar' })}>
                                Reprovar
                              </Button>
                            </Flex>
                          ),
                      },
                    ]}
                  />
                </Flex>
              ),
            },
            {
              key: 'planos',
              label: 'Planos de inspeção',
              children: (
                <Flex vertical gap={12} align="start">
                  <Button onClick={() => setPlano({ inspecionarProducao: true, inspecionarCompra: false, ativo: true })}>
                    Novo
                  </Button>
                  <Table<Plano>
                    rowKey="produtoId"
                    style={{ width: '100%' }}
                    scroll={{ x: true }}
                    loading={planos.isLoading}
                    dataSource={planos.data?.conteudo ?? []}
                    locale={{ emptyText: 'Nenhum produto com inspeção' }}
                    pagination={{
                      current: paginaPlanos,
                      pageSize: 20,
                      total: planos.data?.totalRegistros,
                      onChange: setPaginaPlanos,
                    }}
                    columns={[
                      { title: 'Produto', dataIndex: 'produtoNome' },
                      { title: 'Produção', dataIndex: 'inspecionarProducao', render: (v: boolean) => (v ? 'Sim' : 'Não') },
                      { title: 'Compra', dataIndex: 'inspecionarCompra', render: (v: boolean) => (v ? 'Sim' : 'Não') },
                      { title: 'Ativo', dataIndex: 'ativo', render: (v: boolean) => (v ? 'Sim' : 'Não') },
                      {
                        title: 'Ações',
                        render: (_, p) => (
                          <Button type="link" onClick={() => setPlano(p)}>
                            Editar
                          </Button>
                        ),
                      },
                    ]}
                  />
                </Flex>
              ),
            },
          ]}
        />
      </Card>

      <Modal
        title={decisao?.tipo === 'aprovar' ? 'Aprovar e liberar o saldo' : 'Reprovar e descartar como perda'}
        open={!!decisao}
        destroyOnHidden
        confirmLoading={acao.isPending}
        onOk={decidir}
        onCancel={() => setDecisao(undefined)}
      >
        <Form form={form} layout="vertical" preserve={false}>
          {decisao?.inspecao.itensChecklist.map((item, n) => (
            <Form.Item key={n} name={['conformidade', n]} valuePropName="checked" style={{ marginBottom: 4 }}>
              <Checkbox>{item} — conforme</Checkbox>
            </Form.Item>
          ))}
          <Form.Item name="parecer" label="Parecer" rules={[{ required: decisao?.tipo === 'reprovar' }]}>
            <Input.TextArea rows={3} maxLength={500} />
          </Form.Item>
          {decisao?.tipo === 'reprovar' && (
            <Form.Item name="aprovadorId" label="Aprovador (ID)" extra="Só acima do limite de aprovação">
              <InputNumber min={1} style={{ width: '100%' }} />
            </Form.Item>
          )}
        </Form>
      </Modal>

      <Modal
        title="Plano de inspeção"
        open={!!plano}
        okText="Salvar"
        okButtonProps={{ disabled: !plano?.produtoId || !plano?.instrucoes?.trim() }}
        confirmLoading={acao.isPending}
        onOk={() => acao.mutate({ metodo: 'put', url: '/api/v1/qualidade/planos', corpo: { ...plano, empresaId } })}
        onCancel={() => setPlano(undefined)}
      >
        <Flex vertical gap={12}>
          <Select
            showSearch
            filterOption={false}
            placeholder="Produto (digite o nome)"
            disabled={!!plano?.id}
            value={plano?.produtoId}
            onSearch={setTermo}
            onChange={(v) => setPlano((p) => ({ ...p, produtoId: v }))}
            options={
              plano?.id
                ? [{ value: plano.produtoId!, label: plano.produtoNome }]
                : produtos.data?.map((p) => ({ value: p.id, label: p.nome }))
            }
          />
          <Input.TextArea
            rows={5}
            maxLength={1000}
            placeholder="O que verificar (um item por linha)"
            value={plano?.instrucoes}
            onChange={(e) => setPlano((p) => ({ ...p, instrucoes: e.target.value }))}
          />
          {marcar('inspecionarProducao', 'Inspecionar o que entra da produção')}
          {marcar('inspecionarCompra', 'Inspecionar o que entra por compra')}
          {marcar('exigirChecklist', 'Exigir marcação de cada linha como item de checklist')}
          <Space.Compact>
            <InputNumber
              min={0.01}
              max={100}
              placeholder="Tudo"
              value={plano?.amostraPercentual}
              onChange={(v) => setPlano((p) => ({ ...p, amostraPercentual: v }))}
            />
            <Space.Addon>% de amostra</Space.Addon>
          </Space.Compact>
          {marcar('ativo', 'Ativo')}
        </Flex>
      </Modal>
    </Flex>
  )
}
