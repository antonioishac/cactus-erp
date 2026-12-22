import { useState } from 'react'
import { PontuacaoTags, RejeitarModal } from './ConciliacaoComponentes'
import { Alert, App, Button, Card, Empty, Flex, Popconfirm, Select, Space, Table, Tag, Tooltip, Typography } from 'antd'
import dayjs from 'dayjs'
import { moeda } from '@shared/format/moeda'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useContasBancariasAtivas } from '@features/financeiro/queries'
import {
  useAceitarSugestaoConciliacao,
  useGerarSugestoesConciliacao,
  useRejeitarSugestaoConciliacao,
  useSugestoesConciliacao,
} from './queries'
import { AVISO_DESEMPATE, COR_SUGESTAO, podeDecidir } from './conciliacaoAssistida'
import type { ConciliacaoRodadaResponse, ConciliacaoSugestaoResponse, SituacaoSugestao } from './types'

const { Title, Paragraph, Text } = Typography

function erroDe(e: unknown, padrao: string): string {
  return e instanceof Error ? e.message : padrao
}

const dia = (d: string) => dayjs(d).format('DD/MM/YYYY')

export default function ConciliacaoAssistidaPage() {
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeGerar = hasAuthority(authorities, 'AGENTES_GERENCIAR') && hasAuthority(authorities, 'CAIXA_CONSULTAR')
  const podeAceitar = hasAuthority(authorities, 'AGENTES_DECIDIR') && hasAuthority(authorities, 'CAIXA_MOVIMENTAR')
  const podeRejeitar = hasAuthority(authorities, 'AGENTES_DECIDIR')

  const [contaId, setContaId] = useState<number | undefined>()
  const [situacao, setSituacao] = useState<SituacaoSugestao | undefined>('PROPOSTA')
  const [pagina, setPagina] = useState(0)
  const [rodada, setRodada] = useState<ConciliacaoRodadaResponse | null>(null)
  const [rejeitando, setRejeitando] = useState<ConciliacaoSugestaoResponse | null>(null)
  const [erroFinanceiro, setErroFinanceiro] = useState<string | null>(null)

  const { data: contas, isLoading: carregandoContas } = useContasBancariasAtivas(empresaAtivaId ?? undefined)
  const { data, isLoading, isFetching, error } = useSugestoesConciliacao(contaId, situacao, pagina)
  const gerar = useGerarSugestoesConciliacao()
  const aceitar = useAceitarSugestaoConciliacao()
  const rejeitar = useRejeitarSugestaoConciliacao()

  const aoGerar = async () => {
    if (contaId === undefined) return
    setErroFinanceiro(null)
    try {
      const r = await gerar.mutateAsync(contaId)
      setRodada(r)
      setSituacao('PROPOSTA')
      setPagina(0)
      message.success(`${r.sugestoesGeradas} sugestão(ões) geradas a partir de ${r.itensExtratoAnalisados} item(ns) do extrato.`)
    } catch (e) {
      setErroFinanceiro(erroDe(e, 'Não foi possível gerar as sugestões (financeiro indisponível?).'))
    }
  }

  const aoAceitar = async (s: ConciliacaoSugestaoResponse) => {
    setErroFinanceiro(null)
    try {
      await aceitar.mutateAsync(s.id)
      message.success('Conciliado no financeiro.')
    } catch (e) {
      // 502: o financeiro recusou; a sugestão continua PROPOSTA com o erro registrado
      setErroFinanceiro(erroDe(e, 'O financeiro recusou a conciliação.'))
    }
  }

  const aoRejeitar = async (motivo: string) => {
    if (!rejeitando) return
    try {
      await rejeitar.mutateAsync({ id: rejeitando.id, motivo: motivo || undefined })
      message.success('Sugestão rejeitada.')
      setRejeitando(null)
    } catch (e) {
      message.error(erroDe(e, 'Falha ao rejeitar.'))
    }
  }

  const linhas = data?.conteudo ?? []

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Conciliação assistida
      </Title>
      <Paragraph type="secondary" style={{ margin: 0 }}>
        O agente sugere pares extrato × lançamento; quem concilia é você. Aceitar usa o seu token no financeiro.
      </Paragraph>

      <Card>
        <Flex gap={12} wrap="wrap" align="center">
          <Select
            aria-label="Conta bancária"
            placeholder="Selecione a conta"
            style={{ width: 320 }}
            loading={carregandoContas}
            value={contaId}
            onChange={(v) => {
              setContaId(v)
              setPagina(0)
              setRodada(null)
              setErroFinanceiro(null)
            }}
            options={(contas ?? []).map((c) => ({ value: c.id, label: c.nome }))}
          />
          <Select
            allowClear
            placeholder="Situação"
            style={{ width: 160 }}
            value={situacao}
            onChange={(v) => {
              setSituacao(v)
              setPagina(0)
            }}
            options={(['PROPOSTA', 'ACEITA', 'REJEITADA'] as SituacaoSugestao[]).map((s) => ({ value: s, label: s }))}
          />
          <Tooltip title={!podeGerar ? 'Exige AGENTES_GERENCIAR e CAIXA_CONSULTAR.' : contaId === undefined ? 'Selecione uma conta.' : ''}>
            <span>
              <Button type="primary" disabled={!podeGerar || contaId === undefined} loading={gerar.isPending} onClick={aoGerar}>
                Gerar sugestões
              </Button>
            </span>
          </Tooltip>
        </Flex>
        {gerar.isPending && (
          <Paragraph type="secondary" style={{ marginTop: 12, marginBottom: 0 }}>
            Analisando o extrato… com o modelo local isto pode levar alguns instantes.
          </Paragraph>
        )}
        {rodada && (
          <Text type="secondary" style={{ display: 'block', marginTop: 12 }}>
            Última rodada: {rodada.itensExtratoAnalisados} itens analisados · {rodada.sugestoesGeradas} sugestões · {rodada.desempatesModelo} desempate(s) pelo modelo ·{' '}
            {(rodada.tokensEntrada + rodada.tokensSaida).toLocaleString('pt-BR')} tokens
          </Text>
        )}
      </Card>

      {erroFinanceiro && (
        <Alert type="error" showIcon closable title="Falha na integração com o financeiro" description={erroFinanceiro} onClose={() => setErroFinanceiro(null)} />
      )}
      {error && <Alert type="error" showIcon title="Não foi possível carregar as sugestões" description={erroDe(error, '')} />}

      <Card>
        <Table<ConciliacaoSugestaoResponse>
          rowKey="id"
          loading={contaId !== undefined && (isLoading || isFetching)}
          dataSource={contaId === undefined ? [] : linhas}
          locale={{
            emptyText: (
              <Empty
                description={
                  contaId === undefined
                    ? 'Selecione uma conta bancária para ver as sugestões.'
                    : 'Nenhuma sugestão nesta situação. Use "Gerar sugestões" para analisar o extrato.'
                }
              />
            ),
          }}
          pagination={{
            current: pagina + 1,
            pageSize: 20,
            total: data?.totalRegistros ?? 0,
            onChange: (p) => setPagina(p - 1),
            showTotal: (t) => `${t} sugestão(ões)`,
          }}
          columns={[
            {
              title: 'Extrato',
              render: (_, s) => (
                <div>
                  <div>{dia(s.dataExtrato)} · {moeda(s.valorExtrato)}</div>
                  <Text type="secondary">{s.historicoExtrato || '—'}</Text>
                </div>
              ),
            },
            {
              title: 'Lançamento',
              render: (_, s) => (
                <div>
                  <div>{dia(s.dataMovimento)} · {moeda(s.valorMovimento)}</div>
                  <Text type="secondary">{s.historicoMovimento || '—'}</Text>
                </div>
              ),
            },
            { title: 'Pontuação', width: 330, render: (_, s) => <PontuacaoTags s={s} /> },
            {
              title: 'Justificativa',
              render: (_, s) => (
                <div>
                  {s.desempateModelo && <Alert type="warning" showIcon title={AVISO_DESEMPATE} style={{ marginBottom: 4 }} />}
                  <Text>{s.justificativa || '—'}</Text>
                  {s.erroAplicacao && <Alert type="error" showIcon title={`O financeiro recusou: ${s.erroAplicacao}`} style={{ marginTop: 4 }} />}
                  {s.motivo && <div><Text type="secondary">Motivo: {s.motivo}</Text></div>}
                </div>
              ),
            },
            { title: 'Situação', width: 110, render: (_, s) => <Tag color={COR_SUGESTAO[s.situacao]}>{s.situacao}</Tag> },
            {
              title: 'Ações',
              width: 190,
              render: (_, s) =>
                podeDecidir(s) ? (
                  <Space>
                    <Popconfirm
                      title="Conciliar este par no financeiro?"
                      okText="Aceitar"
                      cancelText="Voltar"
                      disabled={!podeAceitar}
                      onConfirm={() => aoAceitar(s)}
                    >
                      <Tooltip title={!podeAceitar ? 'Exige AGENTES_DECIDIR e CAIXA_MOVIMENTAR.' : ''}>
                        <span>
                          <Button size="small" type="primary" disabled={!podeAceitar} loading={aceitar.isPending && aceitar.variables === s.id}>
                            Aceitar
                          </Button>
                        </span>
                      </Tooltip>
                    </Popconfirm>
                    <Button size="small" disabled={!podeRejeitar} onClick={() => setRejeitando(s)}>
                      Rejeitar
                    </Button>
                  </Space>
                ) : (
                  <Text type="secondary">{s.decididoPor ?? '—'}</Text>
                ),
            },
          ]}
        />
      </Card>

      <RejeitarModal aberto={rejeitando !== null} carregando={rejeitar.isPending} onConfirmar={aoRejeitar} onCancelar={() => setRejeitando(null)} />
    </Flex>
  )
}
