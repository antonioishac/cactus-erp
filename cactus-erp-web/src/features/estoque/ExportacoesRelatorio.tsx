import { DeleteOutlined, DownloadOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Flex, Select, Table, Tag } from 'antd'
import dayjs from 'dayjs'
import { useState } from 'react'
import {
  baixarExportacao,
  excluirExportacao,
  listarExportacoes,
  pedirExportacao,
  type Exportacao,
  type Frequencia,
  type Pedido,
} from './centralRelatorios'

const FREQUENCIAS = { DIARIA: 'Diária', SEMANAL: 'Semanal', MENSAL: 'Mensal' }
const data = (v: string | null) => (v ? dayjs(v).format('DD/MM/YYYY HH:mm') : '-')

interface Props {
  empresaId?: number | null
  modelo?: string
  montarPedido: () => Pedido
  titulos: Record<string, string>
}

/** Gera o relatório em segundo plano, uma vez ou de forma recorrente, e lista os arquivos do usuário. */
export default function ExportacoesRelatorio({ empresaId, modelo, montarPedido, titulos }: Props) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const [formato, setFormato] = useState<Exportacao['formato']>('XLSX')
  const [frequencia, setFrequencia] = useState<Frequencia>()
  const chave = ['relatorios-estoque', 'exportacoes', empresaId]
  const lista = useQuery({
    queryKey: chave,
    queryFn: listarExportacoes,
    refetchInterval: (q) => (q.state.data?.some((e) => e.situacao === 'PENDENTE') ? 5000 : false),
  })
  const atualizar = () => queryClient.invalidateQueries({ queryKey: chave })
  const erro = () => message.error('Falha na exportação.')
  const pedir = useMutation({
    mutationFn: () => pedirExportacao({ modelo: modelo!, formato, pedido: montarPedido(), frequencia }),
    onSuccess: () => {
      message.success('Exportação na fila.')
      return atualizar()
    },
    onError: erro,
  })
  const excluir = useMutation({ mutationFn: excluirExportacao, onSuccess: atualizar, onError: erro })

  return (
    <Card title="Exportações em segundo plano">
      <Flex gap={12} wrap="wrap" style={{ marginBottom: 12 }}>
        <Select
          aria-label="Formato"
          value={formato}
          onChange={setFormato}
          options={['PDF', 'XLSX', 'CSV'].map((v) => ({ value: v, label: v }))}
        />
        <Select
          aria-label="Repetição"
          allowClear
          placeholder="Uma vez"
          style={{ width: 140 }}
          value={frequencia}
          onChange={setFrequencia}
          options={Object.entries(FREQUENCIAS).map(([value, label]) => ({ value, label }))}
        />
        <Button disabled={!modelo} loading={pedir.isPending} onClick={() => pedir.mutate()}>
          Gerar em segundo plano
        </Button>
      </Flex>
      <Table<Exportacao>
        size="small"
        rowKey="id"
        loading={lista.isLoading}
        dataSource={lista.data}
        pagination={false}
        scroll={{ x: 'max-content' }}
        columns={[
          { title: 'Relatório', render: (_, e) => `${titulos[e.modelo] ?? e.modelo} (${e.formato})` },
          { title: 'Repetição', render: (_, e) => (e.frequencia ? FREQUENCIAS[e.frequencia] : 'Uma vez') },
          {
            title: 'Situação',
            render: (_, e) =>
              e.situacao === 'ERRO' ? <Tag color="red" title={e.erro ?? ''}>Erro</Tag>
                : e.situacao === 'PENDENTE' ? <Tag>Na fila</Tag>
                  : <Tag color="green">Pronto</Tag>,
          },
          { title: 'Gerado em', render: (_, e) => data(e.geradoEm) },
          { title: 'Próxima', render: (_, e) => (e.frequencia ? data(e.proximaExecucao) : '-') },
          {
            title: '',
            render: (_, e) => (
              <Flex gap={8}>
                <Button
                  aria-label="Baixar"
                  icon={<DownloadOutlined />}
                  disabled={e.situacao !== 'CONCLUIDO'}
                  onClick={() => baixarExportacao(e).catch(erro)}
                />
                <Button aria-label="Excluir" icon={<DeleteOutlined />} onClick={() => excluir.mutate(e.id)} />
              </Flex>
            ),
          },
        ]}
      />
    </Card>
  )
}
