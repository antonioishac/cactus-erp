import { useState } from 'react'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  App,
  Button,
  Card,
  DatePicker,
  Flex,
  Form,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Segmented,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import dayjs, { type Dayjs } from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { producaoApi } from '@shared/api/httpClients'
import type { AppError } from '@shared/api/problemDetail'
import ProdutoSelect from './ProdutoSelect'

interface Remessa {
  id: number
  terceiro: string
  produtoNome: string
  unidade?: string
  quantidade: number
  saldo: number
  dataRemessa: string
  prazoRetorno?: string
  documento?: string
}

interface Valores {
  terceiro?: string
  produtoId?: number
  quantidade: number
  data: Dayjs
  prazo?: Dayjs
  documento?: string
}

const URL = '/api/v1/remessas-terceiros'
const dia = (d?: string) => (d ? dayjs(d).format('DD/MM/YYYY') : '-')

export default function TerceirosPage() {
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'PRODUCAO_GERENCIAR')
  const [filtro, setFiltro] = useState<'pendentes' | 'todas'>('pendentes')
  const [page, setPage] = useState(0)
  // 'nova' abre o envio; uma remessa abre o retorno dela
  const [aberta, setAberta] = useState<Remessa | 'nova'>()
  const [form] = Form.useForm<Valores>()
  const cliente = useQueryClient()
  const chave = ['producao', 'terceiros', empresaAtivaId]

  const { data, isLoading } = useQuery({
    queryKey: [...chave, filtro, page],
    queryFn: async () =>
      (
        await producaoApi.get<{ content: Remessa[]; page: { totalElements: number } }>(URL, {
          params: {
            empresaId: empresaAtivaId,
            pendente: filtro === 'pendentes' ? true : undefined,
            page,
          },
        })
      ).data,
    enabled: !!empresaAtivaId,
    placeholderData: keepPreviousData,
  })

  const acao = useMutation({
    mutationFn: (executar: () => Promise<unknown>) => executar(),
    onSuccess: () => {
      setAberta(undefined)
      return cliente.invalidateQueries({ queryKey: chave })
    },
    onError: (erro) => message.error((erro as unknown as AppError).message),
  })

  function abrir(remessa: Remessa | 'nova') {
    form.resetFields()
    form.setFieldsValue({
      data: dayjs(),
      quantidade: remessa === 'nova' ? undefined : remessa.saldo,
    })
    setAberta(remessa)
  }

  async function gravar() {
    const v = await form.validateFields()
    const data = v.data.format('YYYY-MM-DD')
    const { quantidade, documento } = v
    acao.mutate(() =>
      aberta === 'nova'
        ? producaoApi.post(URL, {
            empresaId: empresaAtivaId,
            terceiro: v.terceiro,
            produtoId: v.produtoId,
            quantidade,
            dataRemessa: data,
            prazoRetorno: v.prazo?.format('YYYY-MM-DD'),
            documento,
          })
        : producaoApi.post(
            `${URL}/${aberta!.id}/retornos`,
            { data, quantidade, documento },
            { params: { empresaId: empresaAtivaId } },
          ),
    )
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap gap={8}>
        <Typography.Title level={3} style={{ margin: 0 }}>
          Material em terceiros
        </Typography.Title>
        {podeGerenciar && (
          <Button type="primary" icon={<PlusOutlined />} onClick={() => abrir('nova')}>
            Nova remessa
          </Button>
        )}
      </Flex>
      <Typography.Text type="secondary">
        Controle de industrialização por terceiros. Não emite NF-e nem movimenta o estoque.
      </Typography.Text>
      <Card>
        <Segmented
          style={{ marginBottom: 12 }}
          value={filtro}
          options={[
            { value: 'pendentes', label: 'Pendentes' },
            { value: 'todas', label: 'Todas' },
          ]}
          onChange={(v: 'pendentes' | 'todas') => {
            setFiltro(v)
            setPage(0)
          }}
        />
        <Table<Remessa>
          rowKey="id"
          loading={isLoading}
          dataSource={data?.content ?? []}
          scroll={{ x: 'max-content' }}
          pagination={{
            current: page + 1,
            pageSize: 20,
            total: data?.page.totalElements ?? 0,
            showSizeChanger: false,
            onChange: (p) => setPage(p - 1),
          }}
          columns={[
            { title: 'Terceiro', dataIndex: 'terceiro' },
            { title: 'Material', dataIndex: 'produtoNome' },
            { title: 'Documento', dataIndex: 'documento' },
            { title: 'Remessa', dataIndex: 'dataRemessa', render: dia },
            {
              title: 'Prazo',
              dataIndex: 'prazoRetorno',
              render: (d: string | undefined, r) =>
                d && r.saldo > 0 && dayjs(d).isBefore(dayjs(), 'day') ? (
                  <Tag color="red">{dia(d)} vencido</Tag>
                ) : (
                  dia(d)
                ),
            },
            { title: 'Enviado', dataIndex: 'quantidade', align: 'right' },
            {
              title: 'Saldo',
              dataIndex: 'saldo',
              align: 'right',
              render: (s: number, r) => `${s} ${r.unidade ?? ''}`,
            },
            {
              title: '',
              key: 'acoes',
              render: (_, r) =>
                podeGerenciar && (
                  <Space>
                    {r.saldo > 0 && (
                      <Button size="small" onClick={() => abrir(r)}>
                        Retorno
                      </Button>
                    )}
                    {r.saldo === r.quantidade && (
                      <Popconfirm
                        title="Excluir remessa?"
                        onConfirm={() =>
                          acao.mutate(() =>
                            producaoApi.delete(`${URL}/${r.id}`, {
                              params: { empresaId: empresaAtivaId },
                            }),
                          )
                        }
                      >
                        <Button size="small" danger>
                          Excluir
                        </Button>
                      </Popconfirm>
                    )}
                  </Space>
                ),
            },
          ]}
        />
      </Card>
      <Modal
        title={aberta === 'nova' ? 'Nova remessa' : 'Registrar retorno'}
        open={aberta !== undefined}
        onCancel={() => setAberta(undefined)}
        onOk={gravar}
        okText="Salvar"
        cancelText="Cancelar"
        confirmLoading={acao.isPending}
        forceRender
      >
        <Form form={form} name="remessaForm" layout="vertical">
          {aberta === 'nova' && (
            <>
              <Form.Item name="terceiro" label="Terceiro" rules={[{ required: true }]}>
                <Input maxLength={150} />
              </Form.Item>
              <Form.Item name="produtoId" label="Material" rules={[{ required: true }]}>
                <ProdutoSelect />
              </Form.Item>
            </>
          )}
          <Form.Item name="quantidade" label="Quantidade" rules={[{ required: true }]}>
            <InputNumber style={{ width: '100%' }} min={0.000001} decimalSeparator="," />
          </Form.Item>
          <Form.Item name="data" label="Data" rules={[{ required: true }]}>
            <DatePicker style={{ width: '100%' }} format="DD/MM/YYYY" />
          </Form.Item>
          {aberta === 'nova' && (
            <Form.Item name="prazo" label="Prazo de retorno">
              <DatePicker style={{ width: '100%' }} format="DD/MM/YYYY" />
            </Form.Item>
          )}
          <Form.Item name="documento" label="Documento (nº da nota)">
            <Input maxLength={60} />
          </Form.Item>
        </Form>
      </Modal>
    </Flex>
  )
}
