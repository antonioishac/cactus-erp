import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Flex, InputNumber, Modal, Popconfirm, Select, Table, Tabs, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { useBuscaColaboradoresParaSelecao, useCriarRequisicao } from '@features/compras/queries'
import { Link } from 'react-router-dom'
import { NomeEmpresa } from './SaldoFiliais'
import { useBuscaProdutosParaSelecao, useDepositosAtivos } from './queries'
import {
  descontarPendentes,
  excluirPonto,
  listarPendentes,
  listarPontos,
  listarReposicao,
  listarTransferencias,
  salvarPonto,
  type PontoReposicao,
  type ReposicaoDeposito,
} from './pontosReposicao'

const { Title, Text } = Typography

const numero = (v: number | null) => (v == null ? '—' : v.toLocaleString('pt-BR'))
const chave = (r: ReposicaoDeposito) => `${r.produtoId}-${r.depositoId}`
const erro = (e: unknown) =>
  (e as { response?: { data?: { detail?: string } } }).response?.data?.detail ?? 'Não foi possível concluir.'

interface Edicao {
  produtoId?: number
  produtoNome?: string
  depositoId?: number
  estoqueMinimo?: number | null
  pontoPedido?: number | null
  estoqueMaximo?: number | null
}

export default function PontosReposicaoPage() {
  const { empresaAtivaId } = useAuth()
  const empresaId = empresaAtivaId ?? undefined
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const depositos = useDepositosAtivos(empresaId)
  const [depositoId, setDepositoId] = useState<number>()
  const [pagina, setPagina] = useState(1)
  const [marcados, setMarcados] = useState<string[]>([])
  const [quantidades, setQuantidades] = useState<Record<string, number>>({})
  const [gerando, setGerando] = useState(false)
  const [solicitante, setSolicitante] = useState<number>()
  const [termoColaborador, setTermoColaborador] = useState<string>()
  const [termoProduto, setTermoProduto] = useState<string>()
  const [edicao, setEdicao] = useState<Edicao>()

  const reposicao = useQuery({
    queryKey: ['pontos-reposicao-lista', empresaId, depositoId],
    queryFn: () => listarReposicao(empresaId!, depositoId),
    enabled: empresaId !== undefined,
  })
  // Sem o serviço de compras a lista continua valendo, só não desconta o que já foi pedido.
  const pendentes = useQuery({
    queryKey: ['compras-pendentes', empresaId],
    queryFn: () => listarPendentes(empresaId!),
    enabled: empresaId !== undefined,
    retry: false,
  })
  const transferencias = useQuery({
    queryKey: ['pontos-reposicao-lista', 'filiais', empresaId, depositoId],
    queryFn: () => listarTransferencias(empresaId!, depositoId),
    enabled: empresaId !== undefined,
    retry: false,
  })
  const pontos = useQuery({
    queryKey: ['pontos-reposicao', empresaId, depositoId, pagina],
    queryFn: () => listarPontos(empresaId!, depositoId, pagina - 1),
    enabled: empresaId !== undefined,
  })
  const colaboradores = useBuscaColaboradoresParaSelecao(termoColaborador)
  const produtos = useBuscaProdutosParaSelecao(termoProduto)
  const criar = useCriarRequisicao()

  const linhas = descontarPendentes(reposicao.data ?? [], pendentes.data ?? [])
  const origens = (r: ReposicaoDeposito) =>
    (transferencias.data ?? []).filter((t) => t.produtoId === r.produtoId && t.depositoId === r.depositoId)
  // o que outra filial cobre não entra na compra; dá para digitar outro valor
  const quantidade = (r: ReposicaoDeposito) =>
    quantidades[chave(r)] ?? Math.max(0, r.quantidadeSugerida - origens(r).reduce((s, t) => s + t.quantidade, 0))
  const selecionadas = linhas.filter((r) => marcados.includes(chave(r)) && quantidade(r) > 0)

  const atualizar = () => {
    queryClient.invalidateQueries({ queryKey: ['pontos-reposicao'] })
    queryClient.invalidateQueries({ queryKey: ['pontos-reposicao-lista'] })
  }
  const salvar = useMutation({
    mutationFn: (e: Edicao) => salvarPonto(e.produtoId!, e.depositoId!, e),
    onSuccess: () => {
      atualizar()
      setEdicao(undefined)
      message.success('Parâmetros salvos.')
    },
    onError: (e) => message.error(erro(e)),
  })
  const excluir = useMutation({
    mutationFn: (p: PontoReposicao) => excluirPonto(p.produtoId, p.depositoId),
    onSuccess: atualizar,
    onError: (e) => message.error(erro(e)),
  })

  const gerarRequisicao = async () => {
    const porProduto = new Map<number, number>()
    selecionadas.forEach((r) => porProduto.set(r.produtoId, (porProduto.get(r.produtoId) ?? 0) + quantidade(r)))
    try {
      await criar.mutateAsync({
        empresaId,
        colaboradorId: solicitante!,
        tipo: 'INTERNA',
        observacao: 'Reposição por ponto de pedido',
        itens: [...porProduto].map(([produtoId, q]) => ({ produtoId, quantidade: q })),
      })
      message.success('Requisição de compra criada.')
      setGerando(false)
      setMarcados([])
    } catch (e) {
      message.error(erro(e))
    }
  }

  const campo = (rotulo: string, nome: 'estoqueMinimo' | 'pontoPedido' | 'estoqueMaximo') => (
    <Flex vertical gap={4}>
      <Text type="secondary">{rotulo}</Text>
      <InputNumber
        min={0}
        value={edicao?.[nome]}
        onChange={(v) => setEdicao((e) => ({ ...e, [nome]: v }))}
        style={{ width: '100%' }}
      />
    </Flex>
  )

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Mínimos e ponto de pedido
      </Title>
      {(reposicao.error || pontos.error) && <Alert type="error" showIcon title="Não foi possível carregar os dados." />}
      <Card>
        <Select
          allowClear
          placeholder="Todos os depósitos"
          style={{ width: 280 }}
          value={depositoId}
          onChange={(v) => {
            setDepositoId(v)
            setPagina(1)
            setMarcados([])
          }}
          options={depositos.data?.map((d) => ({ value: d.id, label: d.nome }))}
        />
        <Tabs
          items={[
            {
              key: 'repor',
              label: `Repor (${linhas.length})`,
              children: (
                <Flex vertical gap={12}>
                  <Flex gap={12} align="center" wrap="wrap">
                    <Button type="primary" disabled={selecionadas.length === 0} onClick={() => setGerando(true)}>
                      Gerar requisição ({selecionadas.length})
                    </Button>
                    {pendentes.isError && (
                      <Text type="secondary">Não foi possível consultar os pedidos de compra: nada foi descontado.</Text>
                    )}
                  </Flex>
                  <Table<ReposicaoDeposito>
                    rowKey={chave}
                    loading={reposicao.isLoading}
                    dataSource={linhas}
                    scroll={{ x: true }}
                    locale={{ emptyText: 'Nada no ponto de pedido' }}
                    rowSelection={{ selectedRowKeys: marcados, onChange: (k) => setMarcados(k as string[]) }}
                    columns={[
                      { title: 'Produto', dataIndex: 'produtoNome' },
                      { title: 'Depósito', dataIndex: 'depositoNome' },
                      { title: 'Disponível', dataIndex: 'quantidadeDisponivel', align: 'right', render: numero },
                      { title: 'Mínimo', dataIndex: 'estoqueMinimo', align: 'right', render: numero },
                      { title: 'Ponto de pedido', dataIndex: 'pontoPedido', align: 'right', render: numero },
                      { title: 'Máximo', dataIndex: 'estoqueMaximo', align: 'right', render: numero },
                      { title: 'Já pedido', dataIndex: 'emPedido', align: 'right', render: (v: number) => (v ? numero(v) : '—') },
                      {
                        title: 'Transferir antes',
                        render: (_, r) =>
                          origens(r).map((t) => (
                            <div key={t.origemDepositoId}>
                              <Link to="/estoque/transferencias">
                                {numero(t.quantidade)} de <NomeEmpresa id={t.origemEmpresaId} /> ({t.origemDepositoNome})
                              </Link>
                            </div>
                          )),
                      },
                      {
                        title: 'Comprar',
                        render: (_, r) => (
                          <InputNumber
                            min={0}
                            value={quantidade(r)}
                            onChange={(v) => setQuantidades((q) => ({ ...q, [chave(r)]: v ?? 0 }))}
                          />
                        ),
                      },
                    ]}
                  />
                </Flex>
              ),
            },
            {
              key: 'parametros',
              label: 'Parâmetros por depósito',
              children: (
                <Flex vertical gap={12}>
                  <div>
                    <Button onClick={() => setEdicao({ depositoId })}>Novo</Button>
                  </div>
                  <Table<PontoReposicao>
                    rowKey="id"
                    loading={pontos.isLoading}
                    dataSource={pontos.data?.conteudo ?? []}
                    scroll={{ x: true }}
                    locale={{ emptyText: 'Vale o mínimo do cadastro de cada produto' }}
                    pagination={{ current: pagina, pageSize: 20, total: pontos.data?.totalElementos, onChange: setPagina }}
                    columns={[
                      { title: 'Produto', dataIndex: 'produtoNome' },
                      { title: 'Depósito', dataIndex: 'depositoNome' },
                      { title: 'Mínimo', dataIndex: 'estoqueMinimo', align: 'right', render: numero },
                      { title: 'Ponto de pedido', dataIndex: 'pontoPedido', align: 'right', render: numero },
                      { title: 'Máximo', dataIndex: 'estoqueMaximo', align: 'right', render: numero },
                      {
                        title: 'Ações',
                        render: (_, p) => (
                          <Flex gap={8}>
                            <Button type="link" onClick={() => setEdicao(p)}>
                              Editar
                            </Button>
                            <Popconfirm title="Remover os parâmetros?" onConfirm={() => excluir.mutate(p)}>
                              <Button type="link" danger>
                                Excluir
                              </Button>
                            </Popconfirm>
                          </Flex>
                        ),
                      },
                    ]}
                  />
                </Flex>
              ),
            },
          ]}
        />
      </Card>

      <Modal
        title="Gerar requisição de compra"
        open={gerando}
        okText="Gerar"
        okButtonProps={{ disabled: !solicitante }}
        confirmLoading={criar.isPending}
        onOk={gerarRequisicao}
        onCancel={() => setGerando(false)}
      >
        <Select
          showSearch
          filterOption={false}
          placeholder="Solicitante (digite o nome)"
          style={{ width: '100%' }}
          loading={colaboradores.isFetching}
          value={solicitante}
          onSearch={setTermoColaborador}
          onChange={setSolicitante}
          options={colaboradores.data?.map((c) => ({ value: c.id, label: c.nome }))}
        />
      </Modal>

      <Modal
        title="Parâmetros de reposição"
        open={!!edicao}
        okText="Salvar"
        okButtonProps={{ disabled: !edicao?.produtoId || !edicao?.depositoId }}
        confirmLoading={salvar.isPending}
        onOk={() => salvar.mutate(edicao!)}
        onCancel={() => setEdicao(undefined)}
      >
        <Flex vertical gap={12}>
          <Select
            showSearch
            filterOption={false}
            placeholder="Produto (digite o nome)"
            value={edicao?.produtoId}
            onSearch={setTermoProduto}
            onChange={(v) => setEdicao((e) => ({ ...e, produtoId: v, produtoNome: undefined }))}
            options={
              edicao?.produtoNome
                ? [{ value: edicao.produtoId!, label: edicao.produtoNome }]
                : produtos.data?.map((p) => ({ value: p.id, label: p.nome }))
            }
          />
          <Select
            placeholder="Depósito"
            value={edicao?.depositoId}
            onChange={(v) => setEdicao((e) => ({ ...e, depositoId: v }))}
            options={depositos.data?.map((d) => ({ value: d.id, label: d.nome }))}
          />
          {campo('Mínimo (vazio = o do produto)', 'estoqueMinimo')}
          {campo('Ponto de pedido (vazio = o mínimo)', 'pontoPedido')}
          {campo('Máximo (vazio = repõe até o ponto)', 'estoqueMaximo')}
        </Flex>
      </Modal>
    </Flex>
  )
}
