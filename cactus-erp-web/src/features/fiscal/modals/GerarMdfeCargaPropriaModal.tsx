import { useMemo } from 'react'
import { useNavigate } from 'react-router-dom'
import { Alert, App, Col, DatePicker, Form, Input, InputNumber, Modal, Row, Select } from 'antd'
import type { Dayjs } from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { moeda } from '@shared/format/moeda'
import { useGerarMdfeCargaPropria, useNfesDisponiveisParaMdfe } from '../queries'
import type { GerarMdfeCargaPropriaRequest } from '../types'

interface Props {
  open: boolean
  onClose: () => void
}

interface FormValues extends Omit<GerarMdfeCargaPropriaRequest, 'empresaId' | 'dataInicioViagem'> {
  dataInicioViagem?: Dayjs
}

/**
 * MDF-e de carga própria (mercadoria da própria empresa no próprio veículo): agrupa NF-e autorizadas, sem CT-e,
 * seguro, CIOT ou pagamento de frete. Destino, valor e produto predominante saem das notas (backend).
 */
export default function GerarMdfeCargaPropriaModal({ open, onClose }: Props) {
  const { message } = App.useApp()
  const navigate = useNavigate()
  const { empresaAtivaId } = useAuth()
  const [form] = Form.useForm<FormValues>()
  const gerar = useGerarMdfeCargaPropria()
  const { data: notas, isLoading: carregando } = useNfesDisponiveisParaMdfe(empresaAtivaId, open)

  const opcoes = useMemo(
    () =>
      (notas ?? []).map((n) => ({
        value: n.id,
        label: `NF-e ${n.serie}/${n.numero}${n.vendaId ? ` — Venda #${n.vendaId}` : ''} — ${moeda(n.valorTotal ?? 0)}${n.pesoBruto ? ` — ${n.pesoBruto} kg` : ' — sem peso'}`,
      })),
    [notas],
  )

  const handleOk = () => {
    form.validateFields().then(async (valores) => {
      if (empresaAtivaId == null) {
        message.error('Selecione uma empresa ativa antes de gerar o MDF-e.')
        return
      }
      const request: GerarMdfeCargaPropriaRequest = {
        ...valores,
        empresaId: empresaAtivaId,
        veiculoPlaca: valores.veiculoPlaca.toUpperCase(),
        veiculoUf: valores.veiculoUf?.toUpperCase() || undefined,
        veiculoRenavam: valores.veiculoRenavam || undefined,
        rntrc: valores.rntrc || undefined,
        dataInicioViagem: valores.dataInicioViagem ? valores.dataInicioViagem.format('YYYY-MM-DD') : undefined,
      }
      try {
        const mdfe = await gerar.mutateAsync(request)
        message.success('MDF-e de carga própria gerado em rascunho.')
        form.resetFields()
        onClose()
        navigate(`/fiscal/mdfes/${mdfe.id}`)
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao gerar MDF-e.')
      }
    })
  }

  return (
    <Modal
      title="MDF-e de carga própria"
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Gerar MDF-e"
      cancelText="Cancelar"
      confirmLoading={gerar.isPending}
      width={680}
      destroyOnHidden
    >
      <Alert
        style={{ marginBottom: 16 }}
        type="info"
        showIcon
        title="Entrega da sua mercadoria no seu veículo"
        description="Só entram NF-e autorizadas, com destino dentro do estado e fora de outro MDF-e. Transportadora contratada emite o próprio manifesto."
      />
      <Form form={form} name="gerarMdfeCargaPropriaForm" layout="vertical">
        <Form.Item name="nfeIds" label="NF-e da viagem" rules={[{ required: true, message: 'Selecione ao menos uma NF-e' }]}>
          <Select mode="multiple" loading={carregando} options={opcoes} placeholder="NF-e autorizadas e livres" optionFilterProp="label" />
        </Form.Item>
        <Row gutter={12}>
          <Col span={8}>
            <Form.Item
              name="veiculoPlaca"
              label="Placa"
              rules={[
                { required: true, message: 'Informe a placa' },
                { pattern: /^[A-Za-z0-9]{7}$/, message: '7 caracteres, sem hífen' },
              ]}
            >
              <Input maxLength={7} placeholder="ABC1D23" />
            </Form.Item>
          </Col>
          <Col span={4}>
            <Form.Item name="veiculoUf" label="UF" rules={[{ len: 2, message: '2 letras' }]} tooltip="Vazio = UF da empresa">
              <Input maxLength={2} />
            </Form.Item>
          </Col>
          <Col span={6}>
            <Form.Item name="veiculoTaraKg" label="Tara (kg)" rules={[{ required: true, message: 'Informe a tara' }]}>
              <InputNumber<number> style={{ width: '100%' }} min={1} decimalSeparator="," />
            </Form.Item>
          </Col>
          <Col span={6}>
            <Form.Item name="veiculoCapacidadeKg" label="Capacidade (kg)">
              <InputNumber<number> style={{ width: '100%' }} min={0} decimalSeparator="," />
            </Form.Item>
          </Col>
        </Row>
        <Row gutter={12}>
          <Col span={8}>
            <Form.Item name="tipoRodado" label="Tipo de rodado" initialValue="05">
              <Select
                options={[
                  { value: '01', label: 'Truck' },
                  { value: '02', label: 'Toco' },
                  { value: '04', label: 'VAN' },
                  { value: '05', label: 'Utilitário' },
                  { value: '06', label: 'Outros' },
                ]}
              />
            </Form.Item>
          </Col>
          <Col span={8}>
            <Form.Item name="tipoCarroceria" label="Carroceria" initialValue="02">
              <Select
                options={[
                  { value: '00', label: 'Não aplicável' },
                  { value: '01', label: 'Aberta' },
                  { value: '02', label: 'Fechada/baú' },
                  { value: '03', label: 'Graneleira' },
                  { value: '04', label: 'Porta-contêiner' },
                  { value: '05', label: 'Sider' },
                ]}
              />
            </Form.Item>
          </Col>
          <Col span={8}>
            <Form.Item name="veiculoRenavam" label="RENAVAM" rules={[{ max: 11 }]}>
              <Input maxLength={11} />
            </Form.Item>
          </Col>
        </Row>
        <Row gutter={12}>
          <Col span={12}>
            <Form.Item name="condutorNome" label="Condutor" rules={[{ required: true, message: 'Informe o condutor' }, { min: 2, max: 60 }]}>
              <Input maxLength={60} />
            </Form.Item>
          </Col>
          <Col span={6}>
            <Form.Item
              name="condutorCpf"
              label="CPF do condutor"
              rules={[
                { required: true, message: 'Informe o CPF' },
                { pattern: /^\d{11}$/, message: '11 dígitos, só números' },
              ]}
            >
              <Input maxLength={11} />
            </Form.Item>
          </Col>
          <Col span={6}>
            <Form.Item name="dataInicioViagem" label="Início da viagem" tooltip="Vazio = hoje">
              <DatePicker style={{ width: '100%' }} format="DD/MM/YYYY" />
            </Form.Item>
          </Col>
        </Row>
        <Row gutter={12}>
          <Col span={8}>
            <Form.Item name="pesoBrutoKg" label="Peso bruto total (kg)" tooltip="Vazio = soma do peso das NF-e">
              <InputNumber<number> style={{ width: '100%' }} min={0.001} decimalSeparator="," />
            </Form.Item>
          </Col>
          <Col span={10}>
            <Form.Item name={['produto', 'descricao']} label="Produto predominante" tooltip="Vazio = item de maior valor das NF-e" rules={[{ min: 2, max: 120 }]}>
              <Input maxLength={120} />
            </Form.Item>
          </Col>
          <Col span={6}>
            <Form.Item name="rntrc" label="RNTRC" tooltip="Opcional na carga própria" rules={[{ pattern: /^\d{8}$/, message: '8 dígitos' }]}>
              <Input maxLength={8} />
            </Form.Item>
          </Col>
        </Row>
      </Form>
    </Modal>
  )
}
