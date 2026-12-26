import { useState } from 'react'
import { Alert, Card, Flex, InputNumber, Table, Tabs, Tag, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { pecaAte, useRuptura } from './ruptura'
import { useEstoqueParado, useSugestaoReposicao, type EstoqueParado, type SugestaoReposicao } from './insights'

const { Title, Text } = Typography

const reais = (v: number) => v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const numero = (v: number) => v.toLocaleString('pt-BR')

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
  const [prazo, setPrazo] = useState(7)
  const [cobertura, setCobertura] = useState(30)
  const [semSaida, setSemSaida] = useState(60)
  const reposicao = useSugestaoReposicao(empresaAtivaId ?? undefined, prazo, cobertura)
  const ruptura = useRuptura(empresaAtivaId ?? undefined)
  const previsoes = new Map(ruptura.data?.map((r) => [r.produtoId, r]))
  const parados = useEstoqueParado(empresaAtivaId ?? undefined, semSaida)

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Reposição e estoque parado
      </Title>
      {(reposicao.error || parados.error) && <Alert type="error" showIcon title="Não foi possível calcular os indicadores." />}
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
                    entrega é a média do último ano de cada produto (em cinza, o informado acima). A previsão usa 90 dias, por dia da semana, sem contar o que já foi pedido; não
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
                                {r.diasAteRuptura === 0 ? 'Acaba hoje' : `Acaba em ${r.diasAteRuptura} dia(s)`}, peça até{' '}
                                {pecaAte(r.dataRuptura, s.prazoHistorico ?? prazo)}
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
              key: 'parado',
              label: `Parado (${parados.data?.length ?? 0})`,
              children: (
                <Flex vertical gap={12}>
                  <Dias rotulo="Sem saída há" valor={semSaida} minimo={7} onChange={setSemSaida} />
                  <Table<EstoqueParado>
                    rowKey="produtoId"
                    loading={parados.isLoading}
                    dataSource={parados.data ?? []}
                    scroll={{ x: true }}
                    locale={{ emptyText: 'Nenhum produto parado no período' }}
                    columns={[
                      { title: 'Produto', dataIndex: 'produtoNome' },
                      { title: 'Em estoque', dataIndex: 'quantidade', align: 'right', render: numero },
                      { title: 'Valor parado (custo)', dataIndex: 'valorImobilizado', align: 'right', render: reais },
                      {
                        title: 'Última saída',
                        dataIndex: 'ultimaSaida',
                        render: (v: string | null) => (v ? dayjs(v).format('DD/MM/YYYY') : 'Nunca saiu'),
                      },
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
