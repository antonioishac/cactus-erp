import { useMemo } from 'react'
import dayjs from 'dayjs'
import { useQuery } from '@tanstack/react-query'
import { Card, Empty, Flex, Skeleton, Tag, Typography } from 'antd'
import {
  AccountBookOutlined,
  BarChartOutlined,
  DatabaseOutlined,
  DollarOutlined,
  FieldTimeOutlined,
  ShoppingCartOutlined,
  TagsOutlined,
  TeamOutlined,
} from '@ant-design/icons'
import { useCurvaAbc, useFaturamento, useFaturamentoDimensao } from '@features/bi/queries'
import type { DimensaoFaturamento, FaturamentoIndicadorResponse } from '@features/bi/types'
import { listarClientes } from '@features/clientes/api'
import { useEstoqueParado, useSugestaoReposicao } from '@features/estoque/insights'
import { useTitulosEmAberto } from '@features/financeiro/queries'
import type { TipoTituloRelatorio } from '@features/financeiro/types'
import { moeda } from '@shared/format/moeda'
import KpiCard from './KpiCard'
import { BarraSegmentada, GraficoArea, GraficoBarras, GraficoRosca } from './graficos'
import { PALETA } from './paleta'

const DIAS = 30
const fmt = (d: dayjs.Dayjs) => d.format('YYYY-MM-DD')

function variacaoPercentual(atual: number, anterior: number | undefined): number | null {
  if (anterior === undefined || anterior === 0) return null
  return ((atual - anterior) / anterior) * 100
}

/** Faturamento dos últimos 30 dias e dos 30 anteriores (base da comparação). */
function useFaturamentoPeriodos(empresaId: number) {
  const hoje = dayjs()
  const atual = useFaturamento({ dataInicio: fmt(hoje.subtract(DIAS - 1, 'day')), dataFim: fmt(hoje), empresaId })
  const anterior = useFaturamento({ dataInicio: fmt(hoje.subtract(DIAS * 2 - 1, 'day')), dataFim: fmt(hoje.subtract(DIAS, 'day')), empresaId })
  return { atual, anterior }
}

/** Soma do período por dia (todos os canais), sempre com os 30 dias, mesmo os sem venda. */
function serieDiaria(dados: FaturamentoIndicadorResponse | undefined) {
  const hoje = dayjs()
  return Array.from({ length: DIAS }, (_, i) => {
    const dia = hoje.subtract(DIAS - 1 - i, 'day')
    const linhas = (dados?.dias ?? []).filter((l) => l.dataReferencia.slice(0, 10) === fmt(dia))
    return {
      rotulo: dia.format('DD/MM'),
      pdv: linhas.filter((l) => l.canal === 'PDV').reduce((s, l) => s + l.valorLiquido, 0),
      b2b: linhas.filter((l) => l.canal === 'B2B').reduce((s, l) => s + l.valorLiquido, 0),
      vendas: linhas.reduce((s, l) => s + l.quantidadeVendas, 0),
    }
  })
}

export function FaturamentoKpi({ empresaId }: { empresaId: number }) {
  const { atual, anterior } = useFaturamentoPeriodos(empresaId)
  const serie = useMemo(() => serieDiaria(atual.data), [atual.data])
  return (
    <KpiCard
      titulo="Faturamento (30 dias)"
      valor={atual.data && moeda(atual.data.valorLiquido)}
      detalhe="vs. período anterior"
      icone={<BarChartOutlined />}
      cor="#047857"
      rota="/bi/faturamento"
      carregando={atual.isLoading}
      falhou={atual.isError}
      variacao={atual.data ? variacaoPercentual(atual.data.valorLiquido, anterior.data?.valorLiquido) : null}
      serie={serie.map((d) => d.pdv + d.b2b)}
    />
  )
}

export function VendasKpi({ empresaId }: { empresaId: number }) {
  const { atual, anterior } = useFaturamentoPeriodos(empresaId)
  const serie = useMemo(() => serieDiaria(atual.data), [atual.data])
  return (
    <KpiCard
      titulo="Vendas realizadas"
      valor={atual.data?.quantidadeVendas}
      detalhe="últimos 30 dias"
      icone={<ShoppingCartOutlined />}
      cor="#0EA5E9"
      rota="/bi/faturamento"
      carregando={atual.isLoading}
      falhou={atual.isError}
      variacao={atual.data ? variacaoPercentual(atual.data.quantidadeVendas, anterior.data?.quantidadeVendas) : null}
      serie={serie.map((d) => d.vendas)}
    />
  )
}

export function TicketMedioKpi({ empresaId }: { empresaId: number }) {
  const { atual, anterior } = useFaturamentoPeriodos(empresaId)
  return (
    <KpiCard
      titulo="Ticket médio"
      valor={atual.data && moeda(atual.data.ticketMedio)}
      detalhe="valor líquido por venda"
      icone={<TagsOutlined />}
      cor="#8B5CF6"
      rota="/bi/faturamento"
      carregando={atual.isLoading}
      falhou={atual.isError}
      variacao={atual.data ? variacaoPercentual(atual.data.ticketMedio, anterior.data?.ticketMedio) : null}
    />
  )
}

export function ClientesAtivos() {
  const { data, isLoading, isError } = useQuery({
    queryKey: ['inicio-clientes-ativos'],
    queryFn: () => listarClientes({ situacao: 'ATIVO' }, 0, 1),
  })
  return (
    <KpiCard
      titulo="Clientes ativos"
      valor={data?.totalRegistros}
      detalhe="na base de cadastro"
      icone={<TeamOutlined />}
      cor="#EC4899"
      rota="/cadastro-base/clientes"
      carregando={isLoading}
      falhou={isError}
    />
  )
}

export function ProdutosAcabando({ empresaId }: { empresaId: number }) {
  const { data, isLoading, error } = useSugestaoReposicao(empresaId)
  const agora = data?.filter((r) => r.urgencia === 'REPOR_AGORA').length
  const atencao = data?.filter((r) => r.urgencia === 'ATENCAO').length
  return (
    <KpiCard
      titulo="Produtos acabando"
      valor={agora}
      detalhe={atencao !== undefined ? `+${atencao} em atenção` : undefined}
      icone={<DatabaseOutlined />}
      cor="#F59E0B"
      rota="/estoque/reposicao"
      carregando={isLoading}
      falhou={!!error}
    />
  )
}

export function EstoqueParadoKpi({ empresaId }: { empresaId: number }) {
  const { data, isLoading, isError } = useEstoqueParado(empresaId)
  return (
    <KpiCard
      titulo="Capital parado em estoque"
      valor={data && (data.some((p) => p.valorImobilizado === null) ? '—' : moeda(data.reduce((s, p) => s + (p.valorImobilizado ?? 0), 0)))}
      detalhe={data && `${data.length} produto(s) sem saída há 60 dias`}
      icone={<FieldTimeOutlined />}
      cor="#64748B"
      rota="/estoque/reposicao"
      carregando={isLoading}
      falhou={isError}
    />
  )
}

export function Vencidos({ empresaId, tipo }: { empresaId: number; tipo: TipoTituloRelatorio }) {
  const ontem = dayjs().subtract(1, 'day').format('YYYY-MM-DD')
  const { data, isLoading, isError } = useTitulosEmAberto({ tipo, empresaId, dataFim: ontem })
  const receber = tipo === 'RECEBER'
  return (
    <KpiCard
      titulo={receber ? 'A receber vencido' : 'A pagar vencido'}
      valor={data && moeda(data.reduce((soma, t) => soma + t.valorSaldo, 0))}
      detalhe={data && `${data.length} título(s) em atraso`}
      icone={receber ? <DollarOutlined /> : <AccountBookOutlined />}
      cor={receber ? '#F59E0B' : '#EF4444'}
      rota="/financeiro/titulos-em-aberto"
      carregando={isLoading}
      falhou={isError}
    />
  )
}

// --- Gráficos em cartões ---

function Painel({ titulo, subtitulo, carregando, vazio, children, extra }: { titulo: string; subtitulo?: string; carregando: boolean; vazio?: boolean; children: React.ReactNode; extra?: React.ReactNode }) {
  return (
    <Card
      title={
        <Flex vertical>
          <span>{titulo}</span>
          {subtitulo && (
            <Typography.Text type="secondary" style={{ fontSize: 12, fontWeight: 400 }}>
              {subtitulo}
            </Typography.Text>
          )}
        </Flex>
      }
      extra={extra}
      style={{ height: '100%' }}
    >
      {carregando ? <Skeleton active /> : vazio ? <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Sem dados no período" /> : children}
    </Card>
  )
}

export function GraficoFaturamento({ empresaId }: { empresaId: number }) {
  const { atual } = useFaturamentoPeriodos(empresaId)
  const serie = useMemo(() => serieDiaria(atual.data), [atual.data])
  const vazio = !atual.data || atual.data.valorLiquido === 0
  return (
    <Painel
      titulo="Faturamento diário"
      subtitulo="Valor líquido por canal, últimos 30 dias"
      carregando={atual.isLoading}
      vazio={vazio}
      extra={atual.data && <Tag color="success">{moeda(atual.data.valorLiquido)}</Tag>}
    >
      <GraficoArea
        pontos={serie.map((d) => ({ rotulo: d.rotulo, valores: [d.pdv, d.b2b] }))}
        series={[
          { nome: 'PDV (balcão)', cor: PALETA[0] ?? '#047857' },
          { nome: 'Vendas B2B', cor: PALETA[3] ?? '#0EA5E9' },
        ]}
        formato={moeda}
      />
    </Painel>
  )
}

function useDimensao(dimensao: DimensaoFaturamento, empresaId: number, tamanho: number) {
  const hoje = dayjs()
  return useFaturamentoDimensao(dimensao, { dataInicio: fmt(hoje.subtract(DIAS - 1, 'day')), dataFim: fmt(hoje), empresaId, comparar: false }, 0, tamanho)
}

export function FormasPagamento({ empresaId }: { empresaId: number }) {
  const { data, isLoading } = useDimensao('por-forma-pagamento', empresaId, 6)
  const itens = data?.itens.conteudo ?? []
  return (
    <Painel titulo="Formas de pagamento" subtitulo="Participação no faturamento" carregando={isLoading} vazio={itens.length === 0}>
      <GraficoRosca fatias={itens.map((i) => ({ nome: i.nome ?? `#${i.chave}`, valor: i.valor }))} formato={moeda} rotuloCentro="Total" />
    </Painel>
  )
}

export function TopProdutos({ empresaId }: { empresaId: number }) {
  const { data, isLoading } = useDimensao('por-produto', empresaId, 6)
  const itens = data?.itens.conteudo ?? []
  return (
    <Painel titulo="Produtos mais vendidos" subtitulo="Por valor, últimos 30 dias" carregando={isLoading} vazio={itens.length === 0}>
      <GraficoBarras itens={itens.map((i) => ({ nome: i.nome ?? `#${i.chave}`, valor: i.valor }))} formato={moeda} />
    </Painel>
  )
}

export function TopVendedores({ empresaId }: { empresaId: number }) {
  const { data, isLoading } = useDimensao('por-vendedor', empresaId, 6)
  const itens = data?.itens.conteudo ?? []
  return (
    <Painel titulo="Ranking de vendedores" subtitulo="Por valor vendido, últimos 30 dias" carregando={isLoading} vazio={itens.length === 0}>
      <GraficoBarras itens={itens.map((i) => ({ nome: i.nome ?? `#${i.chave}`, valor: i.valor }))} formato={moeda} cor="#0EA5E9" />
    </Painel>
  )
}

export function FluxoFinanceiro({ empresaId }: { empresaId: number }) {
  const hoje = dayjs()
  const filtro = (tipo: TipoTituloRelatorio, proximos: boolean) =>
    proximos ? { tipo, empresaId, dataInicio: fmt(hoje), dataFim: fmt(hoje.add(30, 'day')) } : { tipo, empresaId, dataFim: fmt(hoje.subtract(1, 'day')) }
  const recVenc = useTitulosEmAberto(filtro('RECEBER', false))
  const recProx = useTitulosEmAberto(filtro('RECEBER', true))
  const pagVenc = useTitulosEmAberto(filtro('PAGAR', false))
  const pagProx = useTitulosEmAberto(filtro('PAGAR', true))
  const soma = (q: { data?: { valorSaldo: number }[] }) => (q.data ?? []).reduce((s, t) => s + t.valorSaldo, 0)
  const carregando = recVenc.isLoading || recProx.isLoading || pagVenc.isLoading || pagProx.isLoading
  const receber = soma(recVenc) + soma(recProx)
  const pagar = soma(pagVenc) + soma(pagProx)
  return (
    <Painel
      titulo="Receber × pagar"
      subtitulo="Vencidas e próximos 30 dias"
      carregando={carregando}
      vazio={receber + pagar === 0}
      extra={<Tag color={receber >= pagar ? 'success' : 'error'}>Saldo {moeda(receber - pagar)}</Tag>}
    >
      <div style={{ display: 'grid', gap: 18 }}>
        <GraficoBarras
          cor="#047857"
          numerar={false}
          formato={moeda}
          itens={[
            { nome: 'A receber — vencido', valor: soma(recVenc) },
            { nome: 'A receber — próximos 30 dias', valor: soma(recProx) },
          ]}
        />
        <GraficoBarras
          cor="#EF4444"
          numerar={false}
          formato={moeda}
          itens={[
            { nome: 'A pagar — vencido', valor: soma(pagVenc) },
            { nome: 'A pagar — próximos 30 dias', valor: soma(pagProx) },
          ]}
        />
      </div>
    </Painel>
  )
}

export function CurvaAbcResumo() {
  const { data, isLoading } = useCurvaAbc({}, 0, 500)
  const itens = data?.conteudo ?? []
  const por = (c: 'A' | 'B' | 'C') => itens.filter((i) => i.classificacao === c)
  const valorA = por('A').reduce((s, i) => s + (i.valorMovimentado ?? 0), 0)
  const total = itens.reduce((s, i) => s + (i.valorMovimentado ?? 0), 0)
  return (
    <Painel titulo="Curva ABC" subtitulo="Produtos por relevância na movimentação" carregando={isLoading} vazio={itens.length === 0}>
      <BarraSegmentada
        partes={[
          { nome: 'Classe A', valor: por('A').length, cor: PALETA[0] ?? '#047857' },
          { nome: 'Classe B', valor: por('B').length, cor: PALETA[4] ?? '#F59E0B' },
          { nome: 'Classe C', valor: por('C').length, cor: '#94A3B8' },
        ]}
      />
      <Typography.Paragraph type="secondary" style={{ marginTop: 14, marginBottom: 0 }}>
        {total > 0 ? `${por('A').length} produto(s) da classe A concentram ${Math.round((valorA / total) * 100)}% do valor movimentado.` : ''}
      </Typography.Paragraph>
    </Painel>
  )
}

export function ReposicaoUrgente({ empresaId }: { empresaId: number }) {
  const { data, isLoading } = useSugestaoReposicao(empresaId)
  const lista = (data ?? []).filter((r) => r.urgencia === 'REPOR_AGORA').sort((a, b) => a.diasCobertura - b.diasCobertura).slice(0, 5)
  return (
    <Painel titulo="Reposição urgente" subtitulo="Menor cobertura de estoque" carregando={isLoading} vazio={lista.length === 0}>
      <div style={{ display: 'grid', gap: 10 }}>
        {lista.map((r) => (
          <Flex key={r.produtoId} justify="space-between" align="center" gap={8}>
            <Typography.Text ellipsis style={{ maxWidth: '65%' }} title={r.produtoNome}>
              {r.produtoNome}
            </Typography.Text>
            <Tag color={r.diasCobertura <= 2 ? 'error' : 'warning'} variant="filled">
              {r.diasCobertura.toLocaleString('pt-BR', { maximumFractionDigits: 1 })} dia(s)
            </Tag>
          </Flex>
        ))}
      </div>
    </Painel>
  )
}
