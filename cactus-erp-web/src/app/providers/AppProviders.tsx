import { useEffect, useMemo, type ReactNode } from 'react'
import { ConfigProvider, App as AntApp } from 'antd'
import ptBR from 'antd/locale/pt_BR'
import { QueryClientProvider } from '@tanstack/react-query'
import type { User } from 'oidc-client-ts'
import { authClient } from '@features/auth/authClient'
import { useAuthStore } from '@features/auth/authStore'
import { aoNaoAutorizado, aoReconectar, encerrarSeRecusado, restaurarSessao } from '@features/auth/sessao'
import { configureHttpAuth } from '@shared/api/httpClients'
import { queryClient } from '@shared/api/queryClient'
import { buildCactusTheme } from '@app/theme/antdTheme'
import { iniciarTema, useThemeStore } from '@app/theme/themeStore'

/**
 * Composition root: liga o `authStore` ao `oidc-client-ts` (restaura sessão
 * salva no boot, assina renovação silenciosa) e ao `httpClients` (injeção de
 * dependência — ver comentário em shared/api/httpClients.ts), e monta os
 * providers globais (tema antd, TanStack Query). Roda uma única vez, no topo
 * da árvore (ver main.tsx).
 */
export default function AppProviders({ children }: { children: ReactNode }) {
  const temaResolvido = useThemeStore((s) => s.resolved)
  const cactusTheme = useMemo(() => buildCactusTheme(temaResolvido), [temaResolvido])
  useEffect(() => iniciarTema(), [])
  const handleUserRenewed = useAuthStore((s) => s.handleUserRenewed)
  const markInitialized = useAuthStore((s) => s.markInitialized)

  useEffect(() => {
    configureHttpAuth(() => useAuthStore.getState().effectiveToken, aoNaoAutorizado)

    // Restaura sessão existente do localStorage (F5, nova aba) sem precisar
    // repetir o fluxo de redirect.
    restaurarSessao().catch(() => markInitialized())

    // Renovação silenciosa via iframe oculto + prompt=none (não refresh_token —
    // o Authorization Server não emite um pra client público, ver authClient.ts),
    // disparada automaticamente pela lib perto da expiração do access token.
    // `addUserLoaded` dispara igual não importa o mecanismo de renovação por
    // trás — ver authStore.handleUserRenewed para a interação com a empresa ativa.
    const onUserLoaded = (user: User) => {
      handleUserRenewed(user).catch(() => undefined)
    }
    // Só a recusa do servidor de autorização encerra a sessão (ver sessao.ts);
    // falha de rede mantém o app aberto e renova ao reconectar.
    const onSilentRenewError = (erro: Error) => {
      encerrarSeRecusado(erro)
    }

    authClient.events.addUserLoaded(onUserLoaded)
    authClient.events.addSilentRenewError(onSilentRenewError)
    window.addEventListener('online', aoReconectar)

    return () => {
      authClient.events.removeUserLoaded(onUserLoaded)
      authClient.events.removeSilentRenewError(onSilentRenewError)
      window.removeEventListener('online', aoReconectar)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- só monta uma vez, ações do zustand são estáveis
  }, [])

  return (
    <ConfigProvider theme={cactusTheme} locale={ptBR}>
      <AntApp>
        <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
      </AntApp>
    </ConfigProvider>
  )
}
