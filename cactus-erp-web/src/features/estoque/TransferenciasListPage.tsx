import { useState } from 'react'
import { App, Button, Card, Flex, Form, Input, InputNumber, Modal, Popconfirm, Select, Space, Table, Tag, Tooltip, Typography } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import NovaTransferenciaModal from './modals/NovaTransferenciaModal'
import {
  useAvancarDocumentoTransferencia,
  useAvancarTransferencia,
  useCancelarTransferencia,
  useDepositosAtivos,
  useEnviarTransferencia,
  useReceberTransferencia,
  useTransferencias,
} from './queries'
import { SITUACAO_TRANSFERENCIA_LABEL } from './types'
import type { AcaoDocumentoTransferencia, TransferenciaEstoqueResponse } from './types'

const { Title } = Typography
const TAMANHO_PAGINA = 10

const COR_SITUACAO: Record<string, string> = {
  SOLICITADA: 'default',
  APROVADA: 'warning',
  SEPARADA: 'warning',
  EM_TRANSITO: 'processing',
  CONCLUIDA: 'success',
  CANCELADA: 'error',
}

/**
 * Sem depósito selecionado lista tudo que sai ou chega na empresa ativa. As ações de origem (aprovar, separar,
 * enviar, cancelar) e de destino (receber) aparecem conforme o depósito seja da empresa ativa.
 */
export default function TransferenciasListPage() {
  const { message } = App.useApp()
  const { empresaAtivaId, authorities } = useAuth()
  const podeTransferir = hasAuthority(authorities, 'ESTOQUE_TRANSFERIR')
  const [depositoId, setDepositoId] = useState<number | undefined>(undefined)
  const [pagina, setPagina] = useState(0)
  const [modalAberto, setModalAberto] = useState(false)

  const { data: depositos } = useDepositosAtivos(empresaAtivaId ?? undefined)
  const { data, isLoading, isPlaceholderData } = useTransferencias(depositoId, pagina, TAMANHO_PAGINA)
  const enviar = useEnviarTransferencia()
  const receber = useReceberTransferencia()
  const cancelar = useCancelarTransferencia()

  const avancar = useAvancarTransferencia()
  const avancarDocumento = useAvancarDocumentoTransferencia()
  const meus = new Set(depositos?.map((d) => d.id))
  const [recebendo, setRecebendo] = useState<TransferenciaEstoqueResponse>()
  const [conferencia] = Form.useForm<{ quantidadeRecebida: number; motivoDivergencia?: string }>()

  async function confirmarRecebimento() {
    const valores = await conferencia.validateFields()
    try {
      await receber.mutateAsync({ id: recebendo!.id, ...valores })
      message.success('Recebimento registrado.')
      setRecebendo(undefined)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao receber transferência.')
    }
  }

  async function executarDocumento(documentoId: number, acao: AcaoDocumentoTransferencia) {
    try {
      const linhas = await avancarDocumento.mutateAsync({ documentoId, acao })
      message.success(`Documento ${documentoId} atualizado (${linhas.length} item(ns)).`)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao atualizar o documento.')
    }
  }

  // linha de um documento: aprovar/separar/enviar/cancelar valem para o documento inteiro
  async function executar(acao: 'aprovar' | 'separar' | 'enviar' | 'cancelar', transferencia: TransferenciaEstoqueResponse) {
    const { id, documentoId } = transferencia
    if (documentoId) return executarDocumento(documentoId, acao)
    try {
      if (acao === 'enviar') await enviar.mutateAsync(id)
      if (acao === 'aprovar' || acao === 'separar') await avancar.mutateAsync({ id, acao })
      if (acao === 'cancelar') await cancelar.mutateAsync(id)
      message.success('Transferência atualizada com sucesso.')
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao atualizar transferência.')
    }
  }

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center">
        <Title level={3} style={{ margin: 0 }}>
          Transferências entre Depósitos
        </Title>
        <Tooltip title={podeTransferir ? undefined : 'Você não tem permissão para transferir estoque'}>
          <Button type="primary" icon={<PlusOutlined />} disabled={!podeTransferir} onClick={() => setModalAberto(true)}>
            Nova Transferência
          </Button>
        </Tooltip>
      </Flex>

      <Card>
        <Flex gap={12} wrap="wrap" style={{ marginBottom: 16 }}>
          <Select
            style={{ width: 280 }}
            placeholder="Todos os depósitos"
            allowClear
            value={depositoId}
            options={depositos?.map((d) => ({ value: d.id, label: d.nome }))}
            onChange={(valor) => {
              setDepositoId(valor)
              setPagina(0)
            }}
          />
        </Flex>

        <Table<TransferenciaEstoqueResponse>
          rowKey="id"
          loading={isLoading || isPlaceholderData}
          dataSource={data?.conteudo ?? []}
          pagination={{
            current: pagina + 1,
            pageSize: TAMANHO_PAGINA,
            total: data?.totalRegistros ?? 0,
            onChange: (novaPagina) => setPagina(novaPagina - 1),
            showTotal: (total) => `${total} transferência(s)`,
          }}
          columns={[
            { title: 'Documento', dataIndex: 'documentoId', width: 110, render: (v?: number) => (v ? `#${v}` : '—') },
            {
              title: 'Produto',
              key: 'produto',
              render: (_, t) => (
                <>
                  <ProdutoResumoCell produtoId={t.produtoId} />
                  {t.loteCodigo && <div>Lote {t.loteCodigo}</div>}
                </>
              ),
            },
            { title: 'Origem', dataIndex: 'depositoOrigemNome' },
            { title: 'Destino', dataIndex: 'depositoDestinoNome' },
            { title: 'Quantidade', dataIndex: 'quantidade', align: 'right' },
            {
              title: 'Recebida',
              key: 'recebida',
              align: 'right',
              render: (_, t) =>
                t.quantidadeRecebida != null && t.quantidadeRecebida < t.quantidade ? (
                  <Tooltip title={t.motivoDivergencia}>
                    <Tag color="error">{t.quantidadeRecebida} (divergência)</Tag>
                  </Tooltip>
                ) : (
                  (t.quantidadeRecebida ?? '—')
                ),
            },
            {
              title: 'Situação',
              dataIndex: 'situacao',
              render: (situacao: keyof typeof SITUACAO_TRANSFERENCIA_LABEL) => (
                <Tag color={COR_SITUACAO[situacao]}>{SITUACAO_TRANSFERENCIA_LABEL[situacao]}</Tag>
              ),
            },
            {
              title: 'Envio',
              dataIndex: 'dataEnvio',
              render: (v?: string) => (v ? dayjs(v).format('DD/MM/YYYY HH:mm') : '—'),
            },
            {
              title: 'Recebimento',
              dataIndex: 'dataRecebimento',
              render: (v?: string) => (v ? dayjs(v).format('DD/MM/YYYY HH:mm') : '—'),
            },
            ...(podeTransferir
              ? [
                  {
                    title: 'Ações',
                    key: 'acoes',
                    render: (_: unknown, t: TransferenciaEstoqueResponse) => (
                      <Space>
                        {meus.has(t.depositoOrigemId) && t.situacao === 'SOLICITADA' && (
                          <Button size="small" onClick={() => executar('aprovar', t)}>
                            Aprovar{t.documentoId ? ' documento' : ''}
                          </Button>
                        )}
                        {meus.has(t.depositoOrigemId) && t.situacao === 'APROVADA' && (
                          <Button size="small" onClick={() => executar('separar', t)}>
                            Separar{t.documentoId ? ' documento' : ''}
                          </Button>
                        )}
                        {meus.has(t.depositoOrigemId) && t.situacao === 'SEPARADA' && (
                          <Button size="small" onClick={() => executar('enviar', t)}>
                            Enviar{t.documentoId ? ' documento' : ''}
                          </Button>
                        )}
                        {meus.has(t.depositoDestinoId) && t.situacao === 'EM_TRANSITO' && (
                          <Button
                            size="small"
                            type="primary"
                            onClick={() => {
                              conferencia.setFieldsValue({ quantidadeRecebida: t.quantidade, motivoDivergencia: undefined })
                              setRecebendo(t)
                            }}
                          >
                            Receber
                          </Button>
                        )}
                        {t.documentoId && meus.has(t.depositoDestinoId) && t.situacao === 'EM_TRANSITO' && (
                          <Popconfirm
                            title="Receber todos os itens em trânsito com a quantidade enviada?"
                            description="Para registrar falta, receba o item com divergência antes."
                            onConfirm={() => executarDocumento(t.documentoId!, 'receber')}
                          >
                            <Button size="small">Receber documento</Button>
                          </Popconfirm>
                        )}
                        {meus.has(t.depositoOrigemId) && ['SOLICITADA', 'APROVADA', 'SEPARADA'].includes(t.situacao) && (
                          <Popconfirm
                            title={t.documentoId ? 'Cancelar o documento inteiro?' : 'Cancelar esta transferência?'}
                            onConfirm={() => executar('cancelar', t)}
                          >
                            <Button size="small" danger>
                              Cancelar{t.documentoId ? ' documento' : ''}
                            </Button>
                          </Popconfirm>
                        )}
                      </Space>
                    ),
                  },
                ]
              : []),
          ]}
        />
      </Card>

      <Modal
        title="Conferir recebimento"
        open={recebendo !== undefined}
        onCancel={() => setRecebendo(undefined)}
        onOk={confirmarRecebimento}
        okText="Confirmar"
        cancelText="Voltar"
        confirmLoading={receber.isPending}
        forceRender
      >
        <Form form={conferencia} name="conferenciaTransferenciaForm" layout="vertical">
          <Form.Item
            name="quantidadeRecebida"
            label={`Quantidade recebida (enviada: ${recebendo?.quantidade ?? ''})`}
            rules={[{ required: true, message: 'Informe a quantidade' }]}
          >
            <InputNumber<number> style={{ width: '100%' }} min={0} max={recebendo?.quantidade} precision={3} />
          </Form.Item>
          <Form.Item name="motivoDivergencia" label="Motivo da divergência (obrigatório se faltar)" rules={[{ max: 250 }]}>
            <Input.TextArea rows={2} maxLength={250} />
          </Form.Item>
        </Form>
      </Modal>

      <NovaTransferenciaModal open={modalAberto} onClose={() => setModalAberto(false)} />
    </Flex>
  )
}
