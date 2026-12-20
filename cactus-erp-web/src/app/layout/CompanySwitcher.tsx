import { useState } from 'react'
import { Select, App } from 'antd'
import { BankOutlined } from '@ant-design/icons'
import { useQueries } from '@tanstack/react-query'
import { useAuth } from '@features/auth/useAuth'
import { useEmpresasDisponiveis } from '@features/auth/queries'
import { buscarEmpresa } from '@features/empresas/api'

/**
 * Header: lista as empresas em que o usuário tem papel atribuído
 * (`GET /empresas-disponiveis`) e troca a empresa ativa (`POST /trocar-empresa`)
 * via `authStore.trocarEmpresaAtiva` — ver authStore.ts para o porquê disso não
 * ser um simples PUT de preferência local (o token efetivo de API muda inteiro).
 *
 * Usa `App.useApp()` (não o `message` estático importado direto de 'antd') pra
 * consumir o `ConfigProvider`/tema corretamente — ver AppProviders.tsx, que já
 * monta o `<App>` do antd em volta de toda a árvore.
 */
export default function CompanySwitcher({ compacto = false }: { compacto?: boolean }) {
  const { message } = App.useApp()
  const { empresaAtivaId, trocarEmpresaAtiva, lojaId } = useAuth()
  const { data: empresas, isLoading } = useEmpresasDisponiveis()
  const [trocando, setTrocando] = useState(false)
  // Sem permissão de ver o cadastro (ou com ele fora do ar) a opção continua identificada pelo número.
  const cadastros = useQueries({
    queries: (empresas ?? []).map((e) => ({
      queryKey: ['empresa-nome', e.empresaId],
      queryFn: () => buscarEmpresa(e.empresaId),
      staleTime: 10 * 60_000,
      retry: false,
      enabled: lojaId == null,
    })),
  })

  async function handleChange(empresaId: number) {
    setTrocando(true)
    const hide = message.loading('Trocando empresa...', 0)
    try {
      await trocarEmpresaAtiva(empresaId)
      message.success('Empresa alterada com sucesso.')
    } catch (err) {
      // err já chega normalizado como AppError (ver shared/api/problemDetail.ts) —
      // o interceptor de resposta em httpClients.ts nunca deixa um AxiosError cru
      // escapar. Código real: SegurancaErrorCode.USUARIO_SEM_ACESSO_EMPRESA (backend).
      const codigo = (err as { codigo?: string })?.codigo
      message.error(
        codigo === 'SEGURANCA_USUARIO_SEM_ACESSO_EMPRESA'
          ? 'Você não tem papel atribuído nessa empresa.'
          : 'Não foi possível trocar de empresa.',
      )
    } finally {
      hide()
      setTrocando(false)
    }
  }

  if (lojaId != null) return null

  return (
    <Select
      value={empresaAtivaId ?? undefined}
      loading={isLoading || trocando}
      disabled={trocando}
      style={{ width: compacto ? 150 : 260 }}
      prefix={<BankOutlined aria-hidden />}
      aria-label="Empresa ativa"
      placeholder="Selecione a empresa"
      popupMatchSelectWidth={false}
      options={(empresas ?? []).map((e, i) => {
        const cadastro = cadastros[i]?.data
        return { value: e.empresaId, label: cadastro?.nomeFantasia || cadastro?.razaoSocial || `Empresa #${e.empresaId}` }
      })}
      onChange={handleChange}
    />
  )
}
