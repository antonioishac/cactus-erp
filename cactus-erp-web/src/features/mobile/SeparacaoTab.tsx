import { useRef, useState } from 'react'
import { App, Alert, Button, Card, Empty, Flex, Input, InputNumber, Select, Spin, Typography } from 'antd'
import { CameraOutlined } from '@ant-design/icons'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { listarProdutos } from '@features/produtos/api'
import type { PageResponse } from '@shared/api/pageResponse'
import { vendasApi } from '@shared/api/httpClients'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import { buscarPorCodigo } from './consultaCodigo'
import LeitorCamera, { temLeitorCamera } from './LeitorCamera'
import { destinoNaSeparacao, separacaoCompleta, type Separacao } from './separacao'

const { Text } = Typography

/** Conferência da venda no coletor: cada leitura é gravada na hora, então dá para retomar em outro aparelho. */
function Conferencia({ separacao, aoMudar }: { separacao: Separacao; aoMudar: () => Promise<unknown> }) {
  const { message } = App.useApp()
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
    await vendasApi.put(`/api/v1/vendas/${separacao.vendaId}/conferencia`, { itens, concluir })
    await aoMudar()
  }

  async function ler(lido: string) {
    setCodigo('')
    setCamera(false)
    if (!lido.trim()) return
    await executar(async () => {
      const achado = await buscarPorCodigo(lido, async (f) => (await listarProdutos(f, 0, 1)).conteudo)
      if (!achado) {
        message.warning('Código não cadastrado.')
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
      {separacao.itens.map((item) => (
        <Card size="small" key={item.itemId}>
          <Flex justify="space-between" align="center" gap={8}>
            <ProdutoResumoCell produtoId={item.produtoId} />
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
  const cliente = useQueryClient()
  const chave = ['separacao', empresaId]
  const pendentes = useQuery({
    queryKey: chave,
    queryFn: async () =>
      (await vendasApi.get<PageResponse<Separacao>>('/api/v1/vendas/separacao', { params: { size: 100 } })).data.conteudo,
  })
  const [escolhida, setEscolhida] = useState<number | undefined>(undefined)
  const atual = pendentes.data?.find((s) => s.vendaId === escolhida)

  if (pendentes.isLoading) return <Spin />

  return (
    <Flex vertical gap={12}>
      {pendentes.isError && <Alert type="error" showIcon title="Não foi possível consultar. Tente de novo." />}
      {pendentes.data?.length === 0 ? (
        <Empty description="Nenhuma venda aguardando conferência." />
      ) : (
        <Select
          size="large"
          placeholder="Venda a separar"
          value={atual?.vendaId}
          onChange={setEscolhida}
          options={pendentes.data?.map((s) => ({ value: s.vendaId, label: `Venda #${s.vendaId} (${s.itens.length} itens)` }))}
        />
      )}
      {atual && (
        <Conferencia key={atual.vendaId} separacao={atual} aoMudar={() => cliente.invalidateQueries({ queryKey: chave })} />
      )}
    </Flex>
  )
}

export default function SeparacaoTab() {
  const { empresaAtivaId } = useAuth()
  return empresaAtivaId ? <Fila key={empresaAtivaId} empresaId={empresaAtivaId} /> : null
}
