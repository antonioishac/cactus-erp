import { useState } from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { Alert, Button, Card, Flex, Input, Select, Spin, Typography } from 'antd'
import { CameraOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useBuscaProdutosParaSelecao, useSaldos } from '@features/estoque/queries'
import { buscarProduto, listarProdutos } from '@features/produtos/api'
import { buscarPorCodigo } from './consultaCodigo'
import LeitorCamera, { temLeitorCamera } from './LeitorCamera'
import Linha from './Linha'

const { Text } = Typography

const numero = (v: number) => v.toLocaleString('pt-BR', { maximumFractionDigits: 3 })
const moeda = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })

/** Consulta rápida por código de barras ou nome: preço e saldo em cada depósito. */
export default function EstoqueTab() {
  const { authorities } = useAuth()
  const podeVerProduto = hasAuthority(authorities, 'CADASTRO_PRODUTO_CONSULTAR')
  const [termo, setTermo] = useState<string | undefined>(undefined)
  const [produtoId, setProdutoId] = useState<number | undefined>(undefined)
  const [codigo, setCodigo] = useState('')
  const [fator, setFator] = useState(1)
  const [camera, setCamera] = useState(false)
  const { data: produtos, isLoading } = useBuscaProdutosParaSelecao(termo)
  const produto = useQuery({
    queryKey: ['mobile-produto', produtoId],
    queryFn: () => buscarProduto(produtoId!),
    enabled: !!produtoId && podeVerProduto,
  })
  const saldos = useSaldos({ produtoId }, 0, 50)
  const lista = produtoId ? (saldos.data?.conteudo ?? []) : []
  const leitura = useMutation({
    mutationFn: (lido: string) => buscarPorCodigo(lido, async (f) => (await listarProdutos(f, 0, 1)).conteudo),
    onSuccess: (achado) => {
      setProdutoId(achado?.produto.id)
      setFator(achado?.fator ?? 1)
    },
  })

  function ler(lido: string) {
    setCodigo(lido)
    setCamera(false)
    leitura.mutate(lido)
  }

  function escolherPorNome(id: number | undefined) {
    setProdutoId(id)
    setFator(1)
    setCodigo('')
    leitura.reset()
  }

  return (
    <Flex vertical gap={12}>
      {podeVerProduto && (
        <>
          <Flex gap={8}>
            <Input.Search
              size="large"
              inputMode="numeric"
              placeholder="Código de barras"
              enterButton="Buscar"
              loading={leitura.isPending}
              value={codigo}
              onChange={(e) => setCodigo(e.target.value)}
              onSearch={(v) => v.trim() && ler(v.trim())}
            />
            {temLeitorCamera() && (
              <Button size="large" icon={<CameraOutlined />} aria-label="Ler com a câmera" onClick={() => setCamera((c) => !c)} />
            )}
          </Flex>
          {camera && <LeitorCamera aoLer={ler} />}
          {leitura.isSuccess && !leitura.data && <Alert type="info" showIcon title="Nenhum produto com esse código." />}
          {leitura.isError && <Alert type="error" showIcon title="Não foi possível consultar. Tente de novo." />}
        </>
      )}
      <Select
        size="large"
        allowClear
        showSearch
        filterOption={false}
        placeholder="Ou digite o nome do produto"
        notFoundContent={!termo || termo.length < 2 ? 'Digite ao menos 2 letras' : isLoading ? 'Buscando…' : 'Nenhum produto encontrado'}
        loading={isLoading && !!termo}
        value={produtoId}
        onSearch={setTermo}
        onChange={escolherPorNome}
        labelRender={(o) => o.label ?? produto.data?.nome}
        options={produtos?.map((p) => ({ value: p.id, label: p.nome }))}
      />
      {produtoId && (
        <>
          <Card>
            {produto.data && (
              <div style={{ marginBottom: 8 }}>
                <Text strong>{produto.data.nome}</Text>
                <div>
                  <Text type="secondary">Preço de venda </Text>
                  <Text strong>{produto.data.valorVenda == null ? '—' : moeda(produto.data.valorVenda)}</Text>
                </div>
                {fator !== 1 && <Text type="secondary">Código de embalagem com {numero(fator)} unidades</Text>}
              </div>
            )}
            <Text type="secondary">Disponível somando os depósitos</Text>
            <div>
              <Text strong style={{ fontSize: 24 }}>
                {numero(lista.reduce((s, x) => s + x.quantidadeDisponivel, 0))}
              </Text>
            </div>
          </Card>
          <Card size="small">
            {saldos.isLoading && <Spin />}
            {!saldos.isLoading && lista.length === 0 && <Text type="secondary">Sem saldo lançado</Text>}
            {lista.map((s) => (
              <Linha
                key={s.id}
                titulo={s.depositoNome}
                detalhe={s.quantidadeReservada > 0 ? `${numero(s.quantidadeReservada)} reservado(s)` : undefined}
                valor={numero(s.quantidadeDisponivel)}
              />
            ))}
          </Card>
        </>
      )}
    </Flex>
  )
}
