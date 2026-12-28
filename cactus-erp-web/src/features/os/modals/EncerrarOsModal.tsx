import { useState } from 'react'
import { DatePicker, Form, InputNumber, Modal, Select, Switch, Typography } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useDepositosAtivos } from '@features/vendas/queries'
import { moeda } from '@shared/format/moeda'
import type { EncerrarOsRequest, OsAberturaResponse } from '../types'

interface Props {
  os: OsAberturaResponse
  salvando: boolean
  onConfirmar: (request: EncerrarOsRequest) => void
  onFechar: () => void
}

export default function EncerrarOsModal({ os, salvando, onConfirmar, onFechar }: Props) {
  const temPecas = os.itens.some((item) => item.tipo === 'PRODUTO')
  const temValor = os.valorTotal > 0
  const [depositoId, setDepositoId] = useState<number>()
  const [faturar, setFaturar] = useState(true)
  const [vencimento, setVencimento] = useState<Dayjs>(dayjs())
  const [parcelas, setParcelas] = useState(1)
  const depositos = useDepositosAtivos(temPecas ? os.empresaId : undefined)

  return (
    <Modal
      title="Encerrar ordem de serviço"
      open
      okText="Confirmar encerramento"
      cancelText="Cancelar"
      okButtonProps={{ disabled: temPecas && !depositoId, loading: salvando }}
      onOk={() =>
        onConfirmar({
          depositoId: temPecas ? depositoId : undefined,
          faturar: temValor && faturar,
          primeiroVencimento: vencimento.format('YYYY-MM-DD'),
          parcelas,
        })
      }
      onCancel={onFechar}
    >
      <Form layout="vertical">
        {temPecas && (
          <Form.Item label="Depósito de saída das peças" required>
            <Select
              aria-label="Depósito de saída das peças"
              value={depositoId}
              onChange={setDepositoId}
              loading={depositos.isFetching}
              options={depositos.data?.map((d) => ({ value: d.id, label: d.nome }))}
            />
          </Form.Item>
        )}
        {temValor && (
          <Form.Item label={`Gerar contas a receber (${moeda(os.valorTotal)})`}>
            <Switch aria-label="Gerar contas a receber" checked={faturar} onChange={setFaturar} />
          </Form.Item>
        )}
        {temValor && faturar && (
          <>
            <Form.Item label="Primeiro vencimento">
              <DatePicker
                aria-label="Primeiro vencimento"
                allowClear={false}
                format="DD/MM/YYYY"
                value={vencimento}
                onChange={(data) => data && setVencimento(data)}
              />
            </Form.Item>
            <Form.Item label="Parcelas (mensais)">
              <InputNumber aria-label="Parcelas" min={1} max={60} precision={0} value={parcelas} onChange={(v) => setParcelas(v ?? 1)} />
            </Form.Item>
          </>
        )}
        {!temPecas && !temValor && (
          <Typography.Text>Esta OS não tem peças nem valor: nada será lançado no estoque ou no financeiro.</Typography.Text>
        )}
      </Form>
    </Modal>
  )
}
