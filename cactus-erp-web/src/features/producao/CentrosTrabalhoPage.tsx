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
  Select,
  Table,
  Typography,
} from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import type { AppError } from '@shared/api/problemDetail'
import { moeda } from '@shared/format/moeda'
import SituacaoTag from '@shared/ui/SituacaoTag'
import * as api from './api'
import { useAcao, useCargaCentros, useCentros } from './queries'
import type { CentroTrabalho } from './types'

type Valores = Omit<CentroTrabalho, 'id' | 'empresaId'>

export default function CentrosTrabalhoPage() {
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'PRODUCAO_GERENCIAR')
  const { data, isLoading } = useCentros(empresaAtivaId)
  const { data: cargas } = useCargaCentros(empresaAtivaId)
  const carga = new Map((cargas ?? []).map((c) => [c.centroId, c]))
  const [editando, setEditando] = useState<CentroTrabalho | 'novo'>()
  const [form] = Form.useForm<Valores>()
  const salvar = useAcao((v: { id?: number; request: Omit<CentroTrabalho, 'id'> }) =>
    api.salvarCentro(v.id, v.request),
  )

  function abrir(centro: CentroTrabalho | 'novo') {
    form.resetFields()
    form.setFieldsValue(centro === 'novo' ? { capacidadeHorasDia: 8, situacao: 'ATIVO' } : centro)
    setEditando(centro)
  }

  async function gravar() {
    const valores = await form.validateFields()
    const atual = editando === 'novo' ? undefined : editando
    if (!empresaAtivaId) return
    try {
      await salvar.mutateAsync({
        id: atual?.id,
        request: { ...valores, empresaId: atual?.empresaId ?? empresaAtivaId },
      })
      message.success('Centro de trabalho salvo.')
      setEditando(undefined)
    } catch (erro) {
      message.error((erro as AppError).message)
    }
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Typography.Title level={3} style={{ margin: 0 }}>
          Centros de trabalho
        </Typography.Title>
        {podeGerenciar && (
          <Button type="primary" icon={<PlusOutlined />} onClick={() => abrir('novo')}>
            Novo centro
          </Button>
        )}
      </Flex>
      <Card>
        <Table<CentroTrabalho>
          rowKey="id"
          loading={isLoading}
          dataSource={data ?? []}
          pagination={false}
          scroll={{ x: 'max-content' }}
          columns={[
            { title: 'Nome', dataIndex: 'nome' },
            { title: 'Capacidade (h/dia)', dataIndex: 'capacidadeHorasDia', align: 'right' },
            { title: 'Carga aberta (h)', key: 'horas', align: 'right', render: (_, c) => carga.get(c.id)?.horasPendentes ?? '-' },
            { title: 'Dias de carga', key: 'dias', align: 'right', render: (_, c) => carga.get(c.id)?.diasDeCarga ?? '-' },
            { title: 'Custo por hora', dataIndex: 'custoHora', align: 'right', render: moeda },
            {
              title: 'Situação',
              dataIndex: 'situacao',
              render: (s: CentroTrabalho['situacao']) => <SituacaoTag situacao={s} />,
            },
            {
              title: '',
              key: 'acoes',
              render: (_, c) =>
                podeGerenciar && (
                  <Button size="small" onClick={() => abrir(c)}>
                    Editar
                  </Button>
                ),
            },
          ]}
        />
      </Card>
      <Modal
        title={editando === 'novo' ? 'Novo centro de trabalho' : 'Editar centro de trabalho'}
        open={editando !== undefined}
        onCancel={() => setEditando(undefined)}
        onOk={gravar}
        okText="Salvar"
        cancelText="Cancelar"
        confirmLoading={salvar.isPending}
        forceRender
      >
        <Form form={form} name="centroTrabalhoForm" layout="vertical">
          <Form.Item
            name="nome"
            label="Nome"
            rules={[{ required: true, message: 'Informe o nome' }]}
          >
            <Input maxLength={100} />
          </Form.Item>
          <Form.Item
            name="capacidadeHorasDia"
            label="Capacidade (h/dia)"
            rules={[{ required: true }]}
          >
            <InputNumber style={{ width: '100%' }} min={0} decimalSeparator="," />
          </Form.Item>
          <Form.Item
            name="custoHora"
            label="Custo total por hora (mão de obra + máquina + indiretos)"
            rules={[{ required: true, message: 'Informe (pode ser 0)' }]}
          >
            <InputNumber style={{ width: '100%' }} min={0} decimalSeparator="," />
          </Form.Item>
          <Form.Item name="custoMaquinaHora" label="Do total: máquina por hora">
            <InputNumber style={{ width: '100%' }} min={0} decimalSeparator="," />
          </Form.Item>
          <Form.Item
            name="custoIndiretoHora"
            label="Do total: indiretos por hora"
            extra="O restante é mão de obra."
          >
            <InputNumber style={{ width: '100%' }} min={0} decimalSeparator="," />
          </Form.Item>
          <Form.Item name="situacao" label="Situação">
            <Select
              options={[
                { value: 'ATIVO', label: 'Ativo' },
                { value: 'INATIVO', label: 'Inativo' },
              ]}
            />
          </Form.Item>
        </Form>
      </Modal>
    </Flex>
  )
}
