import { useState } from 'react'
import { App, Button, Flex, Select, Typography } from 'antd'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useCondicoesPagamento, useFormasPagamentoParaSelecao, useNotasFiscaisTipos, useVendedores } from '@features/vendas/queries'
import { lojaApi } from '@shared/api/httpClients'

export interface VinculoVenda {
  vendedorId?: number | null
  condicoesPagamentoId?: number | null
  notaFiscalTipoId?: number | null
  formaPagamentoId?: number | null
}

/** Cadastros de vendas do ERP; com os quatro preenchidos, cada pedido pago vira venda confirmada. */
export default function VendaErpCampos({ lojaId, atual }: { lojaId: number; atual?: VinculoVenda }) {
  const { message } = App.useApp()
  const cliente = useQueryClient()
  const [edicao, setEdicao] = useState<VinculoVenda>({})
  const valor = { ...atual, ...edicao }
  const { data: vendedores } = useVendedores(0, 100)
  const { data: condicoes } = useCondicoesPagamento(0, 100)
  const { data: tipos } = useNotasFiscaisTipos()
  const { data: formas } = useFormasPagamentoParaSelecao()
  const salvar = useMutation({
    mutationFn: () => lojaApi.put(`/api/v1/lojas/${lojaId}/erp/venda`, valor),
    onSuccess: () => {
      message.success('Venda no ERP atualizada.')
      return cliente.invalidateQueries()
    },
    onError: (erro) => message.error(erro.message),
  })

  const campos: [keyof VinculoVenda, string, { value: number; label: string }[] | undefined][] = [
    ['vendedorId', 'Vendedor da loja', vendedores?.conteudo.map((v) => ({ value: v.id, label: `Vendedor #${v.id}` }))],
    ['condicoesPagamentoId', 'Condição de pagamento', condicoes?.conteudo.map((c) => ({ value: c.id, label: c.nome }))],
    ['notaFiscalTipoId', 'Tipo de nota fiscal', tipos?.conteudo.map((t) => ({ value: t.id, label: t.nome }))],
    ['formaPagamentoId', 'Forma de pagamento', formas?.map((f) => ({ value: f.id, label: f.descricao }))],
  ]

  return (
    <Flex vertical gap={8} style={{ marginBottom: 16 }}>
      <Typography.Text type="secondary">
        Venda no ERP: preencha os quatro para o pedido pago virar venda (exige depósito e cliente). Nenhuma nota é emitida.
      </Typography.Text>
      {campos.map(([chave, rotulo, opcoes]) => (
        <Select
          key={chave}
          allowClear
          placeholder={rotulo}
          value={valor[chave] ?? undefined}
          options={opcoes}
          onChange={(v) => setEdicao((anterior) => ({ ...anterior, [chave]: v ?? null }))}
        />
      ))}
      <Button loading={salvar.isPending} onClick={() => salvar.mutate()}>
        Salvar venda no ERP
      </Button>
    </Flex>
  )
}
