import { useState } from 'react'
import { App, Alert, Button, Card, Flex, Form, Input, Modal, Popconfirm, Select, Space, Switch, Table, Tag } from 'antd'
import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons'
import { useQuery } from '@tanstack/react-query'
import SituacaoTag from '@shared/ui/SituacaoTag'
import LojaShell from './LojaShell'
import { equipeApi, listarPapeis, useLista, type PapelUsuarioLoja, type UsuarioLojaResponse } from './adminApi'

function Equipe({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const { data, isLoading, salvar, excluir } = useLista('loja-equipe', equipeApi, lojaId)
  const { data: papeis = [] } = useQuery({ queryKey: ['loja-papeis'], queryFn: listarPapeis, staleTime: 10 * 60_000 })
  const [aberto, setAberto] = useState(false)
  const [editando, setEditando] = useState<UsuarioLojaResponse | undefined>()
  const [form] = Form.useForm<{ nome: string; email: string; papel: PapelUsuarioLoja; ativa: boolean }>()
  const descricao = (p: PapelUsuarioLoja) => papeis.find((x) => x.papel === p)?.descricao

  function abrir(u?: UsuarioLojaResponse) {
    setEditando(u)
    form.resetFields()
    form.setFieldsValue(u ? { nome: u.nome, email: u.email, papel: u.papel, ativa: u.situacao === 'ATIVO' } : { ativa: true, papel: 'PEDIDOS' })
    setAberto(true)
  }
  async function enviar() {
    const { ativa, ...v } = await form.validateFields()
    try {
      await salvar.mutateAsync({ id: editando?.id, body: { ...v, lojaId, situacao: ativa ? 'ATIVO' : 'INATIVO' } })
      message.success('Usuário salvo.')
      setAberto(false)
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao salvar.')
    }
  }
  return (
    <Flex vertical gap={16}>
      <Alert
        type="info"
        showIcon
        title="Papéis"
        description={
          <ul style={{ margin: 0, paddingLeft: 18 }}>
            {papeis.map((p) => (
              <li key={p.papel}>
                <b>{p.papel}</b>: {p.descricao}
              </li>
            ))}
          </ul>
        }
      />
      <Card
        title="Equipe da loja"
        extra={
          <Button type="primary" icon={<PlusOutlined />} disabled={!podeGerenciar} onClick={() => abrir()}>
            Adicionar pessoa
          </Button>
        }
      >
        <Table
          rowKey="id"
          size="small"
          loading={isLoading}
          dataSource={data}
          pagination={false}
          columns={[
            { title: 'Nome', dataIndex: 'nome' },
            { title: 'E-mail', dataIndex: 'email' },
            { title: 'Papel', dataIndex: 'papel', render: (p: PapelUsuarioLoja) => <Tag title={descricao(p)}>{p}</Tag> },
            { title: 'Situação', dataIndex: 'situacao', render: (s) => <SituacaoTag situacao={s} /> },
            {
              title: '',
              render: (_, u) => (
                <Space>
                  <Button size="small" icon={<EditOutlined />} aria-label="Editar usuário" disabled={!podeGerenciar} onClick={() => abrir(u)} />
                  <Popconfirm title="Remover da equipe?" onConfirm={() => excluir.mutate(u.id)}>
                    <Button size="small" danger icon={<DeleteOutlined />} aria-label="Remover usuário" disabled={!podeGerenciar} />
                  </Popconfirm>
                </Space>
              ),
            },
          ]}
        />
      </Card>
      <Modal open={aberto} title={editando ? 'Editar usuário' : 'Adicionar pessoa'} onCancel={() => setAberto(false)} onOk={enviar} confirmLoading={salvar.isPending} okText="Salvar" destroyOnHidden>
        <Form form={form} name="equipeLojaForm" layout="vertical">
          <Form.Item name="nome" label="Nome" rules={[{ required: true, max: 120 }]}>
            <Input />
          </Form.Item>
          <Form.Item name="email" label="E-mail" rules={[{ required: true, type: 'email' }]}>
            <Input disabled={!!editando} />
          </Form.Item>
          <Form.Item name="papel" label="Papel" rules={[{ required: true }]}>
            <Select options={papeis.map((p) => ({ value: p.papel, label: `${p.papel} — ${p.descricao}` }))} />
          </Form.Item>
          <Form.Item name="ativa" label="Acesso ativo" valuePropName="checked">
            <Switch />
          </Form.Item>
        </Form>
      </Modal>
    </Flex>
  )
}

export default function EquipeLojaPage() {
  return (
    <LojaShell titulo="Usuários e permissões" descricao="Quem trabalha na loja e o que cada papel pode fazer.">
      {(ctx) => <Equipe {...ctx} />}
    </LojaShell>
  )
}
