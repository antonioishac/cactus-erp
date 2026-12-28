import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Checkbox, DatePicker, Flex, Input, Modal, Select, Space, Table, Typography } from 'antd'
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons'
import dayjs, { type Dayjs } from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import AsyncSelect from '@shared/ui/AsyncSelect'
import type { AppError } from '@shared/api/problemDetail'
import { moeda } from '@shared/format/moeda'
import {
  consultarRelatorio,
  excluirVisao,
  exportarRelatorio,
  listarModelos,
  listarVisoes,
  salvarVisao,
  type Coluna,
  type Configuracao,
  type FiltroColuna,
  type Linha,
  type Operador,
  type Pedido,
} from './centralRelatorios'
import ExportacoesRelatorio from './ExportacoesRelatorio'
import { useBuscaProdutosParaSelecao, useDepositosAtivos } from './queries'

const { Title, Text } = Typography
const TAMANHO_PAGINA = 100
const CONFIGURACAO_VAZIA: Configuracao = { colunas: [], agrupar: [], decrescente: false, filtros: [] }
const OPERADORES: { value: Operador; label: string }[] = [
  { value: 'IGUAL', label: 'igual a' },
  { value: 'CONTEM', label: 'contém' },
  { value: 'MAIOR_IGUAL', label: 'a partir de' },
  { value: 'MENOR_IGUAL', label: 'até' },
]

function formatar(coluna: Coluna, valor: string | number | null | undefined) {
  if (valor === null || valor === undefined) return ''
  if (coluna.tipo === 'MOEDA') return moeda(Number(valor))
  if (coluna.tipo === 'NUMERO') return Number(valor).toLocaleString('pt-BR', { maximumFractionDigits: 6 })
  if (coluna.tipo === 'DATA') return dayjs(String(valor)).format('DD/MM/YYYY')
  return String(valor)
}

/** Central de relatórios: escolher, filtrar, agrupar, salvar visão e exportar. */
export default function CentralRelatoriosPage() {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const { empresaAtivaId } = useAuth()

  const [codigo, setCodigo] = useState<string>()
  const [configuracao, setConfiguracao] = useState<Configuracao>(CONFIGURACAO_VAZIA)
  const [periodo, setPeriodo] = useState<[Dayjs, Dayjs]>([dayjs().startOf('month'), dayjs()])
  const [dataBase, setDataBase] = useState<Dayjs>(dayjs())
  const [produtoId, setProdutoId] = useState<number>()
  const [termoProduto, setTermoProduto] = useState<string>()
  const [emitido, setEmitido] = useState<{ modelo: string; pedido: Pedido }>()
  const [pagina, setPagina] = useState(0)
  const [visaoId, setVisaoId] = useState<number>()
  const [salvando, setSalvando] = useState(false)
  const [nome, setNome] = useState('')
  const [compartilhada, setCompartilhada] = useState(false)
  const [favorita, setFavorita] = useState(false)

  const { data: modelos } = useQuery({ queryKey: ['relatorios-estoque', 'modelos'], queryFn: listarModelos })
  const { data: visoes } = useQuery({ queryKey: ['relatorios-estoque', 'visoes', empresaAtivaId], queryFn: listarVisoes })
  const { data: depositos } = useDepositosAtivos(empresaAtivaId ?? undefined)
  const { data: produtos, isLoading: carregandoProdutos } = useBuscaProdutosParaSelecao(termoProduto)
  const resultado = useQuery({
    queryKey: ['relatorios-estoque', 'resultado', empresaAtivaId, emitido, pagina],
    queryFn: () => consultarRelatorio(emitido!.modelo, { ...emitido!.pedido, pagina, tamanho: TAMANHO_PAGINA }),
    enabled: !!emitido,
    retry: false,
  })

  const modelo = modelos?.find((m) => m.codigo === codigo)
  const visao = visoes?.find((v) => v.id === visaoId)
  const opcoesColunas = modelo?.colunas.map((c) => ({ value: c.chave, label: c.titulo })) ?? []
  const erro = (e: unknown) => message.error((e as Partial<AppError>).message ?? 'Falha na operação.')

  const mudar = (parte: Partial<Configuracao>) => setConfiguracao((c) => ({ ...c, ...parte }))
  const mudarFiltro = (indice: number, parte: Partial<FiltroColuna>) =>
    mudar({ filtros: configuracao.filtros.map((f, i) => (i === indice ? { ...f, ...parte } : f)) })

  function montarPedido(): Pedido {
    return {
      dataInicio: modelo?.usaPeriodo ? periodo[0].format('YYYY-MM-DD') : undefined,
      dataFim: modelo?.usaPeriodo
        ? periodo[1].format('YYYY-MM-DD')
        : modelo?.usaDataBase
          ? dataBase.format('YYYY-MM-DD')
          : undefined,
      depositoId: configuracao.depositoId,
      produtoId,
      consulta: {
        colunas: configuracao.colunas,
        agrupar: configuracao.agrupar,
        ordem: configuracao.ordemCampo ? [{ campo: configuracao.ordemCampo, decrescente: configuracao.decrescente }] : [],
        filtros: configuracao.filtros
          .filter((f) => f.campo && f.valor)
          .map((f) => ({ campo: f.campo!, operador: f.operador, valores: [f.valor!] })),
      },
    }
  }

  function escolherModelo(novo: string) {
    setCodigo(novo)
    setConfiguracao(CONFIGURACAO_VAZIA)
    setVisaoId(undefined)
    setEmitido(undefined)
  }

  function aplicarVisao(id?: number) {
    setVisaoId(id)
    const escolhida = visoes?.find((v) => v.id === id)
    if (!escolhida) return
    setCodigo(escolhida.modelo)
    setEmitido(undefined)
    try {
      setConfiguracao({ ...CONFIGURACAO_VAZIA, ...(JSON.parse(escolhida.configuracao) as Partial<Configuracao>) })
    } catch {
      message.error('Visão salva com formato inválido.')
    }
  }

  function abrirSalvar() {
    setNome(visao?.nome ?? '')
    setCompartilhada(visao?.compartilhada ?? false)
    setFavorita(visao?.favorita ?? false)
    setSalvando(true)
  }

  const salvar = useMutation({
    mutationFn: () =>
      salvarVisao(
        { modelo: codigo!, nome, compartilhada, favorita, configuracao: JSON.stringify(configuracao) },
        visao?.minha ? visao.id : undefined,
      ),
    onSuccess: (salva) => {
      setVisaoId(salva.id)
      setSalvando(false)
      message.success('Visão salva.')
      return queryClient.invalidateQueries({ queryKey: ['relatorios-estoque', 'visoes'] })
    },
    onError: erro,
  })
  const excluir = useMutation({
    mutationFn: (id: number) => excluirVisao(id),
    onSuccess: () => {
      setVisaoId(undefined)
      return queryClient.invalidateQueries({ queryKey: ['relatorios-estoque', 'visoes'] })
    },
    onError: erro,
  })
  const exportar = useMutation({
    mutationFn: (formato: 'PDF' | 'XLSX' | 'CSV') => exportarRelatorio(codigo!, montarPedido(), formato),
    onError: () => message.error('Falha ao gerar o arquivo do relatório.'),
  })

  function gerar() {
    setPagina(0)
    setEmitido({ modelo: codigo!, pedido: montarPedido() })
  }

  const colunas = resultado.data?.colunas ?? []
  const comRotulo = resultado.data?.linhas.some((l) => l.tipo !== 'DETALHE')

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Central de Relatórios
      </Title>

      <Card>
        <Flex vertical gap={12}>
          <Flex gap={12} wrap="wrap">
            <Select
              style={{ width: 300 }}
              placeholder="Escolha o relatório"
              value={codigo}
              onChange={escolherModelo}
              options={[...new Set(modelos?.map((m) => m.grupo))].map((grupo) => ({
                label: grupo,
                options: modelos!.filter((m) => m.grupo === grupo).map((m) => ({ value: m.codigo, label: m.titulo })),
              }))}
            />
            <Select
              allowClear
              style={{ width: 300 }}
              placeholder="Visões salvas (★ favoritas)"
              value={visaoId}
              onChange={aplicarVisao}
              options={visoes?.map((v) => ({
                value: v.id,
                label: `${v.favorita ? '★ ' : ''}${v.nome}${v.compartilhada ? ' (equipe)' : ''}`,
              }))}
            />
            <Button disabled={!codigo} onClick={abrirSalvar}>
              Salvar visão
            </Button>
            {visao?.minha && (
              <Button danger loading={excluir.isPending} onClick={() => excluir.mutate(visao.id)}>
                Excluir visão
              </Button>
            )}
          </Flex>

          {modelo && (
            <>
              <Flex gap={12} wrap="wrap">
                {modelo.usaPeriodo && (
                  <DatePicker.RangePicker
                    format="DD/MM/YYYY"
                    allowClear={false}
                    value={periodo}
                    onChange={(v) => v && setPeriodo(v as [Dayjs, Dayjs])}
                  />
                )}
                {modelo.usaDataBase && (
                  <DatePicker format="DD/MM/YYYY" allowClear={false} value={dataBase} onChange={(v) => v && setDataBase(v)} />
                )}
                <Select
                  allowClear
                  style={{ width: 220 }}
                  placeholder="Todos os depósitos"
                  value={configuracao.depositoId}
                  onChange={(depositoId?: number) => mudar({ depositoId })}
                  options={depositos?.map((d) => ({ value: d.id, label: d.nome }))}
                />
                <AsyncSelect
                  allowClear
                  style={{ width: 320 }}
                  opcoes={produtos}
                  carregando={carregandoProdutos}
                  termo={termoProduto}
                  onTermoChange={setTermoProduto}
                  toOption={(p) => ({ value: p.id, label: `${p.codigoInterno} — ${p.nome}` })}
                  onChange={(id: number | undefined) => setProdutoId(id)}
                />
              </Flex>
              <Flex gap={12} wrap="wrap">
                <Select
                  mode="multiple"
                  maxCount={3}
                  allowClear
                  style={{ minWidth: 260 }}
                  placeholder="Agrupar por (até 3)"
                  value={configuracao.agrupar}
                  onChange={(agrupar: string[]) => mudar({ agrupar })}
                  options={opcoesColunas}
                />
                <Select
                  mode="multiple"
                  allowClear
                  style={{ minWidth: 320 }}
                  placeholder="Colunas (todas)"
                  value={configuracao.colunas}
                  onChange={(escolhidas: string[]) => mudar({ colunas: escolhidas })}
                  options={opcoesColunas}
                />
                <Select
                  allowClear
                  style={{ width: 200 }}
                  placeholder="Ordenar por"
                  value={configuracao.ordemCampo}
                  onChange={(ordemCampo?: string) => mudar({ ordemCampo })}
                  options={opcoesColunas}
                />
                <Checkbox checked={configuracao.decrescente} onChange={(e) => mudar({ decrescente: e.target.checked })}>
                  Decrescente
                </Checkbox>
              </Flex>
              {configuracao.filtros.map((f, i) => (
                <Space key={i} wrap>
                  <Select
                    style={{ width: 200 }}
                    placeholder="Campo"
                    value={f.campo}
                    onChange={(campo: string) => mudarFiltro(i, { campo })}
                    options={opcoesColunas}
                  />
                  <Select
                    style={{ width: 140 }}
                    value={f.operador}
                    onChange={(operador: Operador) => mudarFiltro(i, { operador })}
                    options={OPERADORES}
                  />
                  <Input
                    style={{ width: 220 }}
                    placeholder="Valor (data: AAAA-MM-DD)"
                    value={f.valor}
                    onChange={(e) => mudarFiltro(i, { valor: e.target.value })}
                  />
                  <Button
                    aria-label="Remover filtro"
                    icon={<DeleteOutlined />}
                    onClick={() => mudar({ filtros: configuracao.filtros.filter((_, j) => j !== i) })}
                  />
                </Space>
              ))}
              <Flex gap={12} wrap="wrap">
                <Button icon={<PlusOutlined />} onClick={() => mudar({ filtros: [...configuracao.filtros, { operador: 'IGUAL' }] })}>
                  Filtro
                </Button>
                <Button type="primary" loading={resultado.isFetching} onClick={gerar}>
                  Gerar
                </Button>
                {(['PDF', 'XLSX', 'CSV'] as const).map((formato) => (
                  <Button
                    key={formato}
                    loading={exportar.isPending && exportar.variables === formato}
                    disabled={exportar.isPending}
                    onClick={() => exportar.mutate(formato)}
                  >
                    {formato}
                  </Button>
                ))}
              </Flex>
            </>
          )}
        </Flex>
      </Card>

      <ExportacoesRelatorio
        empresaId={empresaAtivaId}
        modelo={codigo}
        montarPedido={montarPedido}
        titulos={Object.fromEntries((modelos ?? []).map((m) => [m.codigo, m.titulo]))}
      />

      {emitido && (
        <Card>
          {resultado.error ? (
            <Text type="danger">{(resultado.error as Partial<AppError>).message ?? 'Falha ao gerar o relatório.'}</Text>
          ) : (
            <>
              <Text type="secondary">{resultado.data?.totalRegistros ?? 0} registro(s)</Text>
              <Table<Linha & { id: number }>
                size="small"
                rowKey="id"
                loading={resultado.isFetching}
                scroll={{ x: 'max-content' }}
                dataSource={resultado.data?.linhas.map((l, id) => ({ ...l, id }))}
                columns={[
                  ...(comRotulo
                    ? [{ key: '_rotulo', title: '', render: (_: unknown, l: Linha) => <Text strong>{l.rotulo}</Text> }]
                    : []),
                  ...colunas.map((c) => ({
                    key: c.chave,
                    title: c.titulo,
                    align: c.tipo === 'MOEDA' || c.tipo === 'NUMERO' ? ('right' as const) : ('left' as const),
                    render: (_: unknown, l: Linha) =>
                      l.tipo === 'DETALHE' ? (
                        formatar(c, l.valores[c.chave])
                      ) : (
                        <Text strong>{formatar(c, l.valores[c.chave])}</Text>
                      ),
                  })),
                ]}
                pagination={{
                  current: pagina + 1,
                  pageSize: TAMANHO_PAGINA,
                  total: resultado.data?.totalLinhas,
                  showSizeChanger: false,
                  onChange: (p) => setPagina(p - 1),
                }}
              />
            </>
          )}
        </Card>
      )}

      <Modal
        title={visao?.minha ? 'Atualizar visão' : 'Salvar visão'}
        open={salvando}
        onCancel={() => setSalvando(false)}
        onOk={() => salvar.mutate()}
        okButtonProps={{ disabled: !nome.trim(), loading: salvar.isPending }}
        okText="Salvar"
      >
        <Flex vertical gap={12}>
          <Input maxLength={80} placeholder="Nome da visão" value={nome} onChange={(e) => setNome(e.target.value)} />
          <Checkbox checked={compartilhada} onChange={(e) => setCompartilhada(e.target.checked)}>
            Compartilhar com a equipe
          </Checkbox>
          <Checkbox checked={favorita} onChange={(e) => setFavorita(e.target.checked)}>
            Favorita
          </Checkbox>
        </Flex>
      </Modal>
    </Flex>
  )
}
