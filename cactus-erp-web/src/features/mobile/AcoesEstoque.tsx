import { useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Drawer, Flex, InputNumber, Select, Skeleton, Typography } from 'antd'
import { useBuscaColaboradoresParaSelecao, useCriarRequisicao } from '@features/compras/queries'
import { listarDepositosAtivos, listarSaldos } from '@features/estoque/api'
import { useCriarTransferencia } from '@features/estoque/queries'
import { atualizarProduto, buscarProduto } from '@features/produtos/api'
import type { ItemBaixo } from './estoqueBaixo'

const { Text } = Typography

export type Acao = 'pedir' | 'transferir' | 'minimo'

const TITULO: Record<Acao, string> = { pedir: 'Pedir', transferir: 'Transferir', minimo: 'Ajustar mínimo' }
const CHAVE_SOLICITANTE = 'cactus.mobile.solicitante'

const observacao = () => `Pelo celular (${/Android|iPhone|iPad/.exec(navigator.userAgent)?.[0] ?? 'navegador'})`
const mensagem = (e: unknown) => (e as { message?: string })?.message ?? 'Não foi possível concluir.'

function lerSolicitante(): number | undefined {
  try {
    return Number(localStorage.getItem(CHAVE_SOLICITANTE)) || undefined
  } catch {
    return undefined
  }
}

interface Props {
  item: ItemBaixo
  empresaId: number
  aoConcluir: () => void
}

function Pedir({ item, empresaId, aoConcluir }: Props) {
  const { message } = App.useApp()
  const [quantidade, setQuantidade] = useState<number | null>(item.quantidadeSugerida || 1)
  const [solicitante, setSolicitante] = useState<number | undefined>(lerSolicitante)
  const [termo, setTermo] = useState<string>()
  const { data: colaboradores, isLoading } = useBuscaColaboradoresParaSelecao(termo)
  const criar = useCriarRequisicao()

  const confirmar = async () => {
    try {
      await criar.mutateAsync({
        empresaId,
        colaboradorId: solicitante!,
        tipo: 'INTERNA',
        observacao: observacao(),
        itens: [{ produtoId: item.produtoId, quantidade: quantidade! }],
      })
      try {
        localStorage.setItem(CHAVE_SOLICITANTE, String(solicitante))
      } catch {
        // sem armazenamento: escolhe de novo na próxima
      }
      message.success('Requisição de compra criada.')
      aoConcluir()
    } catch (e) {
      message.error(mensagem(e))
    }
  }

  return (
    <Flex vertical gap={12}>
      <Text type="secondary">Quantidade</Text>
      <InputNumber size="large" min={1} value={quantidade} onChange={setQuantidade} style={{ width: '100%' }} />
      <Select
        size="large"
        showSearch
        filterOption={false}
        placeholder="Solicitante"
        loading={isLoading}
        value={solicitante}
        onSearch={setTermo}
        onChange={setSolicitante}
        options={colaboradores?.map((c) => ({ value: c.id, label: c.nome }))}
      />
      <Button type="primary" size="large" block disabled={!solicitante || !quantidade} loading={criar.isPending} onClick={confirmar}>
        Confirmar pedido
      </Button>
    </Flex>
  )
}

function Transferir({ item, empresaId, aoConcluir }: Props) {
  const { message } = App.useApp()
  const depositos = useQuery({ queryKey: ['mobile-depositos', empresaId], queryFn: () => listarDepositosAtivos(empresaId) })
  const saldos = useQuery({
    queryKey: ['mobile-saldos', item.produtoId],
    queryFn: () => listarSaldos({ produtoId: item.produtoId }, 0, 50),
    staleTime: 0,
  })
  const [origem, setOrigem] = useState<number>()
  const [destino, setDestino] = useState<number>()
  const [quantidade, setQuantidade] = useState<number | null>(null)
  const criar = useCriarTransferencia()

  if (depositos.error || saldos.error) return <Alert type="error" showIcon title="Não foi possível carregar os depósitos." />
  if (!depositos.data || !saldos.data) return <Skeleton active />
  const lista = saldos.data.conteudo
  const disponivel = (id: number) => lista.find((s) => s.depositoId === id)?.quantidadeDisponivel ?? 0
  const opcoes = depositos.data.map((d) => ({ value: d.id, label: `${d.nome} (${disponivel(d.id).toLocaleString('pt-BR')})` }))
  if (opcoes.length < 2) return <Alert type="info" showIcon title="É preciso ter dois depósitos ativos para transferir." />

  const confirmar = async () => {
    try {
      await criar.mutateAsync({
        produtoId: item.produtoId,
        depositoOrigemId: origem!,
        depositoDestinoId: destino!,
        quantidade: quantidade!,
        observacao: observacao(),
      })
      message.success('Transferência solicitada. Falta aprovar, separar, enviar e receber.')
      aoConcluir()
    } catch (e) {
      message.error(mensagem(e))
    }
  }

  return (
    <Flex vertical gap={12}>
      <Select size="large" placeholder="De onde sai" value={origem} onChange={setOrigem} options={opcoes} />
      <Select
        size="large"
        placeholder="Para onde vai"
        value={destino}
        onChange={setDestino}
        options={opcoes.filter((o) => o.value !== origem)}
      />
      <Text type="secondary">Quantidade</Text>
      <InputNumber size="large" min={1} value={quantidade} onChange={setQuantidade} style={{ width: '100%' }} />
      {origem && quantidade && quantidade > disponivel(origem) && <Text type="danger">Mais do que há disponível na origem.</Text>}
      <Button
        type="primary"
        size="large"
        block
        disabled={!origem || !destino || origem === destino || !quantidade || quantidade > disponivel(origem)}
        loading={criar.isPending}
        onClick={confirmar}
      >
        Confirmar transferência
      </Button>
    </Flex>
  )
}

function Minimo({ item, aoConcluir }: Props) {
  const { message } = App.useApp()
  const cliente = useQueryClient()
  const produto = useQuery({ queryKey: ['mobile-produto', item.produtoId], queryFn: () => buscarProduto(item.produtoId), staleTime: 0 })
  const [minimo, setMinimo] = useState<number | null>()
  const [salvando, setSalvando] = useState(false)

  if (produto.error) return <Alert type="error" showIcon title="Não foi possível abrir o produto." />
  if (!produto.data) return <Skeleton active />
  const valor = minimo === undefined ? (produto.data.estoqueMinimo ?? null) : minimo

  const confirmar = async () => {
    setSalvando(true)
    try {
      // a API só tem a gravação completa: relê na hora para não desfazer mudança de outra pessoa
      const atual = await buscarProduto(item.produtoId)
      await atualizarProduto(item.produtoId, { ...atual, estoqueMinimo: valor! })
      await cliente.invalidateQueries({ queryKey: ['mobile-produto', item.produtoId] })
      message.success('Estoque mínimo atualizado.')
      aoConcluir()
    } catch (e) {
      message.error(mensagem(e))
    } finally {
      setSalvando(false)
    }
  }

  return (
    <Flex vertical gap={12}>
      <Text type="secondary">Mínimo atual: {produto.data.estoqueMinimo?.toLocaleString('pt-BR') ?? 'não definido'}</Text>
      <InputNumber size="large" min={0} value={valor} onChange={setMinimo} style={{ width: '100%' }} />
      <Button type="primary" size="large" block disabled={valor === null} loading={salvando} onClick={confirmar}>
        Confirmar mínimo
      </Button>
    </Flex>
  )
}

const CONTEUDO = { pedir: Pedir, transferir: Transferir, minimo: Minimo }

export default function AcoesEstoque({ acao, ...props }: Omit<Props, 'item'> & { acao?: { tipo: Acao; item: ItemBaixo } }) {
  const Conteudo = acao && CONTEUDO[acao.tipo]
  return (
    <Drawer
      placement="bottom"
      size="large"
      destroyOnHidden
      open={!!acao}
      onClose={props.aoConcluir}
      title={acao && `${TITULO[acao.tipo]}: ${acao.item.produtoNome}`}
    >
      {acao && Conteudo && <Conteudo key={`${acao.tipo}-${acao.item.produtoId}`} item={acao.item} {...props} />}
    </Drawer>
  )
}
