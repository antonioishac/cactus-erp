import { moeda } from '@shared/format/moeda'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { App, Breadcrumb, Button, Card, Descriptions, Flex, Skeleton, Space, Table, Tag, Tooltip, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import PedidoEntrega from './painel/PedidoEntrega'
import PagamentosPedido from './PagamentosPedido'
import CancelarPedidoModal from './modals/CancelarPedidoModal'
import EnvioPedidoModal from './modals/EnvioPedidoModal'
import {
  useConfirmarPagamentoPedido,
  useMarcarPedidoEmSeparacao,
  useMarcarPedidoEntregue,
  usePedido,
} from './queries'
import { FORMA_PAGAMENTO_LOJA_LABEL, SITUACAO_PEDIDO_LABEL } from './types'
import type { ItemPedidoResponse } from './types'
import RegistroIndisponivel from '@shared/ui/RegistroIndisponivel'

const { Title } = Typography

const COR_SITUACAO: Record<string, string> = {
  AGUARDANDO_PAGAMENTO: 'gold',
  PAGO: 'blue',
  EM_SEPARACAO: 'processing',
  ENVIADO: 'cyan',
  ENTREGUE: 'success',
  CANCELADO: 'default',
  DEVOLVIDO: 'purple',
}

export default function PedidoDetailPage() {
  const navigate = useNavigate()
  const { message } = App.useApp()
  const { id } = useParams()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'LOJA_GERENCIAR')
  const [modalCancelarAberto, setModalCancelarAberto] = useState(false)
  const [modalEnvioAberto, setModalEnvioAberto] = useState(false)

  const pedidoId = id ? Number(id) : undefined
  const { data: pedido, isLoading, error: erroRegistro } = usePedido(pedidoId)
  const confirmarPagamento = useConfirmarPagamentoPedido(pedidoId ?? -1)
  const marcarEmSeparacao = useMarcarPedidoEmSeparacao(pedidoId ?? -1)
  const marcarEntregue = useMarcarPedidoEntregue(pedidoId ?? -1)

  if (erroRegistro && !pedido) return <RegistroIndisponivel erro={erroRegistro} voltarPara="/loja-virtual/pedidos" />

  if (isLoading || !pedido) {
    return <Skeleton active />
  }

  async function transicionar(acao: () => Promise<unknown>, sucesso: string) {
    try {
      await acao()
      message.success(sucesso)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao atualizar o pedido.')
    }
  }

  const naEntrega = pedido.formaPagamento === 'DINHEIRO' || pedido.formaPagamento === 'MAQUININHA'
  const podeCancelar = podeGerenciar && (pedido.situacao !== 'ENVIADO' || naEntrega) && pedido.situacao !== 'ENTREGUE' && pedido.situacao !== 'CANCELADO' && pedido.situacao !== 'DEVOLVIDO'

  return (
    <Flex vertical gap={16}>
      <Breadcrumb
        items={[
          { title: <a onClick={() => navigate('/loja-virtual/pedidos')}>Pedidos</a> },
          { title: `Pedido #${pedido.id}` },
        ]}
      />

      <Card>
        <Flex justify="space-between" align="center" style={{ marginBottom: 16 }}>
          <Title level={4} style={{ margin: 0 }}>
            Pedido #{pedido.id}
          </Title>
          <Space>
            {podeGerenciar && pedido.situacao === 'AGUARDANDO_PAGAMENTO' && (
              <Button type="primary" onClick={() => transicionar(() => confirmarPagamento.mutateAsync(), 'Pagamento confirmado.')}>
                Confirmar Pagamento
              </Button>
            )}
            {podeGerenciar && pedido.situacao === 'PAGO' && (
              <Button onClick={() => transicionar(() => marcarEmSeparacao.mutateAsync(), 'Pedido em separação.')}>
                Marcar Em Separação
              </Button>
            )}
            {podeGerenciar && pedido.situacao === 'EM_SEPARACAO' && (
              <Button onClick={() => setModalEnvioAberto(true)}>Marcar Enviado</Button>
            )}
            {podeGerenciar && pedido.situacao === 'ENVIADO' && (
              <Button onClick={() => transicionar(() => marcarEntregue.mutateAsync(), 'Pedido entregue.')}>Marcar Entregue</Button>
            )}
            <Tooltip title={podeCancelar ? undefined : 'Não é possível cancelar a partir desta situação'}>
              <Button danger disabled={!podeCancelar} onClick={() => setModalCancelarAberto(true)}>
                Cancelar
              </Button>
            </Tooltip>
          </Space>
        </Flex>

        <Descriptions bordered column={2} size="small">
          <Descriptions.Item label="Cliente">{pedido.clienteNome}</Descriptions.Item>
          <Descriptions.Item label="E-mail">{pedido.clienteEmail}</Descriptions.Item>
          <Descriptions.Item label="Data">{dayjs(pedido.dataCriacao).format('DD/MM/YYYY HH:mm')}</Descriptions.Item>
          <Descriptions.Item label="Forma de pagamento">{FORMA_PAGAMENTO_LOJA_LABEL[pedido.formaPagamento]}{pedido.trocoPara ? ` (troco para R$ ${pedido.trocoPara.toFixed(2).replace('.', ',')})` : ''}</Descriptions.Item>
          <Descriptions.Item label="Situação" span={pedido.motivoCancelamento ? 1 : 'filled'}>
            <Tag color={COR_SITUACAO[pedido.situacao]}>{SITUACAO_PEDIDO_LABEL[pedido.situacao]}</Tag>
          </Descriptions.Item>
          {pedido.motivoCancelamento && <Descriptions.Item label="Motivo do cancelamento">{pedido.motivoCancelamento}</Descriptions.Item>}
          <Descriptions.Item label="Endereço de entrega" span={2}>
            {[pedido.logradouroEntrega, pedido.numeroEntrega, pedido.bairroEntrega, pedido.municipioEntrega, pedido.ufEntrega]
              .filter(Boolean)
              .join(', ') || '—'}
          </Descriptions.Item>
          <Descriptions.Item label="Subtotal">{moeda(pedido.valorSubtotal)}</Descriptions.Item>
          <Descriptions.Item label="Frete">{moeda(pedido.valorFrete)}</Descriptions.Item>
          <Descriptions.Item label="Serviço de frete">
            {pedido.servicoFrete
              ? `${pedido.servicoFrete}${pedido.prazoFreteDias != null ? ` — ${pedido.prazoFreteDias} dia(s)` : ''}`
              : '—'}
          </Descriptions.Item>
          <Descriptions.Item label="Rastreio">
            {pedido.codigoRastreio ? `${pedido.codigoRastreio}${pedido.transportadora ? ` (${pedido.transportadora})` : ''}` : '—'}
          </Descriptions.Item>
          <Descriptions.Item label="Cupom">{pedido.cupomCodigo ?? '—'}</Descriptions.Item>
          <Descriptions.Item label="Desconto">
            {pedido.valorDesconto ? `- ${moeda(pedido.valorDesconto)}` : '—'}
          </Descriptions.Item>
          <Descriptions.Item label="Total" span={2}>
            <strong>{moeda(pedido.valorTotal)}</strong>
          </Descriptions.Item>
        </Descriptions>
      </Card>

      <PedidoEntrega pedido={pedido} podeGerenciar={podeGerenciar} />

      <PagamentosPedido pedidoId={pedido.id} podeGerenciar={podeGerenciar} />

      <Card title="Itens">
        <Table<ItemPedidoResponse>
          rowKey="id"
          dataSource={pedido.itens}
          pagination={false}
          columns={[
            { title: 'SKU', dataIndex: 'skuSnapshot' },
            {
              title: 'Produto',
              dataIndex: 'nomeSnapshot',
              render: (nome: string, item) => (
                <>
                  {nome}
                  {item.opcoes?.map((o) => (
                    <div key={`${o.grupo}-${o.nome}`}>
                      + {o.grupo}: {o.nome}
                    </div>
                  ))}
                  {item.observacao && <div>Obs.: {item.observacao}</div>}
                </>
              ),
            },
            { title: 'Quantidade', dataIndex: 'quantidade', align: 'right' },
            { title: 'Preço unitário', dataIndex: 'precoUnitario', align: 'right', render: (v: number) => moeda(v) },
            { title: 'Total', dataIndex: 'valorTotal', align: 'right', render: (v: number) => moeda(v) },
          ]}
        />
      </Card>

      {pedidoId && <EnvioPedidoModal open={modalEnvioAberto} pedidoId={pedidoId} onClose={() => setModalEnvioAberto(false)} />}
      {pedidoId && <CancelarPedidoModal open={modalCancelarAberto} pedidoId={pedidoId} onClose={() => setModalCancelarAberto(false)} />}
    </Flex>
  )
}
