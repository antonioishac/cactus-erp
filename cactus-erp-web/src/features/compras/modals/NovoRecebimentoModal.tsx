import { App, AutoComplete, Col, DatePicker, Form, Input, InputNumber, Modal, Row, Select, theme } from 'antd'
import dayjs from 'dayjs'
import { useProdutoResumo } from '@shared/hooks/useProdutoResumo'
import ProdutoResumoCell from '@shared/ui/ProdutoResumoCell'
import { obterOuCriarLote } from '../api'
import { useCriarRecebimento, useDepositosAtivos, useLotesParaSelecao } from '../queries'
import type { DepositoResumo, PedidoCompraItemResponse, RecebimentoCompraItemRequest } from '../types'

interface NovoRecebimentoModalProps {
  open: boolean
  pedidoId: number
  empresaId: number
  itensPendentes: PedidoCompraItemResponse[]
  onClose: () => void
}

interface FormValues {
  dataRecebimento: dayjs.Dayjs
  numeroNotaFiscal?: string
  chaveAcessoNfe?: string
  observacao?: string
  itens: { quantidadeRecebida?: number; depositoId?: number; lote?: string; validade?: dayjs.Dayjs }[]
}

/**
 * `RecebimentoCompraItemRequest` referencia `pedidoCompraItemId`, não
 * `produtoId` — a linha do form é indexada exatamente pela ordem de
 * `itensPendentes`, não editável pelo usuário (sem add/remove, ver Javadoc de
 * `RecebimentoCompraController`: o backend valida quantidade recebida contra
 * o pendente do próprio item do pedido).
 */
function LinhaItemRecebimento({
  item,
  index,
  depositos,
}: {
  item: PedidoCompraItemResponse
  index: number
  depositos: DepositoResumo[] | undefined
}) {
  const { token } = theme.useToken()
  const { data: lotes } = useLotesParaSelecao(item.produtoId)
  const { data: produto } = useProdutoResumo(item.produtoId)
  const form = Form.useFormInstance<FormValues>()
  const lote = Form.useWatch(['itens', index, 'lote'], form)?.trim()
  const quantidade = Form.useWatch(['itens', index, 'quantidadeRecebida'], form)
  const loteNovo = Boolean(lote) && !lotes?.some((l) => l.codigo.toLowerCase() === lote?.toLowerCase())
  const exigeLote = Boolean(produto?.controlaLote) && Boolean(quantidade)
  return (
    <Row gutter={12} align="middle" style={{ marginBottom: 4 }}>
      <Col span={7}>
        <ProdutoResumoCell produtoId={item.produtoId} />
        <div style={{ color: token.colorTextTertiary, fontSize: 12 }}>Pendente: {item.quantidadePendente}</div>
      </Col>
      <Col span={5}>
        <Form.Item
          name={['itens', index, 'quantidadeRecebida']}
          style={{ marginBottom: 0 }}
        >
          <InputNumber style={{ width: '100%' }} min={0} max={item.quantidadePendente} precision={3} placeholder="Não chegou" />
        </Form.Item>
      </Col>
      <Col span={7}>
        <Form.Item
          name={['itens', index, 'depositoId']}
          rules={[{ required: Boolean(quantidade), message: 'Selecione o depósito' }]}
          style={{ marginBottom: 0 }}
        >
          <Select placeholder="Depósito" options={depositos?.map((d) => ({ value: d.id, label: d.nome }))} />
        </Form.Item>
      </Col>
      <Col span={5}>
        <Form.Item
          name={['itens', index, 'lote']}
          rules={[{ required: exigeLote, whitespace: true, message: 'Informe o lote' }, { max: 60 }]}
          style={{ marginBottom: 0 }}
        >
          <AutoComplete
            allowClear
            placeholder={produto?.controlaLote ? 'Lote' : 'Lote (opcional)'}
            options={lotes?.map((l) => ({ value: l.codigo }))}
          />
        </Form.Item>
        {loteNovo && (
          <Form.Item name={['itens', index, 'validade']} style={{ margin: '4px 0 0' }} extra="Lote novo: será criado">
            <DatePicker style={{ width: '100%' }} format="DD/MM/YYYY" placeholder="Validade" />
          </Form.Item>
        )}
      </Col>
    </Row>
  )
}

export default function NovoRecebimentoModal({ open, pedidoId, empresaId, itensPendentes, onClose }: NovoRecebimentoModalProps) {
  const { message } = App.useApp()
  const [form] = Form.useForm<FormValues>()
  const { data: depositos } = useDepositosAtivos(empresaId)
  const criar = useCriarRecebimento(pedidoId)

  const handleOk = () => {
    form.validateFields().then(async (valores) => {
      const linhas = valores.itens
        .map((linha, index) => ({ ...linha, item: itensPendentes[index] as PedidoCompraItemResponse }))
        .filter((linha) => (linha.quantidadeRecebida ?? 0) > 0)
      if (linhas.length === 0) {
        message.warning('Informe a quantidade recebida de pelo menos um item.')
        return
      }

      try {
        const itens: RecebimentoCompraItemRequest[] = []
        for (const linha of linhas) {
          const codigo = linha.lote?.trim()
          itens.push({
            pedidoCompraItemId: linha.item.id,
            quantidadeRecebida: linha.quantidadeRecebida as number,
            depositoId: linha.depositoId as number,
            loteId: codigo
              ? await obterOuCriarLote(linha.item.produtoId, codigo, linha.validade?.format('YYYY-MM-DD'))
              : undefined,
          })
        }
        await criar.mutateAsync({
          pedidoId,
          dataRecebimento: valores.dataRecebimento.format('YYYY-MM-DD'),
          numeroNotaFiscal: valores.numeroNotaFiscal,
          chaveAcessoNfe: valores.chaveAcessoNfe,
          observacao: valores.observacao,
          itens,
        })
        message.success('Recebimento registrado — entrada gerada no estoque.')
        form.resetFields()
        onClose()
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao registrar recebimento.')
      }
    })
  }

  return (
    <Modal
      title="Novo recebimento"
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Registrar Recebimento"
      cancelText="Cancelar"
      confirmLoading={criar.isPending}
      width={780}
      destroyOnHidden
    >
      {/* já vem com o pendente preenchido: o caso comum é chegar tudo, e o usuário só ajusta a diferença */}
      <Form
        key={depositos?.length === 1 ? 'um-deposito' : 'escolher-deposito'}
        form={form}
        preserve={false}
        name="novoRecebimentoForm"
        layout="vertical"
        initialValues={{
          dataRecebimento: dayjs(),
          itens: itensPendentes.map((item) => ({
            quantidadeRecebida: item.quantidadePendente,
            depositoId: depositos?.length === 1 ? depositos[0]?.id : undefined,
          })),
        }}
      >
        <Row gutter={12}>
          <Col span={8}>
            <Form.Item name="dataRecebimento" label="Data do recebimento" rules={[{ required: true, message: 'Informe a data' }]}>
              <DatePicker style={{ width: '100%' }} format="DD/MM/YYYY" />
            </Form.Item>
          </Col>
          <Col span={8}>
            <Form.Item name="numeroNotaFiscal" label="Número da nota fiscal">
              <Input maxLength={20} />
            </Form.Item>
          </Col>
          <Col span={8}>
            <Form.Item name="chaveAcessoNfe" label="Chave de acesso NF-e">
              <Input maxLength={44} />
            </Form.Item>
          </Col>
        </Row>
        <Form.Item name="observacao" label="Observação" rules={[{ max: 250 }]}>
          <Input.TextArea rows={2} maxLength={250} showCount />
        </Form.Item>

        <div style={{ marginBottom: 8, fontWeight: 500 }}>Itens pendentes de recebimento</div>
        {itensPendentes.map((item, index) => (
          <LinhaItemRecebimento key={item.id} item={item} index={index} depositos={depositos} />
        ))}
      </Form>
    </Modal>
  )
}
