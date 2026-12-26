import { useState } from 'react'
import {
  App,
  Button,
  Card,
  Flex,
  Form,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Space,
  Table,
  Typography,
} from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import type { AppError } from '@shared/api/problemDetail'
import { duasCasas } from '@shared/format/moeda'
import SituacaoTag from '@shared/ui/SituacaoTag'
import AlertaMargemCard from './AlertaMargemCard'
import * as api from './api'
import { useAcao, usePerfis } from './queries'
import type { PerfilPreco, PerfilPrecoRequest } from './types'

const { Title, Paragraph } = Typography

const CAMPOS = [
  { name: 'impostosPercentual', label: 'Impostos %' },
  { name: 'taxasPercentual', label: 'Comissões e taxas %' },
  { name: 'despesasPercentual', label: 'Despesas %' },
  { name: 'lucroPercentual', label: 'Lucro desejado %' },
] as const

type Valores = Omit<PerfilPrecoRequest, 'empresaId' | 'situacao'>

export default function PerfisPrecoPage() {
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'PRODUCAO_GERENCIAR')
  const { data, isLoading } = usePerfis(empresaAtivaId)
  const [editando, setEditando] = useState<PerfilPreco | 'novo'>()
  const [form] = Form.useForm<Valores>()
  const salvar = useAcao((v: { id?: number; request: PerfilPrecoRequest }) =>
    api.salvarPerfil(v.id, v.request),
  )
  const excluir = useAcao(api.excluirPerfil)

  function abrir(perfil: PerfilPreco | 'novo') {
    form.resetFields()
    if (perfil !== 'novo') form.setFieldsValue(perfil)
    setEditando(perfil)
  }

  async function gravar() {
    const valores = await form.validateFields()
    const atual = editando === 'novo' ? undefined : editando
    if (!empresaAtivaId) return
    try {
      await salvar.mutateAsync({
        id: atual?.id,
        request: {
          ...valores,
          empresaId: atual?.empresaId ?? empresaAtivaId,
          situacao: atual?.situacao ?? 'ATIVO',
        },
      })
      message.success('Perfil salvo.')
      setEditando(undefined)
    } catch (erro) {
      message.error((erro as AppError).message)
    }
  }

  async function remover(id: number) {
    try {
      await excluir.mutateAsync(id)
      message.success('Perfil excluído.')
    } catch (erro) {
      message.error((erro as AppError).message)
    }
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Title level={3} style={{ margin: 0 }}>
          Perfis de preço
        </Title>
        {podeGerenciar && (
          <Button type="primary" icon={<PlusOutlined />} onClick={() => abrir('novo')}>
            Novo perfil
          </Button>
        )}
      </Flex>
      <Paragraph type="secondary" style={{ margin: 0 }}>
        Preço = custo ÷ (1 − (impostos + comissões e taxas + despesas + lucro)). Os percentuais são
        sobre o preço de venda.
      </Paragraph>
      <Card>
        <Table<PerfilPreco>
          rowKey="id"
          loading={isLoading}
          dataSource={data ?? []}
          pagination={false}
          scroll={{ x: 'max-content' }}
          columns={[
            { title: 'Nome', dataIndex: 'nome' },
            ...CAMPOS.map((c) => ({
              title: c.label,
              dataIndex: c.name,
              align: 'right' as const,
              render: duasCasas,
            })),
            {
              title: 'Situação',
              dataIndex: 'situacao',
              render: (s: PerfilPreco['situacao']) => <SituacaoTag situacao={s} />,
            },
            ...(podeGerenciar
              ? [
                  {
                    title: 'Ações',
                    key: 'acoes',
                    render: (_: unknown, p: PerfilPreco) => (
                      <Space>
                        <Button size="small" onClick={() => abrir(p)}>
                          Editar
                        </Button>
                        <Popconfirm title="Excluir este perfil?" onConfirm={() => remover(p.id)}>
                          <Button size="small" danger>
                            Excluir
                          </Button>
                        </Popconfirm>
                      </Space>
                    ),
                  },
                ]
              : []),
          ]}
        />
      </Card>
      {hasAuthority(authorities, 'CUSTO_CONSULTAR') && (
        <AlertaMargemCard key={empresaAtivaId} perfis={data ?? []} />
      )}
      <Modal
        title={editando === 'novo' ? 'Novo perfil de preço' : 'Editar perfil de preço'}
        open={editando !== undefined}
        onCancel={() => setEditando(undefined)}
        onOk={gravar}
        okText="Salvar"
        cancelText="Cancelar"
        confirmLoading={salvar.isPending}
        forceRender
      >
        <Form form={form} name="perfilPrecoForm" layout="vertical">
          <Form.Item
            name="nome"
            label="Nome"
            rules={[{ required: true, message: 'Informe o nome' }]}
          >
            <Input maxLength={100} />
          </Form.Item>
          {CAMPOS.map((c) => (
            <Form.Item
              key={c.name}
              name={c.name}
              label={c.label}
              rules={[{ required: true, message: 'Informe (pode ser 0)' }]}
            >
              <InputNumber style={{ width: '100%' }} min={0} max={99.9999} decimalSeparator="," />
            </Form.Item>
          ))}
        </Form>
      </Modal>
    </Flex>
  )
}
