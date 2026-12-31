import { useCallback, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { App, Badge, Button, Card, Empty, Flex, Popconfirm, Segmented, Skeleton, Space, Switch, Tag, Typography } from 'antd'
import { useQueryClient } from '@tanstack/react-query'
import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/pt-br'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { moeda } from '@shared/format/moeda'
import AvisoFalhaLista from '../AvisoFalhaLista'
import SeletorLoja from '../SeletorLoja'
import CancelarPedidoModal from '../modals/CancelarPedidoModal'
import EnvioPedidoModal from '../modals/EnvioPedidoModal'
import { confirmarPagamentoPedido, marcarPedidoEmSeparacao, marcarPedidoEntregue } from '../api'
import { SITUACAO_PEDIDO_LABEL } from '../types'
import { marcarEtapaPedido, useQuadro, type CartaoPedido, type ColunaQuadro, type EtapaDelivery, type SituacaoColuna } from './painelApi'
import { useAvisoNovoPedido } from './useAvisoNovoPedido'

dayjs.extend(relativeTime)
dayjs.locale('pt-br')

const { Text, Title } = Typography

const COR: Record<SituacaoColuna, string> = {
  AGUARDANDO_PAGAMENTO: '#d4a017',
  PAGO: '#1677ff',
  EM_SEPARACAO: '#722ed1',
  ENVIADO: '#13a8a8',
  ENTREGUE: '#1A8754',
}

type Acao = 'pagar' | 'separar' | 'enviar' | 'entregar'

const ACAO_DA_COLUNA: Partial<Record<SituacaoColuna, { acao: Acao; rotulo: string }>> = {
  AGUARDANDO_PAGAMENTO: { acao: 'pagar', rotulo: 'Confirmar pagamento' },
  PAGO: { acao: 'separar', rotulo: 'Separar' },
  EM_SEPARACAO: { acao: 'enviar', rotulo: 'Enviar' },
  ENVIADO: { acao: 'entregar', rotulo: 'Marcar entregue' },
}

const ETAPA_LABEL: Record<EtapaDelivery, string> = {
  EM_PREPARO: 'Em preparo',
  PRONTO: 'Pronto',
  SAIU_PARA_ENTREGA: 'Saiu para entrega',
}

/** Próximos passos de delivery de um pedido pago ou em preparo. */
function proximasEtapas(p: CartaoPedido): EtapaDelivery[] {
  if (p.etapa === 'PRONTO') return p.retirada ? [] : ['SAIU_PARA_ENTREGA']
  if (p.etapa === 'EM_PREPARO') return ['PRONTO']
  return ['EM_PREPARO']
}

export default function PedidosQuadroPage() {
  const navigate = useNavigate()
  const { message, notification } = App.useApp()
  const queryClient = useQueryClient()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [lojaId, setLojaId] = useState<number | undefined>(undefined)
  const [modo, setModo] = useState<'quadro' | 'lista'>('quadro')
  const [enviando, setEnviando] = useState<number | undefined>(undefined)
  const [cancelando, setCancelando] = useState<number | undefined>(undefined)
  const [ocupado, setOcupado] = useState<number | undefined>(undefined)
  const { data: colunas, isLoading, error } = useQuadro(lojaId)

  const avisar = useCallback(
    (id: number) => notification.info({ message: `Novo pedido pago: #${id}`, duration: 10 }),
    [notification],
  )
  const { somLigado, alternarSom } = useAvisoNovoPedido(colunas, lojaId, avisar)

  async function avancar(pedido: CartaoPedido, etapa: EtapaDelivery) {
    setOcupado(pedido.id)
    try {
      await marcarEtapaPedido(pedido.id, etapa)
      message.success(`Pedido #${pedido.id}: ${ETAPA_LABEL[etapa]}.`)
      await atualizar()
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao atualizar o pedido.')
    } finally {
      setOcupado(undefined)
    }
  }

  const atualizar = () => queryClient.invalidateQueries({ queryKey: ['quadro-pedidos'] })

  async function executar(pedido: CartaoPedido, acao: Acao) {
    if (acao === 'enviar') {
      setEnviando(pedido.id)
      return
    }
    setOcupado(pedido.id)
    try {
      if (acao === 'pagar') await confirmarPagamentoPedido(pedido.id)
      if (acao === 'separar') await marcarPedidoEmSeparacao(pedido.id)
      if (acao === 'entregar') await marcarPedidoEntregue(pedido.id)
      message.success(`Pedido #${pedido.id} atualizado.`)
      await atualizar()
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao atualizar o pedido.')
    } finally {
      setOcupado(undefined)
    }
  }

  function cartao(coluna: ColunaQuadro, p: CartaoPedido) {
    const delivery = coluna.situacao === 'PAGO' || coluna.situacao === 'EM_SEPARACAO'
    let acao = ACAO_DA_COLUNA[coluna.situacao]
    // Retirada no balcão não é "enviada": pronta, vai direto para entregue.
    if (coluna.situacao === 'EM_SEPARACAO' && p.retirada) {
      acao = p.etapa === 'PRONTO' ? { acao: 'entregar', rotulo: 'Entregue no balcão' } : undefined
    }
    const podeCancelar = coluna.situacao !== 'ENVIADO' && coluna.situacao !== 'ENTREGUE'
    return (
      <Card key={p.id} size="small" hoverable style={{ borderLeft: `3px solid ${COR[coluna.situacao]}` }} styles={{ body: { padding: 12 } }}>
        <Flex justify="space-between" align="start" onClick={() => navigate(`/loja-virtual/pedidos/${p.id}`)} style={{ cursor: 'pointer' }}>
          <div>
            <Text strong>#{p.id}</Text> <Text type="secondary">· {p.clienteNome}</Text>
            <div>
              <Text type="secondary" style={{ fontSize: 12 }}>
                {p.itens} item(ns){p.formaPagamento ? ` · ${p.formaPagamento}` : ''} · {dayjs(p.dataCriacao).fromNow()}
              </Text>
            </div>
            {(p.etapa || p.retirada || p.tempoEstimadoMin) && (
              <div>
                {p.etapa && <Tag color="processing">{ETAPA_LABEL[p.etapa]}</Tag>}
                {p.retirada && <Tag>Retirada</Tag>}
                {p.tempoEstimadoMin && <Tag>~{p.tempoEstimadoMin} min</Tag>}
              </div>
            )}
            {p.codigoRastreio && <Text type="secondary" style={{ fontSize: 12 }}>Rastreio: {p.codigoRastreio}</Text>}
          </div>
          <Text strong style={{ whiteSpace: 'nowrap', marginLeft: 8 }}>{moeda(p.valorTotal)}</Text>
        </Flex>
        {podeGerenciar && (acao || podeCancelar) && (
          <Space style={{ marginTop: 8 }} wrap>
            {delivery &&
              proximasEtapas(p).map((etapa) => (
                <Button key={etapa} size="small" loading={ocupado === p.id} onClick={() => avancar(p, etapa)}>
                  {ETAPA_LABEL[etapa]}
                </Button>
              ))}
            {acao && (
              <Button size="small" type="primary" loading={ocupado === p.id} onClick={() => executar(p, acao.acao)}>
                {acao.rotulo}
              </Button>
            )}
            {podeCancelar && (
              <Popconfirm title="Cancelar este pedido?" okText="Continuar" cancelText="Voltar" onConfirm={() => setCancelando(p.id)}>
                <Button size="small" danger type="text">
                  Cancelar
                </Button>
              </Popconfirm>
            )}
          </Space>
        )}
      </Card>
    )
  }

  const lista = (colunas ?? []).flatMap((c) => c.pedidos.map((p) => ({ coluna: c, p })))

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap gap={12}>
        <Title level={3} style={{ margin: 0 }}>
          Pedidos — fila de trabalho
        </Title>
        <Flex gap={12} wrap>
          <SeletorLoja value={lojaId} onChange={setLojaId} placeholder="Todas as lojas" />
          <Space>
            <Switch checked={somLigado} onChange={alternarSom} aria-label="Aviso sonoro" />
            <Text>Aviso sonoro</Text>
          </Space>
          <Segmented
            value={modo}
            onChange={(v) => setModo(v as 'quadro' | 'lista')}
            options={[{ label: 'Quadro', value: 'quadro' }, { label: 'Lista', value: 'lista' }]}
          />
          <Button onClick={() => navigate('/loja-virtual/pedidos')}>Histórico completo</Button>
        </Flex>
      </Flex>

      <AvisoFalhaLista erro={error} lojaId={lojaId} />

      {isLoading ? (
        <Skeleton active />
      ) : modo === 'quadro' ? (
        <Flex gap={12} align="start" style={{ overflowX: 'auto', paddingBottom: 8 }}>
          {(colunas ?? []).map((c) => (
            <div key={c.situacao} style={{ minWidth: 300, flex: '1 0 300px', background: '#f5f7f2', borderRadius: 10, padding: 10 }}>
              <Flex justify="space-between" align="center" style={{ marginBottom: 10 }}>
                <Space>
                  <Badge color={COR[c.situacao]} />
                  <Text strong>{SITUACAO_PEDIDO_LABEL[c.situacao]}</Text>
                  <Badge count={c.total} showZero color="#8a948b" />
                </Space>
                <Text type="secondary" style={{ fontSize: 12, whiteSpace: 'nowrap' }}>{moeda(c.valorTotal)}</Text>
              </Flex>
              <Flex vertical gap={8} style={{ maxHeight: 'calc(100vh - 260px)', overflowY: 'auto' }}>
                {c.pedidos.length === 0 ? <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Nenhum pedido" /> : c.pedidos.map((p) => cartao(c, p))}
                {c.total > c.pedidos.length && (
                  <Text type="secondary" style={{ textAlign: 'center', fontSize: 12 }}>
                    + {c.total - c.pedidos.length} mais antigos (veja o histórico completo)
                  </Text>
                )}
              </Flex>
            </div>
          ))}
        </Flex>
      ) : (
        <Flex vertical gap={8}>
          {lista.length === 0 ? <Empty description="Nenhum pedido" /> : lista.map(({ coluna, p }) => cartao(coluna, p))}
        </Flex>
      )}

      {enviando !== undefined && (
        <EnvioPedidoModal
          open
          pedidoId={enviando}
          onClose={() => {
            setEnviando(undefined)
            void atualizar()
          }}
        />
      )}
      {cancelando !== undefined && (
        <CancelarPedidoModal
          open
          pedidoId={cancelando}
          onClose={() => {
            setCancelando(undefined)
            void atualizar()
          }}
        />
      )}
    </Flex>
  )
}
