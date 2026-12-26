import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Flex, Form, InputNumber, Modal, Select, Table, Typography } from 'antd'
import { useState } from 'react'
import { estoqueApi } from '@shared/api/httpClients'
import { detalheDoErro, useEnderecos } from './enderecos'

interface SaldoEnderecado {
  enderecos: { enderecoId: number; codigo: string; quantidade: number }[]
  semEndereco: number
}

interface Sugestao {
  enderecoId: number
  codigo: string
  capacidadeLivre: number | null
  jaTemProduto: boolean
}

/** Onde o produto está dentro do depósito. Só aparece em depósito com endereços. */
export default function EnderecosDoSaldo({ produtoId, depositoId }: { produtoId: number; depositoId: number }) {
  const { message } = App.useApp()
  const cliente = useQueryClient()
  const [form] = Form.useForm()
  const [aberto, setAberto] = useState(false)
  const { data: cadastrados } = useEnderecos(depositoId)
  const temEnderecos = !!cadastrados?.length
  const [origem, setOrigem] = useState<SaldoEnderecado['enderecos'][number]>()
  const [formMover] = Form.useForm()
  const { data: sugestoes } = useQuery({
    queryKey: ['estoque', 'saldo-endereco', 'sugestao', produtoId, depositoId],
    enabled: temEnderecos,
    queryFn: async () =>
      (await estoqueApi.get<Sugestao[]>('/api/v1/enderecos/sugestao', { params: { produtoId, depositoId } })).data,
  })
  const { data } = useQuery({
    queryKey: ['estoque', 'saldo-endereco', produtoId, depositoId],
    enabled: temEnderecos,
    queryFn: async () =>
      (await estoqueApi.get<SaldoEnderecado>('/api/v1/enderecos/saldos', { params: { produtoId, depositoId } })).data,
  })
  const salvar = useMutation({
    mutationFn: ({ enderecoId, quantidade }: { enderecoId: number; quantidade: number }) =>
      estoqueApi.put(`/api/v1/enderecos/${enderecoId}/saldo`, { produtoId, quantidade }),
    onSuccess: () => {
      setAberto(false)
      return cliente.invalidateQueries({ queryKey: ['estoque', 'saldo-endereco'] })
    },
    onError: (erro) => {
      message.error(detalheDoErro(erro))
    },
  })
  const mover = useMutation({
    mutationFn: (corpo: { destinoId: number; quantidade: number }) =>
      estoqueApi.post('/api/v1/enderecos/movimentacoes', { ...corpo, produtoId, origemId: origem?.enderecoId }),
    onSuccess: () => {
      setOrigem(undefined)
      return cliente.invalidateQueries({ queryKey: ['estoque', 'saldo-endereco'] })
    },
    onError: (erro) => {
      message.error(detalheDoErro(erro))
    },
  })
  if (!temEnderecos) return null

  const abrir = (enderecoId?: number, quantidade?: number) => {
    form.setFieldsValue({ enderecoId, quantidade })
    setAberto(true)
  }

  return (
    <Flex vertical gap={8} align="start" style={{ width: '100%' }}>
      <Flex gap={12} align="center">
        <Button size="small" onClick={() => abrir()}>
          Endereçar
        </Button>
        <Typography.Text type="secondary">Sem endereço: {data?.semEndereco ?? '-'}</Typography.Text>
        {!!data?.semEndereco && !!sugestoes?.length && (
          <Typography.Text type="secondary">
            Guardar em:
            {sugestoes.slice(0, 3).map((s) => (
              <Button
                key={s.enderecoId}
                type="link"
                size="small"
                title={s.jaTemProduto ? 'Já tem este produto' : 'Endereço vazio'}
                onClick={() => {
                  const atual = data.enderecos.find((l) => l.enderecoId === s.enderecoId)?.quantidade ?? 0
                  abrir(s.enderecoId, atual + Math.min(data.semEndereco, s.capacidadeLivre ?? data.semEndereco))
                }}
              >
                {s.codigo}
              </Button>
            ))}
          </Typography.Text>
        )}
      </Flex>
      <Table<SaldoEnderecado['enderecos'][number]>
        rowKey="enderecoId"
        size="small"
        style={{ width: '100%' }}
        pagination={false}
        dataSource={data?.enderecos ?? []}
        locale={{ emptyText: 'Produto ainda não endereçado' }}
        columns={[
          { title: 'Endereço', dataIndex: 'codigo' },
          { title: 'Quantidade', dataIndex: 'quantidade', align: 'right' },
          {
            key: 'acoes',
            render: (_, linha) => (
              <Flex gap={8}>
                <Button size="small" onClick={() => abrir(linha.enderecoId, linha.quantidade)}>
                  Alterar
                </Button>
                <Button
                  size="small"
                  onClick={() => {
                    formMover.setFieldsValue({ destinoId: undefined, quantidade: linha.quantidade })
                    setOrigem(linha)
                  }}
                >
                  Mover
                </Button>
              </Flex>
            ),
          },
        ]}
      />
      <Modal
        title={`Mover de ${origem?.codigo ?? ''}`}
        open={!!origem}
        forceRender
        confirmLoading={mover.isPending}
        onOk={async () => mover.mutate(await formMover.validateFields())}
        onCancel={() => setOrigem(undefined)}
      >
        <Form form={formMover} layout="vertical">
          <Form.Item name="destinoId" label="Destino" rules={[{ required: true }]}>
            <Select
              showSearch
              optionFilterProp="label"
              options={cadastrados
                ?.filter((e) => e.ativo && e.id !== origem?.enderecoId)
                .map((e) => ({ value: e.id, label: e.codigo }))}
            />
          </Form.Item>
          <Form.Item name="quantidade" label="Quantidade" rules={[{ required: true }]}>
            <InputNumber min={0.000001} max={origem?.quantidade} style={{ width: '100%' }} />
          </Form.Item>
        </Form>
      </Modal>
      <Modal
        title="Quantidade no endereço"
        open={aberto}
        forceRender
        confirmLoading={salvar.isPending}
        onOk={async () => salvar.mutate(await form.validateFields())}
        onCancel={() => setAberto(false)}
      >
        <Form form={form} layout="vertical">
          <Form.Item name="enderecoId" label="Endereço" rules={[{ required: true }]}>
            <Select
              showSearch
              optionFilterProp="label"
              options={cadastrados?.map((e) => ({ value: e.id, label: e.codigo }))}
              onChange={(id) =>
                form.setFieldValue('quantidade', data?.enderecos.find((l) => l.enderecoId === id)?.quantidade)
              }
            />
          </Form.Item>
          <Form.Item name="quantidade" label="Quantidade" rules={[{ required: true }]} extra="0 retira o produto do endereço">
            <InputNumber min={0} style={{ width: '100%' }} />
          </Form.Item>
        </Form>
      </Modal>
    </Flex>
  )
}
