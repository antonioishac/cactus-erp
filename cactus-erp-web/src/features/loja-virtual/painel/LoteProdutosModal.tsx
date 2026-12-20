import { App, Alert, Form, InputNumber, Modal, Select } from 'antd'
import { useQueryClient } from '@tanstack/react-query'
import { useMutation } from '@tanstack/react-query'
import { useTodasCategorias } from '../queries'
import { aplicarLote, type AtualizacaoLoteRequest } from './painelApi'

interface Valores {
  situacao?: 'ATIVO' | 'INATIVO'
  ajustePercentualPreco?: number
  categoriaLojaId?: number
}

/** Edição em lote: só o que for preenchido é aplicado aos produtos selecionados (tudo ou nada). */
export default function LoteProdutosModal({ lojaId, produtoIds, onClose }: { lojaId?: number; produtoIds: number[]; onClose: (aplicou: boolean) => void }) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const [form] = Form.useForm<Valores>()
  const { data: categorias } = useTodasCategorias(lojaId)
  const aplicar = useMutation({
    mutationFn: (r: AtualizacaoLoteRequest) => aplicarLote(r),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['produtos-loja'] }),
  })

  async function ok() {
    const v = await form.validateFields()
    if (v.situacao === undefined && v.ajustePercentualPreco == null && v.categoriaLojaId === undefined) {
      message.warning('Preencha ao menos uma alteração.')
      return
    }
    try {
      const r = await aplicar.mutateAsync({ produtoIds, ...v, ajustePercentualPreco: v.ajustePercentualPreco ?? undefined })
      message.success(`${r.produtosAtualizados} produto(s) atualizado(s)${r.variantesComPrecoAjustado ? `, ${r.variantesComPrecoAjustado} preço(s) reajustado(s)` : ''}.`)
      onClose(true)
    } catch (e) {
      message.error(e instanceof Error ? e.message : 'Falha ao aplicar o lote.')
    }
  }

  return (
    <Modal open title={`Editar ${produtoIds.length} produto(s) em lote`} okText="Aplicar" cancelText="Cancelar" confirmLoading={aplicar.isPending} onOk={ok} onCancel={() => onClose(false)} destroyOnHidden>
      <Alert type="info" showIcon style={{ marginBottom: 16 }} title="Deixe em branco o que não quer mudar." />
      <Form form={form} name="loteProdutosForm" layout="vertical">
        <Form.Item name="situacao" label="Situação">
          <Select allowClear placeholder="Manter" options={[{ value: 'ATIVO', label: 'Ativar' }, { value: 'INATIVO', label: 'Inativar' }]} />
        </Form.Item>
        <Form.Item name="ajustePercentualPreco" label="Reajuste de preço (%)" extra="Ex.: 10 aumenta 10%; -15 dá 15% de desconto em preço e promoção. Entre -90 e 500.">
          <InputNumber min={-90} max={500} step={1} style={{ width: '100%' }} placeholder="Manter" />
        </Form.Item>
        <Form.Item name="categoriaLojaId" label="Mover para a categoria" extra={lojaId ? undefined : 'Selecione uma loja na lista para trocar de categoria.'}>
          <Select allowClear disabled={!lojaId} placeholder="Manter" options={categorias?.map((c) => ({ value: c.id, label: c.nome }))} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
