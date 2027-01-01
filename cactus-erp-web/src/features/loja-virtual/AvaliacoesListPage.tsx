import { useState } from 'react'
import { App, Button, Card, Flex, Input, Modal, Rate, Segmented, Space, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import AvisoFalhaLista from './AvisoFalhaLista'
import SeletorLoja from './SeletorLoja'
import KanbanColunas, { type ColunaKanban } from './painel/KanbanColunas'
import { useAvaliacoes, useModerarAvaliacao } from './queries'
import type { AvaliacaoResponse, ModerarAvaliacaoRequest } from './types'

const { Title, Text } = Typography
const TAMANHO_PAGINA = 10

// "Aguardando" só existe quando a loja exige aprovação prévia; sem isso a avaliação nasce publicada.
const COLUNAS_INFO = [
  { id: 'AGUARDANDO', titulo: 'Aguardando aprovação', cor: '#1677ff' },
  { id: 'SEM_RESPOSTA', titulo: 'Publicadas, sem resposta', cor: '#d4a017' },
  { id: 'RESPONDIDA', titulo: 'Publicadas e respondidas', cor: '#1A8754' },
  { id: 'OCULTA', titulo: 'Ocultas', cor: '#8a948b' },
]
const colunaDe = (a: AvaliacaoResponse) =>
  a.aguardandoAprovacao ? 'AGUARDANDO' : a.oculta ? 'OCULTA' : a.resposta ? 'RESPONDIDA' : 'SEM_RESPOSTA'

export default function AvaliacoesListPage() {
  const { message } = App.useApp()
  const [modo, setModo] = useState<'quadro' | 'lista'>('quadro')
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [lojaId, setLojaId] = useState<number | undefined>(undefined)
  const [pagina, setPagina] = useState(0)
  const [respondendo, setRespondendo] = useState<AvaliacaoResponse | null>(null)
  const [resposta, setResposta] = useState('')
  const { data, isLoading, isPlaceholderData, error } = useAvaliacoes(lojaId, pagina, TAMANHO_PAGINA)
  const { data: todas, isLoading: carregandoQuadro } = useAvaliacoes(lojaId, 0, 200)
  const moderar = useModerarAvaliacao()

  const colunas: ColunaKanban<AvaliacaoResponse>[] = COLUNAS_INFO.map((c) => ({
    ...c,
    itens: (todas?.conteudo ?? []).filter((a) => colunaDe(a) === c.id),
  }))

  function mover(a: AvaliacaoResponse, _de: string, para: string) {
    if (para === 'AGUARDANDO') return void message.warning('Uma avaliação já moderada não volta para a fila.')
    if (para === 'OCULTA') return void salvar(a, { oculta: true, resposta: a.resposta }, 'Avaliação ocultada.')
    if (para === 'RESPONDIDA' && !a.resposta) {
      setRespondendo(a)
      setResposta('')
      return
    }
    if (para === 'SEM_RESPOSTA' && a.resposta) {
      message.warning('Para voltar a "sem resposta", edite a resposta e deixe-a em branco.')
      return
    }
    void salvar(a, { oculta: false, resposta: a.resposta }, 'Avaliação publicada.')
  }

  async function salvar(avaliacao: AvaliacaoResponse, mudanca: ModerarAvaliacaoRequest, sucesso: string) {
    try {
      await moderar.mutateAsync({ id: avaliacao.id, ...mudanca })
      message.success(sucesso)
      setRespondendo(null)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao atualizar a avaliação.')
    }
  }

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Avaliações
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
        </Flex>

        {modo === 'quadro' ? (
          <KanbanColunas
            colunas={colunas}
            idDe={(a) => a.id}
            podeArrastar={podeGerenciar}
            onMover={mover}
            vazio={carregandoQuadro ? 'Carregando…' : 'Nenhuma avaliação'}
            renderCartao={(a) => (
              <Card size="small" styles={{ body: { padding: 12 } }}>
                <Flex justify="space-between" gap={8}>
                  <Text strong ellipsis>{a.produtoNome}</Text>
                  <Text type="secondary" style={{ fontSize: 12, whiteSpace: 'nowrap' }}>{dayjs(a.dataCriacao).format('DD/MM/YY')}</Text>
                </Flex>
                <Rate disabled value={a.nota} style={{ fontSize: 14 }} />
                <div><Text type="secondary" style={{ fontSize: 12 }}>{a.clienteNome}</Text></div>
                <Typography.Paragraph style={{ margin: '4px 0 0' }} ellipsis={{ rows: 3 }}>{a.comentario ?? '—'}</Typography.Paragraph>
                {a.resposta && <Text type="secondary" style={{ fontSize: 12 }}>Resposta: {a.resposta}</Text>}
                {podeGerenciar && (
                  <div style={{ marginTop: 6 }} onPointerDown={(e) => e.stopPropagation()}>
                    <Button size="small" type="link" style={{ padding: 0 }} onClick={() => { setRespondendo(a); setResposta(a.resposta ?? '') }}>
                      Responder
                    </Button>
                  </div>
                )}
              </Card>
            )}
          />
        ) : (
        <Table<AvaliacaoResponse>
          rowKey="id"
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          locale={{ emptyText: 'Nenhuma avaliação' }}
          scroll={{ x: 900 }}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} avaliação(ões)`,
          }}
          columns={[
            { title: 'Data', dataIndex: 'dataCriacao', render: (v: string) => dayjs(v).format('DD/MM/YYYY') },
            { title: 'Produto', dataIndex: 'produtoNome' },
            { title: 'Cliente', dataIndex: 'clienteNome' },
            { title: 'Nota', dataIndex: 'nota', render: (v: number) => <Rate disabled value={v} /> },
            {
              title: 'Comentário',
              dataIndex: 'comentario',
              width: 300,
              render: (v: string | undefined, a) => (
                <>
                  {v ?? '—'}
                  {a.resposta && (
                    <div>
                      <Text type="secondary">Resposta: {a.resposta}</Text>
                    </div>
                  )}
                </>
              ),
            },
            {
              title: 'Na vitrine',
              dataIndex: 'oculta',
              render: (v: boolean, a) =>
                a.aguardandoAprovacao ? <Tag color="processing">Aguardando</Tag> : <Tag color={v ? 'default' : 'success'}>{v ? 'Oculta' : 'Publicada'}</Tag>,
            },
            ...(podeGerenciar
              ? [
                  {
                    title: 'Ações',
                    key: 'acoes',
                    width: 190,
                    render: (_: unknown, a: AvaliacaoResponse) => (
                      <Space>
                        <Button
                          size="small"
                          onClick={() => {
                            setRespondendo(a)
                            setResposta(a.resposta ?? '')
                          }}
                        >
                          Responder
                        </Button>
                        <Button
                          size="small"
                          onClick={() =>
                            salvar(a, { oculta: !a.oculta, resposta: a.resposta }, a.oculta ? 'Publicada.' : 'Ocultada.')
                          }
                        >
                          {a.oculta ? 'Publicar' : 'Ocultar'}
                        </Button>
                      </Space>
                    ),
                  },
                ]
              : []),
          ]}
        />
        )}
      </Card>

      <Modal
        title="Responder avaliação"
        open={respondendo !== null}
        onCancel={() => setRespondendo(null)}
        onOk={() => respondendo && salvar(respondendo, { oculta: respondendo.oculta, resposta }, 'Resposta salva.')}
        okText="Salvar"
        cancelText="Voltar"
        confirmLoading={moderar.isPending}
      >
        <Input.TextArea rows={4} maxLength={500} showCount value={resposta} onChange={(e) => setResposta(e.target.value)} />
      </Modal>
    </Flex>
  )
}
