import { App, Form, InputNumber, Modal, Select } from 'antd'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '@features/auth/useAuth'
import { useEnderecos } from '../enderecos'
import { useAbrirInventario } from '../queries'
import { TIPO_INVENTARIO_LABEL } from '../types'
import type { TipoInventario } from '../types'

interface AbrirInventarioModalProps {
  open: boolean
  depositoId: number
  onClose: () => void
}

interface Campos {
  tipo: TipoInventario
  classes?: string[]
  ruas?: string[]
  semContagemHaDias?: number
}

const VALORES_PADRAO: Campos = { tipo: 'POR_SALDO' }

/** Tira um snapshot do saldo atual de todo produto com estoque no depósito — cada um vira um item a contar (ver `InventarioFisicoController.abrir`). */
export default function AbrirInventarioModal({ open, depositoId, onClose }: AbrirInventarioModalProps) {
  const { message } = App.useApp()
  const [form] = Form.useForm<Campos>()
  const { empresaAtivaId } = useAuth()
  const abrir = useAbrirInventario()
  const navigate = useNavigate()
  const { data: enderecos } = useEnderecos(depositoId)
  const ruas = [...new Set(enderecos?.map((e) => e.rua))]

  const handleOk = () => {
    form.validateFields().then(async ({ ruas: ruasEscolhidas, semContagemHaDias, ...valores }) => {
      try {
        const inventario = await abrir.mutateAsync({
          empresaId: empresaAtivaId ?? 0,
          depositoId,
          ...valores,
          semContagemHaDias: semContagemHaDias ?? undefined,
          enderecoIds: ruasEscolhidas?.length
            ? enderecos?.filter((e) => ruasEscolhidas.includes(e.rua)).map((e) => e.id)
            : undefined,
        })
        message.success('Inventário aberto.')
        form.resetFields()
        onClose()
        navigate(`/estoque/inventarios/${inventario.id}`)
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao abrir inventário.')
      }
    })
  }

  return (
    <Modal
      title="Abrir inventário"
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Abrir"
      cancelText="Cancelar"
      confirmLoading={abrir.isPending}
      destroyOnHidden
    >
      <Form form={form} name="abrirInventarioForm" layout="vertical" initialValues={VALORES_PADRAO}>
        <Form.Item
          name="tipo"
          label="Tipo de contagem"
          rules={[{ required: true }]}
          tooltip="Cega força uma contagem real, sem o contador ver o saldo esperado. Por saldo é mais rápida, mas mais sujeita a viés."
        >
          <Select options={Object.entries(TIPO_INVENTARIO_LABEL).map(([value, label]) => ({ value, label }))} />
        </Form.Item>
        <Form.Item
          name="classes"
          label="Curva ABC (cíclico)"
          tooltip="Saídas dos últimos 90 dias; produto sem saída conta como C. Vazio = todos."
        >
          <Select mode="multiple" allowClear options={['A', 'B', 'C'].map((c) => ({ value: c, label: `Classe ${c}` }))} />
        </Form.Item>
        {ruas.length > 0 && (
          <Form.Item
            name="ruas"
            label="Ruas"
            tooltip="Entram os produtos endereçados nessas ruas. Conte o total de cada um no depósito, não só o da rua."
          >
            <Select mode="multiple" allowClear options={ruas.map((r) => ({ value: r, label: r }))} />
          </Form.Item>
        )}
        <Form.Item name="semContagemHaDias" label="Somente sem contagem há (dias)">
          <InputNumber min={1} precision={0} style={{ width: '100%' }} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
