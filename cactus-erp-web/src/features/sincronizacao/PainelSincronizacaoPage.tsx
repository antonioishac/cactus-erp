import { useMemo } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Col, Empty, Flex, Popconfirm, Row, Table, Tag, Tooltip, Typography } from 'antd'
import {
  ArrowRightOutlined,
  CheckCircleOutlined,
  CloudSyncOutlined,
  ExclamationCircleOutlined,
  HourglassOutlined,
  ReloadOutlined,
} from '@ant-design/icons'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { BarraSegmentada } from '@features/dashboard/graficos'
import { useLotesSincronizacao, useRegistrosSincronizacao, useReprocessarRegistro } from './queries'
import { TIPO_REGISTRO_LABEL } from './types'
import type { StatusRegistroSincronizacao, TipoRegistroSincronizacao } from './types'

const { Title, Text, Paragraph } = Typography
const AMOSTRA = 500

function useContagem(status: StatusRegistroSincronizacao) {
  const { data, isLoading, isError } = useRegistrosSincronizacao({ status }, 0, 1)
  return { total: data?.totalRegistros ?? 0, isLoading, isError }
}

function Indicador({ titulo, valor, detalhe, cor, icone }: { titulo: string; valor: number; detalhe: string; cor: string; icone: React.ReactNode }) {
  return (
    <Card style={{ height: '100%', borderTop: `3px solid ${cor}` }} styles={{ body: { padding: 16 } }}>
      <Flex justify="space-between" align="center">
        <Text type="secondary">{titulo}</Text>
        <span style={{ color: cor, fontSize: 18 }}>{icone}</span>
      </Flex>
      <div style={{ fontSize: 28, fontWeight: 700, lineHeight: 1.3 }}>{valor.toLocaleString('pt-BR')}</div>
      <Text type="secondary" style={{ fontSize: 12.5 }}>
        {detalhe}
      </Text>
    </Card>
  )
}

function tempoRelativo(iso: string) {
  const min = dayjs().diff(dayjs(iso), 'minute')
  if (min < 1) return 'agora há pouco'
  if (min < 60) return `há ${min} min`
  if (min < 1440) return `há ${Math.floor(min / 60)} h`
  return `há ${Math.floor(min / 1440)} dia(s)`
}

function ComoFunciona() {
  const caixa = (titulo: string, itens: string, cor: string) => (
    <div style={{ flex: 1, minWidth: 220, border: `1px solid ${cor}55`, background: `${cor}12`, borderRadius: 12, padding: 12 }}>
      <Text strong style={{ color: cor }}>
        {titulo}
      </Text>
      <div style={{ fontSize: 13, marginTop: 2 }}>{itens}</div>
    </div>
  )
  return (
    <Card title="Como a sincronização funciona">
      <Paragraph style={{ marginBottom: 12 }}>
        O <strong>ERP</strong> é a retaguarda e o <strong>PDV</strong> é o caixa. Os dois conversam nos dois sentidos, sempre por iniciativa do caixa: ele pergunta o que mudou e
        envia o que aconteceu. Se a internet cair, o caixa continua vendendo e envia tudo depois, sem perder nada.
      </Paragraph>
      <Flex gap={12} align="stretch" wrap="wrap">
        {caixa('ERP → PDV  (o caixa busca)', 'Produtos, preços, clientes, formas de pagamento e saldos de estoque.', '#047857')}
        <Flex align="center" style={{ fontSize: 20, opacity: 0.5 }}>
          <ArrowRightOutlined />
        </Flex>
        {caixa('PDV → ERP  (o caixa envia)', 'Abertura de caixa, vendas, sangrias, devoluções e baixas de estoque. É o que aparece nesta tela.', '#0EA5E9')}
      </Flex>
      <Paragraph type="secondary" style={{ margin: '12px 0 0', fontSize: 12.5 }}>
        Cada envio passa por quatro etapas: <Tag>Recebido</Tag>
        <Tag color="processing">Publicado</Tag>
        <Tag color="success">Processado</Tag> — ou <Tag color="error">Erro</Tag> quando o ERP não conseguiu aplicar (ex.: cadastro incompleto). Um registro com erro pode ser reenviado
        depois de corrigido o cadastro.
      </Paragraph>
    </Card>
  )
}

export default function PainelSincronizacaoPage() {
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeGerenciar = hasAuthority(authorities, 'SINCRONIZACAO_GERENCIAR')
  const reprocessar = useReprocessarRegistro()
  const queryClient = useQueryClient()

  const processados = useContagem('PROCESSADO')
  const publicados = useContagem('PUBLICADO')
  const recebidos = useContagem('RECEBIDO')
  const erros = useContagem('ERRO')
  const emAndamento = publicados.total + recebidos.total
  const total = processados.total + emAndamento + erros.total

  const lotes = useLotesSincronizacao({}, 0, AMOSTRA)
  const registros = useRegistrosSincronizacao({}, 0, AMOSTRA)
  const comErro = useRegistrosSincronizacao({ status: 'ERRO' }, 0, 10)

  const porCaixa = useMemo(() => {
    const mapa = new Map<string, { chave: string; loja: number; dispositivo: string; ultimo: string; lotes: number; aceitos: number; rejeitados: number }>()
    for (const l of lotes.data?.conteudo ?? []) {
      const chave = `${l.lojaId}|${l.dispositivoId}`
      const atual = mapa.get(chave) ?? { chave, loja: l.lojaId, dispositivo: l.dispositivoId, ultimo: l.dataCriacao, lotes: 0, aceitos: 0, rejeitados: 0 }
      atual.lotes += 1
      atual.aceitos += l.totalAceitos
      atual.rejeitados += l.totalRejeitados
      if (l.dataCriacao > atual.ultimo) atual.ultimo = l.dataCriacao
      mapa.set(chave, atual)
    }
    return [...mapa.values()].sort((a, b) => b.ultimo.localeCompare(a.ultimo))
  }, [lotes.data])

  const porTipo = useMemo(() => {
    const mapa = new Map<TipoRegistroSincronizacao, Record<StatusRegistroSincronizacao, number>>()
    for (const r of registros.data?.conteudo ?? []) {
      const linha = mapa.get(r.tipoRegistro) ?? { RECEBIDO: 0, PUBLICADO: 0, PROCESSADO: 0, ERRO: 0 }
      linha[r.status] += 1
      mapa.set(r.tipoRegistro, linha)
    }
    return [...mapa.entries()].map(([tipo, c]) => ({ tipo, ...c, total: c.RECEBIDO + c.PUBLICADO + c.PROCESSADO + c.ERRO })).sort((a, b) => b.total - a.total)
  }, [registros.data])

  async function reenviar(id: number) {
    try {
      await reprocessar.mutateAsync(id)
      message.success('Registro devolvido para a fila de processamento.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao reprocessar.')
    }
  }

  const saudavel = erros.total === 0
  const carregando = processados.isLoading || erros.isLoading

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap gap={8}>
        <div>
          <Title level={3} style={{ margin: 0 }}>
            Sincronização com o PDV
          </Title>
          <Text type="secondary">Acompanhamento do que os caixas enviaram ao ERP</Text>
        </div>
        <Button icon={<ReloadOutlined />} onClick={() => {
            void queryClient.invalidateQueries({ queryKey: ['sincronizacao-registros'] })
            void queryClient.invalidateQueries({ queryKey: ['sincronizacao-lotes'] })
          }}>
          Atualizar
        </Button>
      </Flex>

      {!carregando && (
        <Alert
          showIcon
          type={saudavel ? 'success' : 'error'}
          title={saudavel ? 'Tudo certo: nenhum envio com erro.' : `${erros.total} envio(s) com erro precisam de atenção.`}
          description={
            saudavel
              ? emAndamento > 0
                ? `${emAndamento} envio(s) ainda em processamento — normal logo após o caixa enviar.`
                : 'Todo o movimento enviado pelos caixas já foi aplicado no ERP.'
              : 'Veja a lista abaixo: cada erro mostra o motivo. Depois de corrigir o cadastro, use "Reenviar".'
          }
        />
      )}

      <ComoFunciona />

      <Row gutter={[16, 16]}>
        <Col xs={24} sm={12} xl={6}>
          <Indicador titulo="Total enviado pelos caixas" valor={total} detalhe="registros recebidos pelo ERP" cor="#0EA5E9" icone={<CloudSyncOutlined />} />
        </Col>
        <Col xs={24} sm={12} xl={6}>
          <Indicador titulo="Processados" valor={processados.total} detalhe="já aplicados no ERP" cor="#047857" icone={<CheckCircleOutlined />} />
        </Col>
        <Col xs={24} sm={12} xl={6}>
          <Indicador titulo="Em andamento" valor={emAndamento} detalhe="recebidos ou na fila" cor="#F59E0B" icone={<HourglassOutlined />} />
        </Col>
        <Col xs={24} sm={12} xl={6}>
          <Indicador titulo="Com erro" valor={erros.total} detalhe="precisam de correção" cor="#EF4444" icone={<ExclamationCircleOutlined />} />
        </Col>
      </Row>

      <Card title="Situação geral" styles={{ body: { paddingTop: 12 } }}>
        <BarraSegmentada
          partes={[
            { nome: 'Processados', valor: processados.total, cor: '#047857' },
            { nome: 'Publicados', valor: publicados.total, cor: '#0EA5E9' },
            { nome: 'Recebidos', valor: recebidos.total, cor: '#F59E0B' },
            { nome: 'Com erro', valor: erros.total, cor: '#EF4444' },
          ]}
        />
      </Card>

      <Row gutter={[16, 16]}>
        <Col xs={24} xl={14}>
          <Card title="Caixas conectados" extra={<Text type="secondary">últimos {AMOSTRA} lotes</Text>} style={{ height: '100%' }}>
            <Table
              size="small"
              rowKey="chave"
              loading={lotes.isLoading}
              pagination={false}
              locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Nenhum caixa enviou dados ainda" /> }}
              dataSource={porCaixa}
              columns={[
                { title: 'Caixa', dataIndex: 'dispositivo', render: (v: string, r) => <span>{v} <Text type="secondary">· loja {r.loja}</Text></span> },
                {
                  title: 'Último envio',
                  dataIndex: 'ultimo',
                  render: (v: string) => {
                    const min = dayjs().diff(dayjs(v), 'minute')
                    return (
                      <Tooltip title={dayjs(v).format('DD/MM/YYYY HH:mm:ss')}>
                        <Tag color={min < 60 ? 'success' : min < 1440 ? 'processing' : 'warning'} bordered={false}>
                          {tempoRelativo(v)}
                        </Tag>
                      </Tooltip>
                    )
                  },
                },
                { title: 'Lotes', dataIndex: 'lotes', align: 'right' },
                { title: 'Aceitos', dataIndex: 'aceitos', align: 'right' },
                {
                  title: 'Recusados',
                  dataIndex: 'rejeitados',
                  align: 'right',
                  render: (v: number) => (v > 0 ? <Tag color="error">{v}</Tag> : <Text type="secondary">0</Text>),
                },
              ]}
            />
            <Text type="secondary" style={{ fontSize: 12 }}>
              "Recusado" = o ERP rejeitou o formato do registro na chegada; o caixa corrige e reenvia sozinho.
            </Text>
          </Card>
        </Col>
        <Col xs={24} xl={10}>
          <Card title="O que está sendo enviado" extra={<Text type="secondary">últimos {AMOSTRA} registros</Text>} style={{ height: '100%' }}>
            <Table
              size="small"
              rowKey="tipo"
              loading={registros.isLoading}
              pagination={false}
              locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Sem registros" /> }}
              dataSource={porTipo}
              columns={[
                { title: 'Tipo', dataIndex: 'tipo', render: (v: TipoRegistroSincronizacao) => TIPO_REGISTRO_LABEL[v] ?? v },
                { title: 'Total', dataIndex: 'total', align: 'right' },
                { title: 'OK', dataIndex: 'PROCESSADO', align: 'right', render: (v: number) => <Text style={{ color: '#047857' }}>{v}</Text> },
                {
                  title: 'Pendentes',
                  align: 'right',
                  render: (_: unknown, r) => r.RECEBIDO + r.PUBLICADO,
                },
                { title: 'Erro', dataIndex: 'ERRO', align: 'right', render: (v: number) => (v > 0 ? <Tag color="error">{v}</Tag> : <Text type="secondary">0</Text>) },
              ]}
            />
          </Card>
        </Col>
      </Row>

      <Card title="Envios com erro" extra={<Text type="secondary">mais recentes</Text>}>
        <Table
          size="small"
          rowKey="id"
          loading={comErro.isLoading}
          pagination={false}
          locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Nenhum envio com erro" /> }}
          dataSource={comErro.data?.conteudo ?? []}
          columns={[
            { title: 'Tipo', dataIndex: 'tipoRegistro', render: (v: TipoRegistroSincronizacao) => TIPO_REGISTRO_LABEL[v] ?? v },
            { title: 'Caixa', dataIndex: 'dispositivoId' },
            { title: 'Origem', dataIndex: 'idOrigem' },
            { title: 'Tentativas', dataIndex: 'tentativas', align: 'right' },
            { title: 'Motivo', dataIndex: 'motivoErro', render: (v?: string) => <Text type="danger">{v ?? '—'}</Text> },
            { title: 'Quando', dataIndex: 'dataAtualizacao', render: (v: string) => tempoRelativo(v) },
            {
              title: '',
              render: (_: unknown, r) => (
                <Popconfirm title="Reenviar este registro para processamento?" onConfirm={() => reenviar(r.id)} okText="Reenviar" cancelText="Cancelar" disabled={!podeGerenciar}>
                  <Tooltip title={podeGerenciar ? undefined : 'Exige a permissão SINCRONIZACAO_GERENCIAR'}>
                    <Button size="small" disabled={!podeGerenciar}>
                      Reenviar
                    </Button>
                  </Tooltip>
                </Popconfirm>
              ),
            },
          ]}
        />
      </Card>
    </Flex>
  )
}
