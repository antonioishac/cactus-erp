import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { Alert, App, Button, Card, Checkbox, DatePicker, Descriptions, Flex, Form, InputNumber, Modal, Popconfirm, Select, Skeleton, Space, Table, Tag, Typography } from 'antd'
import { ArrowLeftOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useManifestarDfe } from '@features/fiscal/dfeQueries'
import { moeda } from '@shared/format/moeda'
import EtiquetasModal from '@shared/etiquetas/EtiquetasModal'
import AsyncSelect from '@shared/ui/AsyncSelect'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import ModalLotesNfe from './ModalLotesNfe'
import { useBuscaProdutosParaSelecao, useDepositosAtivos, usePedidos } from './queries'
import {
  COR_SITUACAO_IMPORTACAO,
  SITUACAO_IMPORTACAO_LABEL,
  useConfirmarImportacao,
  useDescartarImportacao,
  useEstornarImportacao,
  useImportacaoNfe,
  useRevincular,
  useVincularItem,
  useVincularPedido,
  type ImportacaoNfe,
  type ItemImportacaoNfe,
} from './importacaoNfe'
import RegistroIndisponivel from '@shared/ui/RegistroIndisponivel'

const { Title, Text } = Typography

const quantidade = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 6 })

function mensagemDe(erro: unknown) {
  return erro instanceof Error ? erro.message : 'Falha na operação.'
}

/** Cadastro assistido: abre o formulário já preenchido com os dados da nota e volta para a conferência. */
function prefillFornecedor(importacao: ImportacaoNfe) {
  const e = importacao.emitente
  const juridica = e.documento.length === 14
  return {
    tipoPessoa: juridica ? 'JURIDICA' : 'FISICA',
    nome: e.nome ?? '',
    nomeFantasia: e.fantasia ?? undefined,
    cnpj: juridica ? e.documento : undefined,
    cpf: juridica ? undefined : e.documento,
    inscricaoEstadual: e.ie ?? undefined,
    enderecos: [
      {
        logradouro: e.logradouro ?? undefined,
        numero: e.numero ?? undefined,
        bairro: e.bairro ?? undefined,
        cep: e.cep ?? undefined,
        municipio: e.municipio ?? undefined,
        uf: e.uf ?? undefined,
        codigoIbgeMunicipio: e.codigoIbge ? Number(e.codigoIbge) : undefined,
        principal: true,
        entrega: false,
        cobranca: false,
        correspondencia: false,
      },
    ],
  }
}

function LinhaVinculo({ importacaoId, item }: { importacaoId: number; item: ItemImportacaoNfe }) {
  const { message } = App.useApp()
  const [termo, setTermo] = useState<string>()
  const [produtoId, setProdutoId] = useState(item.produtoId ?? undefined)
  const [fator, setFator] = useState<number>(item.fatorConversao)
  const { data: produtos, isLoading } = useBuscaProdutosParaSelecao(termo)
  const vincular = useVincularItem(importacaoId)
  const alterado = produtoId !== (item.produtoId ?? undefined) || fator !== item.fatorConversao

  return (
    <Flex vertical gap={4}>
      {item.produtoId && <ProdutoResumoCell produtoId={item.produtoId} />}
      <Space wrap>
        <AsyncSelect
          style={{ width: 260 }}
          placeholder="Buscar produto"
          opcoes={produtos}
          carregando={isLoading}
          termo={termo}
          onTermoChange={setTermo}
          toOption={(p) => ({ value: p.id, label: p.nome })}
          value={produtoId}
          labelValorAtual={item.produtoId ? `Produto #${item.produtoId}` : undefined}
          onChange={setProdutoId}
        />
        <Space.Compact>
          <Space.Addon>1 {item.unidade} =</Space.Addon>
          <InputNumber
            style={{ width: 170 }}
            min={0.000001}
            value={fator}
            onChange={(v) => setFator(v ?? 1)}
          />
        </Space.Compact>
        {alterado && produtoId && (
          <Button
            type="primary"
            size="small"
            loading={vincular.isPending}
            onClick={() =>
              vincular.mutate({ itemId: item.id, produtoId, fatorConversao: fator }, { onError: (e) => message.error(mensagemDe(e)) })
            }
          >
            Vincular
          </Button>
        )}
      </Space>
    </Flex>
  )
}

interface FormConfirmacao {
  depositoId: number
  dataRecebimento: dayjs.Dayjs
  gerarContasPagar: boolean
  parcelas: { dataVencimento: dayjs.Dayjs; valor: number }[]
  incluirIpiNoCusto: boolean
  incluirStNoCusto: boolean
  atualizarPrecoCompra: boolean
  aceitarDivergencias: boolean
}

function ModalConfirmar({ importacao, onClose }: { importacao: ImportacaoNfe; onClose: () => void }) {
  const { message } = App.useApp()
  const [form] = Form.useForm<FormConfirmacao>()
  const { data: depositos } = useDepositosAtivos(importacao.empresaId)
  const confirmar = useConfirmarImportacao(importacao.id)
  const gerar = Form.useWatch('gerarContasPagar', form) ?? true

  async function handleOk() {
    const v = await form.validateFields()
    try {
      await confirmar.mutateAsync({
        ...v,
        dataRecebimento: v.dataRecebimento.format('YYYY-MM-DD'),
        parcelas: v.gerarContasPagar
          ? v.parcelas.map((p) => ({ valor: p.valor, dataVencimento: p.dataVencimento.format('YYYY-MM-DD') }))
          : undefined,
        aceitarDivergencias: v.aceitarDivergencias ?? false,
      })
      message.success('Entrada confirmada.')
      onClose()
    } catch (erro) {
      message.error(mensagemDe(erro))
    }
  }

  return (
    <Modal open title="Confirmar entrada" okText="Confirmar entrada" onOk={handleOk} onCancel={onClose} confirmLoading={confirmar.isPending}>
      <Form
        form={form}
        layout="vertical"
        initialValues={{
          dataRecebimento: dayjs(),
          gerarContasPagar: true,
          incluirIpiNoCusto: true,
          incluirStNoCusto: true,
          atualizarPrecoCompra: true,
          parcelas: importacao.duplicatas.map((d) => ({ dataVencimento: dayjs(d.dataVencimento), valor: d.valor })),
        }}
      >
        <Form.Item name="depositoId" label="Depósito" rules={[{ required: true, message: 'Selecione o depósito' }]}>
          <Select options={depositos?.map((d) => ({ value: d.id, label: d.nome }))} />
        </Form.Item>
        <Form.Item name="dataRecebimento" label="Data do recebimento" rules={[{ required: true }]}>
          <DatePicker format="DD/MM/YYYY" style={{ width: '100%' }} />
        </Form.Item>
        <Form.Item name="gerarContasPagar" valuePropName="checked" style={{ marginBottom: 4 }}>
          <Checkbox>Gerar contas a pagar</Checkbox>
        </Form.Item>
        {gerar && (
          <Form.List name="parcelas">
            {(campos, { add, remove }) => (
              <Flex vertical gap={8} style={{ marginBottom: 16 }}>
                {campos.map((campo) => (
                  <Space key={campo.key} align="start">
                    <Form.Item name={[campo.name, 'dataVencimento']} rules={[{ required: true, message: 'Vencimento' }]} noStyle>
                      <DatePicker format="DD/MM/YYYY" placeholder="Vencimento" />
                    </Form.Item>
                    <Space.Compact>
                      <Space.Addon>R$</Space.Addon>
                      <Form.Item name={[campo.name, 'valor']} rules={[{ required: true, message: 'Valor' }]} noStyle>
                        <InputNumber min={0.01} precision={2} />
                      </Form.Item>
                    </Space.Compact>
                    <Button type="link" onClick={() => remove(campo.name)}>
                      Remover
                    </Button>
                  </Space>
                ))}
                <Button onClick={() => add()}>Adicionar parcela</Button>
              </Flex>
            )}
          </Form.List>
        )}
        <Form.Item name="incluirIpiNoCusto" valuePropName="checked" style={{ marginBottom: 4 }}>
          <Checkbox>IPI entra no custo (não é recuperado)</Checkbox>
        </Form.Item>
        <Form.Item name="incluirStNoCusto" valuePropName="checked" style={{ marginBottom: 4 }}>
          <Checkbox>ICMS-ST entra no custo (não é recuperado)</Checkbox>
        </Form.Item>
        <Form.Item name="atualizarPrecoCompra" valuePropName="checked" style={{ marginBottom: 4 }}>
          <Checkbox>Atualizar preço de compra e custo no cadastro</Checkbox>
        </Form.Item>
        {importacao.divergencias.length > 0 && (
          <Form.Item
            name="aceitarDivergencias"
            valuePropName="checked"
            rules={[{ validator: (_, v) => (v ? Promise.resolve() : Promise.reject(new Error('Confira as divergências'))) }]}
          >
            <Checkbox>Conferi e aceito as divergências com o pedido</Checkbox>
          </Form.Item>
        )}
      </Form>
    </Modal>
  )
}

export default function ImportacaoNfeDetailPage() {
  const id = Number(useParams<{ id: string }>().id)
  const navigate = useNavigate()
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const [confirmando, setConfirmando] = useState(false)
  const [imprimindo, setImprimindo] = useState(false)
  const [itemLotes, setItemLotes] = useState<ItemImportacaoNfe | null>(null)
  const { data: importacao, isLoading, error: erroRegistro } = useImportacaoNfe(id)
  const revincular = useRevincular(id)
  const vincularPedido = useVincularPedido(id)
  const descartar = useDescartarImportacao(id)
  const estornar = useEstornarImportacao(id)
  const manifestar = useManifestarDfe()
  const { data: pedidos } = usePedidos({ fornecedorId: importacao?.fornecedorId ?? undefined }, 0, 100)

  if (erroRegistro && !importacao) return <RegistroIndisponivel erro={erroRegistro} voltarPara="/compras/entradas-nfe" />

  if (isLoading || !importacao) {
    return (
      <Card>
        <Skeleton active paragraph={{ rows: 8 }} />
      </Card>
    )
  }

  const pendente = importacao.situacao === 'PENDENTE'
  const podeReceber = hasAuthority(authorities, 'COMPRAS_RECEBER')
  const semVinculo = importacao.itens.filter((i) => !i.produtoId).length
  const etiquetas = importacao.itens.flatMap((i) => {
    const produtoId = i.produtoId
    if (!produtoId) return []
    if (i.lotes.length === 0) return [{ produtoId, quantidade: i.quantidadeEstoque }]
    return i.lotes.map((l) => ({ produtoId, lote: l.codigo, validade: l.dataValidade ?? undefined, quantidade: l.quantidade * i.fatorConversao }))
  })
  const falha = { onError: (e: unknown) => message.error(mensagemDe(e)) }
  const pedidosAbertos = (importacao.fornecedorId ? (pedidos?.conteudo ?? []) : []).filter(
    (p) => p.empresaId === importacao.empresaId && (p.situacao === 'ENVIADO' || p.situacao === 'PARCIALMENTE_RECEBIDO'),
  )

  return (
    <Flex vertical gap={16}>
      <Flex justify="space-between" align="center" wrap="wrap" gap={12}>
        <Space>
          <Button icon={<ArrowLeftOutlined />} onClick={() => navigate('/compras/entradas-nfe')} />
          <Title level={3} style={{ margin: 0 }}>
            NF-e {importacao.numero}
          </Title>
          <Tag color={COR_SITUACAO_IMPORTACAO[importacao.situacao]}>{SITUACAO_IMPORTACAO_LABEL[importacao.situacao]}</Tag>
          {importacao.ambiente === '2' && <Tag color="orange">Homologação</Tag>}
        </Space>
        <Space wrap>
          {etiquetas.length > 0 && <Button onClick={() => setImprimindo(true)}>Etiquetas</Button>}
          {pendente && podeReceber && (
            <>
              <Button loading={revincular.isPending} onClick={() => revincular.mutate(undefined, falha)}>
                Refazer vínculos
              </Button>
              <Popconfirm
                title="Descartar esta prévia?"
                onConfirm={() => descartar.mutate(undefined, { ...falha, onSuccess: () => navigate('/compras/entradas-nfe') })}
              >
                <Button danger>Descartar</Button>
              </Popconfirm>
              <Button type="primary" disabled={!importacao.fornecedorId || semVinculo > 0} onClick={() => setConfirmando(true)}>
                Confirmar entrada
              </Button>
            </>
          )}
          {importacao.situacao === 'CONFIRMADA' && importacao.dfeDocumentoId && hasAuthority(authorities, 'FISCAL_GERENCIAR') && (
            <Popconfirm
              title="Enviar à SEFAZ a confirmação da operação?"
              onConfirm={() =>
                manifestar.mutate(
                  { documentoId: importacao.dfeDocumentoId as number, request: { tipo: 'CONFIRMACAO' } },
                  { ...falha, onSuccess: (m) => message.info(m.mensagemSefaz ?? 'Manifestação registrada.') },
                )
              }
            >
              <Button loading={manifestar.isPending}>Manifestar confirmação</Button>
            </Popconfirm>
          )}
          {importacao.situacao === 'CONFIRMADA' && hasAuthority(authorities, 'COMPRAS_GERENCIAR') && (
            <Popconfirm
              title="Estornar a entrada? O estoque sai e as contas a pagar são canceladas."
              onConfirm={() => estornar.mutate(undefined, { ...falha, onSuccess: () => message.success('Entrada estornada.') })}
            >
              <Button danger loading={estornar.isPending}>
                Estornar
              </Button>
            </Popconfirm>
          )}
        </Space>
      </Flex>

      {pendente && !importacao.fornecedorId && (
        <Alert
          type="warning"
          showIcon
          title={`Fornecedor ${importacao.emitente.nome ?? ''} (${importacao.emitente.documento}) não cadastrado`}
          action={
            hasAuthority(authorities, 'CADASTRO_FORNECEDOR_CRIAR') && (
              <Button onClick={() => navigate('/cadastro-base/fornecedores/novo', { state: { prefill: prefillFornecedor(importacao) } })}>
                Cadastrar fornecedor
              </Button>
            )
          }
          description="Depois de salvar, volte aqui e use Refazer vínculos."
        />
      )}
      {pendente && semVinculo > 0 && (
        <Alert type="info" showIcon title={`${semVinculo} item(ns) sem produto vinculado.`} />
      )}
      {importacao.divergencias.length > 0 && (
        <Alert
          type="warning"
          showIcon
          title="Divergências com o pedido"
          description={importacao.divergencias.map((d, i) => (
            <div key={i}>
              Item {importacao.itens.find((x) => x.id === d.itemId)?.numeroItem}: {d.mensagem}
              {d.esperado != null && ` (pedido ${quantidade.format(d.esperado)}, nota ${quantidade.format(d.informado ?? 0)})`}
            </div>
          ))}
        />
      )}

      <Card>
        <Descriptions column={{ xs: 1, md: 3 }} size="small">
          <Descriptions.Item label="Emitente">{importacao.emitente.nome}</Descriptions.Item>
          <Descriptions.Item label="Documento">{importacao.emitente.documento}</Descriptions.Item>
          <Descriptions.Item label="Valor da nota">{moeda(importacao.valorTotal)}</Descriptions.Item>
          <Descriptions.Item label="Chave" span={3}>
            <Text copyable>{importacao.chaveAcesso}</Text>
          </Descriptions.Item>
        </Descriptions>
        {pendente && podeReceber ? (
          <Select
            allowClear
            style={{ width: 360, marginTop: 8 }}
            placeholder="Vincular a um pedido de compra (opcional)"
            disabled={!importacao.fornecedorId}
            value={importacao.pedidoId ?? undefined}
            options={pedidosAbertos.map((p) => ({ value: p.id, label: `Pedido #${p.id} — ${moeda(p.valorTotal)}` }))}
            onChange={(pedidoId?: number) => vincularPedido.mutate(pedidoId ?? null, falha)}
          />
        ) : (
          importacao.pedidoId && (
            <Button type="link" onClick={() => navigate(`/compras/pedidos/${importacao.pedidoId}`)}>
              Pedido #{importacao.pedidoId}
            </Button>
          )
        )}
      </Card>

      <Card title="Itens">
        <Table<ItemImportacaoNfe>
          rowKey="id"
          size="small"
          pagination={false}
          scroll={{ x: 1000 }}
          dataSource={importacao.itens}
          columns={[
            {
              title: 'Na nota',
              render: (_, i) => (
                <>
                  <div>{i.descricao}</div>
                  <Text type="secondary" style={{ fontSize: 12 }}>
                    Cód. {i.codigoFornecedor}
                    {i.gtin && ` · GTIN ${i.gtin}`}
                    {i.ncm && ` · NCM ${i.ncm}`}
                    {i.lotes.length > 0 && ` · Lote ${i.lotes.map((l) => l.codigo).join(', ')}`}
                  </Text>
                  {pendente && podeReceber && (
                    <Button type="link" size="small" onClick={() => setItemLotes(i)}>
                      {i.lotes.length > 0 ? 'Editar lotes' : 'Informar lote'}
                    </Button>
                  )}
                </>
              ),
            },
            { title: 'Qtd. nota', align: 'right', render: (_, i) => `${quantidade.format(i.quantidade)} ${i.unidade}` },
            {
              title: 'Produto no estoque',
              width: 460,
              render: (_, i) =>
                pendente && podeReceber ? (
                  // a chave reinicia o formulário da linha quando o vínculo muda no servidor
                  <LinhaVinculo key={`${i.id}-${i.produtoId}-${i.fatorConversao}`} importacaoId={importacao.id} item={i} />
                ) : (
                  i.produtoId && <ProdutoResumoCell produtoId={i.produtoId} />
                ),
            },
            {
              title: 'Entra no estoque',
              align: 'right',
              render: (_, i) => <Text strong>{quantidade.format(i.quantidadeEstoque)}</Text>,
            },
            { title: 'Custo unit.', align: 'right', render: (_, i) => moeda(i.custoUnitario) },
            {
              title: 'Vínculo',
              render: (_, i) => (i.vinculo ? <Tag>{i.vinculo === 'DE_PARA' ? 'Lembrado' : i.vinculo === 'GTIN' ? 'Código de barras' : 'Manual'}</Tag> : <Tag color="error">Pendente</Tag>),
            },
          ]}
        />
        {pendente && semVinculo > 0 && hasAuthority(authorities, 'CADASTRO_PRODUTO_CRIAR') && (
          <Flex gap={8} wrap="wrap" style={{ marginTop: 12 }}>
            {importacao.itens
              .filter((i) => !i.produtoId)
              .map((i) => (
                <Button
                  key={i.id}
                  onClick={() =>
                    navigate('/cadastro-base/produtos/novo', {
                      state: {
                        prefill: {
                          nome: i.descricao,
                          codigoInterno: i.codigoFornecedor,
                          gtin: i.gtin ?? undefined,
                          valorCompra: i.custoUnitario,
                        },
                        referencia: `NCM ${i.ncm ?? '—'} · CEST ${i.cest ?? '—'} · unidade ${i.unidade}`,
                      },
                    })
                  }
                >
                  Cadastrar “{i.descricao}”
                </Button>
              ))}
          </Flex>
        )}
      </Card>
      {itemLotes && <ModalLotesNfe importacaoId={importacao.id} item={itemLotes} onClose={() => setItemLotes(null)} />}
      {imprimindo && <EtiquetasModal itens={etiquetas} onClose={() => setImprimindo(false)} />}
      {confirmando && <ModalConfirmar importacao={importacao} onClose={() => setConfirmando(false)} />}
    </Flex>
  )
}
