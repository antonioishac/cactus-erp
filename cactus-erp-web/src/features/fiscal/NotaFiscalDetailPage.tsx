import { moeda } from '@shared/format/moeda'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { App, Alert, Breadcrumb, Button, Card, Descriptions, Flex, Popconfirm, Skeleton, Space, Table, Tag, Tooltip, Typography } from 'antd'
import { CloseCircleOutlined, DownloadOutlined, EditOutlined, FilePdfOutlined, RollbackOutlined, SendOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import { ClienteResumoCell, TransportadoraResumoCell } from './ResumoCells'
import { baixarDanfeNotaFiscal, baixarXmlCartaCorrecao, baixarXmlNotaFiscal } from './api'
import CancelarNotaFiscalModal from './modals/CancelarNotaFiscalModal'
import CartaCorrecaoModal from './modals/CartaCorrecaoModal'
import IntegracaoPendenteAviso from './IntegracaoPendenteAviso'
import OrientacaoSefazAviso from './OrientacaoSefazAviso'
import TransporteNotaFiscalCard from './TransporteNotaFiscalCard'
import { useCartasCorrecao, useDevolverNotaFiscal, useEmitirNotaFiscal, useNotaFiscal, useReprocessarIntegracaoNotaFiscal } from './queries'
import { AMBIENTE_FISCAL_LABEL, SITUACAO_NOTA_FISCAL_LABEL } from './types'
import type { CartaCorrecaoResponse, NotaFiscalEletronicaItemResponse } from './types'
import RegistroIndisponivel from '@shared/ui/RegistroIndisponivel'

const { Title } = Typography

const COR_SITUACAO: Record<string, string> = {
  RASCUNHO: 'default',
  ENVIADA: 'processing',
  AUTORIZADA: 'success',
  REJEITADA: 'error',
  DENEGADA: 'error',
  ERRO: 'error',
  CANCELADA: 'default',
}

/**
 * NF-e transmitida direto à SEFAZ pelo `fiscal-service` (sem ACBr Monitor). A
 * transmissão real ainda não foi exercitada contra a SEFAZ (falta certificado A1
 * de homologação, ver `BACKLOG.md`) — o XML gerado e assinado já é validado
 * contra o XSD oficial nos testes do backend.
 */
export default function NotaFiscalDetailPage() {
  const { id } = useParams<{ id: string }>()
  const notaId = Number(id)
  const navigate = useNavigate()
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const podeEmitir = hasAuthority(authorities, 'FISCAL_EMITIR')
  const podeGerenciar = hasAuthority(authorities, 'FISCAL_GERENCIAR')
  const [cancelarAberto, setCancelarAberto] = useState(false)
  const [cartaAberta, setCartaAberta] = useState(false)

  const { data: nota, isLoading, error: erroRegistro } = useNotaFiscal(notaId)
  const emitir = useEmitirNotaFiscal(notaId)
  const devolver = useDevolverNotaFiscal(notaId)
  const reprocessar = useReprocessarIntegracaoNotaFiscal(notaId)
  const { data: cartas = [] } = useCartasCorrecao(notaId)

  async function handleDevolver() {
    try {
      const criada = await devolver.mutateAsync()
      message.success('Rascunho de devolução criado. Confira e emita.')
      navigate(`/fiscal/notas-fiscais/${criada.id}`)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao gerar a devolução.')
    }
  }

  async function handleReprocessar() {
    try {
      const atualizada = await reprocessar.mutateAsync()
      // O endpoint responde 200 mesmo quando a falha persiste: o resultado vem em integracaoErro.
      if (atualizada.integracaoErro) message.warning('Ainda há pendência de estoque/financeiro.')
      else message.success('Estoque e financeiro atualizados.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao reprocessar.')
    }
  }

  async function handleEmitir() {
    try {
      await emitir.mutateAsync()
      message.success('Retorno da SEFAZ processado.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao emitir NF-e.')
    }
  }

  if (erroRegistro && !nota) return <RegistroIndisponivel erro={erroRegistro} voltarPara="/fiscal/notas-fiscais" />

  if (isLoading || !nota) {
    return (
      <Card>
        <Skeleton active paragraph={{ rows: 8 }} />
      </Card>
    )
  }

  // REJEITADA pode ser reenviada com o mesmo número depois de corrigir o cadastro (rejeição não consome numeração).
  const podeEmitirAgora = ['RASCUNHO', 'ERRO', 'REJEITADA', 'ENVIADA'].includes(nota.situacao) && podeEmitir
  const temXml = nota.situacao === 'AUTORIZADA' || nota.situacao === 'DENEGADA' || nota.situacao === 'CANCELADA'
  const podeCancelarAgora = nota.situacao === 'AUTORIZADA' && podeGerenciar

  async function handleBaixarXml() {
    try {
      await baixarXmlNotaFiscal(notaId)
    } catch {
      message.error('Não foi possível baixar o XML da NF-e.')
    }
  }

  return (
    <Flex vertical gap={16}>
      <Breadcrumb items={[{ title: <a onClick={() => navigate('/fiscal/notas-fiscais')}>Notas Fiscais</a> }, { title: `NF-e #${nota.id}` }]} />

      <Card>
        <Flex justify="space-between" align="center" wrap="wrap" gap={16}>
          <Space size="large">
            <Title level={4} style={{ margin: 0 }}>
              NF-e #{nota.id} — {nota.pedidoId ? `Pedido da loja #${nota.pedidoId}` : `Venda #${nota.vendaId}`}
            </Title>
            <Tag color={COR_SITUACAO[nota.situacao]}>{SITUACAO_NOTA_FISCAL_LABEL[nota.situacao]}</Tag>
          </Space>
          <Space>
            {temXml && (
              <Button icon={<DownloadOutlined />} onClick={handleBaixarXml}>
                Baixar XML
              </Button>
            )}
            {nota.situacao === 'AUTORIZADA' && (
              <Tooltip title={podeCancelarAgora ? undefined : 'Sem permissão (FISCAL_GERENCIAR)'}>
                <Button danger icon={<CloseCircleOutlined />} disabled={!podeCancelarAgora} onClick={() => setCancelarAberto(true)}>
                  Cancelar NF-e
                </Button>
              </Tooltip>
            )}
            {(nota.situacao === 'AUTORIZADA' || nota.situacao === 'CANCELADA') && (
              <Tooltip title="DANFE em PDF (canhoto, código de barras da chave e quadro de impostos)">
                <Button icon={<FilePdfOutlined />} onClick={() => baixarDanfeNotaFiscal(nota.id)}>
                  DANFE (PDF)
                </Button>
              </Tooltip>
            )}
            {nota.situacao === 'AUTORIZADA' && (
              <Tooltip title={podeGerenciar ? undefined : 'Sem permissão (FISCAL_GERENCIAR)'}>
                <Button icon={<EditOutlined />} disabled={!podeGerenciar} onClick={() => setCartaAberta(true)}>
                  Carta de correção
                </Button>
              </Tooltip>
            )}
            {nota.situacao === 'AUTORIZADA' && !nota.notaOrigemId && (
              <Popconfirm
                title="Gerar NF-e de devolução?"
                description="Cria um rascunho de entrada com todos os itens ainda não devolvidos."
                okText="Gerar"
                cancelText="Voltar"
                disabled={!podeEmitir}
                onConfirm={handleDevolver}
              >
                <Button icon={<RollbackOutlined />} disabled={!podeEmitir} loading={devolver.isPending}>
                  Devolução
                </Button>
              </Popconfirm>
            )}
            <Tooltip title={podeEmitirAgora ? undefined : 'Sem permissão, ou a nota já foi autorizada/denegada'}>
              <Button type="primary" icon={<SendOutlined />} disabled={!podeEmitirAgora} loading={emitir.isPending} onClick={handleEmitir}>
                {nota.situacao === 'RASCUNHO' ? 'Emitir' : 'Reenviar'}
              </Button>
            </Tooltip>
          </Space>
        </Flex>

        {nota.mensagemSefaz && (
          <Alert
            style={{ marginTop: 16 }}
            type={nota.situacao === 'AUTORIZADA' ? 'success' : nota.situacao === 'ERRO' || nota.situacao === 'DENEGADA' ? 'error' : 'warning'}
            title={nota.codigoStatusSefaz ? `Retorno da SEFAZ (cStat ${nota.codigoStatusSefaz})` : 'Retorno da SEFAZ'}
            description={
              <>
                {nota.mensagemSefaz}
                {nota.situacao !== 'AUTORIZADA' && <OrientacaoSefazAviso orientacao={nota.orientacao} />}
              </>
            }
            showIcon
          />
        )}

        <IntegracaoPendenteAviso
          erro={nota.integracaoErro}
          podeReprocessar={podeEmitir}
          carregando={reprocessar.isPending}
          onReprocessar={handleReprocessar}
        />

        <Descriptions column={3} style={{ marginTop: 16 }}>
          <Descriptions.Item label="Cliente">
            {nota.pedidoId ? 'Comprador da loja virtual' : <ClienteResumoCell clienteId={nota.clienteId} />}
          </Descriptions.Item>
          <Descriptions.Item label="Transportadora">
            {nota.transportadoraId ? <TransportadoraResumoCell transportadoraId={nota.transportadoraId} /> : '—'}
          </Descriptions.Item>
          <Descriptions.Item label="Ambiente">{nota.ambiente ? AMBIENTE_FISCAL_LABEL[nota.ambiente] : '—'}</Descriptions.Item>
          <Descriptions.Item label="Modelo/Série/Número">
            {nota.numero ? `${nota.modelo}/${nota.serie}/${nota.numero}` : '—'}
          </Descriptions.Item>
          <Descriptions.Item label="Data de emissão">
            {nota.dataEmissao ? dayjs(nota.dataEmissao).format('DD/MM/YYYY HH:mm') : '—'}
          </Descriptions.Item>
          <Descriptions.Item label="Total">
            <strong>{moeda(nota.valorTotal)}</strong>
          </Descriptions.Item>
          <Descriptions.Item label="Chave de acesso" span={2}>
            {nota.chaveAcesso || '—'}
          </Descriptions.Item>
          <Descriptions.Item label="Protocolo de autorização">{nota.protocoloAutorizacao || '—'}</Descriptions.Item>
          {nota.situacao === 'CANCELADA' && (
            <>
              <Descriptions.Item label="Protocolo de cancelamento">{nota.protocoloCancelamento || '—'}</Descriptions.Item>
              <Descriptions.Item label="Cancelada em">
                {nota.dataCancelamento ? dayjs(nota.dataCancelamento).format('DD/MM/YYYY HH:mm') : '—'}
              </Descriptions.Item>
              <Descriptions.Item label="Justificativa do cancelamento">{nota.justificativaCancelamento || '—'}</Descriptions.Item>
            </>
          )}
        </Descriptions>
      </Card>

      <TransporteNotaFiscalCard nota={nota} />

      <CancelarNotaFiscalModal open={cancelarAberto} notaId={nota.id} onClose={() => setCancelarAberto(false)} />

      <CartaCorrecaoModal open={cartaAberta} notaId={nota.id} onClose={() => setCartaAberta(false)} />

      {cartas.length > 0 && (
        <Card title="Cartas de correção">
          <Table<CartaCorrecaoResponse>
            rowKey="id"
            dataSource={cartas}
            pagination={false}
            columns={[
              { title: 'Seq.', dataIndex: 'sequencia', width: 60 },
              { title: 'Correção', dataIndex: 'texto' },
              {
                title: 'Situação',
                dataIndex: 'situacao',
                width: 120,
                render: (v: CartaCorrecaoResponse['situacao']) => <Tag color={v === 'HOMOLOGADA' ? 'success' : 'error'}>{v === 'HOMOLOGADA' ? 'Homologada' : 'Rejeitada'}</Tag>,
              },
              { title: 'Protocolo', dataIndex: 'protocolo', render: (v?: string) => v || '—' },
              { title: 'Retorno da SEFAZ', dataIndex: 'mensagemSefaz', render: (v?: string) => v || '—' },
              {
                title: 'Registrada em',
                key: 'data',
                width: 150,
                render: (_, c) => dayjs(c.dataRegistro ?? c.dataCriacao).format('DD/MM/YYYY HH:mm'),
              },
              {
                title: '',
                key: 'xml',
                width: 60,
                render: (_, c) => <Button type="link" icon={<DownloadOutlined />} aria-label="Baixar XML da carta" onClick={() => baixarXmlCartaCorrecao(nota.id, c.id)} />,
              },
            ]}
          />
        </Card>
      )}

      <Card title="Itens">
        <Table<NotaFiscalEletronicaItemResponse>
          rowKey="id"
          dataSource={nota.itens}
          pagination={false}
          columns={[
            { title: 'Nº', dataIndex: 'numeroItem', width: 50 },
            { title: 'Produto', key: 'produto', render: (_, item) => <ProdutoResumoCell produtoId={item.produtoId} /> },
            { title: 'NCM', dataIndex: 'ncm', render: (v?: string) => v || '—' },
            { title: 'CFOP', dataIndex: 'cfop', render: (v?: string) => v || '—' },
            { title: 'CST/CSOSN', key: 'cst', render: (_, item) => item.cstIcms || item.csosn || '—' },
            { title: 'Quantidade', dataIndex: 'quantidade', align: 'right' },
            { title: 'Valor unitário', dataIndex: 'valorUnitario', align: 'right', render: (v: number) => moeda(v) },
            { title: 'Valor total', dataIndex: 'valorTotal', align: 'right', render: (v: number) => moeda(v) },
          ]}
        />
      </Card>
    </Flex>
  )
}
