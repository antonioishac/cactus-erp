import { useRef, useState } from 'react'
import { App, Alert, Button, Card, Empty, Flex, Input, InputNumber, Select, Spin, Typography } from 'antd'
import { CameraOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { useDepositosAtivos, useInventario, useInventarios, useLancarContagemInventario } from '@features/estoque/queries'
import type { InventarioFisicoItemResponse } from '@features/estoque/types'
import { listarProdutos } from '@features/produtos/api'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import { buscarPorCodigo } from './consultaCodigo'
import { destinoDaLeitura, somarQuantidade } from './contagem'
import LeitorCamera, { temLeitorCamera } from './LeitorCamera'

const { Text } = Typography

/** Contagem de inventário no coletor: leitor (teclado), câmera ou quantidade digitada. Nunca mostra o saldo do sistema. */
function Contagem({ inventarioId }: { inventarioId: number }) {
  const { message } = App.useApp()
  const { data: inventario, isLoading } = useInventario(inventarioId)
  const lancar = useLancarContagemInventario(inventarioId)
  const [contadas, setContadas] = useState<Record<number, number>>({})
  const [codigo, setCodigo] = useState('')
  const [camera, setCamera] = useState(false)
  const [visiveis, setVisiveis] = useState<number[]>([])
  const ocupado = useRef(false)

  const contada = (item: InventarioFisicoItemResponse) => contadas[item.id] ?? item.quantidadeContada

  async function gravar(item: InventarioFisicoItemResponse, quantidadeContada: number) {
    await lancar.mutateAsync({ itemId: item.id, request: { quantidadeContada } })
    setContadas((c) => ({ ...c, [item.id]: quantidadeContada }))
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
      const achado = await buscarPorCodigo(lido, async (f) => (await listarProdutos(f, 0, 1)).conteudo)
      if (!achado) {
        message.warning('Código não cadastrado.')
        return
      }
      const destino = destinoDaLeitura(inventario.itens, achado)
      if (destino.tipo === 'fora') message.warning(`${achado.produto.nome} não está neste inventário.`)
      else if (destino.tipo === 'escolher') {
        setVisiveis((v) => [...destino.itens.map((i) => i.id), ...v.filter((id) => !destino.itens.some((i) => i.id === id))])
        message.info(`${achado.produto.nome} tem mais de um lote: digite a quantidade na linha do lote.`)
      } else {
        const total = somarQuantidade(contada(destino.item), destino.fator)
        await gravar(destino.item, total)
        message.success(`${achado.produto.nome}: +${destino.fator} (total ${total})`)
      }
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao registrar a leitura.')
    } finally {
      ocupado.current = false
    }
  }

  async function digitar(item: InventarioFisicoItemResponse, texto: string) {
    const valor = Number(texto.replace(',', '.'))
    if (!texto.trim() || !Number.isFinite(valor) || valor < 0 || valor === contada(item)) return
    try {
      await gravar(item, valor)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao lançar a contagem.')
    }
  }

  if (isLoading || !inventario) return <Spin />

  const pendentes = inventario.itens.filter((i) => contada(i) == null)
  // lidos agora primeiro; depois os que faltam, limitados para não travar o aparelho
  const porId = new Map(inventario.itens.map((i) => [i.id, i]))
  const lista = [
    ...visiveis.flatMap((id) => porId.get(id) ?? []),
    ...pendentes.filter((i) => !visiveis.includes(i.id)).slice(0, 20),
  ]

  return (
    <Flex vertical gap={12}>
      <Flex gap={8}>
        <Input.Search
          size="large"
          autoFocus
          placeholder="Leia o código de barras"
          enterButton="Somar"
          loading={lancar.isPending}
          value={codigo}
          onChange={(e) => setCodigo(e.target.value)}
          onSearch={ler}
        />
        {temLeitorCamera() && (
          <Button size="large" icon={<CameraOutlined />} aria-label="Ler com a câmera" onClick={() => setCamera((c) => !c)} />
        )}
      </Flex>
      {camera && <LeitorCamera aoLer={ler} />}
      <Text type="secondary">
        {inventario.itens.length - pendentes.length} de {inventario.itens.length} contados. A finalização é feita no ERP.
      </Text>
      {lista.map((item) => (
        <Card size="small" key={item.id}>
          <Flex justify="space-between" align="center" gap={8}>
            <div>
              <ProdutoResumoCell produtoId={item.produtoId} />
              {item.loteId && (
                <div>
                  <Text type="secondary">Lote {item.loteId}</Text>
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
  const inventarioId = abertos.find((i) => i.id === escolhido)?.id ?? (abertos.length === 1 ? abertos[0]!.id : undefined)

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
      {(depositos.isError || inventarios.isError) && <Alert type="error" showIcon title="Não foi possível consultar. Tente de novo." />}
      {inventarios.isSuccess && abertos.length === 0 && <Empty description="Nenhum inventário em contagem neste depósito." />}
      {inventarioId && <Contagem key={inventarioId} inventarioId={inventarioId} />}
    </Flex>
  )
}

export default function ContagemTab() {
  const { empresaAtivaId } = useAuth()
  return empresaAtivaId ? <Selecao key={empresaAtivaId} empresaId={empresaAtivaId} /> : null
}
