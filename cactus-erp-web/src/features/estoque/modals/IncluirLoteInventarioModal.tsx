import { useState } from 'react'
import { App, Form, Modal, Select } from 'antd'
import { useQueries } from '@tanstack/react-query'
import { buscarProduto } from '@features/produtos/api'
import { useIncluirItemInventario, useLotes } from '../queries'

const SEM_LOTE = 0

interface Props {
  inventarioId: number
  produtoIds: number[]
  open: boolean
  onClose: () => void
}

/** Lote achado na prateleira que não veio na abertura (sem saldo no sistema), ou sobra sem lote. */
export default function IncluirLoteInventarioModal({ inventarioId, produtoIds, open, onClose }: Props) {
  const { message } = App.useApp()
  const [produtoId, setProdutoId] = useState<number>()
  const [loteId, setLoteId] = useState<number>()
  const produtos = useQueries({
    queries: (open ? produtoIds : []).map((id) => ({ queryKey: ['produtos', id], queryFn: () => buscarProduto(id) })),
  })
  const { data: lotes, isLoading } = useLotes(produtoId, 0, 200)
  const incluir = useIncluirItemInventario(inventarioId)

  function fechar() {
    setProdutoId(undefined)
    setLoteId(undefined)
    onClose()
  }

  async function confirmar() {
    if (produtoId === undefined || loteId === undefined) return
    try {
      await incluir.mutateAsync({ produtoId, loteId: loteId === SEM_LOTE ? undefined : loteId })
      message.success('Linha incluída: informe a quantidade contada.')
      fechar()
    } catch (erro) {
      message.error(erro instanceof Error ? erro.message : 'Falha ao incluir a linha.')
    }
  }

  return (
    <Modal
      title="Incluir lote na contagem"
      open={open}
      onCancel={fechar}
      onOk={confirmar}
      okText="Incluir"
      cancelText="Voltar"
      okButtonProps={{ disabled: produtoId === undefined || loteId === undefined }}
      confirmLoading={incluir.isPending}
      destroyOnHidden
    >
      <Form layout="vertical">
        <Form.Item label="Produto">
          <Select
            showSearch
            aria-label="Produto"
            optionFilterProp="label"
            value={produtoId}
            onChange={(v) => {
              setProdutoId(v)
              setLoteId(undefined)
            }}
            options={produtoIds.map((id, i) => {
              const p = produtos[i]?.data
              return { value: id, label: p ? `${p.codigoInterno} — ${p.nome}` : `#${id}` }
            })}
          />
        </Form.Item>
        <Form.Item label="Lote" extra="Lote novo: cadastre antes em Estoque > Lotes.">
          <Select
            showSearch
            aria-label="Lote"
            optionFilterProp="label"
            disabled={produtoId === undefined}
            loading={isLoading && produtoId !== undefined}
            value={loteId}
            onChange={setLoteId}
            options={[
              { value: SEM_LOTE, label: 'Sem lote' },
              ...(lotes?.conteudo ?? []).map((l) => ({ value: l.id, label: l.codigo })),
            ]}
          />
        </Form.Item>
      </Form>
    </Modal>
  )
}
