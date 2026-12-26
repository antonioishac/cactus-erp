import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Flex, Form, InputNumber, Modal, Select, Table, Typography } from 'antd'
import { useState } from 'react'
import { estoqueApi } from '@shared/api/httpClients'
import { detalheDoErro, useEnderecos } from './enderecos'

interface SaldoEnderecado {
  enderecos: { enderecoId: number; codigo: string; quantidade: number }[]
  semEndereco: number
}

/** Onde o produto está dentro do depósito. Só aparece em depósito com endereços. */
export default function EnderecosDoSaldo({ produtoId, depositoId }: { produtoId: number; depositoId: number }) {
  const { message } = App.useApp()
  const cliente = useQueryClient()
  const [form] = Form.useForm()
  const [aberto, setAberto] = useState(false)
  const { data: cadastrados } = useEnderecos(depositoId)
  const temEnderecos = !!cadastrados?.length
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
              <Button size="small" onClick={() => abrir(linha.enderecoId, linha.quantidade)}>
                Alterar
              </Button>
            ),
          },
        ]}
      />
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
