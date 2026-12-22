import { useState } from 'react'
import { Alert, App, Button, Card, Empty, Flex, Popconfirm, Select, Space, Table, Tag, Tooltip, Typography } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { RejeitarModal } from './ConciliacaoComponentes'
import { DeParaCell, ImpactoCorrecao, ProblemaTag } from './QualidadeCadastroComponentes'
import {
  useAceitarSugestaoQualidade,
  useGerarSugestoesQualidade,
  useRejeitarSugestaoQualidade,
  useSugestoesQualidade,
} from './queries'
import { COR_SUGESTAO } from './conciliacaoAssistida'
import { ROTULO_PROBLEMA, podeDecidirQualidade, soAlerta } from './qualidadeCadastro'
import type { QualidadeRodadaResponse, QualidadeSugestaoResponse, SituacaoSugestao, TipoProblemaQualidade } from './types'

const { Title, Paragraph, Text } = Typography

function erroDe(e: unknown, padrao: string): string {
  return e instanceof Error ? e.message : padrao
}

export default function QualidadeCadastroPage() {
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeGerar = hasAuthority(authorities, 'AGENTES_GERENCIAR')
  const podeAceitar = hasAuthority(authorities, 'AGENTES_DECIDIR') && hasAuthority(authorities, 'CADASTRO_PRODUTO_EDITAR')
  const podeRejeitar = hasAuthority(authorities, 'AGENTES_DECIDIR')

  const [situacao, setSituacao] = useState<SituacaoSugestao | undefined>('PROPOSTA')
  const [tipo, setTipo] = useState<TipoProblemaQualidade | undefined>()
  const [pagina, setPagina] = useState(0)
  const [rodada, setRodada] = useState<QualidadeRodadaResponse | null>(null)
  const [rejeitando, setRejeitando] = useState<QualidadeSugestaoResponse | null>(null)
  const [erroCadastro, setErroCadastro] = useState<string | null>(null)

  const { data, isLoading, isFetching, error } = useSugestoesQualidade(situacao, tipo, pagina)
  const gerar = useGerarSugestoesQualidade()
  const aceitar = useAceitarSugestaoQualidade()
  const rejeitar = useRejeitarSugestaoQualidade()

  const aoGerar = async () => {
    setErroCadastro(null)
    try {
      const r = await gerar.mutateAsync()
      setRodada(r)
      setSituacao('PROPOSTA')
      setPagina(0)
      message.success(`${r.sugestoesGeradas} sugestão(ões) geradas a partir de ${r.produtosAnalisados} produto(s).`)
    } catch (e) {
      setErroCadastro(erroDe(e, 'Não foi possível gerar as sugestões.'))
    }
  }

  const aoAceitar = async (s: QualidadeSugestaoResponse) => {
    setErroCadastro(null)
    try {
      await aceitar.mutateAsync(s.id)
      message.success('Cadastro corrigido.')
    } catch (e) {
      // 502: o cadastro recusou; a sugestão continua PROPOSTA com o erro registrado
      setErroCadastro(erroDe(e, 'O cadastro recusou a correção.'))
    }
  }

  const aoRejeitar = async (motivo: string) => {
    if (!rejeitando) return
    try {
      await rejeitar.mutateAsync({ id: rejeitando.id, motivo: motivo || undefined })
      message.success(soAlerta(rejeitando) ? 'Alerta dispensado.' : 'Sugestão rejeitada.')
      setRejeitando(null)
    } catch (e) {
      message.error(erroDe(e, 'Falha ao rejeitar.'))
    }
  }

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Qualidade do cadastro
      </Title>
      <Paragraph type="secondary" style={{ margin: 0 }}>
        O agente confere NCM, GTIN, descrição, unidade, categoria, marca e duplicados dos produtos e sugere a correção; quem corrige é você. Duplicados
        nunca são mesclados: só sinalizados. Aceitar usa o seu token no cadastro.
      </Paragraph>

      <Card>
        <Flex gap={12} wrap="wrap" align="center">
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
          <Select
            allowClear
            placeholder="Problema"
            style={{ width: 220 }}
            value={tipo}
            onChange={(v) => {
              setTipo(v)
              setPagina(0)
            }}
            options={(Object.keys(ROTULO_PROBLEMA) as TipoProblemaQualidade[]).map((t) => ({ value: t, label: ROTULO_PROBLEMA[t] }))}
          />
          <Tooltip title={!podeGerar ? 'Exige AGENTES_GERENCIAR.' : ''}>
            <span>
              <Button type="primary" disabled={!podeGerar} loading={gerar.isPending} onClick={aoGerar}>
                Gerar sugestões
              </Button>
            </span>
          </Tooltip>
        </Flex>
        {gerar.isPending && (
          <Paragraph type="secondary" style={{ marginTop: 12, marginBottom: 0 }}>
            Analisando o cadastro de produtos… com o modelo local isto pode levar alguns instantes.
          </Paragraph>
        )}
        {rodada && (
          <Text type="secondary" style={{ display: 'block', marginTop: 12 }}>
            Última rodada: {rodada.produtosAnalisados} produtos analisados · {rodada.sugestoesGeradas} sugestões · {rodada.resolvidasPeloModelo} resolvida(s)
            pelo modelo · {(rodada.tokensEntrada + rodada.tokensSaida).toLocaleString('pt-BR')} tokens
          </Text>
        )}
      </Card>

      {erroCadastro && (
        <Alert type="error" showIcon closable title="Falha na integração com o cadastro" description={erroCadastro} onClose={() => setErroCadastro(null)} />
      )}
      {error && <Alert type="error" showIcon title="Não foi possível carregar as sugestões" description={erroDe(error, '')} />}

      <Card>
        <Table<QualidadeSugestaoResponse>
          rowKey="id"
          loading={isLoading || isFetching}
          dataSource={data?.conteudo ?? []}
          locale={{ emptyText: <Empty description='Nenhuma sugestão nesta seleção. Use "Gerar sugestões" para analisar o cadastro.' /> }}
          pagination={{
            current: pagina + 1,
            pageSize: 20,
            total: data?.totalRegistros ?? 0,
            onChange: (p) => setPagina(p - 1),
            showTotal: (t) => `${t} sugestão(ões)`,
          }}
          columns={[
            { title: 'Produto', render: (_, s) => s.produtoNome ?? `Produto ${s.produtoId}` },
            { title: 'Problema', width: 190, render: (_, s) => <ProblemaTag tipo={s.tipo} /> },
            { title: 'Valor', width: 240, render: (_, s) => <DeParaCell s={s} /> },
            {
              title: 'Justificativa',
              render: (_, s) => (
                <div>
                  <Text>{s.justificativa || '—'}</Text>
                  {s.erroAplicacao && <Alert type="error" showIcon title={`O cadastro recusou: ${s.erroAplicacao}`} style={{ marginTop: 4 }} />}
                  {s.motivo && (
                    <div>
                      <Text type="secondary">Motivo: {s.motivo}</Text>
                    </div>
                  )}
                </div>
              ),
            },
            { title: 'Situação', width: 110, render: (_, s) => <Tag color={COR_SUGESTAO[s.situacao]}>{s.situacao}</Tag> },
            {
              title: 'Ações',
              width: 200,
              render: (_, s) =>
                podeDecidirQualidade(s) ? (
                  <Space>
                    {!soAlerta(s) && (
                      <Popconfirm
                        title="Corrigir o cadastro?"
                        description={<ImpactoCorrecao s={s} />}
                        okText="Aceitar"
                        cancelText="Voltar"
                        disabled={!podeAceitar}
                        onConfirm={() => aoAceitar(s)}
                      >
                        <Tooltip title={!podeAceitar ? 'Exige AGENTES_DECIDIR e CADASTRO_PRODUTO_EDITAR.' : ''}>
                          <span>
                            <Button size="small" type="primary" disabled={!podeAceitar} loading={aceitar.isPending && aceitar.variables === s.id}>
                              Aceitar
                            </Button>
                          </span>
                        </Tooltip>
                      </Popconfirm>
                    )}
                    <Button size="small" disabled={!podeRejeitar} onClick={() => setRejeitando(s)}>
                      {soAlerta(s) ? 'Dispensar' : 'Rejeitar'}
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
