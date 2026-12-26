import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Flex, Form, Input, InputNumber, Modal, Popconfirm, Select, Switch, Table } from 'antd'
import { useState, type Key } from 'react'
import { estoqueApi } from '@shared/api/httpClients'
import { FORMATOS, htmlEtiquetas, imprimirHtml, type FormatoEtiqueta } from '@shared/etiquetas/impressao'
import { detalheDoErro, TIPOS_ENDERECO, useEnderecos, type Endereco } from './enderecos'

const PARTES = [
  ['rua', 'Rua'],
  ['predio', 'Prédio'],
  ['nivel', 'Nível'],
  ['posicao', 'Posição'],
] as const

/** Cadastro dos endereços (opcionais) de um depósito. */
export default function EnderecosDoDeposito({ depositoId, podeGerenciar }: { depositoId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const cliente = useQueryClient()
  const [form] = Form.useForm()
  const [edicao, setEdicao] = useState<Partial<Endereco>>()
  const { data, isLoading } = useEnderecos(depositoId)
  const [formato, setFormato] = useState<FormatoEtiqueta>('a4_24')
  const [selecionados, setSelecionados] = useState<Key[]>([])
  // Sem seleção, imprime todos.
  const imprimir = () => {
    const alvo = (data ?? []).filter((e) => !selecionados.length || selecionados.includes(e.id))
    const etiquetas = alvo.map((e) => ({ nome: TIPOS_ENDERECO[e.tipo], codigo: e.codigo, quantidade: 1 }))
    imprimirHtml(htmlEtiquetas(etiquetas, formato))
  }
  const acao = useMutation({
    mutationFn: (chamada: () => Promise<unknown>) => chamada(),
    onSuccess: () => {
      setEdicao(undefined)
      return cliente.invalidateQueries({ queryKey: ['estoque', 'enderecos'] })
    },
    onError: (erro) => {
      message.error(detalheDoErro(erro))
    },
  })
  const salvar = async () => {
    const corpo = { ...(await form.validateFields()), depositoId }
    acao.mutate(() =>
      edicao?.id ? estoqueApi.put(`/api/v1/enderecos/${edicao.id}`, corpo) : estoqueApi.post('/api/v1/enderecos', corpo),
    )
  }

  return (
    <Card
      title="Endereços"
      extra={
        <Flex gap={8}>
          <Select<FormatoEtiqueta>
            style={{ width: 260 }}
            value={formato}
            onChange={setFormato}
            options={Object.entries(FORMATOS).map(([value, f]) => ({ value: value as FormatoEtiqueta, label: f.rotulo }))}
          />
          <Button disabled={!data?.length} onClick={imprimir}>
            Etiquetas
          </Button>
          <Button disabled={!podeGerenciar} onClick={() => setEdicao({ tipo: 'PICKING', ativo: true })}>
            Novo endereço
          </Button>
        </Flex>
      }
    >
      <Table<Endereco>
        rowKey="id"
        rowSelection={{ selectedRowKeys: selecionados, onChange: setSelecionados }}
        size="small"
        loading={isLoading}
        dataSource={data ?? []}
        locale={{ emptyText: 'Depósito sem endereçamento' }}
        columns={[
          { title: 'Endereço', dataIndex: 'codigo' },
          { title: 'Tipo', dataIndex: 'tipo', render: (v: Endereco['tipo']) => TIPOS_ENDERECO[v] },
          { title: 'Capacidade', dataIndex: 'capacidade', align: 'right' },
          { title: 'Ativo', dataIndex: 'ativo', render: (v: boolean) => (v ? 'Sim' : 'Não') },
          {
            key: 'acoes',
            render: (_, endereco) =>
              podeGerenciar && (
                <Flex gap={8}>
                  <Button size="small" onClick={() => setEdicao(endereco)}>
                    Editar
                  </Button>
                  <Popconfirm
                    title="Excluir endereço?"
                    onConfirm={() => acao.mutate(() => estoqueApi.delete(`/api/v1/enderecos/${endereco.id}`))}
                  >
                    <Button size="small" danger>
                      Excluir
                    </Button>
                  </Popconfirm>
                </Flex>
              ),
          },
        ]}
      />
      <Modal
        title={edicao?.id ? 'Editar endereço' : 'Novo endereço'}
        open={!!edicao}
        confirmLoading={acao.isPending}
        destroyOnHidden
        onOk={salvar}
        onCancel={() => setEdicao(undefined)}
      >
        <Form form={form} layout="vertical" preserve={false} initialValues={edicao}>
          <Flex gap={8}>
            {PARTES.map(([name, label]) => (
              <Form.Item key={name} name={name} label={label} rules={[{ required: true, whitespace: true }]}>
                <Input maxLength={10} />
              </Form.Item>
            ))}
          </Flex>
          <Form.Item name="tipo" label="Tipo" rules={[{ required: true }]}>
            <Select options={Object.entries(TIPOS_ENDERECO).map(([value, label]) => ({ value, label }))} />
          </Form.Item>
          <Form.Item name="capacidade" label="Capacidade (unidades)" extra="Vazio = sem limite">
            <InputNumber min={0.000001} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="ativo" label="Ativo" valuePropName="checked">
            <Switch />
          </Form.Item>
        </Form>
      </Modal>
    </Card>
  )
}
