import { useState } from 'react'
import { App, Modal, Select, Typography } from 'antd'
import { useBuscaProdutosParaSelecao } from '@features/estoque/queries'
import { useVincularProdutoErp } from '../queries'
import type { VarianteProdutoLojaResponse } from '../types'

interface Props {
  variante: VarianteProdutoLojaResponse
  onClose: () => void
}

export default function VinculoErpModal({ variante, onClose }: Props) {
  const { message } = App.useApp()
  const [termo, setTermo] = useState<string | undefined>(undefined)
  const [produtoId, setProdutoId] = useState<number | undefined>(variante.produtoErpId)
  const { data: produtos, isLoading } = useBuscaProdutosParaSelecao(termo)
  const vincular = useVincularProdutoErp()

  async function salvar() {
    try {
      await vincular.mutateAsync({ varianteId: variante.id, produtoErpId: produtoId })
      message.success(produtoId ? 'Produto vinculado.' : 'Vínculo removido.')
      onClose()
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao vincular o produto.')
    }
  }

  const opcoes = produtos?.map((p) => ({ value: p.id, label: p.nome })) ?? []
  if (produtoId && !opcoes.some((o) => o.value === produtoId)) {
    opcoes.unshift({ value: produtoId, label: `Produto #${produtoId}` })
  }

  return (
    <Modal
      title={`Produto no ERP — ${variante.sku}`}
      open
      onCancel={onClose}
      onOk={salvar}
      okText="Salvar"
      cancelText="Voltar"
      confirmLoading={vincular.isPending}
    >
      <Typography.Paragraph type="secondary">
        Preço e estoque desta variante passam a vir do ERP na próxima sincronização. Limpe o campo para desvincular.
      </Typography.Paragraph>
      <Select
        allowClear
        showSearch
        filterOption={false}
        style={{ width: '100%' }}
        placeholder="Digite o nome do produto"
        value={produtoId}
        loading={isLoading && !!termo}
        onSearch={setTermo}
        onChange={setProdutoId}
        options={opcoes}
      />
    </Modal>
  )
}
