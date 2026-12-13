import { useEffect } from 'react'
import { Alert, App, Form, Input, Modal, Select } from 'antd'
import { useAtualizarRegra, useCriarRegra, useTodasContas, useTodosCentrosCusto } from '../queries'
import { EVENTO_CONTABIL_LABEL, MARCADORES_HISTORICO, marcadoresInvalidos } from '../types'
import type { EventoContabil, RegraContabilizacaoRequest, RegraContabilizacaoResponse } from '../types'

interface Props {
  open: boolean
  empresaId: number
  valorInicial?: RegraContabilizacaoResponse
  onClose: () => void
}

export default function RegraContabilizacaoModal({ open, empresaId, valorInicial, onClose }: Props) {
  const { message } = App.useApp()
  const [form] = Form.useForm<RegraContabilizacaoRequest>()
  const criar = useCriarRegra()
  const atualizar = useAtualizarRegra()
  const salvando = criar.isPending || atualizar.isPending

  const { data: contas, isLoading: carregandoContas } = useTodasContas(empresaId)
  const { data: centros } = useTodosCentrosCusto(empresaId)
  const contasAnaliticas = contas?.filter((c) => c.contaAnalitica)

  useEffect(() => {
    if (open) {
      form.setFieldsValue(valorInicial ?? { empresaId, situacao: 'ATIVO', historicoModelo: '{evento} {origemId}' })
    }
  }, [open, valorInicial, empresaId, form])

  const handleOk = () => {
    form.validateFields().then(async (valores) => {
      try {
        const request: RegraContabilizacaoRequest = { ...valores, empresaId }
        if (valorInicial) {
          await atualizar.mutateAsync({ id: valorInicial.id, request })
          message.success('Regra atualizada.')
        } else {
          await criar.mutateAsync(request)
          message.success('Regra criada.')
        }
        form.resetFields()
        onClose()
      } catch (erro) {
        message.error(erro instanceof Error ? erro.message : 'Falha ao salvar regra.')
      }
    })
  }

  const opcoesConta = contasAnaliticas?.map((c) => ({ value: c.id, label: `${c.codigo} — ${c.nome}` }))

  return (
    <Modal
      title={valorInicial ? 'Editar regra de contabilização' : 'Nova regra de contabilização'}
      open={open}
      onCancel={onClose}
      onOk={handleOk}
      okText="Salvar"
      cancelText="Cancelar"
      confirmLoading={salvando}
      destroyOnHidden
      width={600}
    >
      <Form form={form} name="regraContabilizacaoForm" layout="vertical">
        <Form.Item name="evento" label="Evento" rules={[{ required: true, message: 'Informe o evento' }]}>
          <Select
            disabled={!!valorInicial}
            placeholder="Evento de negócio"
            options={Object.entries(EVENTO_CONTABIL_LABEL).map(([value, label]) => ({ value, label }))}
          />
        </Form.Item>
        <Form.Item name="descricao" label="Descrição" rules={[{ max: 150 }]}>
          <Input />
        </Form.Item>
        <Form.Item
          name="contaDebitoId"
          label="Conta de débito"
          rules={[{ required: true, message: 'Informe a conta de débito' }]}
        >
          <Select showSearch loading={carregandoContas} optionFilterProp="label" options={opcoesConta} placeholder="Conta analítica" />
        </Form.Item>
        <Form.Item
          name="contaCreditoId"
          label="Conta de crédito"
          dependencies={['contaDebitoId']}
          rules={[
            { required: true, message: 'Informe a conta de crédito' },
            ({ getFieldValue }) => ({
              validator: (_, valor) =>
                valor && valor === getFieldValue('contaDebitoId')
                  ? Promise.reject(new Error('Débito e crédito devem ser contas diferentes'))
                  : Promise.resolve(),
            }),
          ]}
        >
          <Select showSearch loading={carregandoContas} optionFilterProp="label" options={opcoesConta} placeholder="Conta analítica" />
        </Form.Item>
        <Form.Item name="centroCustoId" label="Centro de custo (opcional)">
          <Select
            allowClear
            showSearch
            optionFilterProp="label"
            options={centros?.map((c) => ({ value: c.id, label: `${c.codigo} — ${c.nome}` }))}
          />
        </Form.Item>
        <Alert
          type="info"
          showIcon
          style={{ marginBottom: 12 }}
          message={`Marcadores disponíveis no histórico: ${MARCADORES_HISTORICO.join('  ')}`}
          description="{evento}: nome do evento; {origemId}: número da venda/compra/título de origem; {documento}: número do documento."
        />
        <Form.Item
          name="historicoModelo"
          label="Modelo de histórico"
          rules={[
            { required: true, message: 'Informe o modelo de histórico' },
            { max: 250 },
            {
              validator: (_, valor?: string) => {
                const invalidos = valor ? marcadoresInvalidos(valor) : []
                return invalidos.length > 0
                  ? Promise.reject(new Error(`Marcador(es) inválido(s): ${invalidos.join(', ')}`))
                  : Promise.resolve()
              },
            },
          ]}
        >
          <Input.TextArea rows={2} showCount maxLength={250} />
        </Form.Item>
      </Form>
    </Modal>
  )
}

export type { EventoContabil }
