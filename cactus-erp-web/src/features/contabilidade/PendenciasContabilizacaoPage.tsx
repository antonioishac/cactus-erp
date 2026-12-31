import { useState } from 'react'
import { App, Button, Card, Flex, Popconfirm, Select, Space, Table, Tooltip, Typography } from 'antd'
import { ReloadOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useDescartarPendencia, usePendencias, useReprocessarPendencia, useReprocessarPendencias } from './queries'
import { EVENTO_CONTABIL_LABEL } from './types'
import type { EventoContabil, EventoPendenteResponse } from './types'

const { Title, Paragraph } = Typography
const TAMANHO_PAGINA = 10
const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })

export default function PendenciasContabilizacaoPage() {
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeLancar = hasAuthority(authorities, 'CONTABIL_LANCAR')
  const [pagina, setPagina] = useState(0)
  const [evento, setEvento] = useState<EventoContabil | undefined>(undefined)

  const { data, isLoading, isPlaceholderData } = usePendencias(empresaAtivaId ?? -1, evento, pagina, TAMANHO_PAGINA)
  const reprocessar = useReprocessarPendencia()
  const reprocessarTodas = useReprocessarPendencias()
  const descartar = useDescartarPendencia()

  async function executar(acao: () => Promise<string>, falha: string) {
    try {
      message.success(await acao())
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : falha)
    }
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Title level={3} style={{ margin: 0 }}>
          Pendências de Contabilização
        </Title>
        <Tooltip title={podeLancar ? undefined : 'Você não tem permissão para lançar'}>
          <Button
            type="primary"
            icon={<ReloadOutlined />}
            disabled={!podeLancar || !data?.totalRegistros}
            loading={reprocessarTodas.isPending}
            onClick={() =>
              executar(async () => {
                const r = await reprocessarTodas.mutateAsync(empresaAtivaId ?? -1)
                return `${r.contabilizados} contabilizado(s), ${r.aindaPendentes} ainda pendente(s).`
              }, 'Falha ao reprocessar.')
            }
          >
            Reprocessar todas
          </Button>
        </Tooltip>
      </Flex>
      <Paragraph type="secondary" style={{ margin: 0 }}>
        Vendas, compras, baixas e apontamentos que ainda não viraram lançamento contábil. Cadastre ou corrija a regra
        do evento e reprocesse.
      </Paragraph>

      <Card>
        <Space style={{ marginBottom: 16 }} wrap>
          <Select
            allowClear
            placeholder="Evento"
            style={{ width: 280 }}
            value={evento}
            onChange={(valor) => {
              setEvento(valor)
              setPagina(0)
            }}
            options={Object.entries(EVENTO_CONTABIL_LABEL).map(([value, label]) => ({ value, label }))}
          />
        </Space>
        <Table<EventoPendenteResponse>
          rowKey="id"
          scroll={{ x: true }}
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} pendência(s)`,
          }}
          columns={[
            { title: 'Data', dataIndex: 'dataLancamento', render: (v: string) => dayjs(v).format('DD/MM/YYYY') },
            { title: 'Evento', dataIndex: 'evento', render: (v: EventoContabil) => EVENTO_CONTABIL_LABEL[v] ?? v },
            { title: 'Documento', render: (_, p) => p.numeroDocumento || `#${p.origemId}` },
            { title: 'Valor', dataIndex: 'valor', align: 'right', render: (v: number) => moeda.format(v) },
            { title: 'Motivo', dataIndex: 'motivo' },
            { title: 'Tentativas', dataIndex: 'tentativas', align: 'center' },
            ...(podeLancar
              ? [
                  {
                    title: 'Ações',
                    key: 'acoes',
                    render: (_: unknown, p: EventoPendenteResponse) => (
                      <Space>
                        <Button
                          size="small"
                          loading={reprocessar.isPending && reprocessar.variables === p.id}
                          onClick={() =>
                            executar(async () => {
                              await reprocessar.mutateAsync(p.id)
                              return 'Lançamento contábil gerado.'
                            }, 'Falha ao reprocessar.')
                          }
                        >
                          Reprocessar
                        </Button>
                        <Popconfirm
                          title="Descartar? O evento não será contabilizado."
                          onConfirm={() =>
                            executar(async () => {
                              await descartar.mutateAsync(p.id)
                              return 'Pendência descartada.'
                            }, 'Falha ao descartar.')
                          }
                        >
                          <Button size="small" danger>
                            Descartar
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
    </Flex>
  )
}
