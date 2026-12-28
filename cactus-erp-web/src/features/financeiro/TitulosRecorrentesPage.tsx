import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Flex, Form, Input, InputNumber, Modal, Select, Switch, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import AsyncSelect from '@shared/ui/AsyncSelect'
import { moeda } from '@shared/format/moeda'
import { gerarTitulosRecorrentes, listarTitulosRecorrentes, salvarTituloRecorrente } from './api'
import { useBuscaClientesParaSelecao, useBuscaFornecedoresParaSelecao, useNaturezasFinanceiras, useTiposDocumentoFinanceiro } from './queries'
import { ClienteResumoCell, FornecedorResumoCell } from './ResumoCells'
import type { TituloRecorrente, TituloRecorrenteRequest } from './types'

const { Title, Text } = Typography

/** Modelos mensais (aluguel, assinatura) que geram contas a pagar/receber por competência. */
export default function TitulosRecorrentesPage() {
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeLancar = hasAuthority(authorities, 'FINANCEIRO_LANCAR')
  const queryClient = useQueryClient()
  const [form] = Form.useForm<TituloRecorrenteRequest>()
  const tipo = Form.useWatch('tipo', form) ?? 'PAGAR'
  const [editando, setEditando] = useState<TituloRecorrente | 'novo' | null>(null)
  const [competencia, setCompetencia] = useState(dayjs().format('YYYY-MM'))
  const [termo, setTermo] = useState<string | undefined>(undefined)

  const { data, isLoading } = useQuery({
    queryKey: ['titulos-recorrentes', empresaAtivaId],
    queryFn: () => listarTitulosRecorrentes(empresaAtivaId as number),
    enabled: !!empresaAtivaId,
  })
  const fornecedores = useBuscaFornecedoresParaSelecao(termo)
  const clientes = useBuscaClientesParaSelecao(termo)
  const pessoas = tipo === 'PAGAR' ? fornecedores : clientes
  const { data: naturezas } = useNaturezasFinanceiras(empresaAtivaId ?? undefined)
  const { data: tiposDocumento } = useTiposDocumentoFinanceiro()

  const salvar = useMutation({
    mutationFn: (v: TituloRecorrenteRequest) =>
      salvarTituloRecorrente(editando === 'novo' ? undefined : editando?.id, v),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['titulos-recorrentes'] })
      setEditando(null)
    },
    onError: (e) => message.error(e.message),
  })
  const gerar = useMutation({
    mutationFn: () => gerarTitulosRecorrentes(empresaAtivaId as number, competencia),
    onSuccess: (r) => message.success(`${r.gerados} título(s) gerado(s), ${r.jaExistentes} já existiam.`),
    onError: (e) => message.error(e.message),
  })

  const abrir = (item: TituloRecorrente | 'novo') => {
    form.resetFields()
    form.setFieldsValue(item === 'novo' ? { tipo: 'PAGAR', ativo: true, diaVencimento: 5, inicio: competencia } : item)
    setTermo(undefined)
    setEditando(item)
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap="wrap" gap={12}>
        <Title level={3} style={{ margin: 0 }}>
          Lançamentos Recorrentes
        </Title>
        <Flex gap={8} align="center" wrap="wrap">
          <Input type="month" value={competencia} onChange={(e) => setCompetencia(e.target.value)} style={{ width: 170 }} />
          <Button disabled={!podeLancar || !competencia} loading={gerar.isPending} onClick={() => gerar.mutate()}>
            Gerar títulos do mês
          </Button>
          <Button type="primary" disabled={!podeLancar} onClick={() => abrir('novo')}>
            Novo
          </Button>
        </Flex>
      </Flex>

      <Card>
        <Table<TituloRecorrente>
          rowKey="id"
          size="small"
          loading={isLoading}
          dataSource={data ?? []}
          onRow={(item) => ({ onClick: () => podeLancar && abrir(item), style: { cursor: podeLancar ? 'pointer' : undefined } })}
          columns={[
            { title: 'Descrição', dataIndex: 'descricao' },
            { title: 'Tipo', dataIndex: 'tipo', render: (v) => (v === 'PAGAR' ? 'A pagar' : 'A receber') },
            {
              title: 'Pessoa',
              render: (_, i) =>
                i.tipo === 'PAGAR' ? <FornecedorResumoCell fornecedorId={i.pessoaId} /> : <ClienteResumoCell clienteId={i.pessoaId} />,
            },
            { title: 'Dia', dataIndex: 'diaVencimento', align: 'right' },
            { title: 'Valor', dataIndex: 'valor', align: 'right', render: moeda },
            {
              title: 'Vigência',
              render: (_, i) => `${dayjs(i.inicio).format('MM/YYYY')} ${i.fim ? `a ${dayjs(i.fim).format('MM/YYYY')}` : 'em diante'}`,
            },
            { title: 'Situação', dataIndex: 'ativo', render: (v) => (v ? <Tag color="success">Ativo</Tag> : <Tag>Inativo</Tag>) },
          ]}
        />
        <Text type="secondary">Gerar o mesmo mês de novo não duplica. Alterar um modelo não muda títulos já gerados.</Text>
      </Card>

      <Modal
        title={editando === 'novo' ? 'Novo recorrente' : 'Editar recorrente'}
        open={editando !== null}
        forceRender
        onCancel={() => setEditando(null)}
        confirmLoading={salvar.isPending}
        onOk={async () => {
          const v = await form.validateFields()
          salvar.mutate({ ...v, fim: v.fim || null, empresaId: empresaAtivaId as number })
        }}
      >
        <Form form={form} name="tituloRecorrente" layout="vertical">
          <Form.Item name="tipo" label="Tipo">
            <Select
              onChange={() => form.resetFields(['pessoaId', 'naturezaFinanceiraId'])}
              options={[
                { value: 'PAGAR', label: 'A pagar' },
                { value: 'RECEBER', label: 'A receber' },
              ]}
            />
          </Form.Item>
          <Form.Item name="pessoaId" label={tipo === 'PAGAR' ? 'Fornecedor' : 'Cliente'} rules={[{ required: true }]}>
            <AsyncSelect<{ id: number; nome: string }>
              opcoes={pessoas.data}
              carregando={pessoas.isLoading}
              termo={termo}
              onTermoChange={setTermo}
              toOption={(p) => ({ value: p.id, label: p.nome })}
            />
          </Form.Item>
          <Form.Item name="descricao" label="Descrição" rules={[{ required: true, whitespace: true }]}>
            <Input maxLength={250} />
          </Form.Item>
          <Form.Item name="naturezaFinanceiraId" label="Natureza financeira" rules={[{ required: true }]}>
            <Select
              options={naturezas
                ?.filter((n) => n.tipo === (tipo === 'PAGAR' ? 'DESPESA' : 'RECEITA'))
                .map((n) => ({ value: n.id, label: `${n.codigo} — ${n.descricao}` }))}
            />
          </Form.Item>
          <Form.Item name="tipoDocumentoId" label="Tipo de documento" rules={[{ required: true }]}>
            <Select options={tiposDocumento?.map((t) => ({ value: t.id, label: `${t.codigo} — ${t.descricao}` }))} />
          </Form.Item>
          <Flex gap={12}>
            <Form.Item name="valor" label="Valor" rules={[{ required: true }]} style={{ flex: 1 }}>
              <InputNumber min={0.01} precision={2} decimalSeparator="," prefix="R$" style={{ width: '100%' }} />
            </Form.Item>
            <Form.Item name="diaVencimento" label="Dia do vencimento" rules={[{ required: true }]}>
              <InputNumber min={1} max={31} precision={0} />
            </Form.Item>
          </Flex>
          <Flex gap={12}>
            <Form.Item name="inicio" label="Primeiro mês" rules={[{ required: true }]} style={{ flex: 1 }}>
              <Input type="month" />
            </Form.Item>
            <Form.Item name="fim" label="Último mês (opcional)" style={{ flex: 1 }}>
              <Input type="month" />
            </Form.Item>
            <Form.Item name="ativo" label="Ativo" valuePropName="checked">
              <Switch />
            </Form.Item>
          </Flex>
        </Form>
      </Modal>
    </Flex>
  )
}
