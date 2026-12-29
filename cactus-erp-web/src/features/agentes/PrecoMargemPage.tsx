import { useState } from 'react'
import { Alert, App, Button, Card, Empty, Flex, Popconfirm, Select, Space, Table, Tag, Tooltip, Typography } from 'antd'
import { moeda } from '@shared/format/moeda'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { RejeitarModal } from './ConciliacaoComponentes'
import { ImpactoAceite, MargemDeParaCell, PrecoDeParaCell, TipoPrecoTag } from './PrecoMargemComponentes'
import { GerarPorFicha } from './GerarPorFicha'
import { useAceitarSugestaoPreco, useGerarSugestoesPreco, useGerarSugestoesPrecoPorFicha, useRejeitarSugestaoPreco, useSugestoesPreco } from './queries'
import { COR_SUGESTAO } from './conciliacaoAssistida'
import { ROTULO_TIPO, podeDecidirPreco } from './precoMargem'
import type { PrecoRodadaResponse, PrecoSugestaoResponse, SituacaoSugestao, TipoSugestaoPreco } from './types'

const { Title, Paragraph, Text } = Typography

function erroDe(e: unknown, padrao: string): string {
  return e instanceof Error ? e.message : padrao
}

export default function PrecoMargemPage() {
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeGerar = hasAuthority(authorities, 'AGENTES_GERENCIAR')
  const podeAceitar = hasAuthority(authorities, 'AGENTES_DECIDIR') && hasAuthority(authorities, 'CADASTRO_PRODUTO_EDITAR')
  const podeRejeitar = hasAuthority(authorities, 'AGENTES_DECIDIR')

  const [situacao, setSituacao] = useState<SituacaoSugestao | undefined>('PROPOSTA')
  const [tipo, setTipo] = useState<TipoSugestaoPreco | undefined>()
  const [pagina, setPagina] = useState(0)
  const [rodada, setRodada] = useState<PrecoRodadaResponse | null>(null)
  const [rejeitando, setRejeitando] = useState<PrecoSugestaoResponse | null>(null)
  const [erroCadastro, setErroCadastro] = useState<string | null>(null)

  const { data, isLoading, isFetching, error } = useSugestoesPreco(situacao, tipo, pagina)
  const gerar = useGerarSugestoesPreco()
  const porFicha = useGerarSugestoesPrecoPorFicha()
  const podePorFicha = podeGerar && hasAuthority(authorities, 'PRODUCAO_CONSULTAR') && hasAuthority(authorities, 'CUSTO_CONSULTAR')
  const aceitar = useAceitarSugestaoPreco()
  const rejeitar = useRejeitarSugestaoPreco()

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

  const aoGerarPorFicha = async (perfilId: number) => {
    setErroCadastro(null)
    try {
      const r = await porFicha.mutateAsync(perfilId)
      setRodada(null)
      setSituacao('PROPOSTA')
      setPagina(0)
      message.success(`${r.sugestoesGeradas} sugestão(ões) geradas a partir de ${r.produtosAnalisados} ficha(s).`)
    } catch (e) {
      message.error(erroDe(e, 'Não foi possível gerar pelas fichas técnicas.'))
    }
  }

  const aoAceitar = async (s: PrecoSugestaoResponse) => {
    setErroCadastro(null)
    try {
      await aceitar.mutateAsync(s.id)
      message.success('Preço alterado no cadastro.')
    } catch (e) {
      // 502: o cadastro recusou; a sugestão continua PROPOSTA com o erro registrado
      setErroCadastro(erroDe(e, 'O cadastro recusou a alteração de preço.'))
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

  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Preço e margem
      </Title>
      <Paragraph type="secondary" style={{ margin: 0 }}>
        O agente sugere reajuste ou promoção pelas regras de margem; quem altera o preço é você. Aceitar usa o seu token no cadastro.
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
            placeholder="Tipo"
            style={{ width: 180 }}
            value={tipo}
            onChange={(v) => {
              setTipo(v)
              setPagina(0)
            }}
            options={(Object.keys(ROTULO_TIPO) as TipoSugestaoPreco[]).map((t) => ({ value: t, label: ROTULO_TIPO[t] }))}
          />
          <Tooltip title={!podeGerar ? 'Exige AGENTES_GERENCIAR.' : ''}>
            <span>
              <Button type="primary" disabled={!podeGerar} loading={gerar.isPending} onClick={aoGerar}>
                Gerar sugestões
              </Button>
            </span>
          </Tooltip>
          {podePorFicha && <GerarPorFicha carregando={porFicha.isPending} onGerar={aoGerarPorFicha} />}
        </Flex>
        {gerar.isPending && (
          <Paragraph type="secondary" style={{ marginTop: 12, marginBottom: 0 }}>
            Analisando custos, preços e estoque parado… com o modelo local isto pode levar alguns instantes.
          </Paragraph>
        )}
        {rodada && (
          <Text type="secondary" style={{ display: 'block', marginTop: 12 }}>
            Última rodada: {rodada.produtosAnalisados} produtos analisados · {rodada.produtosSemCustoOuPreco} sem custo/preço · {rodada.sugestoesGeradas} sugestões ·{' '}
            {rodada.comentariosModelo} comentário(s) do modelo · {(rodada.tokensEntrada + rodada.tokensSaida).toLocaleString('pt-BR')} tokens
          </Text>
        )}
      </Card>

      {erroCadastro && (
        <Alert type="error" showIcon closable title="Falha na integração com o cadastro" description={erroCadastro} onClose={() => setErroCadastro(null)} />
      )}
      {error && <Alert type="error" showIcon title="Não foi possível carregar as sugestões" description={erroDe(error, '')} />}

      <Card>
        <Table<PrecoSugestaoResponse>
          rowKey="id"
          loading={isLoading || isFetching}
          dataSource={data?.conteudo ?? []}
          locale={{ emptyText: <Empty description='Nenhuma sugestão nesta seleção. Use "Gerar sugestões" para analisar custos e estoque.' /> }}
          pagination={{
            current: pagina + 1,
            pageSize: 20,
            total: data?.totalRegistros ?? 0,
            onChange: (p) => setPagina(p - 1),
            showTotal: (t) => `${t} sugestão(ões)`,
          }}
          columns={[
            { title: 'Produto', render: (_, s) => s.produtoNome ?? `Produto ${s.produtoId}` },
            { title: 'Tipo', width: 140, render: (_, s) => <TipoPrecoTag tipo={s.tipo} /> },
            { title: 'Preço', width: 170, render: (_, s) => <PrecoDeParaCell s={s} /> },
            { title: 'Margem', width: 140, render: (_, s) => <MargemDeParaCell s={s} /> },
            { title: 'Custo', width: 110, render: (_, s) => moeda(s.custoEfetivo) },
            {
              title: 'Justificativa',
              render: (_, s) => (
                <div>
                  <Text>{s.justificativa || '—'}</Text>
                  {s.comentarioModelo && (
                    <div>
                      <Text type="secondary">Modelo: {s.comentarioModelo}</Text>
                    </div>
                  )}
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
              width: 190,
              render: (_, s) =>
                podeDecidirPreco(s) ? (
                  <Space>
                    <Popconfirm
                      title="Alterar o preço no cadastro?"
                      description={<ImpactoAceite s={s} />}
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
