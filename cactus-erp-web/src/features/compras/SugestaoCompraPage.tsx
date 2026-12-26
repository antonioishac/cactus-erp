import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Empty, Flex, InputNumber, Select, Spin, Table, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { listarSaldoFiliais } from '@features/estoque/api'
import { useSugestaoReposicao } from '@features/estoque/insights'
import { descontarPendentes, listarPendentes, listarReposicao } from '@features/estoque/pontosReposicao'
import { pecaAte, useRuptura } from '@features/estoque/ruptura'
import { comprasApi } from '@shared/api/httpClients'
import { adicionarItemPedido } from './api'
import {
  useBuscaColaboradoresParaSelecao,
  useCriarPedido,
  useCriarRequisicao,
  useFornecedorResumo,
} from './queries'
import {
  agruparPorFornecedor,
  itemDoPedido,
  montarSugestoes,
  type LinhaSugestao,
  type UltimaCompra,
} from './sugestaoCompra'

const { Title, Text } = Typography
const numero = (v: number) => v.toLocaleString('pt-BR')
const erro = (e: unknown) =>
  (e as { response?: { data?: { detail?: string } } }).response?.data?.detail ?? 'Não foi possível concluir.'

function NomeFornecedor({ id }: { id: number }) {
  const { data } = useFornecedorResumo(id)
  return <>{data?.nome ?? `Fornecedor ${id}`}</>
}

/** Só sugere: a transferência é feita na tela própria. */
function OutraFilial({ produtoId, empresaId }: { produtoId: number; empresaId: number }) {
  const { data } = useQuery({
    queryKey: ['estoque', 'saldo-filiais', produtoId],
    queryFn: () => listarSaldoFiliais(produtoId),
    retry: false,
  })
  const saldo = (data ?? [])
    .filter((s) => s.empresaId !== empresaId && s.quantidadeDisponivel > 0)
    .reduce((total, s) => total + Number(s.quantidadeDisponivel), 0)
  if (!saldo) return <>—</>
  return <Link to="/estoque/transferencias">{numero(saldo)} em outra filial: transferir</Link>
}

export default function SugestaoCompraPage() {
  const { empresaAtivaId } = useAuth()
  const empresaId = empresaAtivaId ?? undefined
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const [quantidades, setQuantidades] = useState<Record<number, number>>({})
  const [gerados, setGerados] = useState<number[]>([])
  const [ocupado, setOcupado] = useState(false)
  const [solicitante, setSolicitante] = useState<number>()
  const [termo, setTermo] = useState<string>()

  const pontos = useQuery({
    queryKey: ['pontos-reposicao-lista', empresaId, undefined],
    queryFn: () => listarReposicao(empresaId!),
    enabled: empresaId !== undefined,
  })
  const pendentes = useQuery({
    queryKey: ['compras-pendentes', empresaId],
    queryFn: () => listarPendentes(empresaId!),
    enabled: empresaId !== undefined,
    retry: false,
  })
  const compras = useQuery({
    queryKey: ['compras-ultimas', empresaId],
    queryFn: async () =>
      (await comprasApi.get<UltimaCompra[]>('/api/v1/pedidos/ultimas-compras', { params: { empresaId } })).data,
    enabled: empresaId !== undefined,
  })
  const previsao = useSugestaoReposicao(empresaId)
  const ruptura = useRuptura(empresaId)
  const colaboradores = useBuscaColaboradoresParaSelecao(termo)
  const criarPedido = useCriarPedido()
  const criarRequisicao = useCriarRequisicao()

  const carregando = pontos.isLoading || previsao.isLoading || compras.isLoading || pendentes.isLoading
  // Sem as compras não há como saber o fornecedor: melhor não mostrar tudo como "sem fornecedor".
  const falhou = pontos.isError || previsao.isError || compras.isError
  const linhas =
    carregando || falhou
      ? []
      : montarSugestoes(
          descontarPendentes(pontos.data ?? [], pendentes.data ?? []),
          previsao.data ?? [],
          compras.data ?? [],
        ).filter((l) => !gerados.includes(l.produtoId))
  const rupturas = new Map((ruptura.data ?? []).map((r) => [r.produtoId, r]))
  const quantidade = (l: LinhaSugestao) => quantidades[l.produtoId] ?? l.sugerido

  const gerar = async (itens: LinhaSugestao[], fornecedorId?: number) => {
    const validos = itens.filter((l) => quantidade(l) > 0)
    if (!validos.length) return
    setOcupado(true)
    try {
      if (fornecedorId === undefined) {
        const criada = await criarRequisicao.mutateAsync({
          empresaId: empresaId!,
          colaboradorId: solicitante!,
          tipo: 'INTERNA',
          observacao: 'Sugestão de compra',
          itens: validos.map((l) => ({ produtoId: l.produtoId, quantidade: quantidade(l) })),
        })
        message.success(`Requisição #${criada.id} criada.`)
      } else {
        const pedido = await criarPedido.mutateAsync({
          empresaId: empresaId!,
          tipo: 'NORMAL',
          fornecedorId,
          colaboradorId: solicitante!,
          origemTipo: 'AVULSO',
          observacao: 'Sugestão de compra',
        })
        // o pedido já existe: tira da lista mesmo se um item falhar, para não duplicar
        setGerados((g) => [...g, ...validos.map((l) => l.produtoId)])
        try {
          for (const l of validos) await adicionarItemPedido(pedido.id, itemDoPedido(l.compra!, quantidade(l)))
        } catch (e) {
          message.error(`Pedido #${pedido.id} ficou incompleto, revise: ${erro(e)}`, 10)
          return
        } finally {
          queryClient.invalidateQueries({ queryKey: ['pedido'] })
        }
        message.success(`Pedido #${pedido.id} criado em rascunho.`)
        return
      }
      setGerados((g) => [...g, ...validos.map((l) => l.produtoId)])
    } catch (e) {
      message.error(erro(e))
    } finally {
      setOcupado(false)
    }
  }

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Sugestão de compra
      </Title>
      {falhou && <Alert type="error" showIcon title="Não foi possível montar a sugestão." />}
      {pendentes.isError && <Alert type="warning" showIcon title="Pedidos em aberto não consultados: nada foi descontado." />}
      <Select
        showSearch
        filterOption={false}
        placeholder="Solicitante (digite o nome)"
        style={{ maxWidth: 360 }}
        loading={colaboradores.isFetching}
        value={solicitante}
        onSearch={setTermo}
        onChange={setSolicitante}
        options={colaboradores.data?.map((c) => ({ value: c.id, label: c.nome }))}
      />
      {carregando && <Spin />}
      {!carregando && !falhou && !linhas.length && <Empty description="Nada para comprar agora" />}
      {agruparPorFornecedor(linhas).map(([fornecedorId, itens]) => (
        <Card
          key={fornecedorId ?? 'sem'}
          title={fornecedorId === undefined ? 'Sem fornecedor conhecido' : <NomeFornecedor id={fornecedorId} />}
          extra={
            <Flex gap={8}>
              {fornecedorId !== undefined && (
                <Button type="primary" disabled={!solicitante || ocupado} onClick={() => gerar(itens, fornecedorId)}>
                  Gerar pedido
                </Button>
              )}
              <Button disabled={!solicitante || ocupado} onClick={() => gerar(itens)}>
                Gerar requisição
              </Button>
            </Flex>
          }
        >
          <Table<LinhaSugestao>
            rowKey="produtoId"
            size="small"
            dataSource={itens}
            scroll={{ x: true }}
            columns={[
              { title: 'Produto', dataIndex: 'produtoNome' },
              { title: 'Disponível', dataIndex: 'disponivel', align: 'right', render: numero },
              {
                title: 'Previsão',
                render: (_, l) => {
                  const r = rupturas.get(l.produtoId)
                  if (r?.diasAteRuptura == null || !r.dataRuptura) return '—'
                  const prazo = previsao.data?.find((s) => s.produtoId === l.produtoId)?.prazoHistorico ?? 7
                  return `acaba em ${r.diasAteRuptura} dias, peça até ${pecaAte(r.dataRuptura, prazo)}`
                },
              },
              {
                title: 'Quantidade',
                render: (_, l) => (
                  <Flex gap={8} align="center">
                    <InputNumber
                      min={0}
                      value={quantidade(l)}
                      onChange={(v) => setQuantidades((q) => ({ ...q, [l.produtoId]: v ?? 0 }))}
                    />
                    {l.compra && (l.compra.fatorConversaoEstoque ?? 1) !== 1 && (
                      <Text type="secondary">
                        pedido: {numero(itemDoPedido(l.compra, quantidade(l)).quantidade)} emb. de{' '}
                        {numero(l.compra.fatorConversaoEstoque!)}
                      </Text>
                    )}
                  </Flex>
                ),
              },
              { title: 'Outras filiais', render: (_, l) => <OutraFilial produtoId={l.produtoId} empresaId={empresaId!} /> },
            ]}
          />
        </Card>
      ))}
    </Flex>
  )
}
