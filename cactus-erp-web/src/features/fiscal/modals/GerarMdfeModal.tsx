import { moeda } from '@shared/format/moeda'
import { useMemo } from 'react'
import { useNavigate } from 'react-router-dom'
import { Alert, App, Col, DatePicker, Form, Input, InputNumber, Modal, Row, Select } from 'antd'
import type { Dayjs } from 'dayjs'
import { useAuth } from '@features/auth/useAuth'
import { useCtesDisponiveisParaMdfe, useGerarMdfe } from '../queries'
import type { GerarMdfeRequest } from '../types'

const TIPOS_CARGA = [
  ['01', 'Granel sólido'],
  ['02', 'Granel líquido'],
  ['03', 'Frigorificada'],
  ['04', 'Conteinerizada'],
  ['05', 'Carga geral'],
  ['06', 'Neogranel'],
  ['07', 'Perigosa (granel sólido)'],
  ['08', 'Perigosa (granel líquido)'],
  ['09', 'Perigosa (frigorificada)'],
  ['10', 'Perigosa (conteinerizada)'],
  ['11', 'Perigosa (carga geral)'],
].map(([value, label]) => ({ value, label }))

const TIPOS_RODADO = [
  ['01', 'Truck'],
  ['02', 'Toco'],
  ['03', 'Cavalo mecânico'],
  ['04', 'VAN'],
  ['05', 'Utilitário'],
  ['06', 'Outros'],
].map(([value, label]) => ({ value, label }))

const TIPOS_CARROCERIA = [
  ['00', 'Não aplicável'],
  ['01', 'Aberta'],
  ['02', 'Fechada/baú'],
  ['03', 'Graneleira'],
  ['04', 'Porta-contêiner'],
  ['05', 'Sider'],
].map(([value, label]) => ({ value, label }))

const obrigatorio = (message: string) => ({ required: true, message })
const digitos = (n: number) => ({ pattern: new RegExp(`^\\d{${n}}$`), message: `${n} dígitos, só números` })

interface GerarMdfeModalProps {
  open: boolean
  onClose: () => void
}

interface FormValues extends Omit<GerarMdfeRequest, 'empresaId' | 'dataInicioViagem'> {
  dataInicioViagem?: Dayjs
}

/**
 * MDF-e agrupa CT-e já AUTORIZADOS da empresa ativa numa viagem. Carga, peso e
 * municípios saem dos próprios CT-e (backend) — aqui só o que é da viagem:
 * veículo, condutor e data. O seletor vem de GET /mdfes/ctes-disponiveis — a
 * mesma regra que POST /mdfes valida, aplicada no banco (sem limite de página).
 */
export default function GerarMdfeModal({ open, onClose }: GerarMdfeModalProps) {
  const { message } = App.useApp()
  const navigate = useNavigate()
  const { empresaAtivaId } = useAuth()
  const [form] = Form.useForm<FormValues>()
  const gerar = useGerarMdfe()
  const lotacao = (Form.useWatch('cteIds', form)?.length ?? 0) === 1
  const { data: ctes, isLoading: carregando } = useCtesDisponiveisParaMdfe(empresaAtivaId, open)

  const opcoes = useMemo(
    () =>
      (ctes ?? []).map((cte) => ({
        value: cte.id,
        label: `CT-e ${cte.serie}/${cte.numero} — Venda #${cte.vendaId} — carga ${moeda(cte.valorTotalCarga ?? 0)}`,
      })),
    [ctes],
  )

  const handleOk = () => {
    form.validateFields().then(async (valores) => {
      if (empresaAtivaId == null) {
        message.error('Selecione uma empresa ativa antes de gerar o MDF-e.')
        return
      }
      const request: GerarMdfeRequest = {
        ...valores,
        empresaId: empresaAtivaId,
        veiculoPlaca: valores.veiculoPlaca.toUpperCase(),
        veiculoUf: valores.veiculoUf?.toUpperCase() || undefined,
        dataInicioViagem: valores.dataInicioViagem ? valores.dataInicioViagem.format('YYYY-MM-DD') : undefined,
        ciotResponsavelDocumento: valores.ciotResponsavelDocumento || undefined,
        produto: { ...valores.produto, ncm: valores.produto.ncm || undefined },
        pagamento: lotacao ? valores.pagamento : undefined,
      }
      try {
        const mdfe = await gerar.mutateAsync(request)
        message.success('MDF-e gerado em rascunho.')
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
      title="Novo MDF-e"
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Gerar MDF-e"
      cancelText="Cancelar"
      confirmLoading={gerar.isPending}
      width={680}
      destroyOnHidden
    >
      {!carregando && opcoes.length === 0 && (
        <Alert
          style={{ marginBottom: 16 }}
          type="info"
          showIcon
          title="Nenhum CT-e disponível"
          description="Só entram CT-e autorizados da empresa ativa que ainda não estão em outro MDF-e."
        />
      )}
      <Form form={form} name="gerarMdfeForm" layout="vertical">
        <Form.Item name="cteIds" label="CT-e da viagem" rules={[{ required: true, message: 'Selecione ao menos um CT-e' }]}>
          <Select mode="multiple" loading={carregando} options={opcoes} placeholder="CT-e autorizados e livres" />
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
          <Col span={12}>
            <Form.Item name="veiculoRenavam" label="RENAVAM" rules={[{ max: 11 }]}>
              <Input maxLength={11} />
            </Form.Item>
          </Col>
        </Row>
        <Row gutter={12}>
          <Col span={8}>
            <Form.Item name="veiculoTaraKg" label="Tara (kg)" rules={[{ required: true, message: 'Informe a tara' }]}>
              <InputNumber<number> style={{ width: '100%' }} min={0} decimalSeparator="," />
            </Form.Item>
          </Col>
          <Col span={8}>
            <Form.Item name="veiculoCapacidadeKg" label="Capacidade (kg)">
              <InputNumber<number> style={{ width: '100%' }} min={0} decimalSeparator="," />
            </Form.Item>
          </Col>
          <Col span={8}>
            <Form.Item name="rntrc" label="RNTRC" rules={[{ max: 8 }]} tooltip="Vazio = RNTRC do primeiro CT-e">
              <Input maxLength={8} />
            </Form.Item>
          </Col>
        </Row>
        <Row gutter={12}>
          <Col span={12}>
            <Form.Item name="tipoRodado" label="Tipo de rodado" initialValue="06">
              <Select options={TIPOS_RODADO} />
            </Form.Item>
          </Col>
          <Col span={12}>
            <Form.Item name="tipoCarroceria" label="Tipo de carroceria" initialValue="02">
              <Select options={TIPOS_CARROCERIA} />
            </Form.Item>
          </Col>
        </Row>
        <Row gutter={12}>
          <Col span={12}>
            <Form.Item name="condutorNome" label="Condutor" rules={[{ required: true, message: 'Informe o condutor' }, { max: 60 }]}>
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
          <Col span={12}>
            <Form.Item name="ciot" label="CIOT" rules={[obrigatorio('Informe o CIOT'), digitos(12)]}>
              <Input maxLength={12} />
            </Form.Item>
          </Col>
          <Col span={12}>
            <Form.Item
              name="ciotResponsavelDocumento"
              label="CNPJ/CPF responsável pelo CIOT"
              tooltip="Vazio = CNPJ da empresa"
              rules={[{ pattern: /^(\d{11}|\d{14})$/, message: '11 ou 14 dígitos' }]}
            >
              <Input maxLength={14} />
            </Form.Item>
          </Col>
        </Row>
        <Row gutter={12}>
          <Col span={8}>
            <Form.Item name={['produto', 'tipoCarga']} label="Tipo de carga" rules={[obrigatorio('Informe o tipo')]}>
              <Select options={TIPOS_CARGA} />
            </Form.Item>
          </Col>
          <Col span={10}>
            <Form.Item name={['produto', 'descricao']} label="Produto predominante" rules={[obrigatorio('Informe o produto'), { min: 2, max: 120 }]}>
              <Input maxLength={120} />
            </Form.Item>
          </Col>
          <Col span={6}>
            <Form.Item name={['produto', 'ncm']} label="NCM" rules={[{ required: lotacao, message: 'Informe o NCM' }, digitos(8)]}>
              <Input maxLength={8} />
            </Form.Item>
          </Col>
        </Row>
        <Row gutter={12}>
          <Col span={12}>
            <Form.Item name={['seguro', 'seguradoraNome']} label="Seguradora" rules={[obrigatorio('Informe a seguradora'), { min: 2, max: 30 }]}>
              <Input maxLength={30} />
            </Form.Item>
          </Col>
          <Col span={12}>
            <Form.Item name={['seguro', 'seguradoraCnpj']} label="CNPJ da seguradora" rules={[obrigatorio('Informe o CNPJ'), digitos(14)]}>
              <Input maxLength={14} />
            </Form.Item>
          </Col>
        </Row>
        <Row gutter={12}>
          <Col span={8}>
            <Form.Item name={['seguro', 'apolice']} label="Apólice" rules={[obrigatorio('Informe a apólice'), { max: 20 }]}>
              <Input maxLength={20} />
            </Form.Item>
          </Col>
          <Col span={8}>
            <Form.Item name={['seguro', 'averbacao']} label="Averbação" rules={[obrigatorio('Informe a averbação'), { max: 40 }]}>
              <Input maxLength={40} />
            </Form.Item>
          </Col>
          <Col span={8}>
            <Form.Item name={['seguro', 'responsavel']} label="Responsável pelo seguro" initialValue="EMITENTE">
              <Select
                options={[
                  { value: 'EMITENTE', label: 'Emitente do MDF-e' },
                  { value: 'CONTRATANTE', label: 'Contratante' },
                ]}
              />
            </Form.Item>
          </Col>
        </Row>
        {lotacao && (
          <>
            <Alert
              style={{ marginBottom: 16 }}
              type="info"
              showIcon
              title="Carga lotação (um único CT-e)"
              description="Informe onde o frete é recebido: PIX, ou banco e agência, ou o CNPJ da instituição de pagamento."
            />
            <Row gutter={12}>
              <Col span={8}>
                <Form.Item name={['pagamento', 'pix']} label="Chave PIX" rules={[{ max: 60 }]}>
                  <Input maxLength={60} />
                </Form.Item>
              </Col>
              <Col span={4}>
                <Form.Item name={['pagamento', 'banco']} label="Banco" rules={[{ max: 5 }]}>
                  <Input maxLength={5} />
                </Form.Item>
              </Col>
              <Col span={4}>
                <Form.Item name={['pagamento', 'agencia']} label="Agência" rules={[{ max: 10 }]}>
                  <Input maxLength={10} />
                </Form.Item>
              </Col>
              <Col span={8}>
                <Form.Item name={['pagamento', 'ipefCnpj']} label="CNPJ da IPEF" rules={[digitos(14)]}>
                  <Input maxLength={14} />
                </Form.Item>
              </Col>
            </Row>
          </>
        )}
      </Form>
    </Modal>
  )
}
