import { useState } from 'react'
import { Alert, Card, Flex, InputNumber, Table, Tabs, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { textoPedido, useRuptura } from './ruptura'
import {
  useEstoqueParado,
  usePerdasSuspeitas,
  type PerdaSuspeita,
  useSugestaoReposicao,
  useVencimentos,
  type EstoqueParado,
  type Sugestao,
  type SugestaoReposicao,
  type VencimentoLote,
} from './insights'

const { Title, Text } = Typography

const reais = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const numero = (v: number) => v.toLocaleString('pt-BR')

const SUGESTOES: Record<Sugestao, { texto: string; cor: string }> = {
  ACOMPANHAR: { texto: 'Acompanhar', cor: 'default' },
  PROMOCAO: { texto: 'Fazer promoção', cor: 'warning' },
  TRANSFERENCIA: { texto: 'Transferir', cor: 'processing' },
  DEVOLUCAO: { texto: 'Devolver ao fornecedor', cor: 'error' },
}

const colunaSugestao = {
  title: 'Sugestão',
  key: 'sugestao',
  render: (_: unknown, l: { sugestao: Sugestao; motivo: string }) => (
    <Flex vertical align="start">
      <Tag color={SUGESTOES[l.sugestao].cor}>{SUGESTOES[l.sugestao].texto}</Tag>
      <Text type="secondary">{l.motivo}</Text>
    </Flex>
  ),
}

const total = (valores: (number | null)[]) => valores.reduce<number>((s, v) => s + (v ?? 0), 0)

const DIMENSOES: Record<PerdaSuspeita['dimensao'], string> = { PRODUTO: 'Produto', TURNO: 'Turno', DEPOSITO: 'Depósito' }

function Dias({ rotulo, valor, minimo, onChange }: { rotulo: string; valor: number; minimo: number; onChange: (v: number) => void }) {
  return (
    <Flex gap={8} align="center">
      <span>{rotulo}</span>
      <InputNumber min={minimo} max={180} value={valor} onChange={(v) => onChange(v ?? valor)} style={{ width: 80 }} />
      <span>dias</span>
    </Flex>
  )
}

export default function InsightsPage() {
  const { empresaAtivaId } = useAuth()
  const [periodoPerdas, setPeriodoPerdas] = useState(180)
  const perdas = usePerdasSuspeitas(empresaAtivaId ?? undefined, periodoPerdas)
  const veCustoPerdas = perdas.data?.some((p) => p.valor !== null) ?? false
  const [prazo, setPrazo] = useState(7)
  const [cobertura, setCobertura] = useState(30)
  const [semSaida, setSemSaida] = useState(60)
  const reposicao = useSugestaoReposicao(empresaAtivaId ?? undefined, prazo, cobertura)
  const ruptura = useRuptura(empresaAtivaId ?? undefined)
  const previsoes = new Map(ruptura.data?.map((r) => [r.produtoId, r]))
  const parados = useEstoqueParado(empresaAtivaId ?? undefined, semSaida)
  const [vencendoEm, setVencendoEm] = useState(30)
  const vencimentos = useVencimentos(empresaAtivaId ?? undefined, vencendoEm)
  const lotes = vencimentos.data?.content ?? []
  // o custo vem nulo para quem não tem CUSTO_CONSULTAR: a coluna e o total somem
  const veCustoLotes = lotes.some((l) => l.valorEmRisco !== null)
  const veCustoParados = parados.data?.some((p) => p.valorImobilizado !== null) ?? false

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Reposição, validade, perdas e estoque parado
      </Title>
      {(reposicao.error || parados.error || vencimentos.error || perdas.error) && <Alert type="error" showIcon title="Não foi possível calcular os indicadores." />}
      <Card>
        <Tabs
          items={[
            {
              key: 'reposicao',
              label: `Comprar (${reposicao.data?.length ?? 0})`,
              children: (
                <Flex vertical gap={12}>
                  <Flex gap={16} wrap="wrap">
                    <Dias rotulo="Sem histórico, o fornecedor entrega em" valor={prazo} minimo={0} onChange={setPrazo} />
                    <Dias rotulo="Comprar para" valor={cobertura} minimo={1} onChange={setCobertura} />
                  </Flex>
                  <Text type="secondary">
                    Média das saídas dos últimos 60 dias, somando os depósitos, menos o que já está em pedido de compra. O prazo de
                    entrega é a média do último ano de cada produto (em cinza, o informado acima). A previsão usa 90 dias, por dia da semana, e soma o pedido em aberto na data prevista; não
                    considera sazonalidade do ano.
                    {reposicao.semPedidos && ' Não foi possível consultar os pedidos de compra: nada foi descontado.'}
                  </Text>
                  <Table<SugestaoReposicao>
                    rowKey="produtoId"
                    loading={reposicao.isLoading}
                    dataSource={reposicao.data ?? []}
                    scroll={{ x: true }}
                    locale={{ emptyText: 'Nada para repor agora' }}
                    columns={[
                      { title: 'Produto', dataIndex: 'produtoNome' },
                      {
                        title: 'Situação',
                        dataIndex: 'urgencia',
                        render: (u: SugestaoReposicao['urgencia']) =>
                          u === 'REPOR_AGORA' ? <Tag color="error">Repor agora</Tag> : <Tag color="warning">Atenção</Tag>,
                      },
                      { title: 'Disponível', dataIndex: 'quantidadeDisponivel', align: 'right', render: numero },
                      { title: 'Saída por dia', dataIndex: 'consumoDiario', align: 'right', render: numero },
                      { title: 'Dura (dias)', dataIndex: 'diasCobertura', align: 'right', render: numero },
                      {
                        title: 'Entrega (dias)',
                        dataIndex: 'prazoHistorico',
                        align: 'right',
                        render: (v: number | undefined) =>
                          v === undefined ? <Text type="secondary">{prazo}</Text> : numero(v),
                      },
                      {
                        title: 'Já pedido',
                        dataIndex: 'emPedido',
                        align: 'right',
                        render: (v: number | undefined, s: SugestaoReposicao) =>
                          v ? `${numero(v)}${s.previsao ? ` (${dayjs(s.previsao).format('DD/MM')})` : ''}` : '—',
                      },
                      {
                        title: 'Previsão',
                        key: 'previsao',
                        render: (_: unknown, s: SugestaoReposicao) => {
                          const r = previsoes.get(s.produtoId)
                          if (!r) return '—'
                          if (r.confianca === 'INSUFICIENTE') return <Text type="secondary">Histórico insuficiente</Text>
                          if (r.diasAteRuptura === null || !r.dataRuptura) return '—'
                          return (
                            <Flex vertical>
                              <span>
                                {r.diasAteRuptura === 0 ? 'Acaba hoje' : `Acaba em ${r.diasAteRuptura} dia(s)`};{' '}
                                {textoPedido(r.dataRuptura, s.prazoHistorico ?? prazo)}
                              </span>
                              <Text type="secondary">Confiança {r.confianca === 'MEDIA' ? 'média' : r.confianca.toLowerCase()}</Text>
                            </Flex>
                          )
                        },
                      },
                      { title: 'Comprar', dataIndex: 'quantidadeSugerida', align: 'right', render: (v: number) => <Text strong>{numero(v)}</Text> },
                    ]}
                  />
                </Flex>
              ),
            },
            {
              key: 'vencimento',
              label: `Vencendo (${vencimentos.data?.totalElements ?? 0})`,
              children: (
                <Flex vertical gap={12}>
                  <Flex gap={16} wrap="wrap" align="center">
                    <Dias rotulo="Vencidos ou vencendo em até" valor={vencendoEm} minimo={0} onChange={setVencendoEm} />
                    {veCustoLotes && <Text strong>Valor em risco: {reais(total(lotes.map((l) => l.valorEmRisco)))}</Text>}
                  </Flex>
                  <Text type="secondary">As sugestões não alteram preço nem estoque.</Text>
                  <Table<VencimentoLote>
                    rowKey={(l) => `${l.loteId}-${l.depositoId}`}
                    loading={vencimentos.isLoading}
                    dataSource={lotes}
                    scroll={{ x: true }}
                    locale={{ emptyText: 'Nenhum lote vencendo no período' }}
                    columns={[
                      { title: 'Produto', dataIndex: 'produtoNome' },
                      { title: 'Lote', dataIndex: 'codigo' },
                      { title: 'Depósito', dataIndex: 'depositoNome' },
                      {
                        title: 'Validade',
                        dataIndex: 'dataValidade',
                        render: (v: string, l: VencimentoLote) =>
                          `${dayjs(v).format('DD/MM/YYYY')} (${l.diasParaVencer < 0 ? 'vencido' : `${l.diasParaVencer} dia(s)`})`,
                      },
                      { title: 'Em estoque', dataIndex: 'quantidade', align: 'right', render: numero },
                      ...(veCustoLotes
                        ? [{ title: 'Valor em risco (custo)', dataIndex: 'valorEmRisco', align: 'right' as const, render: reais }]
                        : []),
                      colunaSugestao,
                    ]}
                  />
                </Flex>
              ),
            },
            {
              key: 'perdas',
              label: `Perdas suspeitas (${perdas.data?.length ?? 0})`,
              children: (
                <Flex vertical gap={12}>
                  <Flex gap={8} align="center">
                    <span>Últimos</span>
                    <InputNumber min={30} max={730} value={periodoPerdas} onChange={(v) => setPeriodoPerdas(v ?? periodoPerdas)} style={{ width: 80 }} />
                    <span>dias</span>
                  </Flex>
                  <Text type="secondary">
                    Três ou mais perdas ou ajustes para menos no mesmo produto, turno ou depósito. No produto, as sobras abatem a
                    falta. O turno é o da hora do registro. É um indício para conferir, não uma acusação.
                  </Text>
                  <Table<PerdaSuspeita>
                    rowKey={(p) => `${p.dimensao}-${p.produtoId ?? p.chave}`}
                    loading={perdas.isLoading}
                    dataSource={perdas.data ?? []}
                    scroll={{ x: true }}
                    locale={{ emptyText: 'Nenhuma falta recorrente no período' }}
                    columns={[
                      {
                        title: 'Por',
                        dataIndex: 'dimensao',
                        render: (d: PerdaSuspeita['dimensao']) => DIMENSOES[d],
                        filters: Object.entries(DIMENSOES).map(([value, text]) => ({ value, text })),
                        onFilter: (valor, p) => p.dimensao === valor,
                      },
                      { title: 'Onde', dataIndex: 'chave' },
                      { title: 'Ocorrências', dataIndex: 'ocorrencias', align: 'right' },
                      { title: 'Produtos', dataIndex: 'produtos', align: 'right' },
                      { title: 'Falta', dataIndex: 'quantidade', align: 'right', render: (v: number | null) => (v === null ? '—' : numero(v)) },
                      ...(veCustoPerdas
                        ? [{ title: 'Valor (custo)', dataIndex: 'valor', align: 'right' as const, render: reais }]
                        : []),
                    ]}
                  />
                </Flex>
              ),
            },
            {
              key: 'parado',
              label: `Parado (${parados.data?.length ?? 0})`,
              children: (
                <Flex vertical gap={12}>
                  <Dias rotulo="Sem saída há" valor={semSaida} minimo={7} onChange={setSemSaida} />
                  {veCustoParados && (
                    <Text strong>Valor em risco: {reais(total((parados.data ?? []).map((p) => p.valorImobilizado)))}</Text>
                  )}
                  <Table<EstoqueParado>
                    rowKey="produtoId"
                    loading={parados.isLoading}
                    dataSource={parados.data ?? []}
                    scroll={{ x: true }}
                    locale={{ emptyText: 'Nenhum produto parado no período' }}
                    columns={[
                      { title: 'Produto', dataIndex: 'produtoNome' },
                      { title: 'Em estoque', dataIndex: 'quantidade', align: 'right', render: numero },
                      ...(veCustoParados
                        ? [{ title: 'Valor parado (custo)', dataIndex: 'valorImobilizado', align: 'right' as const, render: reais }]
                        : []),
                      {
                        title: 'Última saída',
                        dataIndex: 'ultimaSaida',
                        render: (v: string | null) => (v ? dayjs(v).format('DD/MM/YYYY') : 'Nunca saiu'),
                      },
                      colunaSugestao,
                    ]}
                  />
                </Flex>
              ),
            },
          ]}
        />
      </Card>
    </Flex>
  )
}
