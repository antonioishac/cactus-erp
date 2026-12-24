import { useQuery } from '@tanstack/react-query'
import { App, DatePicker, Form, Input, InputNumber, Modal, Select } from 'antd'
import type { Dayjs } from 'dayjs'
import { listarDepositosAtivos } from '@features/estoque/api'
import type { AppError } from '@shared/api/problemDetail'
import { criarOrdem } from './ordens'
import { useAcao, useFichas } from './queries'

interface Campos {
  fichaId: number
  quantidade: number
  depositoInsumoId: number
  depositoAcabadoId: number
  dataPrevista?: Dayjs
  observacao?: string
}

interface Props {
  empresaId: number
  onFechar: () => void
  onCriada: (id: number) => void
}

export default function NovaOrdemModal({ empresaId, onFechar, onCriada }: Props) {
  const { message } = App.useApp()
  const [form] = Form.useForm<Campos>()
  const { data: fichas } = useFichas({ empresaId, tipo: 'PRODUCAO', situacao: 'ATIVO' }, 0, 200)
  const { data: depositos } = useQuery({
    queryKey: ['producao', 'depositos', empresaId],
    queryFn: () => listarDepositosAtivos(empresaId),
  })
  const criar = useAcao(criarOrdem)
  const opcoesDeposito = depositos?.map((d) => ({ value: d.id, label: `${d.codigo} — ${d.nome}` }))

  async function salvar({ dataPrevista, ...campos }: Campos) {
    try {
      const ordem = await criar.mutateAsync({
        ...campos,
        dataPrevista: dataPrevista?.format('YYYY-MM-DD'),
      })
      message.success('Ordem criada.')
      onCriada(ordem.id)
    } catch (erro) {
      message.error((erro as AppError).message)
    }
  }

  return (
    <Modal
      open
      title="Nova ordem de produção"
      okText="Criar"
      confirmLoading={criar.isPending}
      onOk={() => form.submit()}
      onCancel={onFechar}
    >
      <Form form={form} layout="vertical" onFinish={salvar}>
        <Form.Item name="fichaId" label="Ficha técnica" rules={[{ required: true }]}>
          <Select
            showSearch
            optionFilterProp="label"
            options={fichas?.conteudo.map((f) => ({
              value: f.id,
              label: `${f.descricao} (v${f.versao}, ${f.unidade})`,
            }))}
          />
        </Form.Item>
        <Form.Item name="quantidade" label="Quantidade a produzir" rules={[{ required: true }]}>
          <InputNumber min={0.000001} decimalSeparator="," style={{ width: '100%' }} />
        </Form.Item>
        <Form.Item
          name="depositoInsumoId"
          label="Depósito dos insumos"
          rules={[{ required: true }]}
        >
          <Select options={opcoesDeposito} />
        </Form.Item>
        <Form.Item
          name="depositoAcabadoId"
          label="Depósito do acabado"
          rules={[{ required: true }]}
        >
          <Select options={opcoesDeposito} />
        </Form.Item>
        <Form.Item name="dataPrevista" label="Data prevista">
          <DatePicker format="DD/MM/YYYY" style={{ width: '100%' }} />
        </Form.Item>
        <Form.Item name="observacao" label="Observação">
          <Input.TextArea maxLength={1000} rows={2} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
