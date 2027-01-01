import { moeda } from '@shared/format/moeda'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { App, Button, Card, Flex, Segmented, Select, Space, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import AvisoFalhaLista from './AvisoFalhaLista'
import SeletorLoja from './SeletorLoja'
import KanbanColunas, { type ColunaKanban } from './painel/KanbanColunas'
import DevolucaoModal, { type AcaoDevolucao } from './modals/DevolucaoModal'
import { useDevolucoes } from './queries'
import { SITUACAO_DEVOLUCAO_LABEL } from './types'
import type { DevolucaoResponse, SituacaoDevolucao } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 10

const COR_HEX: Record<SituacaoDevolucao, string> = {
  SOLICITADA: '#d4a017',
  APROVADA: '#1677ff',
  RECUSADA: '#8a948b',
  CONCLUIDA: '#1A8754',
}
const ORDEM: SituacaoDevolucao[] = ['SOLICITADA', 'APROVADA', 'RECUSADA', 'CONCLUIDA']
const ACAO_DESTINO: Partial<Record<SituacaoDevolucao, Partial<Record<SituacaoDevolucao, AcaoDevolucao>>>> = {
  SOLICITADA: { APROVADA: 'aprovar', RECUSADA: 'recusar' },
  APROVADA: { CONCLUIDA: 'concluir', RECUSADA: 'recusar' },
}

const COR_SITUACAO: Record<SituacaoDevolucao, string> = {
  SOLICITADA: 'gold',
  APROVADA: 'processing',
  RECUSADA: 'default',
  CONCLUIDA: 'success',
}

export default function DevolucoesListPage() {
  const navigate = useNavigate()
  const { message } = App.useApp()
  const [modo, setModo] = useState<'quadro' | 'lista'>('quadro')
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [lojaId, setLojaId] = useState<number | undefined>(undefined)
  const [situacao, setSituacao] = useState<SituacaoDevolucao | undefined>(undefined)
  const [pagina, setPagina] = useState(0)
  const [decisao, setDecisao] = useState<{ devolucao: DevolucaoResponse; acao: AcaoDevolucao } | null>(null)

  const { data, isLoading, isPlaceholderData, error } = useDevolucoes(lojaId, situacao, pagina, TAMANHO_PAGINA)
  const { data: todas, isLoading: carregandoQuadro } = useDevolucoes(lojaId, undefined, 0, 200)

  const colunas: ColunaKanban<DevolucaoResponse>[] = ORDEM.map((sit) => ({
    id: sit,
    titulo: SITUACAO_DEVOLUCAO_LABEL[sit],
    cor: COR_HEX[sit],
    itens: (todas?.conteudo ?? []).filter((d) => d.situacao === sit),
  }))

  function mover(d: DevolucaoResponse, de: string, para: string) {
    const acao = ACAO_DESTINO[de as SituacaoDevolucao]?.[para as SituacaoDevolucao]
    // depois de aprovada, só a troca pode ser recusada (o servidor libera o estoque reservado)
    if (!acao || (de === 'APROVADA' && acao === 'recusar' && d.formaReembolso !== 'TROCA')) {
      message.warning(`Uma devolução ${SITUACAO_DEVOLUCAO_LABEL[de as SituacaoDevolucao].toLowerCase()} não pode ir para ${SITUACAO_DEVOLUCAO_LABEL[para as SituacaoDevolucao].toLowerCase()}.`)
      return
    }
    setDecisao({ devolucao: d, acao })
  }

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Devoluções
      </Title>

      <Card>
        <AvisoFalhaLista erro={error} lojaId={lojaId} />
        <Flex gap={12} wrap="wrap" style={{ marginBottom: 16 }}>
          <Segmented
            value={modo}
            onChange={(v) => setModo(v as 'quadro' | 'lista')}
            options={[{ label: 'Quadro', value: 'quadro' }, { label: 'Lista', value: 'lista' }]}
          />
          <SeletorLoja
            value={lojaId}
            onChange={(v) => {
              setLojaId(v)
              setPagina(0)
            }}
            placeholder="Todas as lojas"
          />
          {modo === 'lista' && <Select
            allowClear
            style={{ width: 200 }}
            placeholder="Todas as situações"
            value={situacao}
            onChange={(v) => {
              setSituacao(v)
              setPagina(0)
            }}
            options={Object.entries(SITUACAO_DEVOLUCAO_LABEL).map(([value, label]) => ({ value, label }))}
          />}
        </Flex>

        {modo === 'quadro' ? (
          <KanbanColunas
            colunas={colunas}
            idDe={(d) => d.id}
            podeArrastar={podeGerenciar}
            onMover={mover}
            vazio={carregandoQuadro ? 'Carregando…' : 'Nenhuma devolução'}
            renderCartao={(d) => (
              <Card size="small" styles={{ body: { padding: 12 } }} style={{ borderLeft: `3px solid ${COR_HEX[d.situacao]}` }}>
                <Flex justify="space-between" gap={8}>
                  <Typography.Text strong>
                    <a onClick={() => navigate(`/loja-virtual/pedidos/${d.pedidoId}`)} onPointerDown={(e) => e.stopPropagation()}>
                      #{d.pedidoId}
                    </a>{' '}
                    <Typography.Text type="secondary">· {d.clienteNome}</Typography.Text>
                  </Typography.Text>
                  <Typography.Text strong style={{ whiteSpace: 'nowrap' }}>{moeda(d.valorPedido)}</Typography.Text>
                </Flex>
                {d.formaReembolso === 'TROCA' && <Tag color="purple">Troca</Tag>}
                <Typography.Paragraph type="secondary" style={{ margin: '4px 0 0', fontSize: 12 }} ellipsis={{ rows: 2 }}>
                  {d.motivo}
                </Typography.Paragraph>
                <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                  {dayjs(d.dataCriacao).format('DD/MM/YYYY HH:mm')}
                </Typography.Text>
              </Card>
            )}
          />
        ) : (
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
            {
              title: 'Pede',
              dataIndex: 'formaReembolso',
              render: (v: string | undefined) => (v === 'TROCA' ? <Tag color="purple">Troca</Tag> : 'Devolução'),
            },
            { title: 'Valor do pedido', dataIndex: 'valorPedido', align: 'right', render: (v: number) => moeda(v) },
            {
              title: 'Situação',
              dataIndex: 'situacao',
              render: (v: SituacaoDevolucao, d) => (
                <>
                  <Tag color={COR_SITUACAO[v]}>{SITUACAO_DEVOLUCAO_LABEL[v]}</Tag>
                  {v === 'CONCLUIDA' && (
                    <Typography.Text type="secondary">
                      {d.formaReembolso === 'TROCA'
                        ? 'produto trocado'
                        : d.valorReembolsado
                          ? `reembolsado ${moeda(d.valorReembolsado)}`
                          : 'sem pagamento online: acertar por fora'}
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
                        {d.situacao === 'APROVADA' && d.formaReembolso === 'TROCA' && (
                          <Button size="small" danger onClick={() => setDecisao({ devolucao: d, acao: 'recusar' })}>
                            Cancelar troca
                          </Button>
                        )}
                      </Space>
                    ),
                  },
                ]
              : []),
          ]}
        />
        )}
      </Card>

      {decisao && <DevolucaoModal {...decisao} onClose={() => setDecisao(null)} />}
    </Flex>
  )
}
