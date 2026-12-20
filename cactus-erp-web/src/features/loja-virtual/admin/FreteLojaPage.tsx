import { useEffect, useState } from 'react'
import { App, Button, Card, Flex, Form, Input, InputNumber, Modal, Popconfirm, Space, Switch, Table, Typography } from 'antd'
import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { moeda } from '@shared/format/moeda'
import SituacaoTag from '@shared/ui/SituacaoTag'
import { atualizarLoja } from '../api'
import { useLoja } from '../queries'
import LojaShell from './LojaShell'
import {
  freteApi,
  salvarConfiguracao,
  useConfiguracao,
  useLista,
  type ConfiguracaoLoja,
  type FreteRegraRequest,
  type FreteRegraResponse,
} from './adminApi'

const { Text } = Typography

const cepMask = (v: string) => v.replace(/\D/g, '').slice(0, 8)

function FreteGratisCard({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const { data: loja } = useLoja(lojaId)
  const [editado, setValor] = useState<number | null | undefined>(undefined)
  const valor = editado === undefined ? (loja?.freteGratisAcima ?? null) : editado
  const salvar = useMutation({
    mutationFn: async () => {
      if (!loja) return
      await atualizarLoja(lojaId, {
        nome: loja.nome,
        razaoSocial: loja.razaoSocial,
        cnpj: loja.cnpj,
        empresaId: loja.empresaId,
        subdominio: loja.subdominio,
        emailContato: loja.emailContato,
        telefone: loja.telefone,
        planoAssinatura: loja.planoAssinatura,
        corPrimaria: loja.corPrimaria,
        freteGratisAcima: valor ?? undefined,
      })
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['lojas', lojaId] })
      void queryClient.invalidateQueries({ queryKey: ['lojas-todas'] })
    },
  })
  return (
    <Card title="Frete grátis">
      <Flex gap={12} align="center" wrap>
        <Text>Frete grátis em pedidos a partir de (R$)</Text>
        <InputNumber min={0} value={valor} onChange={setValor} disabled={!podeGerenciar} style={{ width: 160 }} placeholder="sem frete grátis" />
        <Button
          type="primary"
          disabled={!podeGerenciar || !loja}
          loading={salvar.isPending}
          onClick={async () => {
            try {
              await salvar.mutateAsync()
              message.success('Regra de frete grátis salva.')
            } catch (e) {
              message.error(e instanceof Error ? e.message : 'Falha ao salvar.')
            }
          }}
        >
          Salvar
        </Button>
      </Flex>
    </Card>
  )
}

function RetiradaCard({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const { data, isLoading } = useConfiguracao(lojaId)
  const [form] = Form.useForm<ConfiguracaoLoja>()
  useEffect(() => {
    if (data) form.setFieldsValue(data)
  }, [data, form])
  const salvar = useMutation({
    mutationFn: (v: ConfiguracaoLoja) => salvarConfiguracao(lojaId, { ...data, ...v } as ConfiguracaoLoja),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['loja-config', lojaId] }),
  })
  return (
    <Card title="Retirada na loja" loading={isLoading}>
      <Form form={form} name="retiradaForm" layout="vertical" disabled={!podeGerenciar}>
        <Form.Item name="retiradaAtiva" label="Oferecer retirada na loja" valuePropName="checked">
          <Switch />
        </Form.Item>
        <Form.Item name="retiradaEndereco" label="Endereço de retirada" rules={[{ max: 300 }]}>
          <Input />
        </Form.Item>
        <Form.Item name="retiradaPrazoHoras" label="Pronto em (horas)">
          <InputNumber min={0} max={720} />
        </Form.Item>
        <Form.Item name="retiradaInstrucoes" label="Instruções" rules={[{ max: 300 }]}>
          <Input.TextArea rows={2} />
        </Form.Item>
        <Button
          type="primary"
          disabled={!podeGerenciar}
          loading={salvar.isPending}
          onClick={async () => {
            try {
              await salvar.mutateAsync(await form.validateFields())
              message.success('Retirada salva.')
            } catch (e) {
              message.error(e instanceof Error ? e.message : 'Falha ao salvar.')
            }
          }}
        >
          Salvar retirada
        </Button>
      </Form>
    </Card>
  )
}

function Tabela({ lojaId, podeGerenciar }: { lojaId: number; podeGerenciar: boolean }) {
  const { message } = App.useApp()
  const { data, isLoading, salvar, excluir } = useLista('loja-frete', freteApi, lojaId)
  const [aberto, setAberto] = useState(false)
  const [editando, setEditando] = useState<FreteRegraResponse | undefined>()
  const [form] = Form.useForm<FreteRegraRequest & { ativa: boolean }>()

  function abrir(r?: FreteRegraResponse) {
    setEditando(r)
    form.resetFields()
    form.setFieldsValue(r ? { ...r, ativa: r.situacao === 'ATIVO' } : { prazoDias: 5, valorBase: 0, valorPorKg: 0, ativa: true })
    setAberto(true)
  }
  async function enviar() {
    const v = await form.validateFields()
    const { ativa, ...resto } = v
    try {
      await salvar.mutateAsync({ id: editando?.id, body: { ...resto, lojaId, situacao: ativa ? 'ATIVO' : 'INATIVO' } })
      message.success('Regra salva.')
      setAberto(false)
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao salvar.')
    }
  }
  return (
    <Card
      title="Tabela de frete própria (por faixa de CEP)"
      extra={
        <Button type="primary" icon={<PlusOutlined />} disabled={!podeGerenciar} onClick={() => abrir()}>
          Nova regra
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
          { title: 'CEP', render: (_, r) => `${r.cepInicio} a ${r.cepFim}` },
          { title: 'Até (kg)', dataIndex: 'pesoMaxKg', render: (v) => v ?? '—' },
          { title: 'Base', dataIndex: 'valorBase', render: (v) => moeda(v) },
          { title: 'Por kg', dataIndex: 'valorPorKg', render: (v) => moeda(v ?? 0) },
          { title: 'Prazo', dataIndex: 'prazoDias', render: (v) => `${v} dias` },
          { title: 'Grátis acima', dataIndex: 'gratisAcima', render: (v) => (v ? moeda(v) : '—') },
          { title: 'Situação', dataIndex: 'situacao', render: (s) => <SituacaoTag situacao={s} /> },
          {
            title: '',
            render: (_, r) => (
              <Space>
                <Button size="small" icon={<EditOutlined />} aria-label="Editar regra" disabled={!podeGerenciar} onClick={() => abrir(r)} />
                <Popconfirm title="Excluir esta regra?" onConfirm={() => excluir.mutate(r.id)}>
                  <Button size="small" danger icon={<DeleteOutlined />} aria-label="Excluir regra" disabled={!podeGerenciar} />
                </Popconfirm>
              </Space>
            ),
          },
        ]}
      />
      <Modal
        open={aberto}
        title={editando ? 'Editar regra de frete' : 'Nova regra de frete'}
        onCancel={() => setAberto(false)}
        onOk={enviar}
        confirmLoading={salvar.isPending}
        okText="Salvar"
        destroyOnHidden
      >
        <Form form={form} name="freteRegraForm" layout="vertical">
          <Form.Item name="nome" label="Nome" rules={[{ required: true, max: 80 }]}>
            <Input placeholder="Entrega Grande SP" />
          </Form.Item>
          <Flex gap={12}>
            <Form.Item name="cepInicio" label="CEP inicial" normalize={cepMask} rules={[{ required: true, pattern: /^\d{8}$/, message: '8 dígitos' }]} style={{ flex: 1 }}>
              <Input placeholder="01000000" />
            </Form.Item>
            <Form.Item name="cepFim" label="CEP final" normalize={cepMask} rules={[{ required: true, pattern: /^\d{8}$/, message: '8 dígitos' }]} style={{ flex: 1 }}>
              <Input placeholder="09999999" />
            </Form.Item>
          </Flex>
          <Flex gap={12}>
            <Form.Item name="valorBase" label="Valor base (R$)" rules={[{ required: true }]}>
              <InputNumber min={0} />
            </Form.Item>
            <Form.Item name="valorPorKg" label="Valor por kg (R$)">
              <InputNumber min={0} />
            </Form.Item>
            <Form.Item name="prazoDias" label="Prazo (dias)" rules={[{ required: true }]}>
              <InputNumber min={0} max={120} />
            </Form.Item>
          </Flex>
          <Flex gap={12}>
            <Form.Item name="pesoMaxKg" label="Peso máximo (kg)">
              <InputNumber min={0.001} placeholder="sem limite" />
            </Form.Item>
            <Form.Item name="gratisAcima" label="Grátis acima de (R$)">
              <InputNumber min={0.01} placeholder="nunca" />
            </Form.Item>
          </Flex>
          <Form.Item name="ativa" label="Regra ativa" valuePropName="checked">
            <Switch />
          </Form.Item>
        </Form>
      </Modal>
    </Card>
  )
}

export default function FreteLojaPage() {
  return (
    <LojaShell titulo="Frete e entrega" descricao="Frete grátis, retirada na loja e tabela de frete por faixa de CEP.">
      {(ctx) => (
        <Flex vertical gap={16}>
          <FreteGratisCard {...ctx} />
          <RetiradaCard {...ctx} />
          <Tabela {...ctx} />
        </Flex>
      )}
    </LojaShell>
  )
}
