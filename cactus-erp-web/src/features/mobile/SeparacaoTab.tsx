import { useEffect, useRef, useState } from 'react'
import { App, Alert, Button, Card, Empty, Flex, Input, InputNumber, Select, Spin, Typography } from 'antd'
import { CameraOutlined } from '@ant-design/icons'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { identificarProduto, listarProdutos } from '@features/produtos/api'
import type { PageResponse } from '@shared/api/pageResponse'
import { vendasApi } from '@shared/api/httpClients'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import { buscarPorCodigo } from './consultaCodigo'
import LeitorCamera, { temLeitorCamera } from './LeitorCamera'
import { destinoNaSeparacao, separacaoCompleta, type Separacao } from './separacao'
import { codigosDoProduto, type CodigoSalvo } from './filaContagem'
import { chaveOperacao, comPendencias, descartarOperacao, enfileirarConferencia, useFilaOffline } from './filaOffline'
import { useOnline, useSincronizarContagem } from './useSincronizarContagem'

const { Text } = Typography

/** Conferência da venda no coletor: cada leitura entra na fila do aparelho e é enviada na hora, se houver rede. */
function Conferencia({ separacao }: { separacao: Separacao }) {
  const { message } = App.useApp()
  const { usuarioId, empresaAtivaId } = useAuth()
  const enviarAgora = useSincronizarContagem()
  const chaveFila = chaveOperacao({ usuarioId: String(usuarioId), tipo: 'conferencia', id: separacao.vendaId })
  const pendente = useFilaOffline((s) => s.fila[chaveFila])
  const codigos = useFilaOffline((s) => s.separacoes[`${usuarioId}:${empresaAtivaId}`]?.codigos)
  const nomeSalvo = (produtoId: number) => Object.values(codigos ?? {}).find((c) => c.produtoId === produtoId)?.nome
  const [codigo, setCodigo] = useState('')
  const [camera, setCamera] = useState(false)
  const [gravando, setGravando] = useState(false)
  const ocupado = useRef(false)

  async function executar(acao: () => Promise<unknown>) {
    if (ocupado.current) {
      message.warning('Aguarde a leitura anterior e leia de novo.')
      return
    }
    ocupado.current = true
    setGravando(true)
    try {
      await acao()
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao registrar a conferência.')
    } finally {
      ocupado.current = false
      setGravando(false)
    }
  }

  async function gravar(itens: { itemId: number; quantidade: number }[], concluir: boolean) {
    enfileirarConferencia(String(usuarioId), empresaAtivaId!, separacao.vendaId, itens, concluir)
    void enviarAgora()
  }

  async function ler(lido: string) {
    setCodigo('')
    setCamera(false)
    if (!lido.trim()) return
    await executar(async () => {
      const local = codigos?.[lido.trim()]
      const achado = local
        ? { produto: { id: local.produtoId, nome: local.nome }, fator: local.fator }
        : navigator.onLine
          ? await buscarPorCodigo(lido, async (f) => (await listarProdutos(f, 0, 1)).conteudo)
          : null
      if (!achado) {
        message.warning(navigator.onLine ? 'Código não cadastrado.' : 'Sem rede: código não é desta lista.')
        return
      }
      const destino = destinoNaSeparacao(separacao.itens, achado)
      if (destino.tipo === 'fora') message.error(`${achado.produto.nome} não é desta venda.`)
      else if (destino.tipo === 'excede') message.error(`${achado.produto.nome}: quantidade acima da pedida.`)
      else {
        await gravar([{ itemId: destino.itemId, quantidade: destino.quantidade }], false)
        message.success(`${achado.produto.nome}: ${destino.quantidade}`)
      }
    })
  }

  return (
    <Flex vertical gap={12}>
      <Flex gap={8}>
        <Input.Search
          size="large"
          autoFocus
          placeholder="Leia o código de barras"
          enterButton="Somar"
          loading={gravando}
          value={codigo}
          onChange={(e) => setCodigo(e.target.value)}
          onSearch={ler}
        />
        {temLeitorCamera() && (
          <Button size="large" icon={<CameraOutlined />} aria-label="Ler com a câmera" onClick={() => setCamera((c) => !c)} />
        )}
      </Flex>
      {camera && <LeitorCamera aoLer={ler} />}
      {pendente &&
        (pendente.erro ? (
          <Alert
            type="error"
            showIcon
            title={`Recusada: ${pendente.erro}`}
            action={<Button onClick={() => descartarOperacao(chaveFila)}>Descartar</Button>}
          />
        ) : (
          <Alert type="warning" showIcon title="Conferência guardada no aparelho, aguardando envio." />
        ))}
      {separacao.itens.map((item) => (
        <Card size="small" key={item.itemId}>
          <Flex justify="space-between" align="center" gap={8}>
            {nomeSalvo(item.produtoId) ? (
              <Text>{nomeSalvo(item.produtoId)}</Text>
            ) : (
              <ProdutoResumoCell produtoId={item.produtoId} />
            )}
            <Flex align="center" gap={6} style={{ flexShrink: 0 }}>
              <InputNumber
                key={item.quantidadeConferida}
                aria-label="Quantidade conferida"
                inputMode="decimal"
                min={0}
                max={item.quantidade}
                decimalSeparator=","
                defaultValue={item.quantidadeConferida}
                onBlur={(e) => {
                  const valor = Number(e.target.value.replace(',', '.'))
                  if (e.target.value.trim() && Number.isFinite(valor) && valor !== item.quantidadeConferida) {
                    void executar(() => gravar([{ itemId: item.itemId, quantidade: valor }], false))
                  }
                }}
                onPressEnter={(e) => e.currentTarget.blur()}
                style={{ width: 80 }}
              />
              <Text type={item.quantidadeConferida === item.quantidade ? 'success' : 'secondary'}>/ {item.quantidade}</Text>
            </Flex>
          </Flex>
        </Card>
      ))}
      <Button
        type="primary"
        size="large"
        disabled={!separacaoCompleta(separacao.itens)}
        loading={gravando}
        onClick={() => executar(() => gravar([], true))}
      >
        Concluir conferência
      </Button>
    </Flex>
  )
}

function Fila({ empresaId }: { empresaId: number }) {
  const { usuarioId } = useAuth()
  const cliente = useQueryClient()
  const online = useOnline()
  useSincronizarContagem()
  const pendentes = useQuery({
    queryKey: ['separacao', empresaId],
    queryFn: async () =>
      (await vendasApi.get<PageResponse<Separacao>>('/api/v1/vendas/separacao', { params: { size: 100 } })).data.conteudo,
  })
  const [escolhida, setEscolhida] = useState<number | undefined>(undefined)
  const chaveCopia = `${usuarioId}:${empresaId}`
  const copia = useFilaOffline((s) => s.separacoes[chaveCopia])
  const fila = useFilaOffline((s) => s.fila)
  const lista = (pendentes.data ?? copia?.vendas)
    ?.map((venda) => ({
      venda,
      op: fila[chaveOperacao({ usuarioId: String(usuarioId), tipo: 'conferencia', id: venda.vendaId })],
    }))
    // concluída no aparelho sai da lista; recusada volta para corrigir
    .filter(({ op }) => !(op?.tipo === 'conferencia' && op.concluir && !op.erro))
    .map(({ venda, op }) => comPendencias(venda, op))
  const atual = lista?.find((s) => s.vendaId === escolhida)

  // Guarda as vendas e os códigos dos produtos delas no aparelho, para conferir sem rede.
  useEffect(() => {
    const vendas = pendentes.data
    if (!vendas) return
    let cancelado = false
    const guardar = (codigos: Record<string, CodigoSalvo>) =>
      useFilaOffline.setState((s) => ({
        separacoes: {
          ...s.separacoes,
          [chaveCopia]: { vendas, codigos: { ...s.separacoes[chaveCopia]?.codigos, ...codigos } },
        },
      }))
    guardar({})
    async function baixar() {
      const atuais = useFilaOffline.getState().separacoes[chaveCopia]?.codigos ?? {}
      const tem = new Set(Object.values(atuais).map((c) => c.produtoId))
      const faltam = [...new Set(vendas!.flatMap((v) => v.itens.map((i) => i.produtoId)))].filter((id) => !tem.has(id))
      for (let i = 0; i < faltam.length && !cancelado; i += 5) {
        const produtos = await Promise.allSettled(
          faltam.slice(i, i + 5).map((id) =>
            cliente.fetchQuery({ queryKey: ['produto-identificacao', id], queryFn: () => identificarProduto(id) }),
          ),
        )
        if (!cancelado)
          guardar(Object.assign({}, ...produtos.map((p) => (p.status === 'fulfilled' ? codigosDoProduto(p.value) : {}))))
      }
    }
    void baixar()
    return () => {
      cancelado = true
    }
  }, [pendentes.data, chaveCopia, cliente])

  if (pendentes.isLoading) return <Spin />

  return (
    <Flex vertical gap={12}>
      {!online && <Alert type="warning" showIcon title="Sem rede: usando a cópia do aparelho." />}
      {pendentes.isError && !lista && <Alert type="error" showIcon title="Não foi possível consultar. Tente de novo." />}
      {lista?.length === 0 ? (
        <Empty description="Nenhuma venda aguardando conferência." />
      ) : (
        <Select
          size="large"
          placeholder="Venda a separar"
          value={atual?.vendaId}
          onChange={setEscolhida}
          options={lista?.map((s) => ({ value: s.vendaId, label: `Venda #${s.vendaId} (${s.itens.length} ${s.itens.length === 1 ? 'item' : 'itens'})` }))}
        />
      )}
      {atual && <Conferencia key={atual.vendaId} separacao={atual} />}
    </Flex>
  )
}

export default function SeparacaoTab() {
  const { empresaAtivaId } = useAuth()
  return empresaAtivaId ? <Fila key={empresaAtivaId} empresaId={empresaAtivaId} /> : null
}
