import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { Alert, App, Breadcrumb, Button, Card, Flex, Input, InputNumber, Popconfirm, Skeleton, Space, Table, Tag, Tooltip, Typography, theme } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import { listarProdutos } from '@features/produtos/api'
import {
  useCancelarInventario,
  useFinalizarInventario,
  useIniciarContagemInventario,
  useInventario,
  useLancarContagemInventario,
} from './queries'
import IncluirLoteInventarioModal from './modals/IncluirLoteInventarioModal'
import { AVISO_CONTAGEM_DETALHE, AVISO_CONTAGEM_TOTAL, textoOutrosEnderecos } from './avisoEndereco'
import { SITUACAO_INVENTARIO_LABEL, TIPO_INVENTARIO_LABEL } from './types'
import type { InventarioFisicoItemResponse } from './types'
import RegistroIndisponivel from '@shared/ui/RegistroIndisponivel'

const { Title, Text } = Typography

const COR_SITUACAO: Record<string, string> = {
  ABERTO: 'default',
  EM_CONTAGEM: 'processing',
  FINALIZADO: 'success',
  CANCELADO: 'error',
}

/**
 * `quantidadeSistema` só é exibida quando o inventário é `POR_SALDO` ou já
 * foi fechado — em `CEGA` durante a contagem, a API devolve o campo mesmo
 * assim (documentado como decisão do app cliente, ver `InventarioFisicoItemResponse.java`),
 * então esconder é responsabilidade desta tela, não do backend.
 */
export default function InventarioDetailPage() {
  const { token } = theme.useToken()
  const { id } = useParams<{ id: string }>()
  const inventarioId = Number(id)
  const navigate = useNavigate()
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'ESTOQUE_INVENTARIO_GERENCIAR')

  const podeApontar = podeGerenciar || hasAuthority(authorities, 'ESTOQUE_INVENTARIO_CONTAR')

  const { data: inventario, isLoading, error: erroRegistro } = useInventario(inventarioId)
  const iniciarContagem = useIniciarContagemInventario(inventarioId)
  const lancarContagem = useLancarContagemInventario(inventarioId)
  const finalizar = useFinalizarInventario(inventarioId)
  const cancelar = useCancelarInventario(inventarioId)

  const [contagens, setContagens] = useState<Record<number, number>>({})

  async function handleIniciarContagem() {
    try {
      await iniciarContagem.mutateAsync()
      message.success('Contagem iniciada.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao iniciar contagem.')
    }
  }

  async function handleLancarContagem(itemId: number) {
    const quantidadeContada = contagens[itemId]
    if (quantidadeContada === undefined) return
    try {
      await lancarContagem.mutateAsync({ itemId, request: { quantidadeContada } })
      message.success('Contagem lançada.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao lançar contagem.')
    }
  }

  const [incluindo, setIncluindo] = useState(false)
  const [leitura, setLeitura] = useState('')
  const [lendo, setLendo] = useState(false)

  /** Cada leitura soma à contagem a quantidade do código (1 no GTIN principal, o fator na embalagem). */
  async function handleLeitura() {
    const codigo = leitura.trim()
    if (!codigo || lendo) return
    setLendo(true)
    try {
      const { conteudo } = await listarProdutos({ gtin: codigo }, 0, 2)
      if (conteudo.length !== 1) {
        message.warning(conteudo.length ? 'Código usado por mais de um produto.' : 'Código não cadastrado.')
        return
      }
      const produto = conteudo[0]!
      const itens = inventario?.itens.filter((i) => i.produtoId === produto.id) ?? []
      if (itens.length !== 1) {
        message.warning(
          itens.length ? `${produto.nome} tem mais de um lote: lance na linha do lote.` : `${produto.nome} não está neste inventário.`,
        )
        return
      }
      const fator = produto.gtin === codigo ? 1 : (produto.codigosBarras?.find((c) => c.codigo === codigo)?.fator ?? 1)
      const item = itens[0]!
      const quantidadeContada = Number(((contagens[item.id] ?? item.quantidadeContada ?? 0) + fator).toFixed(6))
      await lancarContagem.mutateAsync({ itemId: item.id, request: { quantidadeContada } })
      setContagens((c) => ({ ...c, [item.id]: quantidadeContada }))
      message.success(`${produto.nome}: +${fator} (total ${quantidadeContada})`)
      const outros = textoOutrosEnderecos(item.outrosEnderecos)
      if (outros) message.warning(`${produto.nome}. ${outros}`)
      setLeitura('')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao registrar a leitura.')
    } finally {
      setLendo(false)
    }
  }

  async function handleFinalizar() {
    try {
      await finalizar.mutateAsync()
      message.success('Inventário finalizado — ajuste automático gerado pra cada divergência.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao finalizar inventário.')
    }
  }

  async function handleCancelar() {
    try {
      await cancelar.mutateAsync()
      message.success('Inventário cancelado.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao cancelar inventário.')
    }
  }

  if (erroRegistro && !inventario) return <RegistroIndisponivel erro={erroRegistro} voltarPara="/estoque/inventarios" />

  if (isLoading || !inventario) {
    return (
      <Card>
        <Skeleton active paragraph={{ rows: 8 }} />
      </Card>
    )
  }

  const podeContar = inventario.situacao === 'EM_CONTAGEM'
  const mostrarQuantidadeSistema = inventario.tipo === 'POR_SALDO' || inventario.situacao === 'FINALIZADO' || inventario.situacao === 'CANCELADO'

  return (
    <Flex vertical gap={16}>
      <Breadcrumb
        items={[
          { title: <a onClick={() => navigate('/estoque/inventarios')}>Inventários Físicos</a> },
          { title: `Inventário #${inventario.id}` },
        ]}
      />

      <Card>
        <Flex justify="space-between" align="center" wrap="wrap" gap={16}>
          <Space size="large">
            <Title level={4} style={{ margin: 0 }}>
              Inventário #{inventario.id} — {inventario.depositoNome}
            </Title>
            <Tag color={COR_SITUACAO[inventario.situacao]}>{SITUACAO_INVENTARIO_LABEL[inventario.situacao]}</Tag>
            <span>{TIPO_INVENTARIO_LABEL[inventario.tipo]}</span>
          </Space>
          <Space>
            {inventario.situacao === 'ABERTO' && (
              <Tooltip title={podeGerenciar ? undefined : 'Sem permissão'}>
                <Button type="primary" disabled={!podeGerenciar} loading={iniciarContagem.isPending} onClick={handleIniciarContagem}>
                  Iniciar Contagem
                </Button>
              </Tooltip>
            )}
            {inventario.situacao === 'EM_CONTAGEM' && (
              <Tooltip title={podeGerenciar ? undefined : 'Sem permissão'}>
                <Button type="primary" disabled={!podeGerenciar} loading={finalizar.isPending} onClick={handleFinalizar}>
                  Finalizar Inventário
                </Button>
              </Tooltip>
            )}
            {(inventario.situacao === 'ABERTO' || inventario.situacao === 'EM_CONTAGEM') && podeGerenciar && (
              <Popconfirm title="Cancelar este inventário?" onConfirm={handleCancelar}>
                <Button danger loading={cancelar.isPending}>
                  Cancelar
                </Button>
              </Popconfirm>
            )}
          </Space>
        </Flex>

        <Flex gap={24} style={{ marginTop: 12, color: token.colorTextTertiary }}>
          <span>Abertura: {dayjs(inventario.dataAbertura).format('DD/MM/YYYY HH:mm')}</span>
          {inventario.dataFechamento && <span>Fechamento: {dayjs(inventario.dataFechamento).format('DD/MM/YYYY HH:mm')}</span>}
        </Flex>
      </Card>

      {inventario.porEndereco && (inventario.situacao === 'ABERTO' || podeContar) && (
        <Alert type="warning" showIcon title={AVISO_CONTAGEM_TOTAL} description={AVISO_CONTAGEM_DETALHE} />
      )}

      <Card>
        {podeContar && podeApontar && (
          <Button style={{ float: 'right', marginBottom: 16 }} onClick={() => setIncluindo(true)}>
            Incluir lote
          </Button>
        )}
        {podeContar && podeApontar && (
          <Input
            aria-label="Ler código de barras"
            placeholder="Leia o código de barras para somar à contagem"
            style={{ maxWidth: 360, marginBottom: 16 }}
            value={leitura}
            onChange={(e) => setLeitura(e.target.value)}
            onPressEnter={handleLeitura}
          />
        )}
        <Table<InventarioFisicoItemResponse>
          rowKey="id"
          dataSource={inventario.itens}
          pagination={false}
          columns={[
            {
              title: 'Produto',
              key: 'produto',
              render: (_, item) => (
                <>
                  <ProdutoResumoCell produtoId={item.produtoId} />
                  {textoOutrosEnderecos(item.outrosEnderecos) && (
                    <div>
                      <Text type="warning">{textoOutrosEnderecos(item.outrosEnderecos)}</Text>
                    </div>
                  )}
                </>
              ),
            },
            {
              title: 'Lote',
              key: 'lote',
              render: (_, item) =>
                item.loteId
                  ? `${item.loteCodigo}${item.loteValidade ? ` (val. ${dayjs(item.loteValidade).format('DD/MM/YYYY')})` : ''}`
                  : inventario.itens.some((i) => i.produtoId === item.produtoId && i.loteId)
                    ? 'Sem lote'
                    : '—',
            },
            ...(mostrarQuantidadeSistema
              ? [{ title: 'Qtd. sistema', dataIndex: 'quantidadeSistema', align: 'right' as const }]
              : []),
            {
              title: 'Qtd. contada',
              key: 'quantidadeContada',
              align: 'right' as const,
              render: (_, item) =>
                podeContar && podeApontar ? (
                  <InputNumber
                    size="small"
                    min={0}
                    value={contagens[item.id] ?? item.quantidadeContada}
                    onChange={(v) => setContagens((c) => ({ ...c, [item.id]: v ?? 0 }))}
                  />
                ) : (
                  (item.quantidadeContada ?? '—')
                ),
            },
            ...(podeContar && podeApontar
              ? [
                  {
                    title: 'Ações',
                    key: 'acoes',
                    render: (_: unknown, item: InventarioFisicoItemResponse) => (
                      <Button size="small" disabled={contagens[item.id] === undefined} onClick={() => handleLancarContagem(item.id)}>
                        Salvar contagem
                      </Button>
                    ),
                  },
                ]
              : []),
            {
              title: 'Divergência',
              dataIndex: 'quantidadeDivergencia',
              align: 'right',
              render: (v?: number) =>
                v === undefined || v === null ? '—' : <Tag color={v === 0 ? 'success' : 'error'}>{v > 0 ? `+${v}` : v}</Tag>,
            },
          ]}
        />
      </Card>
      <IncluirLoteInventarioModal
        inventarioId={inventario.id}
        produtoIds={[...new Set(inventario.itens.map((i) => i.produtoId))]}
        open={incluindo}
        onClose={() => setIncluindo(false)}
      />
    </Flex>
  )
}
