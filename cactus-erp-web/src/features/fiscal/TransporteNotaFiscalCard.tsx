import { useState } from 'react'
import { App, Button, Card, DatePicker, Descriptions, Form, Input, InputNumber, Modal } from 'antd'
import { EditOutlined } from '@ant-design/icons'
import dayjs, { type Dayjs } from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { hasAuthority } from '@features/auth/authority'
import { useInformarTransporteNotaFiscal } from './queries'
import type { NotaFiscalEletronicaResponse } from './types'

interface Campos {
  dataSaida?: Dayjs | null
  volumesQuantidade?: number | null
  volumesEspecie?: string
  pesoLiquido?: number | null
  pesoBruto?: number | null
}

const peso = (v?: number | null) => (v == null ? '—' : `${v.toLocaleString('pt-BR', { maximumFractionDigits: 3 })} kg`)

/** Saída e volumes da NF-e (XML e DANFE). O backend só aceita alteração em RASCUNHO ou REJEITADA. */
export default function TransporteNotaFiscalCard({ nota }: { nota: NotaFiscalEletronicaResponse }) {
  const { message } = App.useApp()
  const { authorities } = useAuth()
  const [aberto, setAberto] = useState(false)
  const [form] = Form.useForm<Campos>()
  const salvar = useInformarTransporteNotaFiscal(nota.id)
  const podeEditar = ['RASCUNHO', 'REJEITADA'].includes(nota.situacao) && hasAuthority(authorities, 'FISCAL_EMITIR')

  async function handleSalvar() {
    const campos = await form.validateFields().catch(() => null)
    if (!campos) return
    try {
      // O PUT substitui o conjunto: campo vazio apaga o valor anterior.
      await salvar.mutateAsync({
        dataSaida: campos.dataSaida?.toISOString() ?? null,
        volumesQuantidade: campos.volumesQuantidade ?? null,
        volumesEspecie: campos.volumesEspecie?.trim() || null,
        pesoLiquido: campos.pesoLiquido ?? null,
        pesoBruto: campos.pesoBruto ?? null,
      })
      message.success('Dados de transporte salvos.')
      setAberto(false)
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao salvar os dados de transporte.')
    }
  }

  return (
    <Card
      title="Saída e volumes"
      extra={
        podeEditar && (
          <Button icon={<EditOutlined />} onClick={() => setAberto(true)}>
            Editar
          </Button>
        )
      }
    >
      <Descriptions column={3}>
        <Descriptions.Item label="Data de saída">{nota.dataSaida ? dayjs(nota.dataSaida).format('DD/MM/YYYY HH:mm') : '—'}</Descriptions.Item>
        <Descriptions.Item label="Volumes">{nota.volumesQuantidade ?? '—'}</Descriptions.Item>
        <Descriptions.Item label="Espécie">{nota.volumesEspecie || '—'}</Descriptions.Item>
        <Descriptions.Item label="Peso líquido">{peso(nota.pesoLiquido)}</Descriptions.Item>
        <Descriptions.Item label="Peso bruto">{peso(nota.pesoBruto)}</Descriptions.Item>
      </Descriptions>

      <Modal
        title="Saída e volumes"
        open={aberto}
        onCancel={() => setAberto(false)}
        onOk={handleSalvar}
        okText="Salvar"
        cancelText="Voltar"
        confirmLoading={salvar.isPending}
        destroyOnHidden
      >
        <Form<Campos>
          form={form}
          name="transporteNotaFiscalForm"
          layout="vertical"
          preserve={false}
          initialValues={{ ...nota, dataSaida: nota.dataSaida ? dayjs(nota.dataSaida) : null }}
        >
          <Form.Item
            name="dataSaida"
            label="Data de saída"
            rules={[
              {
                validator: (_, v?: Dayjs | null) =>
                  !v || v.isAfter(dayjs()) ? Promise.resolve() : Promise.reject(new Error('A data de saída não pode estar no passado')),
              },
            ]}
          >
            <DatePicker showTime={{ format: 'HH:mm' }} format="DD/MM/YYYY HH:mm" style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="volumesQuantidade" label="Quantidade de volumes">
            <InputNumber min={1} precision={0} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="volumesEspecie" label="Espécie">
            <Input maxLength={60} placeholder="Caixa, pallet..." />
          </Form.Item>
          <Form.Item name="pesoLiquido" label="Peso líquido (kg)">
            <InputNumber min={0} max={999999999999} precision={3} decimalSeparator="," style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="pesoBruto" label="Peso bruto (kg)">
            <InputNumber min={0} max={999999999999} precision={3} decimalSeparator="," style={{ width: '100%' }} />
          </Form.Item>
        </Form>
      </Modal>
    </Card>
  )
}
