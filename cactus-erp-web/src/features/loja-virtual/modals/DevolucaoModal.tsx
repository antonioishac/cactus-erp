import { moeda } from '@shared/format/moeda'
import { Alert, App, Checkbox, Form, Input, Modal, Radio, Typography } from 'antd'
import { useDecidirDevolucao } from '../queries'
import type { DevolucaoResponse, FormaReembolso } from '../types'

export type AcaoDevolucao = 'aprovar' | 'recusar' | 'concluir'

const TEXTOS: Record<AcaoDevolucao, { titulo: string; ok: string; sucesso: string }> = {
  aprovar: { titulo: 'Aprovar devolução', ok: 'Aprovar', sucesso: 'Devolução aprovada.' },
  recusar: { titulo: 'Recusar devolução', ok: 'Recusar', sucesso: 'Devolução recusada.' },
  concluir: { titulo: 'Concluir devolução', ok: 'Concluir devolução', sucesso: 'Devolução concluída.' },
}

interface Props {
  devolucao: DevolucaoResponse
  acao: AcaoDevolucao
  onClose: () => void
}

export default function DevolucaoModal({ devolucao, acao, onClose }: Props) {
  const { message } = App.useApp()
  const [form] = Form.useForm<{ resposta?: string; reporEstoque: boolean; formaReembolso: FormaReembolso; codigoRastreioTroca?: string }>()
  const troca = devolucao.formaReembolso === 'TROCA'
  const decidir = useDecidirDevolucao()
  const textos = TEXTOS[acao]

  const handleOk = () => {
    form.validateFields().then(async ({ resposta, reporEstoque, formaReembolso, codigoRastreioTroca }) => {
      try {
        await decidir.mutateAsync(
          acao === 'concluir'
            ? { id: devolucao.id, acao, reporEstoque, formaReembolso, codigoRastreioTroca }
            : { id: devolucao.id, acao, resposta },
        )
        message.success(textos.sucesso)
        onClose()
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao atualizar a devolução.')
      }
    })
  }

  return (
    <Modal
      title={`${textos.titulo} — pedido #${devolucao.pedidoId}`}
      open
      onCancel={onClose}
      onOk={handleOk}
      okText={textos.ok}
      okButtonProps={{ danger: acao === 'recusar' }}
      cancelText="Voltar"
      confirmLoading={decidir.isPending}
    >
      <Typography.Paragraph type="secondary">Motivo do comprador: {devolucao.motivo}</Typography.Paragraph>
      <Typography.Paragraph>
        {troca ? (
          <>Troca: {devolucao.itens.map((i) => `${i.quantidade}× ${i.nome} por ${i.trocaPor}`).join(', ')}.</>
        ) : (
          <>
            {devolucao.itens?.length
              ? `Devolução parcial: ${devolucao.itens.map((i) => `${i.quantidade}× ${i.nome}`).join(', ')}.`
              : 'Pedido inteiro.'}{' '}
            Valor a devolver: <strong>{moeda(devolucao.valorDevolucao)}</strong>
          </>
        )}
      </Typography.Paragraph>
      <Form form={form} name="devolucaoForm" layout="vertical" initialValues={{ reporEstoque: true, formaReembolso: troca ? 'TROCA' : 'DINHEIRO' }}>
        {acao === 'concluir' ? (
          <>
            <Typography.Paragraph>
              Confirme só depois de receber a mercadoria. A nota fiscal de devolução não é emitida por aqui.
            </Typography.Paragraph>
            <Form.Item name="formaReembolso" label="Como o comprador recebe o valor">
              <Radio.Group>
                {troca && <Radio value="TROCA">Enviar o produto novo (troca)</Radio>}
                <Radio value="DINHEIRO">Dinheiro de volta (estorno no pagamento)</Radio>
                <Radio value="VALE_TROCA">Vale-troca (cupom de uso único, vale 90 dias)</Radio>
              </Radio.Group>
            </Form.Item>
            <Form.Item noStyle shouldUpdate={(a, b) => a.formaReembolso !== b.formaReembolso}>
              {({ getFieldValue }) =>
                getFieldValue('formaReembolso') === 'VALE_TROCA' && (
                  <Alert
                    style={{ marginBottom: 16 }}
                    type="info"
                    showIcon
                    title="Nada é estornado no gateway"
                    description="O código do vale vai no aviso por e-mail ao comprador e fica registrado na devolução."
                  />
                )
              }
            </Form.Item>
            <Form.Item noStyle shouldUpdate={(a, b) => a.formaReembolso !== b.formaReembolso}>
              {({ getFieldValue }) =>
                getFieldValue('formaReembolso') === 'TROCA' && (
                  <Form.Item name="codigoRastreioTroca" label="Rastreio do produto novo (opcional, vai ao comprador)">
                    <Input maxLength={60} />
                  </Form.Item>
                )
              }
            </Form.Item>
            <Form.Item name="reporEstoque" valuePropName="checked">
              <Checkbox>Os produtos voltaram em condição de venda (repor estoque)</Checkbox>
            </Form.Item>
          </>
        ) : (
          <Form.Item
            name="resposta"
            label={acao === 'recusar' ? 'Justificativa (vai para o comprador)' : 'Instruções ao comprador (opcional)'}
            rules={[{ required: acao === 'recusar', whitespace: true, message: 'Informe a justificativa' }, { max: 250 }]}
          >
            <Input.TextArea rows={3} maxLength={250} showCount autoFocus />
          </Form.Item>
        )}
      </Form>
    </Modal>
  )
}
