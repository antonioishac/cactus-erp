import { useEffect, useRef, useState } from 'react'
import {
  App,
  Alert,
  Button,
  Card,
  Empty,
  Flex,
  Input,
  InputNumber,
  Select,
  Spin,
  Typography,
} from 'antd'
import { CameraOutlined } from '@ant-design/icons'
import { useQueryClient } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { useDepositosAtivos, useInventario, useInventarios } from '@features/estoque/queries'
import {
  AVISO_CONTAGEM_DETALHE,
  AVISO_CONTAGEM_TOTAL,
  textoOutrosEnderecos,
} from '@features/estoque/avisoEndereco'
import type { InventarioFisicoItemResponse } from '@features/estoque/types'
import {
  identificarPorCodigo,
  identificarProduto,
  type ProdutoIdentificacao,
} from '@features/produtos/api'
import { destinoDaLeitura, somarQuantidade } from './contagem'
import {
  codigosDoProduto,
  descartar,
  enfileirar,
  useFilaContagem,
  type CodigoSalvo,
} from './filaContagem'
import { useOnline, useSincronizarContagem } from './useSincronizarContagem'
import LeitorCamera, { temLeitorCamera } from './LeitorCamera'

const { Text } = Typography

/** Contagem de inventário no coletor: leitor (teclado), câmera ou quantidade digitada. Nunca mostra o saldo do sistema. */
function Contagem({ inventarioId }: { inventarioId: number }) {
  const { message } = App.useApp()
  const { usuarioId, empresaAtivaId } = useAuth()
  const { data } = useInventario(inventarioId)
  const chave = `${usuarioId}:${empresaAtivaId}`
  const salvo = useFilaContagem((s) => s.salvos[chave])
  const fila = useFilaContagem((s) => s.fila)
  const copia = salvo?.inventario.id === inventarioId ? salvo : undefined
  const inventario = data ?? copia?.inventario
  const online = useOnline()
  const enviarAgora = useSincronizarContagem()
  const queryClient = useQueryClient()
  const [codigo, setCodigo] = useState('')
  const [camera, setCamera] = useState(false)
  const [visiveis, setVisiveis] = useState<number[]>([])
  const ocupado = useRef(false)

  // Guarda o inventário e os códigos dos produtos dele no aparelho, para contar sem rede.
  useEffect(() => {
    if (!data) return
    let cancelado = false
    const guardar = (codigos: Record<string, CodigoSalvo>) =>
      useFilaContagem.setState((s) => {
        const anterior = s.salvos[chave]?.inventario.id === data.id ? s.salvos[chave].codigos : {}
        return {
          salvos: {
            ...s.salvos,
            [chave]: { inventario: data, codigos: { ...anterior, ...codigos } },
          },
        }
      })
    guardar({})
    async function baixar() {
      const atual = useFilaContagem.getState().salvos[chave]?.codigos ?? {}
      const tem = new Set(Object.values(atual).map((c) => c.produtoId))
      const faltam = [...new Set(data!.itens.map((i) => i.produtoId))].filter((id) => !tem.has(id))
      for (let i = 0; i < faltam.length && !cancelado; i += 5) {
        const produtos = await Promise.allSettled(
          faltam.slice(i, i + 5).map((id) =>
            queryClient.fetchQuery({
              queryKey: ['produto-identificacao', id],
              queryFn: () => identificarProduto(id),
            }),
          ),
        )
        if (!cancelado)
          guardar(
            Object.assign(
              {},
              ...produtos.map((p) => (p.status === 'fulfilled' ? codigosDoProduto(p.value) : {})),
            ),
          )
      }
    }
    void baixar()
    return () => {
      cancelado = true
    }
  }, [data, chave, queryClient])

  const contada = (item: InventarioFisicoItemResponse) =>
    fila[`${usuarioId}:${inventarioId}:${item.id}`]?.quantidade ?? item.quantidadeContada

  function gravar(item: InventarioFisicoItemResponse, quantidade: number) {
    enfileirar({
      usuarioId: String(usuarioId),
      empresaId: empresaAtivaId!,
      inventarioId,
      itemId: item.id,
      quantidade,
      contadoEm: new Date().toISOString(),
    })
    void enviarAgora()
    setVisiveis((v) => [item.id, ...v.filter((id) => id !== item.id)])
  }

  async function ler(lido: string) {
    setCodigo('')
    setCamera(false)
    if (!lido.trim() || !inventario) return
    if (ocupado.current) {
      message.warning('Aguarde a leitura anterior e leia de novo.')
      return
    }
    ocupado.current = true
    try {
      const local = copia?.codigos[lido.trim()]
      if (!local && !navigator.onLine) {
        message.warning('Sem rede: código não encontrado neste inventário.')
        return
      }
      let achado: { produto: Pick<ProdutoIdentificacao, 'id' | 'nome'>; fator: number } | null = null
      if (local) achado = { produto: { id: local.produtoId, nome: local.nome }, fator: local.fator }
      else {
        const [produto] = await identificarPorCodigo(lido.trim())
        if (produto) {
          const embalagem = produto.codigosBarras?.find((c) => c.codigo === lido.trim())
          achado = { produto, fator: embalagem?.fator ?? 1 }
        }
      }
      if (!achado) {
        message.warning('Código não cadastrado.')
        return
      }
      const destino = destinoDaLeitura(inventario.itens, achado)
      if (destino.tipo === 'fora')
        message.warning(`${achado.produto.nome} não está neste inventário.`)
      else if (destino.tipo === 'escolher') {
        setVisiveis((v) => [
          ...destino.itens.map((i) => i.id),
          ...v.filter((id) => !destino.itens.some((i) => i.id === id)),
        ])
        message.info(
          `${achado.produto.nome} tem mais de um lote: digite a quantidade na linha do lote.`,
        )
      } else {
        const total = somarQuantidade(contada(destino.item), destino.fator)
        gravar(destino.item, total)
        message.success(`${achado.produto.nome}: +${destino.fator} (total ${total})`)
        const outros = textoOutrosEnderecos(destino.item.outrosEnderecos)
        if (outros) message.warning(`${achado.produto.nome}. ${outros}`)
      }
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao registrar a leitura.')
    } finally {
      ocupado.current = false
    }
  }

  function digitar(item: InventarioFisicoItemResponse, texto: string) {
    const valor = Number(texto.replace(',', '.'))
    if (!texto.trim() || !Number.isFinite(valor) || valor < 0 || valor === contada(item)) return
    gravar(item, valor)
  }

  if (!inventario) return <Spin />

  const daqui = Object.entries(fila).filter(
    ([, p]) => p.usuarioId === String(usuarioId) && p.inventarioId === inventarioId,
  )
  const recusados = daqui.filter(([, p]) => p.erro)
  const aEnviar = daqui.length - recusados.length
  const nomes = new Map(Object.values(copia?.codigos ?? {}).map((c) => [c.produtoId, c.nome]))

  const pendentes = inventario.itens.filter((i) => contada(i) == null)
  // lidos agora primeiro; depois os que faltam, limitados para não travar o aparelho
  const porId = new Map(inventario.itens.map((i) => [i.id, i]))
  const lista = [
    ...visiveis.flatMap((id) => porId.get(id) ?? []),
    ...pendentes.filter((i) => !visiveis.includes(i.id)).slice(0, 20),
  ]

  return (
    <Flex vertical gap={12}>
      {inventario.porEndereco && (
        <Alert type="warning" showIcon title={AVISO_CONTAGEM_TOTAL} description={AVISO_CONTAGEM_DETALHE} />
      )}
      <Flex gap={8}>
        <Input.Search
          size="large"
          autoFocus
          placeholder="Leia o código de barras"
          enterButton="Somar"
          value={codigo}
          onChange={(e) => setCodigo(e.target.value)}
          onSearch={ler}
        />
        {temLeitorCamera() && (
          <Button
            size="large"
            icon={<CameraOutlined />}
            aria-label="Ler com a câmera"
            onClick={() => setCamera((c) => !c)}
          />
        )}
      </Flex>
      {camera && <LeitorCamera aoLer={ler} />}
      {(!online || aEnviar > 0) && (
        <Alert
          type="warning"
          showIcon
          title={`${online ? 'Enviando' : 'Sem rede'}: ${aEnviar} linha(s) guardada(s) neste aparelho.`}
          description="Não finalize o inventário no ERP antes do envio."
        />
      )}
      {recusados.map(([k, p]) => (
        <Alert
          key={k}
          type="error"
          showIcon
          title={`Linha ${p.itemId} (${p.quantidade}) não foi aceita: ${p.erro}`}
          action={
            <Button size="small" onClick={() => descartar(k)}>
              Descartar
            </Button>
          }
        />
      ))}
      <Text type="secondary">
        {inventario.itens.length - pendentes.length} de {inventario.itens.length} contados. A
        finalização é feita no ERP.
      </Text>
      {lista.map((item) => (
        <Card size="small" key={item.id}>
          <Flex justify="space-between" align="center" gap={8}>
            <div>
              {nomes.get(item.produtoId) ?? `#${item.produtoId}`}
              {item.loteId && (
                <div>
                  <Text type="secondary">Lote {item.loteCodigo ?? item.loteId}</Text>
                </div>
              )}
              {textoOutrosEnderecos(item.outrosEnderecos) && (
                <div>
                  <Text type="warning">{textoOutrosEnderecos(item.outrosEnderecos)}</Text>
                </div>
              )}
            </div>
            <InputNumber
              key={contada(item) ?? 'vazio'}
              aria-label="Quantidade contada"
              inputMode="decimal"
              min={0}
              decimalSeparator=","
              defaultValue={contada(item)}
              onBlur={(e) => digitar(item, e.target.value)}
              onPressEnter={(e) => e.currentTarget.blur()}
              style={{ width: 96, flexShrink: 0 }}
            />
          </Flex>
        </Card>
      ))}
    </Flex>
  )
}

function Selecao({ empresaId }: { empresaId: number }) {
  const depositos = useDepositosAtivos(empresaId)
  const [depositoId, setDepositoId] = useState<number | undefined>(undefined)
  const [escolhido, setEscolhido] = useState<number | undefined>(undefined)
  const deposito = depositoId ?? (depositos.data?.length === 1 ? depositos.data[0]!.id : undefined)
  const inventarios = useInventarios(deposito, 0, 50)
  const abertos = inventarios.data?.conteudo.filter((i) => i.situacao === 'EM_CONTAGEM') ?? []
  const inventarioId =
    abertos.find((i) => i.id === escolhido)?.id ??
    (abertos.length === 1 ? abertos[0]!.id : undefined)

  const { usuarioId } = useAuth()
  const online = useOnline()
  const salvo = useFilaContagem((s) => s.salvos[`${usuarioId}:${empresaId}`])

  // sem rede as listas não carregam: segue no último inventário aberto neste aparelho
  if (salvo && (!online || depositos.isError || inventarios.isError))
    return <Contagem key={salvo.inventario.id} inventarioId={salvo.inventario.id} />

  return (
    <Flex vertical gap={12}>
      <Select
        size="large"
        placeholder="Depósito"
        loading={depositos.isLoading}
        value={deposito}
        onChange={setDepositoId}
        options={depositos.data?.map((d) => ({ value: d.id, label: d.nome }))}
      />
      {abertos.length > 1 && (
        <Select
          size="large"
          placeholder="Inventário"
          value={inventarioId}
          onChange={setEscolhido}
          options={abertos.map((i) => ({ value: i.id, label: `Inventário #${i.id}` }))}
        />
      )}
      {(depositos.isError || inventarios.isError) && (
        <Alert type="error" showIcon title="Não foi possível consultar. Tente de novo." />
      )}
      {inventarios.isSuccess && abertos.length === 0 && (
        <Empty description="Nenhum inventário em contagem neste depósito." />
      )}
      {inventarioId && <Contagem key={inventarioId} inventarioId={inventarioId} />}
    </Flex>
  )
}

export default function ContagemTab() {
  const { empresaAtivaId } = useAuth()
  return empresaAtivaId ? <Selecao key={empresaAtivaId} empresaId={empresaAtivaId} /> : null
}
