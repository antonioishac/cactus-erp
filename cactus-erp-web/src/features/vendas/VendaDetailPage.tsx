import { moeda } from '@shared/format/moeda'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { Alert, App, Breadcrumb, Button, Card, Descriptions, Flex, Popconfirm, Skeleton, Space, Table, Tag, Tooltip, Typography } from 'antd'
import { EditOutlined, FileProtectOutlined, PlusOutlined, SendOutlined, TruckOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import GerarCteModal from '@features/fiscal/modals/GerarCteModal'
import { useGerarNotaFiscalDeVenda } from '@features/fiscal/queries'
import { ClienteResumoCell } from './ResumoCells'
import AdicionarItemVendaModal from './modals/AdicionarItemVendaModal'
import DefinirFreteModal from './modals/DefinirFreteModal'
import { useCancelarVenda, useComissoes, useConfirmarVenda, useFreteVenda, useRemoverItemVenda, useVenda, useDepositosAtivos } from './queries'
import { SITUACAO_COMISSAO_LABEL, SITUACAO_VENDA_LABEL } from './types'
import type { VendaItemResponse } from './types'
import RegistroIndisponivel from '@shared/ui/RegistroIndisponivel'
import AlertaAlcada from './AlertaAlcada'
import TitulosDaVendaCard from './TitulosDaVendaCard'
import { descontoPendente } from './alcada'

const { Title } = Typography

const COR_SITUACAO: Record<string, string> = {
  RASCUNHO: 'default',
  CONFIRMADA: 'success',
  CANCELADA: 'error',
}

const COR_SITUACAO_COMISSAO: Record<string, string> = {
  PENDENTE: 'gold',
  PAGO: 'success',
  CANCELADO: 'error',
}

export default function VendaDetailPage() {
  const { id } = useParams<{ id: string }>()
  const vendaId = Number(id)
  const navigate = useNavigate()
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeVender = hasAuthority(authorities, 'VENDAS_VENDER')
  const podeCancelar = hasAuthority(authorities, 'VENDAS_CANCELAR')
  const podeEmitirFiscal = hasAuthority(authorities, 'FISCAL_EMITIR')

  const [modalItemAberto, setModalItemAberto] = useState(false)
  const [itemEmEdicao, setItemEmEdicao] = useState<VendaItemResponse | null>(null)
  const [modalFreteAberto, setModalFreteAberto] = useState(false)
  const [modalCteAberto, setModalCteAberto] = useState(false)

  const { data: venda, isLoading, error: erroRegistro } = useVenda(vendaId)
  const { data: frete } = useFreteVenda(vendaId)
  const { data: depositos } = useDepositosAtivos(venda?.empresaId)
  const { data: comissoes } = useComissoes({ vendedorId: venda?.vendedorId }, 0, 50)
  const removerItem = useRemoverItemVenda(vendaId)
  const confirmar = useConfirmarVenda(vendaId)
  const cancelar = useCancelarVenda(vendaId)
  const gerarNotaFiscal = useGerarNotaFiscalDeVenda()

  const comissaoDaVenda = comissoes?.conteudo.find((c) => c.vendaId === vendaId)

  async function handleRemoverItem(itemId: number) {
    try {
      await removerItem.mutateAsync(itemId)
      message.success('Item removido.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao remover item.')
    }
  }

  async function handleConfirmar() {
    try {
      await confirmar.mutateAsync()
      message.success('Venda confirmada — estoque baixado, contas a receber e comissão geradas.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao confirmar venda.')
    }
  }

  async function handleCancelar() {
    try {
      await cancelar.mutateAsync()
      message.success('Venda cancelada.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao cancelar venda.')
    }
  }

  async function handleGerarNotaFiscal() {
    try {
      const nota = await gerarNotaFiscal.mutateAsync(vendaId)
      message.success('NF-e gerada a partir da venda.')
      navigate(`/fiscal/notas-fiscais/${nota.id}`)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao gerar NF-e.')
    }
  }

  if (erroRegistro && !venda) return <RegistroIndisponivel erro={erroRegistro} voltarPara="/vendas/vendas" />

  if (isLoading || !venda) {
    return (
      <Card>
        <Skeleton active paragraph={{ rows: 8 }} />
      </Card>
    )
  }

  const podeAprovarDesconto = hasAuthority(authorities, 'VENDAS_APROVAR_DESCONTO')
  const pendente = venda.situacao === 'RASCUNHO' ? descontoPendente(venda) : undefined
  const bloqueadoPorAlcada = pendente !== undefined && !podeAprovarDesconto
  const podeEditarItens = venda.situacao === 'RASCUNHO' && podeVender
  const podeConfirmar = venda.situacao === 'RASCUNHO' && podeVender && venda.itens.length > 0 && venda.itens.every((item) => item.depositoId) && !bloqueadoPorAlcada
  const podeCancelarAgora = venda.situacao !== 'CANCELADA' && podeCancelar
  const podeDefinirFrete = venda.situacao === 'RASCUNHO' && podeVender
  const podeGerarNotaFiscal = venda.situacao === 'CONFIRMADA' && podeEmitirFiscal
  const podeGerarCte = venda.situacao === 'CONFIRMADA' && podeEmitirFiscal && !!frete?.transportadoraId

  return (
    <Flex vertical gap={16}>
      <Breadcrumb items={[{ title: <a onClick={() => navigate('/vendas/vendas')}>Vendas</a> }, { title: `Venda #${venda.id}` }]} />

      <Card>
        <Flex justify="space-between" align="center" wrap="wrap" gap={16}>
          <Space size="large">
            <Title level={4} style={{ margin: 0 }}>
              Venda #{venda.id}
            </Title>
            <Tag color={COR_SITUACAO[venda.situacao]}>{SITUACAO_VENDA_LABEL[venda.situacao]}</Tag>
            {venda.vendaOrcamentoId && <Tag>Gerada do orçamento #{venda.vendaOrcamentoId}</Tag>}
          </Space>
          <Space>
            {podeDefinirFrete && (
              <Button icon={<TruckOutlined />} onClick={() => setModalFreteAberto(true)}>
                {frete ? 'Editar Frete' : 'Definir Frete'}
              </Button>
            )}
            {venda.situacao === 'RASCUNHO' && (
              <Tooltip title={podeConfirmar ? undefined : bloqueadoPorAlcada ? 'Desconto acima da alçada' : 'Adicione ao menos um item, todos com depósito definido, antes de confirmar'}>
                <Button type="primary" disabled={!podeConfirmar} loading={confirmar.isPending} onClick={handleConfirmar}>
                  Confirmar Venda
                </Button>
              </Tooltip>
            )}
            {podeCancelarAgora && (
              <Popconfirm
                title="Cancelar esta venda?"
                description={venda.situacao === 'CONFIRMADA' ? 'O estoque volta e os títulos em aberto são cancelados.' : undefined}
                onConfirm={handleCancelar}
              >
                <Button danger loading={cancelar.isPending}>
                  Cancelar
                </Button>
              </Popconfirm>
            )}
            {venda.situacao === 'CONFIRMADA' && (
              <>
                <Tooltip title={podeGerarNotaFiscal ? undefined : 'Sem permissão para emitir documento fiscal'}>
                  <Button
                    icon={<SendOutlined />}
                    disabled={!podeGerarNotaFiscal}
                    loading={gerarNotaFiscal.isPending}
                    onClick={handleGerarNotaFiscal}
                  >
                    Gerar NF-e
                  </Button>
                </Tooltip>
                <Tooltip
                  title={
                    !podeEmitirFiscal
                      ? 'Sem permissão para emitir documento fiscal'
                      : !frete?.transportadoraId
                        ? 'Defina o frete (com transportadora) antes de gerar o CT-e'
                        : undefined
                  }
                >
                  <Button icon={<FileProtectOutlined />} disabled={!podeGerarCte} onClick={() => setModalCteAberto(true)}>
                    Gerar CT-e
                  </Button>
                </Tooltip>
              </>
            )}
          </Space>
        </Flex>

        {venda.nfeCanceladaEm && (
          <Alert
            style={{ marginTop: 16 }}
            type="warning"
            showIcon
            title={`NF-e nº ${venda.nfeCanceladaNumero} cancelada em ${dayjs(venda.nfeCanceladaEm).format('DD/MM/YYYY HH:mm')}`}
            description={
              venda.situacao === 'CANCELADA'
                ? 'A venda também está cancelada.'
                : 'A venda, o estoque e os títulos continuam como estavam: emita uma nova NF-e ou acerte a venda.'
            }
          />
        )}

        <AlertaAlcada
          pendente={pendente}
          alcada={venda.alcadaDesconto}
          podeAprovar={podeAprovarDesconto}
          aprovado={venda.descontoAprovado}
          aprovadoPor={venda.descontoAprovadoPor}
        />

        <Descriptions column={3} style={{ marginTop: 16 }}>
          <Descriptions.Item label="Cliente">
            <ClienteResumoCell clienteId={venda.clienteId} />
          </Descriptions.Item>
          <Descriptions.Item label="Data da venda">{venda.dataVenda ? dayjs(venda.dataVenda).format('DD/MM/YYYY') : '—'}</Descriptions.Item>
          <Descriptions.Item label="Data de saída">{venda.dataSaida ? dayjs(venda.dataSaida).format('DD/MM/YYYY') : '—'}</Descriptions.Item>
          <Descriptions.Item label="Local de entrega">{venda.localEntrega || '—'}</Descriptions.Item>
          <Descriptions.Item label="Local de cobrança">{venda.localCobranca || '—'}</Descriptions.Item>
          <Descriptions.Item label="Nº da fatura">{venda.numeroFatura ?? '—'}</Descriptions.Item>
          <Descriptions.Item label="Subtotal">{moeda(venda.valorSubtotal)}</Descriptions.Item>
          <Descriptions.Item label="Desconto">{moeda(venda.valorDesconto)}</Descriptions.Item>
          {!!venda.valorFrete && <Descriptions.Item label="Frete">{moeda(venda.valorFrete)}</Descriptions.Item>}
          {!!venda.valorSeguro && <Descriptions.Item label="Seguro">{moeda(venda.valorSeguro)}</Descriptions.Item>}
          <Descriptions.Item label="Total">
            <strong>{moeda(venda.valorTotal)}</strong>
          </Descriptions.Item>
          <Descriptions.Item label="Observação" span={3}>
            {venda.observacao || '—'}
          </Descriptions.Item>
        </Descriptions>
      </Card>

      <Card
        title="Itens"
        extra={
          podeEditarItens && (
            <Button
              type="primary"
              icon={<PlusOutlined />}
              onClick={() => {
                setItemEmEdicao(null)
                setModalItemAberto(true)
              }}
            >
              Adicionar Item
            </Button>
          )
        }
      >
        <Table<VendaItemResponse>
          rowKey="id"
          dataSource={venda.itens}
          pagination={false}
          locale={{ emptyText: 'Nenhum item adicionado ainda' }}
          columns={[
            { title: 'Produto', key: 'produto', render: (_, item) => <ProdutoResumoCell produtoId={item.produtoId} /> },
            {
              title: 'Depósito',
              dataIndex: 'depositoId',
              render: (v?: number) => (v ? (depositos?.find((d) => d.id === v)?.nome ?? `#${v}`) : <Tag color="warning">Sem depósito</Tag>),
            },
            { title: 'Quantidade', dataIndex: 'quantidade', align: 'right' },
            { title: 'Valor unitário', dataIndex: 'valorUnitario', align: 'right', render: (v: number) => moeda(v) },
            { title: 'Desconto', dataIndex: 'valorDesconto', align: 'right', render: (v: number) => moeda(v) },
            { title: 'Valor total', dataIndex: 'valorTotal', align: 'right', render: (v: number) => moeda(v) },
            ...(podeEditarItens
              ? [
                  {
                    title: 'Ações',
                    key: 'acoes',
                    render: (_: unknown, item: VendaItemResponse) => (
                      <Space>
                        <Button
                          size="small"
                          icon={<EditOutlined />}
                          onClick={() => {
                            setItemEmEdicao(item)
                            setModalItemAberto(true)
                          }}
                        >
                          Editar
                        </Button>
                        <Popconfirm title="Remover este item?" onConfirm={() => handleRemoverItem(item.id)}>
                          <Button size="small" danger>
                            Remover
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

      {venda.situacao !== 'RASCUNHO' && hasAuthority(authorities, 'FINANCEIRO_CONSULTAR') && (
        <TitulosDaVendaCard vendaId={vendaId} />
      )}

      {venda.situacao === 'CONFIRMADA' && (
        <Card title="Comissão do vendedor">
          {comissaoDaVenda ? (
            <Descriptions column={3}>
              <Descriptions.Item label="Valor da venda">{moeda(comissaoDaVenda.valorVenda)}</Descriptions.Item>
              <Descriptions.Item label="Valor da comissão">
                <strong>{moeda(comissaoDaVenda.valorComissao)}</strong>
              </Descriptions.Item>
              <Descriptions.Item label="Situação">
                <Tag color={COR_SITUACAO_COMISSAO[comissaoDaVenda.situacao]}>{SITUACAO_COMISSAO_LABEL[comissaoDaVenda.situacao]}</Tag>
              </Descriptions.Item>
            </Descriptions>
          ) : (
            <Typography.Text type="secondary">Nenhuma comissão gerada para esta venda.</Typography.Text>
          )}
        </Card>
      )}

      <AdicionarItemVendaModal
        open={modalItemAberto}
        vendaId={vendaId}
        empresaId={venda.empresaId}
        itemEmEdicao={itemEmEdicao}
        onClose={() => {
          setModalItemAberto(false)
          setItemEmEdicao(null)
        }}
      />
      <DefinirFreteModal open={modalFreteAberto} vendaId={vendaId} onClose={() => setModalFreteAberto(false)} />
      <GerarCteModal open={modalCteAberto} vendaId={vendaId} onClose={() => setModalCteAberto(false)} />
    </Flex>
  )
}
