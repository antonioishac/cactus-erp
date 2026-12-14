import { useState } from 'react'
import { App, Button, Card, Flex, Input, Modal, Rate, Space, Table, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import SeletorLoja from './SeletorLoja'
import { useAvaliacoes, useModerarAvaliacao } from './queries'
import type { AvaliacaoResponse, ModerarAvaliacaoRequest } from './types'

const { Title, Text } = Typography
const TAMANHO_PAGINA = 10

export default function AvaliacoesListPage() {
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [lojaId, setLojaId] = useState<number | undefined>(undefined)
  const [pagina, setPagina] = useState(0)
  const [respondendo, setRespondendo] = useState<AvaliacaoResponse | null>(null)
  const [resposta, setResposta] = useState('')
  const { data, isLoading, isPlaceholderData } = useAvaliacoes(lojaId, pagina, TAMANHO_PAGINA)
  const moderar = useModerarAvaliacao()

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
        <Flex style={{ marginBottom: 16 }}>
          <SeletorLoja
            value={lojaId}
            onChange={(v) => {
              setLojaId(v)
              setPagina(0)
            }}
            placeholder="Todas as lojas"
          />
        </Flex>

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
              render: (v: boolean) => <Tag color={v ? 'default' : 'success'}>{v ? 'Oculta' : 'Publicada'}</Tag>,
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
