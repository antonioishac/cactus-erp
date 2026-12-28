import { App, Button, DatePicker, Flex, Form, Input, InputNumber, Modal, Typography } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useInformarLotes, type ItemImportacaoNfe } from './importacaoNfe'

interface Linha {
  codigo: string
  quantidade: number
  dataValidade?: Dayjs
}

export default function ModalLotesNfe({ importacaoId, item, onClose }: { importacaoId: number; item: ItemImportacaoNfe; onClose: () => void }) {
  const { message } = App.useApp()
  const [form] = Form.useForm<{ lotes: Linha[] }>()
  const informar = useInformarLotes(importacaoId)
  const inicial = item.lotes.length
    ? item.lotes.map((l) => ({ codigo: l.codigo, quantidade: l.quantidade, dataValidade: l.dataValidade ? dayjs(l.dataValidade) : undefined }))
    : [{ quantidade: item.quantidade }]

  const salvar = ({ lotes = [] }: { lotes: Linha[] }) =>
    informar.mutate(
      { itemId: item.id, lotes: lotes.map((l) => ({ ...l, dataValidade: l.dataValidade?.format('YYYY-MM-DD') })) },
      {
        onSuccess: onClose,
        onError: (e) =>
          message.error((e as { response?: { data?: { message?: string } } }).response?.data?.message ?? 'Não foi possível salvar os lotes.'),
      },
    )

  return (
    <Modal title={`Lotes: ${item.descricao}`} open onCancel={onClose} onOk={() => form.submit()} okText="Salvar" confirmLoading={informar.isPending} width={640}>
      <Typography.Paragraph type="secondary">
        A soma deve ser {item.quantidade} {item.unidade} (quantidade da nota).
      </Typography.Paragraph>
      <Form form={form} initialValues={{ lotes: inicial }} onFinish={salvar}>
        <Form.List name="lotes">
          {(campos, { add, remove }) => (
            <>
              {campos.map((c) => (
                <Flex key={c.key} gap={8}>
                  <Form.Item name={[c.name, 'codigo']} rules={[{ required: true, message: 'Lote' }]}>
                    <Input placeholder="Lote" maxLength={60} />
                  </Form.Item>
                  <Form.Item name={[c.name, 'quantidade']} rules={[{ required: true, message: 'Quantidade' }]}>
                    <InputNumber placeholder="Quantidade" min={0.000001} />
                  </Form.Item>
                  <Form.Item name={[c.name, 'dataValidade']}>
                    <DatePicker placeholder="Validade" format="DD/MM/YYYY" />
                  </Form.Item>
                  <Button type="link" danger onClick={() => remove(c.name)}>
                    Remover
                  </Button>
                </Flex>
              ))}
              <Button onClick={() => add({})}>Adicionar lote</Button>
            </>
          )}
        </Form.List>
      </Form>
    </Modal>
  )
}
