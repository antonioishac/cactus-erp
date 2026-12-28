import { moeda } from '@shared/format/moeda'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Button, Card, Flex, Segmented, Select, Table, Tag, Typography } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import AsyncSelect from '@shared/ui/AsyncSelect'
import { ClienteResumoCell } from './ResumoCells'
import { useBuscaClientesParaSelecao, useBuscaColaboradoresParaSelecao, useOsAberturas, useTodosOsStatus } from './queries'
import type { OsAberturaResponse } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 10

export default function OsAberturasListPage() {
  const navigate = useNavigate()
  const [pagina, setPagina] = useState(0)
  const [clienteId, setClienteId] = useState<number | undefined>(undefined)
  const [termoCliente, setTermoCliente] = useState<string | undefined>(undefined)
  const { data: clientes, isLoading: carregandoClientes } = useBuscaClientesParaSelecao(termoCliente)

  const [fila, setFila] = useState<'TODAS' | 'ABERTAS' | 'ATRASADAS' | 'ENCERRADAS'>('ABERTAS')
  const [osStatusId, setOsStatusId] = useState<number | undefined>(undefined)
  const [colaboradorId, setColaboradorId] = useState<number | undefined>(undefined)
  const [termoColaborador, setTermoColaborador] = useState<string | undefined>(undefined)
  const { data: statusOs } = useTodosOsStatus()
  const { data: colaboradores, isLoading: carregandoColaboradores } = useBuscaColaboradoresParaSelecao(termoColaborador)

  const { data, isLoading, isPlaceholderData } = useOsAberturas(
    {
      clienteId,
      osStatusId,
      colaboradorId,
      abertas: fila === 'ABERTAS' ? true : fila === 'ENCERRADAS' ? false : undefined,
      atrasadas: fila === 'ATRASADAS' || undefined,
    },
    pagina, TAMANHO_PAGINA)

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Title level={3} style={{ margin: 0 }}>
          Ordens de Serviço
        </Title>
        <Button type="primary" icon={<PlusOutlined />} onClick={() => navigate('/os/aberturas/novo')}>
          Abrir OS
        </Button>
      </Flex>

      <Card>
        <Flex style={{ marginBottom: 16 }} gap={12} align="center" wrap="wrap">
          <Segmented
            value={fila}
            onChange={(v) => {
              setFila(v as typeof fila)
              setPagina(0)
            }}
            options={[
              { label: 'Em aberto', value: 'ABERTAS' },
              { label: 'Atrasadas', value: 'ATRASADAS' },
              { label: 'Encerradas', value: 'ENCERRADAS' },
              { label: 'Todas', value: 'TODAS' },
            ]}
          />
          <Select
            allowClear
            placeholder="Todos os status"
            style={{ width: 200 }}
            value={osStatusId}
            onChange={(v) => {
              setOsStatusId(v)
              setPagina(0)
            }}
            options={statusOs?.map((s) => ({ value: s.id, label: s.nome }))}
          />
          <AsyncSelect
            style={{ width: 240 }}
            allowClear
            placeholder="Todos os colaboradores"
            opcoes={colaboradores}
            carregando={carregandoColaboradores}
            termo={termoColaborador}
            onTermoChange={setTermoColaborador}
            toOption={(c) => ({ value: c.id, label: c.nome })}
            value={colaboradorId}
            onChange={(v) => {
              setColaboradorId(v as number | undefined)
              setPagina(0)
            }}
          />
          <span>Cliente:</span>
          <AsyncSelect
            style={{ width: 280 }}
            allowClear
            opcoes={clientes}
            carregando={carregandoClientes}
            termo={termoCliente}
            onTermoChange={setTermoCliente}
            toOption={(c) => ({ value: c.id, label: c.nome })}
            value={clienteId}
            onChange={(value) => {
              setClienteId(value as number | undefined)
              setPagina(0)
            }}
          />
        </Flex>

        <Table<OsAberturaResponse>
          rowKey="id"
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          onRow={(os) => ({
            style: { cursor: 'pointer' },
            onClick: () => navigate(`/os/aberturas/${os.id}`),
          })}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} ordem(ns) de serviço`,
          }}
          columns={[
            { title: 'Número', key: 'numero', render: (_, os) => os.numero || `#${os.id}` },
            { title: 'Cliente', key: 'cliente', render: (_, os) => <ClienteResumoCell clienteId={os.clienteId} /> },
            { title: 'Status', dataIndex: 'osStatusNome', render: (v) => <Tag>{v}</Tag> },
            { title: 'Data de início', dataIndex: 'dataInicio', render: (v?: string) => (v ? dayjs(v).format('DD/MM/YYYY') : '—') },
            {
              title: 'Previsão',
              dataIndex: 'dataPrevisao',
              render: (v: string | undefined, os) => (
                <Flex gap={4}>
                  {v ? dayjs(v).format('DD/MM/YYYY') : '—'}
                  {v && !os.dataFim && dayjs(v).isBefore(dayjs(), 'day') && <Tag color="volcano">Atrasada</Tag>}
                </Flex>
              ),
            },
            { title: 'Total', dataIndex: 'valorTotal', align: 'right', render: (v: number) => moeda(v) },
            {
              title: 'Orçamento',
              dataIndex: 'orcamentoAprovado',
              render: (v: boolean) => (v ? <Tag color="success">Aprovado</Tag> : <Tag>Pendente</Tag>),
            },
            {
              title: 'Encerrada',
              dataIndex: 'dataFim',
              render: (v?: string) => (v ? <Tag color="default">{dayjs(v).format('DD/MM/YYYY')}</Tag> : <Tag color="processing">Em aberto</Tag>),
            },
          ]}
        />
      </Card>
    </Flex>
  )
}
