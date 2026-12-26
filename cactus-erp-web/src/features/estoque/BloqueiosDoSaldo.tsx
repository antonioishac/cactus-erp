import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Flex, Form, Input, InputNumber, Modal, Select, Table } from 'antd'
import dayjs from 'dayjs'
import { useState } from 'react'
import { estoqueApi } from '@shared/api/httpClients'
import type { PageResponse } from '@shared/api/pageResponse'

const MOTIVOS = { BLOQUEIO: 'Bloqueio', QUARENTENA: 'Quarentena', AVARIA: 'Avaria' }

interface Bloqueio {
  id: number
  motivo: keyof typeof MOTIVOS
  observacao?: string
  quantidadePendente: number
  dataCriacao: string
}

/** Bloqueios ativos de um produto num depósito: bloquear, liberar ou descartar como perda. */
export default function BloqueiosDoSaldo({ produtoId, depositoId }: { produtoId: number; depositoId: number }) {
  const { message } = App.useApp()
  const cliente = useQueryClient()
  const [form] = Form.useForm()
  const [aberto, setAberto] = useState(false)
  const [baixa, setBaixa] = useState<{ id: number; tipo: 'liberar' | 'descartar' }>()
  const { data, isLoading } = useQuery({
    queryKey: ['estoque', 'bloqueios', produtoId, depositoId],
    queryFn: async () =>
      (
        await estoqueApi.get<PageResponse<Bloqueio>>('/api/v1/bloqueios', {
          params: { produtoId, depositoId, situacao: 'ATIVO', size: 100 },
        })
      ).data,
  })
  const fechar = () => {
    setAberto(false)
    setBaixa(undefined)
  }
  const acao = useMutation({
    mutationFn: ({ url, corpo }: { url: string; corpo: object }) => estoqueApi.post(url, corpo),
    onSuccess: () => {
      fechar()
      return cliente.invalidateQueries({ queryKey: ['estoque'] })
    },
    onError: (erro: { response?: { data?: { detail?: string } } }) => {
      message.error(erro.response?.data?.detail ?? 'Não foi possível concluir a operação')
    },
  })

  const confirmar = async () => {
    const valores = await form.validateFields()
    acao.mutate(
      baixa
        ? { url: `/api/v1/bloqueios/${baixa.id}/${baixa.tipo}`, corpo: valores }
        : { url: '/api/v1/bloqueios', corpo: { ...valores, produtoId, depositoId } },
    )
  }

  return (
    <Flex vertical gap={8} align="start">
      <Button size="small" onClick={() => setAberto(true)}>
        Bloquear saldo
      </Button>
      <Table<Bloqueio>
        rowKey="id"
        size="small"
        style={{ width: '100%' }}
        pagination={false}
        loading={isLoading}
        dataSource={data?.conteudo ?? []}
        locale={{ emptyText: 'Nenhum saldo bloqueado' }}
        columns={[
          { title: 'Motivo', dataIndex: 'motivo', render: (v: Bloqueio['motivo']) => MOTIVOS[v] },
          { title: 'Observação', dataIndex: 'observacao' },
          { title: 'Quantidade', dataIndex: 'quantidadePendente', align: 'right' },
          { title: 'Desde', dataIndex: 'dataCriacao', render: (v: string) => dayjs(v).format('DD/MM/YYYY HH:mm') },
          {
            key: 'acoes',
            render: (_, bloqueio) => (
              <Flex gap={8}>
                <Button size="small" onClick={() => setBaixa({ id: bloqueio.id, tipo: 'liberar' })}>
                  Liberar
                </Button>
                <Button size="small" danger onClick={() => setBaixa({ id: bloqueio.id, tipo: 'descartar' })}>
                  Descartar
                </Button>
              </Flex>
            ),
          },
        ]}
      />
      <Modal
        title={baixa ? (baixa.tipo === 'liberar' ? 'Liberar saldo' : 'Descartar como perda') : 'Bloquear saldo'}
        open={aberto || !!baixa}
        confirmLoading={acao.isPending}
        destroyOnHidden
        onOk={confirmar}
        onCancel={fechar}
      >
        <Form form={form} layout="vertical" preserve={false}>
          {!baixa && (
            <Form.Item name="motivo" label="Motivo" rules={[{ required: true }]}>
              <Select options={Object.entries(MOTIVOS).map(([value, label]) => ({ value, label }))} />
            </Form.Item>
          )}
          <Form.Item name="quantidade" label="Quantidade" rules={[{ required: !baixa }]} extra={baixa && 'Vazio = tudo'}>
            <InputNumber min={0.000001} style={{ width: '100%' }} />
          </Form.Item>
          {!baixa && (
            <Form.Item name="observacao" label="Observação">
              <Input maxLength={200} />
            </Form.Item>
          )}
          {baixa?.tipo === 'descartar' && (
            <Form.Item name="aprovadorId" label="Aprovador (ID)" extra="Só acima do limite de aprovação">
              <InputNumber min={1} style={{ width: '100%' }} />
            </Form.Item>
          )}
        </Form>
      </Modal>
    </Flex>
  )
}
