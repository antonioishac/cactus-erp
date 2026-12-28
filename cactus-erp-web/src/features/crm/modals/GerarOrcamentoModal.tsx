import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { App, DatePicker, Form, Modal, Select, Typography } from 'antd'
import type { Dayjs } from 'dayjs'
import { useCriarOrcamento, useTodasCondicoesPagamento } from '@features/vendas/queries'
import AsyncSelect from '@shared/ui/AsyncSelect'
import { useBuscaClientesParaSelecao, useClienteResumo, useVendedoresComNome, useVincularOrcamento } from '../queries'
import type { OportunidadeResponse } from '../types'

interface FormValues {
  clienteId: number
  vendedorId: number
  condicoesPagamentoId: number
  validade?: Dayjs
}

interface GerarOrcamentoModalProps {
  open: boolean
  oportunidade: OportunidadeResponse
  onClose: () => void
}

/** Cria o orçamento (rascunho, sem itens) no vendas-service e guarda a referência na oportunidade. */
export default function GerarOrcamentoModal({ open, oportunidade, onClose }: GerarOrcamentoModalProps) {
  const navigate = useNavigate()
  const { message } = App.useApp()
  const [form] = Form.useForm<FormValues>()
  const [termo, setTermo] = useState<string | undefined>(undefined)
  const { data: clientes, isLoading: carregandoClientes } = useBuscaClientesParaSelecao(termo)
  const { data: clienteAtual } = useClienteResumo(oportunidade.clienteId)
  const { data: vendedores } = useVendedoresComNome()
  const { data: condicoes } = useTodasCondicoesPagamento()
  const criar = useCriarOrcamento()
  const vincular = useVincularOrcamento(oportunidade.id)

  useEffect(() => {
    if (open) {
      form.resetFields()
      form.setFieldsValue({ clienteId: oportunidade.clienteId, vendedorId: oportunidade.vendedorId })
    }
  }, [open, oportunidade.clienteId, oportunidade.vendedorId, form])

  async function handleOk() {
    const valores = await form.validateFields()
    let orcamentoId: number | undefined
    try {
      const orcamento = await criar.mutateAsync({
        ...valores,
        validade: valores.validade?.format('YYYY-MM-DD'),
        observacao: `Oportunidade #${oportunidade.id} — ${oportunidade.nome}`,
      })
      orcamentoId = orcamento.id
      await vincular.mutateAsync(orcamentoId)
      message.success('Orçamento criado. Adicione os itens.')
      navigate(`/vendas/orcamentos/${orcamentoId}`)
    } catch (erro) {
      const detalhe = erro instanceof Error ? erro.message : 'Falha ao gerar orçamento.'
      if (orcamentoId === undefined) {
        message.error(detalhe)
      } else {
        message.error(`O orçamento #${orcamentoId} foi criado, mas não ficou ligado à oportunidade: ${detalhe}`)
        onClose()
      }
    }
  }

  return (
    <Modal
      title="Gerar orçamento"
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Gerar"
      cancelText="Cancelar"
      confirmLoading={criar.isPending || vincular.isPending}
      destroyOnHidden
    >
      <Typography.Paragraph type="secondary">O orçamento nasce em rascunho; os itens são incluídos na tela dele.</Typography.Paragraph>
      <Form form={form} name="gerarOrcamentoForm" layout="vertical">
        <Form.Item name="clienteId" label="Cliente" rules={[{ required: true, message: 'Selecione o cliente' }]}>
          <AsyncSelect
            opcoes={clientes}
            carregando={carregandoClientes}
            termo={termo}
            onTermoChange={setTermo}
            toOption={(c) => ({ value: c.id, label: c.nome })}
            labelValorAtual={clienteAtual?.nome}
          />
        </Form.Item>
        <Form.Item name="vendedorId" label="Vendedor" rules={[{ required: true, message: 'Selecione o vendedor' }]}>
          <Select showSearch optionFilterProp="label" options={vendedores?.map((v) => ({ value: v.id, label: v.nome }))} />
        </Form.Item>
        <Form.Item name="condicoesPagamentoId" label="Condição de pagamento" rules={[{ required: true, message: 'Selecione a condição' }]}>
          <Select options={condicoes?.conteudo.map((c) => ({ value: c.id, label: c.nome }))} />
        </Form.Item>
        <Form.Item name="validade" label="Validade do orçamento">
          <DatePicker style={{ width: '100%' }} format="DD/MM/YYYY" />
        </Form.Item>
      </Form>
    </Modal>
  )
}
