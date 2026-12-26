import { useEffect, useMemo, useState } from 'react'
import { Alert, App, Button, Card, Flex, Image, Input, InputNumber, Popconfirm, Progress, Select, Space, Switch, Table, Tabs, Tag, Tooltip, Typography } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import {
  useAgenteEmpresa,
  useAgentes,
  useAjustarAgente,
  useAnexo,
  useAprovarLote,
  useAprovarProposta,
  useAtualizarEmpresa,
  useExecucoes,
  useExecutarAgente,
  usePerguntarAoErp,
  usePropostas,
  useRejeitarProposta,
  useReverterProposta,
} from './queries'
import type { AgenteResponse, ExecucaoResponse, PerfilModelo, PoliticaAgente, PropostaResponse, SituacaoProposta } from './types'
import { PerguntarEstoque } from './PerguntarEstoque'

const { Title, Paragraph, Text } = Typography

const POLITICAS: { value: PoliticaAgente; label: string }[] = [
  { value: 'REVISAO', label: 'Revisão humana (recomendado)' },
  { value: 'AUTO', label: 'Automático acima da confiança mínima' },
  { value: 'SOMENTE_SUGERIR', label: 'Somente sugerir' },
]

const COR_SITUACAO: Record<SituacaoProposta, string> = {
  PENDENTE: 'gold',
  APROVADA: 'blue',
  APLICADA: 'green',
  REJEITADA: 'default',
  FALHOU: 'red',
  REVERTIDA: 'purple',
}

function erroDe(e: unknown, padrao: string): string {
  return e instanceof Error ? e.message : padrao
}

function FotoProposta({ id }: { id: number }) {
  const { data } = useAnexo(id, true)
  const url = useMemo(() => (data ? URL.createObjectURL(data) : undefined), [data])
  useEffect(() => () => {
    if (url) URL.revokeObjectURL(url)
  }, [url])
  return url ? <Image src={url} width={160} alt="Foto proposta" /> : <Text type="secondary">Carregando foto…</Text>
}

function PainelEmpresa({ pode }: { pode: boolean }) {
  const { message } = App.useApp()
  const { data } = useAgenteEmpresa()
  const salvar = useAtualizarEmpresa()
  if (!data) return null
  const pct = data.limiteMensalTokens ? Math.min(100, Math.round((data.tokensNoMes / data.limiteMensalTokens) * 100)) : 0
  const aplicar = async (parcial: Partial<{ iaHabilitada: boolean; perfilPadrao: PerfilModelo; limiteMensalTokens: number | null }>) => {
    try {
      await salvar.mutateAsync({
        iaHabilitada: data.iaHabilitada,
        perfilPadrao: data.perfilPadrao,
        limiteMensalTokens: data.limiteMensalTokens,
        ...parcial,
      })
    } catch (e) {
      message.error(erroDe(e, 'Falha ao salvar.'))
    }
  }
  return (
    <Card title="Inteligência artificial da empresa">
      <Flex gap={24} wrap="wrap" align="center">
        <Space>
          <Switch checked={data.iaHabilitada} disabled={!pode} onChange={(v) => aplicar({ iaHabilitada: v })} />
          <Text strong>{data.iaHabilitada ? 'IA habilitada' : 'IA desligada'}</Text>
        </Space>
        <Space>
          <Text>Modelo padrão:</Text>
          <Select
            value={data.perfilPadrao}
            disabled={!pode}
            style={{ width: 200 }}
            onChange={(v) => aplicar({ perfilPadrao: v })}
            options={[
              { value: 'LOCAL', label: 'Local (sem custo por uso)' },
              { value: 'NUVEM', label: 'Nuvem', disabled: !data.modeloNuvemDisponivel },
            ]}
          />
        </Space>
        <Space>
          <Text>Limite mensal de tokens:</Text>
          <InputNumber
            min={0}
            value={data.limiteMensalTokens ?? undefined}
            disabled={!pode}
            placeholder="sem limite"
            onBlur={(e) => {
              const v = e.target.value.replace(/\D/g, '')
              const novo = v === '' ? null : Number(v)
              if (novo !== data.limiteMensalTokens) aplicar({ limiteMensalTokens: novo })
            }}
          />
        </Space>
      </Flex>
      <Flex gap={12} align="center" style={{ marginTop: 16 }}>
        <Text type="secondary">Consumo no mês: {data.tokensNoMes.toLocaleString('pt-BR')} tokens</Text>
        {data.limiteMensalTokens ? <Progress percent={pct} style={{ width: 240 }} status={pct >= 100 ? 'exception' : 'normal'} /> : null}
      </Flex>
      {!data.iaHabilitada && (
        <Alert
          style={{ marginTop: 16 }}
          type="info"
          showIcon
          title="Com a IA desligada o ERP funciona normalmente"
          description="Os agentes só rodam depois de habilitados aqui. Cada proposta passa por revisão antes de alterar qualquer cadastro."
        />
      )}
    </Card>
  )
}

function AgenteCard({ agente, podeGerenciar, iaLigada }: { agente: AgenteResponse; podeGerenciar: boolean; iaLigada: boolean }) {
  const { message } = App.useApp()
  const ajustar = useAjustarAgente()
  const executar = useExecutarAgente()
  const salvar = async (parcial: Partial<{ ativo: boolean; politica: PoliticaAgente; confiancaMinima: number }>) => {
    try {
      await ajustar.mutateAsync({
        codigo: agente.codigo,
        pedido: {
          ativo: agente.ativo,
          politica: agente.politica,
          confiancaMinima: agente.confiancaMinima,
          perfilModelo: agente.perfilModelo,
          ...parcial,
        },
      })
    } catch (e) {
      message.error(erroDe(e, 'Falha ao ajustar o agente.'))
    }
  }
  const rodar = async () => {
    try {
      await executar.mutateAsync(agente.codigo)
      message.success('Execução iniciada. Acompanhe na aba Execuções.')
    } catch (e) {
      message.error(erroDe(e, 'Não foi possível executar.'))
    }
  }
  return (
    <Card
      title={agente.nome}
      extra={<Switch checked={agente.ativo} disabled={!podeGerenciar} onChange={(v) => salvar({ ativo: v })} />}
    >
      <Paragraph type="secondary">{agente.descricao}</Paragraph>
      <Flex gap={12} wrap="wrap" align="center">
        <Select
          value={agente.politica}
          disabled={!podeGerenciar}
          style={{ width: 280 }}
          options={POLITICAS}
          onChange={(v) => salvar({ politica: v })}
        />
        <Space>
          <Text>Confiança mínima</Text>
          <InputNumber
            min={0}
            max={1}
            step={0.05}
            value={agente.confiancaMinima}
            disabled={!podeGerenciar}
            onChange={(v) => v != null && salvar({ confiancaMinima: v })}
          />
        </Space>
      </Flex>
      <Flex gap={8} style={{ marginTop: 12 }}>
        <Tag color="gold">{agente.pendentes} pendente(s)</Tag>
        <Tag color="green">{agente.aplicadas} aplicada(s)</Tag>
        <Tag>{agente.rejeitadas} rejeitada(s)</Tag>
      </Flex>
      <Tooltip title={!iaLigada ? 'Habilite a IA da empresa primeiro.' : !agente.ativo ? 'Ligue o agente primeiro.' : ''}>
        <span>
          <Button
            type="primary"
            style={{ marginTop: 16 }}
            disabled={!podeGerenciar || !iaLigada || !agente.ativo}
            loading={executar.isPending}
            onClick={rodar}
          >
            Executar agora
          </Button>
        </span>
      </Tooltip>
    </Card>
  )
}

function AbaAgentes({ podeGerenciar }: { podeGerenciar: boolean }) {
  const { data: agentes, isLoading } = useAgentes()
  const { data: empresa } = useAgenteEmpresa()
  return (
    <Flex vertical gap={16}>
      <PainelEmpresa pode={podeGerenciar} />
      <Flex gap={16} wrap="wrap">
        {(agentes ?? []).map((a) => (
          <div key={a.codigo} style={{ flex: '1 1 420px', maxWidth: 640 }}>
            <AgenteCard agente={a} podeGerenciar={podeGerenciar} iaLigada={!!empresa?.iaHabilitada} />
          </div>
        ))}
        {isLoading && <Text type="secondary">Carregando…</Text>}
      </Flex>
    </Flex>
  )
}

function AbaPropostas({ podeDecidir }: { podeDecidir: boolean }) {
  const { message } = App.useApp()
  const [situacao, setSituacao] = useState<SituacaoProposta | undefined>('PENDENTE')
  const [pagina, setPagina] = useState(0)
  const [selecionadas, setSelecionadas] = useState<number[]>([])
  const { data, isLoading } = usePropostas(situacao, undefined, pagina)
  const aprovar = useAprovarProposta()
  const rejeitar = useRejeitarProposta()
  const reverter = useReverterProposta()
  const lote = useAprovarLote()

  const executar = async (acao: () => Promise<unknown>, ok: string) => {
    try {
      await acao()
      message.success(ok)
    } catch (e) {
      message.error(erroDe(e, 'Falha ao processar a proposta.'))
    }
  }

  const aprovarSelecionadas = async () => {
    try {
      const r = await lote.mutateAsync(selecionadas)
      setSelecionadas([])
      message.success(`${r.aplicadas} aplicada(s), ${r.falhas} com falha.`)
    } catch (e) {
      message.error(erroDe(e, 'Falha na aprovação em lote.'))
    }
  }

  return (
    <Card>
      <Flex gap={12} wrap="wrap" style={{ marginBottom: 16 }}>
        <Select
          allowClear
          placeholder="Situação"
          style={{ width: 200 }}
          value={situacao}
          onChange={(v) => {
            setSituacao(v)
            setPagina(0)
          }}
          options={Object.keys(COR_SITUACAO).map((s) => ({ value: s, label: s }))}
        />
        {podeDecidir && (
          <Popconfirm title={`Aprovar ${selecionadas.length} proposta(s)?`} onConfirm={aprovarSelecionadas} disabled={!selecionadas.length}>
            <Button disabled={!selecionadas.length} loading={lote.isPending}>
              Aprovar selecionadas
            </Button>
          </Popconfirm>
        )}
      </Flex>
      <Table<PropostaResponse>
        rowKey="id"
        loading={isLoading}
        dataSource={data?.conteudo ?? []}
        rowSelection={
          podeDecidir
            ? {
                selectedRowKeys: selecionadas,
                onChange: (k) => setSelecionadas(k as number[]),
                getCheckboxProps: (p) => ({ disabled: p.situacao !== 'PENDENTE' || !p.aplicavel }),
              }
            : undefined
        }
        pagination={{
          current: pagina + 1,
          pageSize: 10,
          total: data?.totalRegistros ?? 0,
          onChange: (p) => setPagina(p - 1),
          showTotal: (t) => `${t} proposta(s)`,
        }}
        expandable={{
          expandedRowRender: (p) => (
            <Flex gap={24} wrap="wrap">
              {p.temAnexo && <FotoProposta id={p.id} />}
              <div style={{ flex: 1, minWidth: 280 }}>
                {p.descricao && <Paragraph>{p.descricao}</Paragraph>}
                {p.evidencia && (
                  <Paragraph type="secondary" style={{ whiteSpace: 'pre-wrap' }}>
                    <strong>Evidência:</strong> {p.evidencia}
                  </Paragraph>
                )}
                {p.motivo && <Paragraph>Motivo: {p.motivo}</Paragraph>}
              </div>
            </Flex>
          ),
        }}
        columns={[
          { title: 'Agente', dataIndex: 'agente', width: 170 },
          { title: 'Proposta', dataIndex: 'titulo' },
          { title: 'Confiança', dataIndex: 'confianca', width: 120, render: (c: number) => `${Math.round(c * 100)}%` },
          { title: 'Criada', dataIndex: 'criadaEm', width: 140, render: (d: string) => dayjs(d).format('DD/MM/YYYY HH:mm') },
          { title: 'Situação', dataIndex: 'situacao', width: 130, render: (s: SituacaoProposta) => <Tag color={COR_SITUACAO[s]}>{s}</Tag> },
          {
            title: 'Ações',
            width: 240,
            render: (_, p) =>
              podeDecidir ? (
                <Space>
                  {p.aplicavel && (p.situacao === 'PENDENTE' || p.situacao === 'FALHOU') && (
                    <Button size="small" type="primary" onClick={() => executar(() => aprovar.mutateAsync(p.id), 'Proposta aplicada.')}>
                      Aprovar
                    </Button>
                  )}
                  {p.situacao === 'PENDENTE' && (
                    <Popconfirm title={p.aplicavel ? 'Rejeitar esta proposta?' : 'Dispensar este alerta?'} onConfirm={() => executar(() => rejeitar.mutateAsync({ id: p.id }), 'Proposta rejeitada.')}>
                      <Button size="small">{p.aplicavel ? 'Rejeitar' : 'Dispensar'}</Button>
                    </Popconfirm>
                  )}
                  {p.situacao === 'APLICADA' && (
                    <Popconfirm title="Desfazer o que foi aplicado?" onConfirm={() => executar(() => reverter.mutateAsync({ id: p.id }), 'Proposta revertida.')}>
                      <Button size="small" danger>
                        Reverter
                      </Button>
                    </Popconfirm>
                  )}
                </Space>
              ) : null,
          },
        ]}
      />
    </Card>
  )
}

function AbaExecucoes() {
  const [pagina, setPagina] = useState(0)
  const { data, isLoading } = useExecucoes(pagina)
  return (
    <Card>
      <Table<ExecucaoResponse>
        rowKey="id"
        loading={isLoading}
        dataSource={data?.conteudo ?? []}
        pagination={{ current: pagina + 1, pageSize: 10, total: data?.totalRegistros ?? 0, onChange: (p) => setPagina(p - 1) }}
        columns={[
          { title: 'Agente', dataIndex: 'agente' },
          { title: 'Início', dataIndex: 'inicio', render: (d: string) => dayjs(d).format('DD/MM/YYYY HH:mm') },
          { title: 'Situação', dataIndex: 'situacao', render: (s: string) => <Tag color={s === 'CONCLUIDA' ? 'green' : s === 'EXECUTANDO' ? 'blue' : 'red'}>{s}</Tag> },
          { title: 'Origem', dataIndex: 'origem' },
          { title: 'Modelo', dataIndex: 'perfilModelo' },
          { title: 'Analisados', dataIndex: 'itensAnalisados', align: 'right' },
          { title: 'Propostas', dataIndex: 'propostasGeradas', align: 'right' },
          { title: 'Tokens', align: 'right', render: (_, e) => (e.tokensEntrada + e.tokensSaida).toLocaleString('pt-BR') },
          { title: 'Resumo', render: (_, e) => e.erro ?? e.resumo ?? '—' },
        ]}
      />
    </Card>
  )
}

const EXEMPLOS = [
  'Quanto faturei neste mês comparado ao mês passado?',
  'Quais os 5 produtos mais vendidos do mês?',
  'Como meus clientes estão pagando?',
  'Qual o valor do meu estoque?',
]

function AbaPergunte() {
  const { message } = App.useApp()
  const { data: empresa } = useAgenteEmpresa()
  const perguntar = usePerguntarAoErp()
  const [texto, setTexto] = useState('')
  const enviar = async (pergunta: string) => {
    if (!pergunta.trim()) return
    try {
      await perguntar.mutateAsync(pergunta.trim())
    } catch (e) {
      message.error(erroDe(e, 'Não foi possível responder agora.'))
    }
  }
  return (
    <Card>
      {!empresa?.iaHabilitada && (
        <Alert
          type="info"
          showIcon
          style={{ marginBottom: 16 }}
          title="A IA está desligada para esta empresa"
          description="Habilite na aba Agentes para usar o Pergunte ao ERP."
        />
      )}
      <Paragraph type="secondary">
        Pergunte em português. A resposta usa só os dados que o seu usuário já pode ver nas telas; este assistente apenas consulta, não altera nada.
      </Paragraph>
      <Flex gap={8} wrap="wrap" style={{ marginBottom: 12 }}>
        {EXEMPLOS.map((e) => (
          <Tag key={e} style={{ cursor: 'pointer' }} onClick={() => setTexto(e)}>
            {e}
          </Tag>
        ))}
      </Flex>
      <Input.TextArea
        rows={3}
        maxLength={1000}
        value={texto}
        onChange={(e) => setTexto(e.target.value)}
        placeholder="Ex.: quanto vendi esta semana no PDV?"
      />
      <Button
        type="primary"
        style={{ marginTop: 12 }}
        loading={perguntar.isPending}
        disabled={!empresa?.iaHabilitada || !texto.trim()}
        onClick={() => enviar(texto)}
      >
        Perguntar
      </Button>
      {perguntar.isPending && <Paragraph type="secondary" style={{ marginTop: 12 }}>Consultando os dados… com o modelo local isto pode levar alguns instantes.</Paragraph>}
      {perguntar.data && (
        <Card size="small" style={{ marginTop: 16 }} title="Resposta">
          <Paragraph style={{ whiteSpace: 'pre-wrap' }}>{perguntar.data.resposta}</Paragraph>
          <Text type="secondary">
            Consultas: {perguntar.data.ferramentasUsadas.join(', ') || 'nenhuma'} · {(perguntar.data.tokensEntrada + perguntar.data.tokensSaida).toLocaleString('pt-BR')} tokens
          </Text>
        </Card>
      )}
    </Card>
  )
}

/** Central de Agentes de IA: o agente propõe, a empresa decide. Tudo que um agente muda passa por aqui. */
export default function CentralAgentesPage() {
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'AGENTES_GERENCIAR')
  const podeDecidir = hasAuthority(authorities, 'AGENTES_DECIDIR')
  return (
    <Flex vertical gap={16}>
      <Title level={3} style={{ margin: 0 }}>
        Central de Agentes
      </Title>
      <Tabs
        items={[
          { key: 'agentes', label: 'Agentes', children: <AbaAgentes podeGerenciar={podeGerenciar} /> },
          { key: 'pergunte', label: 'Pergunte ao ERP', children: <AbaPergunte /> },
          { key: 'estoque', label: 'Pergunte ao estoque', children: <PerguntarEstoque /> },
          { key: 'propostas', label: 'Propostas', children: <AbaPropostas podeDecidir={podeDecidir} /> },
          { key: 'execucoes', label: 'Execuções', children: <AbaExecucoes /> },
        ]}
      />
    </Flex>
  )
}
