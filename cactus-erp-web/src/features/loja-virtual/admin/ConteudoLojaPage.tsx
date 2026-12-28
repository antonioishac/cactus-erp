import { useState } from 'react'
import { App, Button, Card, Flex, Form, Input, Modal, Popconfirm, Segmented, Space, Switch, Table, Tabs } from 'antd'
import { ArrowDownOutlined, ArrowUpOutlined, DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons'
import { useMutation } from '@tanstack/react-query'
import SituacaoTag from '@shared/ui/SituacaoTag'
import LojaShell from './LojaShell'
import {
  menusApi,
  paginasApi,
  reordenarMenu,
  useLista,
  type MenuResponse,
  type PaginaRequest,
  type PaginaResponse,
  type PosicaoMenu,
} from './adminApi'

const slugify = (v: string) =>
  v
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')

function Paginas({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const { data, isLoading, salvar, excluir } = useLista('loja-paginas', paginasApi, lojaId)
  const [aberto, setAberto] = useState(false)
  const [editando, setEditando] = useState<PaginaResponse | undefined>()
  const [form] = Form.useForm<PaginaRequest & { ativa: boolean }>()

  function abrir(p?: PaginaResponse) {
    setEditando(p)
    form.resetFields()
    form.setFieldsValue(p ? { ...p, ativa: p.situacao === 'ATIVO' } : { ativa: true })
    setAberto(true)
  }
  async function enviar() {
    const { ativa, ...v } = await form.validateFields()
    try {
      await salvar.mutateAsync({ id: editando?.id, body: { ...v, lojaId, situacao: ativa ? 'ATIVO' : 'INATIVO' } })
      message.success('Página salva.')
      setAberto(false)
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao salvar.')
    }
  }
  return (
    <>
      <Flex justify="space-between" style={{ marginBottom: 12 }}>
        <span>Sobre nós, trocas e devoluções, privacidade, termos... Aparecem em /pagina/&lt;endereço&gt; na vitrine.</span>
        <Button type="primary" icon={<PlusOutlined />} disabled={!podeGerenciar} onClick={() => abrir()}>
          Nova página
        </Button>
      </Flex>
      <Table
        rowKey="id"
        size="small"
        loading={isLoading}
        dataSource={data}
        pagination={false}
        columns={[
          { title: 'Título', dataIndex: 'titulo' },
          { title: 'Endereço', dataIndex: 'slug', render: (s) => `/pagina/${s}` },
          { title: 'Situação', dataIndex: 'situacao', render: (s) => <SituacaoTag situacao={s} /> },
          {
            title: '',
            render: (_, p) => (
              <Space>
                <Button size="small" icon={<EditOutlined />} aria-label="Editar página" disabled={!podeGerenciar} onClick={() => abrir(p)} />
                <Popconfirm title="Excluir esta página?" onConfirm={() => excluir.mutate(p.id)}>
                  <Button size="small" danger icon={<DeleteOutlined />} aria-label="Excluir página" disabled={!podeGerenciar} />
                </Popconfirm>
              </Space>
            ),
          },
        ]}
      />
      <Modal open={aberto} title={editando ? 'Editar página' : 'Nova página'} onCancel={() => setAberto(false)} onOk={enviar} confirmLoading={salvar.isPending} okText="Salvar" width={640} destroyOnHidden>
        <Form form={form} name="paginaLojaForm" layout="vertical">
          <Form.Item
            name="titulo"
            label="Título"
            rules={[{ required: true, max: 120 }]}
          >
            <Input
              onChange={(e) => {
                if (!editando && !form.isFieldTouched('slug')) form.setFieldValue('slug', slugify(e.target.value))
              }}
            />
          </Form.Item>
          <Form.Item label="Endereço (slug)" required>
            <Space.Compact block>
              <Space.Addon>/pagina/</Space.Addon>
              <Form.Item name="slug" noStyle rules={[{ required: true, pattern: /^[a-z0-9]+(-[a-z0-9]+)*$/, message: 'minúsculas, números e hífen' }]}>
                <Input />
              </Form.Item>
            </Space.Compact>
          </Form.Item>
          <Form.Item name="conteudo" label="Conteúdo" extra="Texto simples; separe parágrafos com uma linha em branco." rules={[{ required: true, max: 20000 }]}>
            <Input.TextArea rows={10} />
          </Form.Item>
          <Form.Item name="ativa" label="Publicada" valuePropName="checked">
            <Switch />
          </Form.Item>
        </Form>
      </Modal>
    </>
  )
}

function Menus({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const { data, isLoading, salvar, excluir, invalidar } = useLista('loja-menus', menusApi, lojaId)
  const [posicao, setPosicao] = useState<PosicaoMenu>('CABECALHO')
  const [aberto, setAberto] = useState(false)
  const [editando, setEditando] = useState<MenuResponse | undefined>()
  const [form] = Form.useForm<{ rotulo: string; url: string; ativa: boolean }>()
  const itens = (data ?? []).filter((m) => m.posicao === posicao)
  const reordenar = useMutation({ mutationFn: (ids: number[]) => reordenarMenu(lojaId, posicao, ids), onSuccess: invalidar })

  function mover(i: number, delta: number) {
    const ids = itens.map((m) => m.id)
    const alvo = i + delta
    if (alvo < 0 || alvo >= ids.length) return
    ;[ids[i], ids[alvo]] = [ids[alvo]!, ids[i]!]
    reordenar.mutate(ids)
  }
  function abrir(m?: MenuResponse) {
    setEditando(m)
    form.resetFields()
    form.setFieldsValue(m ? { rotulo: m.rotulo, url: m.url, ativa: m.situacao === 'ATIVO' } : { ativa: true })
    setAberto(true)
  }
  async function enviar() {
    const { ativa, ...v } = await form.validateFields()
    try {
      await salvar.mutateAsync({ id: editando?.id, body: { ...v, lojaId, posicao, situacao: ativa ? 'ATIVO' : 'INATIVO' } })
      message.success('Item salvo.')
      setAberto(false)
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao salvar.')
    }
  }
  return (
    <>
      <Flex justify="space-between" style={{ marginBottom: 12 }} wrap gap={8}>
        <Segmented
          value={posicao}
          onChange={(v) => setPosicao(v as PosicaoMenu)}
          options={[
            { value: 'CABECALHO', label: 'Menu do cabeçalho' },
            { value: 'RODAPE', label: 'Menu do rodapé' },
          ]}
        />
        <Button type="primary" icon={<PlusOutlined />} disabled={!podeGerenciar} onClick={() => abrir()}>
          Novo item
        </Button>
      </Flex>
      <Table
        rowKey="id"
        size="small"
        loading={isLoading}
        dataSource={itens}
        pagination={false}
        columns={[
          { title: 'Rótulo', dataIndex: 'rotulo' },
          { title: 'Link', dataIndex: 'url' },
          { title: 'Situação', dataIndex: 'situacao', render: (s) => <SituacaoTag situacao={s} /> },
          {
            title: '',
            render: (_, m, i) => (
              <Space>
                <Button size="small" icon={<ArrowUpOutlined />} aria-label="Subir" disabled={!podeGerenciar || i === 0} onClick={() => mover(i, -1)} />
                <Button size="small" icon={<ArrowDownOutlined />} aria-label="Descer" disabled={!podeGerenciar || i === itens.length - 1} onClick={() => mover(i, 1)} />
                <Button size="small" icon={<EditOutlined />} aria-label="Editar item" disabled={!podeGerenciar} onClick={() => abrir(m)} />
                <Popconfirm title="Excluir este item?" onConfirm={() => excluir.mutate(m.id)}>
                  <Button size="small" danger icon={<DeleteOutlined />} aria-label="Excluir item" disabled={!podeGerenciar} />
                </Popconfirm>
              </Space>
            ),
          },
        ]}
      />
      <Modal open={aberto} title={editando ? 'Editar item de menu' : 'Novo item de menu'} onCancel={() => setAberto(false)} onOk={enviar} confirmLoading={salvar.isPending} okText="Salvar" destroyOnHidden>
        <Form form={form} name="menuLojaForm" layout="vertical">
          <Form.Item name="rotulo" label="Rótulo" rules={[{ required: true, max: 60 }]}>
            <Input />
          </Form.Item>
          <Form.Item name="url" label="Link" extra="Caminho da loja (/pagina/trocas, /produtos) ou URL completa." rules={[{ required: true, max: 300, pattern: /^(\/|https?:\/\/)/, message: 'Comece com / ou http(s)://' }]}>
            <Input placeholder="/pagina/trocas" />
          </Form.Item>
          <Form.Item name="ativa" label="Visível" valuePropName="checked">
            <Switch />
          </Form.Item>
        </Form>
      </Modal>
    </>
  )
}

export default function ConteudoLojaPage() {
  return (
    <LojaShell titulo="Páginas e menus" descricao="Conteúdo institucional e navegação da vitrine.">
      {(ctx) => (
        <Card>
          <Tabs
            items={[
              { key: 'paginas', label: 'Páginas institucionais', children: <Paginas {...ctx} /> },
              { key: 'menus', label: 'Menus', children: <Menus {...ctx} /> },
            ]}
          />
        </Card>
      )}
    </LojaShell>
  )
}
