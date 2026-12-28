import { useState } from 'react'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, DatePicker, Flex, Form, Input, InputNumber, Modal, Select, Switch, Table, Tag, Typography } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import dayjs, { type Dayjs } from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import AsyncSelect from '@shared/ui/AsyncSelect'
import { moeda } from '@shared/format/moeda'
import { gerarOsContratosVencidos, listarOsContratos, salvarOsContrato, type OsContratoRequest, type OsContratoResponse } from './api'
import { useBuscaClientesParaSelecao, useTodosOsStatus } from './queries'
import { ClienteResumoCell } from './ResumoCells'

const CHAVE = ['os-contratos']

type FormValues = Omit<OsContratoRequest, 'empresaId' | 'proximaData'> & { proximaData: Dayjs }

/** Manutenção preventiva: cada contrato abre uma OS no intervalo combinado (automaticamente, todo dia). */
export default function OsContratosPage() {
  const { message } = App.useApp()
  const { authorities, empresaAtivaId } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'OS_GERENCIAR')
  const cliente = useQueryClient()
  const [pagina, setPagina] = useState(0)
  const [edicao, setEdicao] = useState<OsContratoResponse | 'novo'>()
  const [form] = Form.useForm<FormValues>()
  const [termoCliente, setTermoCliente] = useState<string>()
  const { data: clientes, isLoading: carregandoClientes } = useBuscaClientesParaSelecao(termoCliente)
  const { data: status } = useTodosOsStatus()

  const { data, isLoading } = useQuery({
    queryKey: [...CHAVE, pagina],
    queryFn: () => listarOsContratos(pagina),
    placeholderData: keepPreviousData,
  })
  const aoFalhar = (erro: Error) => message.error(erro.message)
  const salvar = useMutation({
    mutationFn: (request: OsContratoRequest) => salvarOsContrato(request, edicao === 'novo' ? undefined : edicao?.id),
    onSuccess: () => {
      message.success('Contrato salvo.')
      setEdicao(undefined)
      return cliente.invalidateQueries({ queryKey: CHAVE })
    },
    onError: aoFalhar,
  })
  const gerar = useMutation({
    mutationFn: gerarOsContratosVencidos,
    onSuccess: (geradas) => {
      message.success(`${geradas} ordem(ns) de serviço aberta(s).`)
      return cliente.invalidateQueries({ queryKey: CHAVE })
    },
    onError: aoFalhar,
  })

  function abrir(contrato?: OsContratoResponse) {
    form.resetFields()
    if (contrato) form.setFieldsValue({ ...contrato, proximaData: dayjs(contrato.proximaData) })
    setEdicao(contrato ?? 'novo')
  }

  async function handleSalvar() {
    const valores = await form.validateFields()
    salvar.mutate({ ...valores, empresaId: empresaAtivaId ?? 0, proximaData: valores.proximaData.format('YYYY-MM-DD') })
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap="wrap" gap={8}>
        <Typography.Title level={3} style={{ margin: 0 }}>
          Contratos de manutenção
        </Typography.Title>
        <Flex gap={8}>
          <Button disabled={!podeGerenciar} loading={gerar.isPending} onClick={() => gerar.mutate()}>
            Abrir OS vencidas agora
          </Button>
          <Button type="primary" icon={<PlusOutlined />} disabled={!podeGerenciar} onClick={() => abrir()}>
            Novo contrato
          </Button>
        </Flex>
      </Flex>

      <Card>
        <Table<OsContratoResponse>
          rowKey="id"
          loading={isLoading}
          dataSource={data?.conteudo ?? []}
          scroll={{ x: true }}
          pagination={{ current: pagina + 1, pageSize: 10, total: data?.totalRegistros, showSizeChanger: false, onChange: (p) => setPagina(p - 1) }}
          columns={[
            { title: 'Cliente', key: 'cliente', render: (_, c) => <ClienteResumoCell clienteId={c.clienteId} /> },
            { title: 'Serviço', dataIndex: 'descricao' },
            { title: 'A cada', dataIndex: 'intervaloMeses', render: (m: number) => (m === 1 ? '1 mês' : `${m} meses`) },
            { title: 'Próxima OS', dataIndex: 'proximaData', render: (d: string) => dayjs(d).format('DD/MM/YYYY') },
            { title: 'Valor', dataIndex: 'valor', align: 'right', render: (v: number) => moeda(v) },
            { title: 'Situação', dataIndex: 'ativo', render: (a: boolean) => <Tag color={a ? 'success' : 'default'}>{a ? 'Ativo' : 'Inativo'}</Tag> },
            {
              title: 'Ações',
              key: 'acoes',
              render: (_, c) => (
                <Button size="small" disabled={!podeGerenciar} onClick={() => abrir(c)}>
                  Editar
                </Button>
              ),
            },
          ]}
        />
      </Card>

      <Modal
        title={edicao === 'novo' ? 'Novo contrato' : 'Editar contrato'}
        open={edicao !== undefined}
        onOk={handleSalvar}
        confirmLoading={salvar.isPending}
        onCancel={() => setEdicao(undefined)}
        okText="Salvar"
        cancelText="Cancelar"
        forceRender
      >
        <Form form={form} layout="vertical" initialValues={{ ativo: true, intervaloMeses: 1 }}>
          <Form.Item name="clienteId" label="Cliente" rules={[{ required: true, message: 'Selecione o cliente' }]}>
            <AsyncSelect
              opcoes={clientes}
              carregando={carregandoClientes}
              termo={termoCliente}
              onTermoChange={setTermoCliente}
              toOption={(c) => ({ value: c.id, label: c.nome })}
            />
          </Form.Item>
          <Form.Item name="descricao" label="Serviço contratado" rules={[{ required: true, message: 'Descreva o serviço' }]}>
            <Input maxLength={250} />
          </Form.Item>
          <Form.Item name="osStatusId" label="Status inicial da OS" rules={[{ required: true, message: 'Selecione o status' }]}>
            <Select options={status?.map((s) => ({ value: s.id, label: s.nome }))} />
          </Form.Item>
          <Flex gap={12} wrap="wrap">
            <Form.Item name="intervaloMeses" label="Intervalo (meses)" rules={[{ required: true }]}>
              <InputNumber min={1} max={60} precision={0} />
            </Form.Item>
            <Form.Item name="proximaData" label="Próxima OS em" rules={[{ required: true, message: 'Informe a data' }]}>
              <DatePicker format="DD/MM/YYYY" />
            </Form.Item>
            <Form.Item name="valor" label="Valor por visita">
              <InputNumber min={0} precision={2} decimalSeparator="," />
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
