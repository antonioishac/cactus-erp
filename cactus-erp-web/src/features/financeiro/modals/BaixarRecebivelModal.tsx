import { useEffect } from 'react'
import { App, Col, Form, Input, InputNumber, Modal, Row, Select } from 'antd'
import dayjs from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { useContasBancariasAtivas, useBaixarRecebivelCartao } from '../queries'
import { formatarReais } from '../recebivelCartao'
import { TIPO_CONTA_BANCARIA_LABEL } from '../types'
import type { BaixaRecebivelRequest, RecebivelCartaoResponse } from '../types'

interface BaixarRecebivelModalProps {
  recebivel: RecebivelCartaoResponse | null
  onClose: () => void
}

/** Baixa manual do repasse da adquirente. `valorRecebido` em branco = backend assume o valor líquido. */
export default function BaixarRecebivelModal({ recebivel, onClose }: BaixarRecebivelModalProps) {
  const { message } = App.useApp()
  const [form] = Form.useForm<BaixaRecebivelRequest>()
  const { empresaAtivaId } = useAuth()
  const { data: contas, isLoading: carregandoContas } = useContasBancariasAtivas(empresaAtivaId ?? undefined)
  const baixar = useBaixarRecebivelCartao()

  /* oxlint-disable react-hooks/set-state-in-effect */
  useEffect(() => {
    if (recebivel) {
      form.setFieldsValue({
        dataRecebimento: dayjs().format('YYYY-MM-DD'),
        valorRecebido: recebivel.valorLiquido,
        contaBancariaId: undefined,
        observacao: undefined,
      })
    }
  }, [recebivel, form])
  /* oxlint-enable react-hooks/set-state-in-effect */

  const handleOk = () => {
    if (!recebivel) return
    form.validateFields().then(async (valores) => {
      try {
        await baixar.mutateAsync({ id: recebivel.id, request: valores })
        message.success('Recebível baixado.')
        onClose()
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao baixar recebível.')
      }
    })
  }

  return (
    <Modal
      title="Baixar recebível"
      open={recebivel !== null}
      onCancel={onClose}
      onOk={handleOk}
      okText="Baixar"
      cancelText="Cancelar"
      confirmLoading={baixar.isPending}
      width={520}
      destroyOnHidden
    >
      <Form form={form} name="baixarRecebivelForm" layout="vertical">
        <Row gutter={12}>
          <Col span={12}>
            <Form.Item name="dataRecebimento" label="Data do recebimento" rules={[{ required: true, message: 'Informe a data' }]}>
              <Input type="date" />
            </Form.Item>
          </Col>
          <Col span={12}>
            <Form.Item
              name="valorRecebido"
              label="Valor recebido (R$)"
              tooltip={recebivel ? `Em branco = valor líquido (${formatarReais(recebivel.valorLiquido)})` : undefined}
            >
              <InputNumber<number> style={{ width: '100%' }} min={0.01} precision={2} decimalSeparator="," />
            </Form.Item>
          </Col>
        </Row>
        <Form.Item name="contaBancariaId" label="Conta bancária" tooltip="Opcional — se informada, lança a entrada do valor recebido no saldo da conta">
          <Select
            allowClear
            loading={carregandoContas}
            options={contas?.map((c) => ({
              value: c.id,
              label: `${c.nome} — ${TIPO_CONTA_BANCARIA_LABEL[c.tipo]}${c.numero ? ` (${c.numero})` : ''}`,
            }))}
          />
        </Form.Item>
        <Form.Item name="observacao" label="Observação" rules={[{ max: 250 }]}>
          <Input.TextArea rows={2} maxLength={250} showCount />
        </Form.Item>
      </Form>
    </Modal>
  )
}
