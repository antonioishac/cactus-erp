import { moeda } from '@shared/format/moeda'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Button, Card, Flex, Select, Space, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import SeletorLoja from './SeletorLoja'
import DevolucaoModal, { type AcaoDevolucao } from './modals/DevolucaoModal'
import { useDevolucoes } from './queries'
import { SITUACAO_DEVOLUCAO_LABEL } from './types'
import type { DevolucaoResponse, SituacaoDevolucao } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 10

const COR_SITUACAO: Record<SituacaoDevolucao, string> = {
  SOLICITADA: 'gold',
  APROVADA: 'processing',
  RECUSADA: 'default',
  CONCLUIDA: 'success',
}

export default function DevolucoesListPage() {
  const navigate = useNavigate()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [lojaId, setLojaId] = useState<number | undefined>(undefined)
  const [situacao, setSituacao] = useState<SituacaoDevolucao | undefined>(undefined)
  const [pagina, setPagina] = useState(0)
  const [decisao, setDecisao] = useState<{ devolucao: DevolucaoResponse; acao: AcaoDevolucao } | null>(null)

  const { data, isLoading, isPlaceholderData } = useDevolucoes(lojaId, situacao, pagina, TAMANHO_PAGINA)

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Devoluções
      </Title>

      <Card>
        <Flex gap={12} wrap="wrap" style={{ marginBottom: 16 }}>
          <SeletorLoja
            value={lojaId}
            onChange={(v) => {
              setLojaId(v)
              setPagina(0)
            }}
            placeholder="Todas as lojas"
          />
          <Select
            allowClear
            style={{ width: 200 }}
            placeholder="Todas as situações"
            value={situacao}
            onChange={(v) => {
              setSituacao(v)
              setPagina(0)
            }}
            options={Object.entries(SITUACAO_DEVOLUCAO_LABEL).map(([value, label]) => ({ value, label }))}
          />
        </Flex>

        <Table<DevolucaoResponse>
          rowKey="id"
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          locale={{ emptyText: 'Nenhuma devolução' }}
          scroll={{ x: 900 }}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} devolução(ões)`,
          }}
          columns={[
            {
              title: 'Pedido',
              dataIndex: 'pedidoId',
              render: (v: number) => <a onClick={() => navigate(`/loja-virtual/pedidos/${v}`)}>#{v}</a>,
            },
            { title: 'Cliente', dataIndex: 'clienteNome' },
            { title: 'Solicitada em', dataIndex: 'dataCriacao', render: (v: string) => dayjs(v).format('DD/MM/YYYY HH:mm') },
            { title: 'Motivo', dataIndex: 'motivo', width: 260 },
            { title: 'Valor do pedido', dataIndex: 'valorPedido', align: 'right', render: (v: number) => moeda(v) },
            {
              title: 'Situação',
              dataIndex: 'situacao',
              render: (v: SituacaoDevolucao, d) => (
                <>
                  <Tag color={COR_SITUACAO[v]}>{SITUACAO_DEVOLUCAO_LABEL[v]}</Tag>
                  {v === 'CONCLUIDA' && (
                    <Typography.Text type="secondary">
                      {d.valorReembolsado ? `reembolsado ${moeda(d.valorReembolsado)}` : 'sem pagamento online: acertar por fora'}
                    </Typography.Text>
                  )}
                </>
              ),
            },
            ...(podeGerenciar
              ? [
                  {
                    title: 'Ações',
                    key: 'acoes',
                    width: 200,
                    render: (_: unknown, d: DevolucaoResponse) => (
                      <Space>
                        {d.situacao === 'SOLICITADA' && (
                          <>
                            <Button size="small" type="primary" onClick={() => setDecisao({ devolucao: d, acao: 'aprovar' })}>
                              Aprovar
                            </Button>
                            <Button size="small" danger onClick={() => setDecisao({ devolucao: d, acao: 'recusar' })}>
                              Recusar
                            </Button>
                          </>
                        )}
                        {d.situacao === 'APROVADA' && (
                          <Button size="small" type="primary" onClick={() => setDecisao({ devolucao: d, acao: 'concluir' })}>
                            Recebi a mercadoria
                          </Button>
                        )}
                      </Space>
                    ),
                  },
                ]
              : []),
          ]}
        />
      </Card>

      {decisao && <DevolucaoModal {...decisao} onClose={() => setDecisao(null)} />}
    </Flex>
  )
}
