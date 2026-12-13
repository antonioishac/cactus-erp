import { useEffect } from 'react'
import { App, Form, Input, Modal } from 'antd'
import dayjs from 'dayjs'
import { useConciliarRecebivelCartao } from '../queries'
import type { ConciliacaoRecebivelRequest, RecebivelCartaoResponse } from '../types'

interface ConciliarRecebivelModalProps {
  recebivel: RecebivelCartaoResponse | null
  onClose: () => void
}

/** Conciliação simples: marca um recebível RECEBIDO como conferido contra o extrato/relatório da adquirente. */
export default function ConciliarRecebivelModal({ recebivel, onClose }: ConciliarRecebivelModalProps) {
  const { message } = App.useApp()
  const [form] = Form.useForm<ConciliacaoRecebivelRequest>()
  const conciliar = useConciliarRecebivelCartao()

  /* oxlint-disable react-hooks/set-state-in-effect */
  useEffect(() => {
    if (recebivel) {
      form.setFieldsValue({ dataConciliacao: dayjs().format('YYYY-MM-DD'), referencia: undefined })
    }
  }, [recebivel, form])
  /* oxlint-enable react-hooks/set-state-in-effect */

  const handleOk = () => {
    if (!recebivel) return
    form.validateFields().then(async (valores) => {
      try {
        await conciliar.mutateAsync({ id: recebivel.id, request: valores })
        message.success('Recebível conciliado.')
        onClose()
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao conciliar recebível.')
      }
    })
  }

  return (
    <Modal
      title="Conciliar recebível"
      open={recebivel !== null}
      onCancel={onClose}
      onOk={handleOk}
      okText="Conciliar"
      cancelText="Cancelar"
      confirmLoading={conciliar.isPending}
      destroyOnHidden
    >
      <Form form={form} name="conciliarRecebivelForm" layout="vertical">
        <Form.Item name="dataConciliacao" label="Data da conciliação" rules={[{ required: true, message: 'Informe a data' }]}>
          <Input type="date" />
        </Form.Item>
        <Form.Item name="referencia" label="Referência" tooltip="Ex.: id do extrato/relatório da adquirente" rules={[{ max: 100 }]}>
          <Input maxLength={100} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
