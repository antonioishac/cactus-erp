import { useEffect } from 'react'
import { App, Col, Form, Input, InputNumber, Modal, Row, Select } from 'antd'
import { useAtualizarTaxaAdquirencia, useCriarTaxaAdquirencia } from '../queries'
import { MODALIDADE_RECEBIVEL_LABEL } from '../types'
import type { TaxaAdquirenciaRequest, TaxaAdquirenciaResponse } from '../types'

interface TaxaAdquirenciaModalProps {
  open: boolean
  empresaId: number
  valorInicial?: TaxaAdquirenciaResponse
  onClose: () => void
}

/** Atualizar só vale para recebíveis gerados dali em diante (os já gerados mantêm a taxa da época). */
export default function TaxaAdquirenciaModal({ open, empresaId, valorInicial, onClose }: TaxaAdquirenciaModalProps) {
  const { message } = App.useApp()
  const [form] = Form.useForm<TaxaAdquirenciaRequest>()
  const criar = useCriarTaxaAdquirencia()
  const atualizar = useAtualizarTaxaAdquirencia()
  const salvando = criar.isPending || atualizar.isPending

  /* oxlint-disable react-hooks/set-state-in-effect */
  useEffect(() => {
    if (open) {
      form.resetFields()
      form.setFieldsValue(
        valorInicial
          ? {
              bandeira: valorInicial.bandeira ?? undefined,
              modalidade: valorInicial.modalidade,
              percentualTaxa: valorInicial.percentualTaxa,
              prazoDias: valorInicial.prazoDias ?? undefined,
            }
          : { modalidade: 'CREDITO' },
      )
    }
  }, [open, valorInicial, form])
  /* oxlint-enable react-hooks/set-state-in-effect */

  const handleOk = () => {
    form.validateFields().then(async (valores) => {
      const request: TaxaAdquirenciaRequest = { ...valores, bandeira: valores.bandeira?.trim() || undefined, empresaId }
      try {
        if (valorInicial) {
          await atualizar.mutateAsync({ id: valorInicial.id, request })
          message.success('Taxa atualizada.')
        } else {
          await criar.mutateAsync(request)
          message.success('Taxa cadastrada.')
        }
        onClose()
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao salvar taxa de adquirência.')
      }
    })
  }

  return (
    <Modal
      title={valorInicial ? 'Editar taxa de adquirência' : 'Nova taxa de adquirência'}
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Salvar"
      cancelText="Cancelar"
      confirmLoading={salvando}
      destroyOnHidden
    >
      <Form form={form} name="taxaAdquirenciaForm" layout="vertical" initialValues={{ modalidade: 'CREDITO' }}>
        <Row gutter={12}>
          <Col span={12}>
            <Form.Item name="bandeira" label="Bandeira" tooltip="Em branco = taxa padrão (TODAS) para a modalidade" rules={[{ max: 30 }]}>
              <Input maxLength={30} placeholder="TODAS" />
            </Form.Item>
          </Col>
          <Col span={12}>
            <Form.Item name="modalidade" label="Modalidade" rules={[{ required: true }]}>
              <Select options={Object.entries(MODALIDADE_RECEBIVEL_LABEL).map(([value, label]) => ({ value, label }))} />
            </Form.Item>
          </Col>
        </Row>
        <Row gutter={12}>
          <Col span={12}>
            <Form.Item name="percentualTaxa" label="Taxa (MDR) %" rules={[{ required: true, message: 'Informe a taxa' }]}>
              <InputNumber<number> style={{ width: '100%' }} min={0} max={100} precision={2} decimalSeparator="," />
            </Form.Item>
          </Col>
          <Col span={12}>
            <Form.Item name="prazoDias" label="Prazo de repasse (dias)">
              <InputNumber<number> style={{ width: '100%' }} min={0} max={365} precision={0} />
            </Form.Item>
          </Col>
        </Row>
      </Form>
    </Modal>
  )
}
