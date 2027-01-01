import { useState } from 'react'
import dayjs from 'dayjs'
import { App, Button, Col, Flex, Form, Input, InputNumber, Modal, Row, Select, Typography } from 'antd'
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons'
import { useAuth } from '@features/auth/useAuth'
import AsyncSelect from '@shared/ui/AsyncSelect'
import {
  useBuscaProdutosParaSelecao,
  useCriarTransferencia,
  useCriarTransferenciaDocumento,
  useDepositosDeTransferencia,
  useSaldoDisponivel,
  useSaldosPorLote,
} from '../queries'
import type { TransferenciaDocumentoRequest } from '../types'

interface NovaTransferenciaModalProps {
  open: boolean
  onClose: () => void
}

function LinhaTransferencia({ nome, remover }: { nome: number; remover?: () => void }) {
  const form = Form.useFormInstance<TransferenciaDocumentoRequest>()
  const depositoOrigemId = Form.useWatch('depositoOrigemId', form)
  const produtoId = Form.useWatch(['itens', nome, 'produtoId'], form)
  const [termo, setTermo] = useState<string | undefined>(undefined)
  const { data: produtos, isLoading } = useBuscaProdutosParaSelecao(termo)
  const { data: lotes } = useSaldosPorLote(produtoId, depositoOrigemId)
  const { data: disponivel } = useSaldoDisponivel(produtoId, depositoOrigemId)
  const opcoesLote = lotes
    ?.filter((l) => l.quantidade > 0)
    .map((l) => ({
      value: l.loteId,
      label: `${l.codigo}${l.dataValidade ? ` — val. ${dayjs(l.dataValidade).format('DD/MM/YYYY')}` : ''} (saldo ${l.quantidade})`,
    }))

  return (
    <Row gutter={12} align="top">
      <Col span={10}>
        <Form.Item name={[nome, 'produtoId']} rules={[{ required: true, message: 'Selecione o produto' }]}>
          <AsyncSelect
            placeholder="Produto"
            opcoes={produtos}
            carregando={isLoading}
            termo={termo}
            onTermoChange={setTermo}
            toOption={(p) => ({ value: p.id, label: `${p.codigoInterno} — ${p.nome}` })}
            onChange={() => form.setFieldValue(['itens', nome, 'loteId'], undefined)}
          />
        </Form.Item>
      </Col>
      <Col span={7}>
        <Form.Item name={[nome, 'loteId']} extra={opcoesLote?.length ? 'Sem escolher, sai o que vence antes.' : undefined}>
          <Select
            allowClear
            showSearch
            optionFilterProp="label"
            placeholder="Lote"
            disabled={!opcoesLote?.length}
            options={opcoesLote}
          />
        </Form.Item>
      </Col>
      <Col span={5}>
        <Form.Item
          name={[nome, 'quantidade']}
          rules={[{ required: true, message: 'Informe a quantidade' }]}
          extra={
            disponivel != null ? (
              <Typography.Text type={disponivel > 0 ? 'secondary' : 'danger'}>Disponível: {disponivel}</Typography.Text>
            ) : undefined
          }
        >
          <InputNumber<number> style={{ width: '100%' }} min={0.000001} precision={3} placeholder="Quantidade" />
        </Form.Item>
      </Col>
      <Col span={2}>
        <Button type="text" danger icon={<DeleteOutlined />} aria-label="Remover item" disabled={!remover} onClick={remover} />
      </Col>
    </Row>
  )
}

/**
 * Só cria a transferência (situação inicial `SOLICITADA`). Com mais de um item vira um documento, que a origem
 * aprova, separa e envia de uma vez na tabela (ver `TransferenciasListPage`).
 */
export default function NovaTransferenciaModal({ open, onClose }: NovaTransferenciaModalProps) {
  const { message } = App.useApp()
  const [form] = Form.useForm<TransferenciaDocumentoRequest>()
  const { empresaAtivaId } = useAuth()
  const { data: depositos, isLoading: carregandoDepositos } = useDepositosDeTransferencia(open)
  const opcoesDeposito = depositos?.map((d) => ({
    value: d.id,
    label: d.empresaId === empresaAtivaId ? d.nome : `${d.nome} (filial ${d.empresaId})`,
  }))
  const criar = useCriarTransferencia()
  const criarDocumento = useCriarTransferenciaDocumento()
  const depositoOrigemId = Form.useWatch('depositoOrigemId', form)

  const handleOk = () => {
    form.validateFields().then(async ({ itens, ...cabecalho }) => {
      try {
        if (itens.length === 1) await criar.mutateAsync({ ...cabecalho, ...itens[0]! })
        else await criarDocumento.mutateAsync({ ...cabecalho, itens })
        message.success('Transferência solicitada. A origem precisa aprovar, separar e enviar.')
        form.resetFields()
        onClose()
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao criar transferência.')
      }
    })
  }

  return (
    <Modal
      title="Solicitar transferência entre depósitos/filiais"
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Criar"
      cancelText="Cancelar"
      confirmLoading={criar.isPending || criarDocumento.isPending}
      width={820}
      destroyOnHidden
    >
      <Form
        form={form}
        name="novaTransferenciaForm"
        layout="vertical"
        preserve={false}
        initialValues={{ itens: [{}] }}
        onValuesChange={(mudou) => {
          if ('depositoOrigemId' in mudou) {
            const itens: TransferenciaDocumentoRequest['itens'] = form.getFieldValue('itens') ?? []
            itens.forEach((_, i) => form.setFieldValue(['itens', i, 'loteId'], undefined))
          }
        }}
      >
        <Row gutter={12}>
          <Col span={12}>
            <Form.Item name="depositoOrigemId" label="Depósito de origem" rules={[{ required: true, message: 'Selecione a origem' }]}>
              <Select showSearch loading={carregandoDepositos} optionFilterProp="label" options={opcoesDeposito} />
            </Form.Item>
          </Col>
          <Col span={12}>
            <Form.Item
              name="depositoDestinoId"
              label="Depósito de destino"
              rules={[
                { required: true, message: 'Selecione o destino' },
                {
                  validator: (_, value) =>
                    value != null && value === depositoOrigemId
                      ? Promise.reject(new Error('Origem e destino não podem ser o mesmo depósito'))
                      : Promise.resolve(),
                },
              ]}
            >
              <Select showSearch loading={carregandoDepositos} optionFilterProp="label" options={opcoesDeposito} />
            </Form.Item>
          </Col>
        </Row>
        <Form.List name="itens">
          {(campos, { add, remove }) => (
            <Flex vertical>
              {campos.map((campo) => (
                <LinhaTransferencia key={campo.key} nome={campo.name} remover={campos.length > 1 ? () => remove(campo.name) : undefined} />
              ))}
              <Button type="dashed" icon={<PlusOutlined />} onClick={() => add({})} style={{ marginBottom: 16 }}>
                Adicionar item
              </Button>
            </Flex>
          )}
        </Form.List>
        <Form.Item name="observacao" label="Observação" rules={[{ max: 250 }]}>
          <Input.TextArea rows={2} maxLength={250} showCount />
        </Form.Item>
      </Form>
    </Modal>
  )
}
