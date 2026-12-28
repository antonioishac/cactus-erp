import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Flex, Form, Input, InputNumber, Modal, Select, Table, Typography, theme } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { moeda } from '@shared/format/moeda'
import { compararOrcamento, definirOrcamento, listarTodasContas, listarTodosCentrosCusto } from './api'
import type { OrcamentoLinha, OrcamentoRequest } from './types'

const { Title, Text } = Typography

/** Orçado × realizado por conta de receita/despesa, opcionalmente num centro de custo. */
export default function OrcamentoPage() {
  const { token } = theme.useToken()
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeEditar = hasAuthority(authorities, 'CONTABIL_GERENCIAR')
  const queryClient = useQueryClient()
  const [form] = Form.useForm<OrcamentoRequest>()
  const [aberto, setAberto] = useState(false)
  const [mesInicio, setMesInicio] = useState(dayjs().format('YYYY-MM'))
  const [mesFim, setMesFim] = useState(dayjs().format('YYYY-MM'))
  const [centroCustoId, setCentroCustoId] = useState<number | undefined>(undefined)

  const { data, isLoading } = useQuery({
    queryKey: ['orcamento', empresaAtivaId, mesInicio, mesFim, centroCustoId],
    queryFn: () => compararOrcamento(empresaAtivaId as number, mesInicio, mesFim, centroCustoId),
    enabled: !!empresaAtivaId && !!mesInicio && !!mesFim,
  })
  const centros = useQuery({
    queryKey: ['centros-custo-todos', empresaAtivaId],
    queryFn: () => listarTodosCentrosCusto(empresaAtivaId as number),
    enabled: !!empresaAtivaId,
  })
  const contas = useQuery({
    queryKey: ['contas-orcamento', empresaAtivaId],
    queryFn: () => listarTodasContas(empresaAtivaId as number),
    enabled: !!empresaAtivaId && aberto,
  })
  const opcoesCentro = centros.data?.map((c) => ({ value: c.id, label: `${c.codigo} - ${c.nome}` }))

  const definir = useMutation({
    mutationFn: definirOrcamento,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['orcamento'] })
      message.success('Orçamento gravado.')
      setAberto(false)
    },
    onError: (e) => message.error(e.message),
  })

  // Receita abaixo do previsto e despesa acima do previsto são o desvio ruim.
  const cor = (l: OrcamentoLinha) =>
    l.desvio === 0 ? undefined : l.desvio > 0 === (l.tipo === 'RECEITA') ? token.colorSuccess : token.colorError

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap="wrap" gap={12}>
        <Title level={3} style={{ margin: 0 }}>
          Orçado × Realizado
        </Title>
        <Button
          type="primary"
          disabled={!podeEditar}
          onClick={() => {
            form.setFieldsValue({ competencia: mesInicio, centroCustoId })
            setAberto(true)
          }}
        >
          Definir orçamento
        </Button>
      </Flex>

      <Card>
        <Flex gap={12} align="center" wrap="wrap" style={{ marginBottom: 16 }}>
          <Input type="month" value={mesInicio} onChange={(e) => setMesInicio(e.target.value)} style={{ width: 170 }} />
          <span>até</span>
          <Input type="month" value={mesFim} onChange={(e) => setMesFim(e.target.value)} style={{ width: 170 }} />
          <Select
            allowClear
            placeholder="Todos os centros de custo"
            value={centroCustoId}
            onChange={setCentroCustoId}
            options={opcoesCentro}
            style={{ minWidth: 240 }}
          />
        </Flex>
        <Table<OrcamentoLinha>
          rowKey="contaId"
          size="small"
          loading={isLoading}
          dataSource={data ?? []}
          pagination={false}
          locale={{ emptyText: 'Sem orçamento nem lançamentos no período' }}
          columns={[
            { title: 'Conta', render: (_, l) => `${l.codigo} - ${l.nome}` },
            { title: 'Tipo', dataIndex: 'tipo', render: (v) => (v === 'RECEITA' ? 'Receita' : 'Despesa') },
            { title: 'Orçado', dataIndex: 'orcado', align: 'right', render: moeda },
            { title: 'Realizado', dataIndex: 'realizado', align: 'right', render: moeda },
            { title: 'Desvio', align: 'right', render: (_, l) => <Text style={{ color: cor(l) }}>{moeda(l.desvio)}</Text> },
            { title: '% do orçado', dataIndex: 'percentual', align: 'right', render: (v) => (v === null ? '-' : `${v}%`) },
          ]}
        />
      </Card>

      <Modal
        title="Definir orçamento"
        open={aberto}
        forceRender
        onCancel={() => setAberto(false)}
        confirmLoading={definir.isPending}
        onOk={async () => {
          const v = await form.validateFields()
          definir.mutate({ ...v, empresaId: empresaAtivaId as number })
        }}
      >
        <Form form={form} name="orcamento" layout="vertical">
          <Form.Item name="competencia" label="Mês" rules={[{ required: true }]}>
            <Input type="month" />
          </Form.Item>
          <Form.Item name="contaId" label="Conta" rules={[{ required: true }]}>
            <Select
              showSearch
              optionFilterProp="label"
              loading={contas.isLoading}
              options={contas.data
                ?.filter((c) => c.contaAnalitica && (c.tipo === 'RECEITA' || c.tipo === 'DESPESA'))
                .map((c) => ({ value: c.id, label: `${c.codigo} - ${c.nome}` }))}
            />
          </Form.Item>
          <Form.Item name="centroCustoId" label="Centro de custo (opcional)">
            <Select allowClear options={opcoesCentro} />
          </Form.Item>
          <Form.Item name="valor" label="Valor orçado (zero apaga)" rules={[{ required: true }]}>
            <InputNumber min={0} precision={2} decimalSeparator="," prefix="R$" style={{ width: '100%' }} />
          </Form.Item>
        </Form>
      </Modal>
    </Flex>
  )
}
