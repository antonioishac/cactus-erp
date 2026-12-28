import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Switch, Tooltip } from 'antd'
import { useAuth } from '@features/auth/useAuth'
import { cadastroBaseApi } from '@shared/api/httpClients'

interface Disponibilidade {
  empresaId: number
  disponivel: boolean
}

/** Liga/desliga o produto na filial ativa; grava na hora, independente do "Salvar" do cadastro. */
export function DisponibilidadeFilial({ produtoId, podeEditar }: { produtoId: number; podeEditar: boolean }) {
  const { empresaAtivaId: empresaId } = useAuth()
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const url = `/api/v1/produtos/${produtoId}/disponibilidade`
  const chave = ['produtos', produtoId, 'disponibilidade', empresaId]

  const { data } = useQuery({
    queryKey: chave,
    queryFn: async () => (await cadastroBaseApi.get<Disponibilidade>(url, { params: { empresaId } })).data,
    enabled: empresaId != null,
  })
  const salvar = useMutation({
    mutationFn: async (disponivel: boolean) =>
      (await cadastroBaseApi.put<Disponibilidade>(url, { empresaId, disponivel })).data,
    onSuccess: (resposta) => {
      queryClient.setQueryData(chave, resposta)
      message.success(resposta.disponivel ? 'Produto disponível nesta filial.' : 'Produto indisponível nesta filial.')
    },
    onError: (erro) => message.error(erro instanceof Error ? erro.message : 'Falha ao alterar a disponibilidade.'),
  })

  if (!data) return null

  return (
    <Tooltip title="Vale só para a filial ativa e o PDV dela. Grava na hora.">
      <Switch
        checked={data.disponivel}
        loading={salvar.isPending}
        disabled={!podeEditar}
        onChange={(valor) => salvar.mutate(valor)}
        checkedChildren="Vende nesta filial"
        unCheckedChildren="Fora desta filial"
      />
    </Tooltip>
  )
}
